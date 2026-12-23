# Architecture

This is how the app is put together. For the reasons, see [../DECISIONS.md](../DECISIONS.md).

## Module graph

Taken from each module's `build.gradle.kts`. An arrow means "depends on". The `threatwatch.android.feature` convention
plugin gives every feature `:core:designsystem`, `:core:domain` and `:core:model`, plus `:core:testing` for tests, so
those arrows are drawn once from the "all features" box. `:baselineprofile` and the test-only `:core:uitest` are left
out.

```mermaid
graph TD
    app[":app"]

    subgraph features["all :feature modules (convention plugin)"]
        feed[":feature:feed"]
        story[":feature:story"]
        subs[":feature:subscriptions"]
        alerts[":feature:alerts"]
        insights[":feature:insights (radar)"]
        debug[":feature:debug"]
    end

    ds[":core:designsystem"]
    domain[":core:domain (JVM)"]
    model[":core:model (JVM)"]
    data[":core:data"]
    db[":core:database"]
    net[":core:network"]
    sec[":core:security"]
    fake[":core:network-fake"]
    testing[":core:testing (JVM)"]

    app --> feed & story & subs & alerts & insights & debug
    app --> data & net & sec & ds & domain & model
    app -. "fakeImplementation only" .-> fake

    features --> ds & domain & model
    story --> sec
    alerts --> sec
    subs --> sec
    debug --> net & data & sec

    data --> domain
    data --> net
    data --> db
    data --> sec
    data --> model
    net --> domain
    net --> model
    fake --> net
    domain --> model
    ds --> model
    sec --> model
    sec --> domain
    testing --> domain
    testing --> model
```

A few things the graph tells you:

- `:core:network-fake` is reachable only through `fakeImplementation` in `:app`. Run `./gradlew :app:dependencies` and
  compare `liveDebugRuntimeClasspath` with `fakeDebugRuntimeClasspath`.
- Features don't depend on each other. Apart from `:feature:debug` they don't depend on `:core:data` or
  `:core:network`. They see repository interfaces from `:core:domain`, and Hilt modules in `:core:data` bind the
  implementations.
- `:core:model` and `:core:domain` are plain Kotlin/JVM (`threatwatch.jvm.library`), so nothing from Android can leak
  into the rules.
- `:core:database` has no project dependencies. It stores primitives and JSON, so it doesn't know the domain model.
- `:feature:debug` may use `:core:network`, `:core:data` and `:core:security` because it drives the backend, the session
  and the push token. Its screen is listed where `BuildConfig.DEBUG_MENU` is on:
  every fake build, release included, and live debug builds.

## Layers

| Layer | Modules | Responsibility |
|---|---|---|
| UI | `:feature:*`, `:core:designsystem`, `:app` | Compose screens, ViewModels that expose `StateFlow`, navigation (owned by `:app`), theme, motion clock, drawn scenes, and the settings, lock, intro and permission screens |
| Domain | `:core:domain`, `:core:model` | Models, repository interfaces, cadence summary and next fire preview, PATCH diff, draft validation, radar comparison, match and estimate rules, `Outcome<T>` and `DataError`. No Android. |
| Data | `:core:data`, `:core:database` | Repositories, mappers, Paging sources and the `RemoteMediator`, Room cache, `LiveFeedCheck`, `PauseCoordinator`, device registration, `ErrorReporter`, the notification code and the Quick Settings tile |
| Network | `:core:network`, `:core:network-fake` | Retrofit API, DTOs, interceptors, `SessionManager` and `TokenAuthenticator`, error mapping, `BackendControls` interface, and the fake server |
| Security | `:core:security` | `SecretBox`, `PushTarget`, `ExternalLinks`, `FLAG_SECURE` policy, crash key allow list, story export |

## Data flow

```mermaid
flowchart LR
    UI["Compose screen"] -- events --> VM["ViewModel"]
    VM -- "StateFlow (collectAsStateWithLifecycle)" --> UI
    VM --> Repo["Repository interface (domain)"]
    Repo --> Impl["Repository impl (data)"]
    Impl --> Api["ThreatWatchApi (Retrofit)"]
    Impl --> Room[("Room cache")]
    Api --> Ok["OkHttp: BaseUrl, Auth, logging, request log, Authenticator"]
    Ok --> Server["fake server (fake flavor) or live host"]
```

ViewModels expose `StateFlow`, and the lists are `PagingData` flows. A single call returns `Outcome`, with a `DataError`
on failure. A paged list carries the same `DataError` as a `DataException` in `LoadResult.Error`, so the screen still gets
a typed error. Of the network failures, the repositories send only 5xx and serialization errors to `ErrorReporter`;
device registration also reports when it gives up, whatever the error.

