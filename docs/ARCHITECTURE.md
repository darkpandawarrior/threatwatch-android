# Architecture

How the app is put together and why. The decisions behind it are in [../DECISIONS.md](../DECISIONS.md). Sections marked
"(lands with the push lane)" describe code that is designed but not on main yet.

## Module graph

Derived from each module's `build.gradle.kts`. An arrow means "depends on". The feature modules also depend on
`:core:designsystem`, `:core:domain` and `:core:model` through the `threatwatch.android.feature` convention plugin, and on
`:core:testing` for tests; those arrows are drawn once as the "all features" box to keep the picture readable.

```mermaid
graph TD
    app[":app"]

    subgraph features["all :feature modules (convention plugin)"]
        feed[":feature:feed"]
        story[":feature:story"]
        subs[":feature:subscriptions"]
        alerts[":feature:alerts"]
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

    app --> feed & story & subs & alerts & debug
    app --> data & net & sec & ds & domain & model
    app -. "fakeImplementation only" .-> fake

    features --> ds & domain & model
    story --> sec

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
    testing --> domain
    testing --> model
```

Facts the graph encodes:

- `:core:network-fake` is reachable only through `fakeImplementation` in `:app`. Run `./gradlew :app:dependencies` and
  compare `liveDebugRuntimeClasspath` with `fakeDebugRuntimeClasspath`.
- Features do not depend on each other and do not depend on `:core:data` or `:core:network`. They see repository
  interfaces from `:core:domain`; `:app` binds the implementations with Hilt.
- `:core:model` and `:core:domain` are plain Kotlin/JVM (`threatwatch.jvm.library`), so nothing from Android can leak
  into the rules.
- `:core:database` has no project dependencies. It stores primitives and JSON, so it does not know the domain model.
- `:feature:debug` is the one feature allowed to depend on `:core:network` and `:core:data` (it drives the backend, the
  session and the push token, and has no production caller). `:feature:alerts` depends on domain and designsystem only.

## Layers

| Layer | Modules | Responsibility |
|---|---|---|
| UI | `:feature:*`, `:core:designsystem`, `:app` | Compose screens, ViewModels that expose one state per screen, navigation (owned by `:app`), theme, motion, the sketch characters |
| Domain | `:core:domain`, `:core:model` | Models, repository interfaces, cadence summary and next fire preview, PATCH diff, draft validation, `Outcome<T>` and `DataError`. No Android. |
| Data | `:core:data`, `:core:database` | Repository implementations, mappers from DTOs to models, Paging sources and the `RemoteMediator`, Room cache, `PauseCoordinator`, device registration, `ErrorReporter` |
| Network | `:core:network`, `:core:network-fake` | Retrofit API, DTOs, interceptors, `SessionManager` and `TokenAuthenticator`, error mapping, `BackendControls` interface, and the fake server |
| Security | `:core:security` | `SecretBox`, `PushTarget`, `ExternalLinks`, `FLAG_SECURE` policy, crash key allow list |

## Data flow

```mermaid
flowchart LR
    UI["Compose screen"] -- events --> VM["ViewModel"]
    VM -- "StateFlow (collectAsStateWithLifecycle)" --> UI
    VM --> Repo["Repository interface (domain)"]
    Repo --> Impl["Repository impl (data)"]
    Impl --> Api["ThreatWatchApi (Retrofit)"]
    Impl --> Room[("Room cache")]
    Api --> Ok["OkHttp: BaseUrl, Auth, logging, Authenticator"]
    Ok --> Server["fake server (fake flavor) or live host"]
```

The ViewModel owns one `StateFlow` per screen. Errors travel as `Outcome.Failure(DataError)`, not as exceptions, so the
screen can match them exhaustively. Only 5xx and serialization errors go to `ErrorReporter`.

## OkHttp chain

`BaseUrlInterceptor` (rewrites the host per request) then `AuthInterceptor` (adds the bearer token) then a logging
interceptor (body logging only when the APK is debuggable, `Authorization` redacted). `TokenAuthenticator` sits on the
client as the `Authenticator`. Connect and read timeouts are 10 s.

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
    participant UI as Search field
    participant VM as FeedViewModel
    participant R as Repository
    participant Srv as Server

    UI->>VM: onQuery("ran")
    UI->>VM: onQuery("rans")
    Note over VM: debounce 300 ms drops "ran"
    VM->>R: feed(q = "rans")
    R->>Srv: GET /cyber-news?q=rans (slow)
    UI->>VM: onQuery("ransom")
    Note over VM: 300 ms later, distinctUntilChanged passes it
    VM->>R: feed(q = "ransom")
    Note over VM: flatMapLatest cancels the "rans" collection
    R->>Srv: GET /cyber-news?q=ransom
    Srv-->>R: ransom results
    R-->>VM: PagingData (ransom)
    Srv-->>R: rans results arrive late
    Note over R: nobody collects them any more, they are dropped
```

Clearing the box skips the debounce, and tapping a section is not debounced. Query and section are saved in
`SavedStateHandle`. `FeedViewModelTest` has a slow first query and checks that it never replaces the second.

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

Only responses move the confirmed state. Spaced taps that end on the original value can cost two PATCHes; back to back
taps cost none.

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

    FCM->>Sys: notification message (app killed, shown by the system)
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

There is ONE route from a tap to the screen: the bus. The NavHost declares no `navDeepLink`, so Navigation does not
also handle `intent.data` and navigate a second time. `MainActivity` is `singleTop`: a tap while the app is open
arrives in `onNewIntent` and takes the same path. The activity publishes the launcher intent only when
`savedInstanceState == null`, so a rotation or process restore does not re-open the alert. A data-only message (any
app state) and the debug button build our own notification (`AlertNotifier`): its PendingIntent carries
`threatwatch://alerts/{subscription}/{window}` and its request code and id come from the window id, so two windows
never share a PendingIntent. A tap that arrives while signed out waits in the bus (it is not lost) until sign-in.

## Where state lives

| State | Where | Survives |
|---|---|---|
| Access token | memory (`SessionManager`) | process only |
| Signed out flag | DataStore | restarts |
| FCM token and device id | DataStore, sealed with `SecretBox` | restarts, not backup |
| Feed, remote keys, story detail | Room | restarts |
| Search query, section, editor draft | `SavedStateHandle` | rotation and process death |
| Undo window, pause desired state | ViewModel and app scope | rotation; not process death |