The last two rows of the table include Android components that aren't strictly UI or data.
[DECISIONS.md](../DECISIONS.md#module-placement-that-is-not-ideal) says why they sit there.

## The saved feed and its place

The unfiltered, unsearched feed is read from Room, filled by `FeedRemoteMediator`. Each appended page rewrites the table,
and the list is then read again around the reader, three pages at once. `KeepPlacePagingSource` wraps Room's source to
count the reader's place from the top of the table, not from the first row held. No page is ever dropped, so the rows held
have no fixed cap. Filtered and searched lists go to the network and don't use this.

What is saved belongs to one backend, named by the configured base URL. The database has one file per backend and deletes
any other; the push registration and the widget's titles count only for the backend they came from.

## The live check

`LiveFeedCheck` (in `:core:data`) is one loop for the whole app, so two checks never run at once. It runs while the app
is on screen, online and signed in. A check is due 60 seconds after the last answer. Failures double the wait up to 10
minutes, and a `Retry-After` from the server is obeyed. No check the app starts on its own begins within 60 seconds of
the one before.

```mermaid
flowchart LR
    Gate["on screen, online, signed in"] --> Loop["LiveFeedCheck"]
    Loop --> Head["FeedHead: first page of the feed"]
    Head -- "answer time, waiting stories" --> State["LiveCheck.state (domain)"]
    State --> Feed["feed: status text, 'N new stories'"]
    State --> Subs["subscriptions: realtime rows"]
    State --> Radar["radar: reads both windows again"]
```

New stories are held as "waiting" until you're shown them, so the list doesn't move under you.

## OkHttp chain

Interceptors run in this order:

1. `BaseUrlInterceptor` rewrites the host of each request.
2. `AuthInterceptor` adds the bearer token.
3. A console logger for headers only, added only when the APK is debuggable, with `Authorization` redacted.
4. `RequestLogInterceptor` records the request in memory for the Lab tab. `:app` provides the log, so that it
   keeps headers and bodies exactly in the builds that have the console.

`TokenAuthenticator` is the client's `Authenticator`. Connect and read timeouts are 10 s.

## Sequence: token expiry, 401, single flight refresh, retry

```mermaid
sequenceDiagram
    participant A as Call A
    participant B as Call B
    participant Ok as OkHttp
    participant Au as TokenAuthenticator
    participant S as SessionManager (Mutex)
    participant Srv as Server

    A->>Ok: GET /cyber-news (token T1)
    B->>Ok: GET /news-subscriptions (token T1)
    Ok->>Srv: both requests
    Srv-->>Ok: 401 (T1 expired)
    Ok->>Au: authenticate(A, 401)
    Ok->>Au: authenticate(B, 401)
    Au->>S: refresh(failed token T1)
    Au->>S: refresh(failed token T1)
    Note over S: A takes the Mutex and refreshes (about 1 s in the fake)
    S->>Srv: refresh
    Srv-->>S: T2
    Note over S: B gets the Mutex, sees current token T2 differs from T1, returns T2 without refreshing
    S-->>Au: T2
    Au-->>Ok: retry with T2 (A)
    Au-->>Ok: retry with T2 (B)
    Ok->>Srv: retried requests
    Srv-->>Ok: 200
    Note over Au: if the retried request also gets 401 (priorResponse != null), give up
```

`TokenAuthenticatorConcurrencyTest` runs the ten call version and asserts one refresh. If a refresh fails, the stale
token is kept and the call fails with the 401.

## Sequence: search with debounce and flatMapLatest

```mermaid
sequenceDiagram
    participant UI as Ask bar
    participant VM as AskViewModel
    participant R as Repository
    participant Srv as Server

    UI->>VM: onWords("ran")
    UI->>VM: onWords("rans")
    Note over VM: debounce 300 ms drops "ran"
    VM->>R: search("rans")
    R->>Srv: GET /cyber-news?q=rans (slow)
    UI->>VM: onWords("ransom")
    Note over VM: 300 ms later, distinctUntilChanged passes it
    VM->>R: search("ransom")
    Note over VM: flatMapLatest cancels the "rans" request
    R->>Srv: GET /cyber-news?q=ransom
    Srv-->>R: ransom results
    R-->>VM: the newest 5 and the count
    Srv-->>R: rans results arrive late
    Note over R: nobody collects them any more, they are dropped
```

The newest five stories show in the Ask sheet as the words are typed; "Search the text for" lists them all on Now, where
`FeedViewModel` has the same three operators for its paged list. A row is drawn only when its answer is for the words in
the box. `AskViewModelTest` and `FeedViewModelTest` each have a slow first query and check that it never replaces the second.

## Sequence: pause tap, PauseCoordinator, PATCH latest value

```mermaid
sequenceDiagram
    participant U as User
    participant VM as SubscriptionsViewModel
    participant PC as PauseCoordinator
    participant Srv as Server

    U->>VM: tap (pause)
    VM->>PC: setPaused(id, true)
    Note over PC: desired = true, UI shows it at once
    PC->>Srv: PATCH {"is_paused": true} (drain loop, per id Mutex)
    U->>VM: tap (resume)
    VM->>PC: setPaused(id, false)
    Note over PC: desired = false, in flight call cannot be unsent
    Srv-->>PC: 200 (paused = true) confirmed = true
    Note over PC: desired differs from confirmed, so drain again
    PC->>Srv: PATCH {"is_paused": false}
    Srv-->>PC: 200 (paused = false) confirmed = false
    PC-->>VM: state matches the server
    Note over PC: on failure: revert to the last confirmed value, emit PauseEvent.Failed (unless the user already tapped back)
```

During a request, only responses move the confirmed state. Spaced taps that end on the original value can cost two
PATCHes. If the taps all
land before the first request starts and end on the original value, no PATCH is sent.

## Sequence: push tap, killed app, validated PushTarget, alerts screen

```mermaid
sequenceDiagram
    participant FCM as FCM
    participant Sys as System tray
    participant U as User
    participant MA as MainActivity
    participant AL as AlertLinks (PushTarget.parse)
    participant Bus as AlertLinkBus
    participant Nav as NavHost (:app)
    participant AS as :feature:alerts
    participant Srv as Server

    FCM->>Sys: notification message (app in background, shown by the Firebase SDK)
    U->>Sys: tap
    Sys->>MA: launcher intent, data map as extras (onCreate, savedInstanceState null)
    MA->>AL: from(intent): data link first, then extras
    Note over AL: canonical UUIDs only, else null and nothing opens
    AL-->>MA: AlertTarget(subscriptionId, windowId)
    MA->>Bus: publish(target)
    Nav->>Bus: collect once the session is signed in
    Nav->>AS: navigate(AlertsRoute), then consume(target)
    AS->>Srv: GET /news-subscriptions/{id}/windows/{window_id}/matches (pages of 50 up to 200)
    Srv-->>AS: window and stories
```

A tap reaches the screen by one route, the bus. The NavHost declares no `navDeepLink`, so Navigation doesn't also
handle `intent.data` and navigate a second time. `MainActivity` is `singleTop`, so a tap while the app is open arrives in
`onNewIntent` and takes the same path. The launcher intent is published only when `savedInstanceState == null`, so a
rotation or process restore doesn't reopen the alert. A tap that arrives while signed out waits in the bus until sign in.

The app builds its own notification (`AlertNotifier`) for a data message in any app state, for a notification message
received in the foreground, and for the debug button. Its `PendingIntent` carries
`threatwatch://alerts/{subscription}/{window}`, and its request code and notification id are the window id's hash.
Once the user has signed out, the service drops the message and the notifier posts nothing.

The messaging service posts that alert and returns. `AlertTitlesWorker` then posts it again with the story titles, if it
is still showing, with a picture that `:app` draws through `AlertPicture` from the design system. Its "Remind me in 1
hour" action queues `AlertReminderWorker`, which posts the alert again if the subscription is still active.
At most 24 alerts show; posting one more takes down the oldest.

The diagram shows the system tray case. For which cases were run on a real phone, see
[API_NOTES.md](../API_NOTES.md#push-payloads).

## Where state lives

| State | Where | Survives |
|---|---|---|
| Access token | memory (`SessionManager`) | process only |
| Widget titles | the widget's own `SharedPreferences` | restarts, not backup, cleared at sign-out |
| Fake server's publish times | a file in the app's storage (fake flavor) | restarts |
| Subscription creates with no answer | memory (`SubscriptionRepositoryImpl`) | process only |
| Signed out flag | DataStore | restarts |
| FCM token and device id | DataStore, sealed with `SecretBox` | restarts, not backup |
| Feed, remote keys, story detail | Room, one file per backend; story detail sealed with `SecretBox` | restarts |
| Search query, section, editor draft, radar picks | `SavedStateHandle` | rotation and process death |
| Settings (theme, motion, app lock and so on) | DataStore | restarts |
| Time of the last answer, waiting stories | `LiveCheck` | process only; the time is restored from the saved feed |
| Undo window, pause desired state | ViewModel and app scope | rotation; not process death |
