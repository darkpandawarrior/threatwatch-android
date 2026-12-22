# Decisions

One entry per significant decision: what I considered, what I chose and why. Where the brief or the API doc was unclear I
say what I assumed. Gaps in the API doc itself are in [API_NOTES.md](API_NOTES.md).

## Architecture and modules

### Module layout

I considered one `:app` module with packages, a few layer modules, and a module per feature. I chose the last:
`:app`, `:core:{model,domain,network,network-fake,data,database,security,designsystem,testing,uitest}`,
`:feature:{feed,story,subscriptions,alerts,debug}` and `:baselineprofile`. The fake backend lives in its own module and
is linked into one flavor only. `:core:model` and `:core:domain` are plain Kotlin/JVM, so cadence rules and PATCH
diffing are tested without Android. Features never depend on each other, so a change such as a new filter stays in one
feature module plus perhaps `:core:model`. The cost is more build files, which the convention plugins absorb. See
[docs/ARCHITECTURE.md](docs/ARCHITECTURE.md).

### Convention plugins

The other option was copying plugin blocks into every build file. I use a `build-logic/convention` included build
(application, library, Compose library, feature, Hilt, JVM library, Firebase, Android test). Module build files stay
short, and the SDK levels (minSdk 26, targetSdk 37) are defined in one place.

### Fake backend only in the fake flavor

`:app` pulls `:core:network-fake` through `fakeImplementation`, so the live APK contains none of it. Switching backend
means picking a variant (`fakeDebug` or `liveDebug`), with no code edit. `./gradlew :app:dependencies` shows the
difference.

### Features do not depend on each other

`:app` owns navigation. Story detail is its own `:feature:story` module because the feed, subscription matches and
alerts all open it. Putting the story screen in the design system was considered and rejected, since a design
system should not know about a domain screen.

### Module rules and the test that holds them

- No feature depends on another feature.
- No feature uses `:core:data`, `:core:database`, `:core:network` or `:core:network-fake`. `:feature:debug` is the one
  exception, because the debug console drives the backend, the session and the push token.
- `:core:model` and `:core:domain` import only Kotlin, the JDK, kotlinx coroutines and serialization, `javax.inject` and
  each other. No Android or framework types.

The convention plugins set these dependencies up, but a module's build file could still add another one.
`ModuleBoundaryTest` in `:core:testing` fails when that happens, locally and in CI. It takes the module list from
`settings.gradle.kts`, so a new feature is covered without editing the test, reads imports with Konsist (test only) and
reads declared dependencies from the build files. It does not look for fully qualified names inside code.

One stated trade-off: `Repositories.kt` in the domain returns `PagingData`, a type from an AndroidX library.
`paging-common` is plain JVM, so the domain still builds and tests without Android. A paging type of my own would mean
rebuilding the load states, retry and refresh that the library already has. The test allows that one import in that one
file.

### Hilt, Retrofit, OkHttp, kotlinx.serialization

I chose the stack I know best and can defend line by line in the live session. Koin and Ktor would have worked too. I saw
no gain that justified switching.

### Result type

I considered `kotlin.Result`, exceptions and my own type, and chose `Outcome<T>` with a sealed `DataError`. `Result` only
carries a `Throwable`, so a caller cannot match errors exhaustively.

## Fake backend

### In-process MockWebServer

The first sketch was an OkHttp interceptor that returns canned responses. It was dropped because a short-circuited 401 never
reaches OkHttp's `Authenticator`, so the real refresh path would not run, and read timeouts would be simulated. The fake
is `mockwebserver3` on 127.0.0.1 inside the app process (fake flavor only). The real interceptors, `Authenticator`,
serialization and timeouts all run.

### One Retrofit instance, base URL swapped per request

The fake's port is only known at runtime. Retrofit is built once against `http://api.invalid/`, and a
`BaseUrlInterceptor`, first in the chain, rewrites the host of each request.

### Fault order

The fake checks auth, then applies a forced failure (`Once` fires on the next request and resets, `Always` stays), then
runs the handler and holds the response back for the latency (300 ms by default), so a write takes effect at once and
only the answer is late. A forced 401 also revokes the token the server accepts, so the refresh really runs.

### Offline mode

The server is on localhost, so airplane mode cannot exercise the offline UI. `FailureMode.Offline` closes the socket
partway through the response. The first version closed the connection before sending anything, OkHttp retried it
transparently and the failure never surfaced.

### Seed data

There are 80 stories, 77 generated and 3 hand-written ones behind the push window. That is enough for four pages at limit
20. The seeded window ends 3 hours before now. Fixed ids are in `FakeSeed` and the README. Subscription changes live in
memory for the life of the process, as the brief asks.

### Cleartext

Cleartext is allowed to 127.0.0.1 in the fake flavor only. The main network security config is HTTPS only.

## Auth

### Token source

No login screen is in scope, so `SessionManager` holds the access token in memory. A signed-out flag persists in
DataStore. The token does not.

### Handling 401

An OkHttp `Authenticator` calls `SessionManager`, which refreshes behind a single `Mutex`. If the token on the failed
request differs from the current one, it retries with the current token and does not refresh. The authenticator gives up
when `priorResponse != null`, so a request is retried at most once. A failed refresh keeps the stale token. Ten parallel
calls on an expired token produce one refresh (`TokenAuthenticatorConcurrencyTest`), and the guard was removed once to confirm
that three tests then fail.

### Fake token life

The access token lasts 120 s (`BackendConfig.tokenTtlSeconds`) and a refresh takes 1 s (a `FakeBackend` constructor
argument).

### Assumption: refresh

The brief says tokens come from "a component you design" and the API doc has no refresh endpoint, so I treat refresh as
an internal call of that component. In the live flavor the dev token comes from `-Pthreatwatch.liveToken`.

## Paging and cache

### Offset paging

The API offers both `limit`/`offset` and `page`/`size`. I use `limit`/`offset` and set the initial load size to the page
size, so offset equals list position. An empty page with `has_next=true` is treated as the end. There is no prepend.

### Offline cache

Room in `:core:database`, filled by a Paging 3 `RemoteMediator`. A refresh from offset 0 replaces the cache, append
continues from the stored next offset, and a cached feed under 15 minutes old skips the refresh. Only the unfiltered,
unsearched feed is cached, because a wrong cached search result is worse than an honest error. Story detail is written
through and read back only when there is no connection, so a 404 or 5xx is never masked. A corrupt row counts as a miss.
When offline with a cached feed, an "Offline: showing stories from <time>" banner appears. Schema 1 is committed and
there is no destructive migration fallback.

### Bad timestamps

For story timestamps in the feed and in matches, a bad value becomes the epoch so that one bad row cannot blank the list.
Subscriptions use a strict parser.

### Subscription cache

The cache overlays list items, and writes with an older `updated_at` are ignored. There is no GET for one subscription, so
`get(id)` reads the cache and otherwise walks the list, up to 20 pages.

### Subscriptions list crash

The first overlay combined the cache flow with the `Pager` flow. That re-emitted `PagingData` and crashed the
Subscriptions tab on the emulator. The overlay is now applied per item.

## Search

### Debounce, distinctUntilChanged, flatMapLatest

The alternatives were to collect after the debounce, where a slow old request can overwrite a newer one, or
`flatMapMerge`. `flatMapLatest` cancels the old query, which is what "older results never replace newer" needs. The
debounce is 300 ms. Clearing the box searches at once and a section tap is not debounced. Query and section live in
`SavedStateHandle`. I swapped in `flatMapMerge` to check that the stale-result test fails, and it does.

## Pause and resume

### PauseCoordinator sends the latest value

I considered sending each tap, and disabling the switch while a request is in flight. I chose to send only the latest
desired state. Each subscription has a `Mutex` drain on the app scope: the switch flips at once, the coordinator sends the
latest value after the call in flight, and only server responses update the confirmed state. On failure the switch goes
back to the last confirmed value and a `PauseEvent.Failed` fires, unless the user already tapped back. Reverting to
`!enabled` would be wrong under rapid taps.

Pause from an alert sends even when the copy on the device says paused. The alert arriving suggests that copy is old, for
example after a resume on another device.

### Limit I accept

A request in flight cannot be unsent, so spaced taps that end on the original value cost up to two PATCHes. If the taps all
land before the first request starts and end on the original value, no PATCH is sent. The UI and server agree at the end either way.

### Switch meaning

ON means active (`checked = !paused`).

## Editor and PATCH

### Cadence is a sealed type

Invalid combinations, such as a weekly cadence with no weekday, cannot be built. The loose shape exists only in
`SubscriptionDraft`, the form model.

### diff() returns Outcome<SubscriptionPatch>

A blank name, no filters or an incomplete cadence returns a validation failure, never a bad PATCH. Filter lists compare as
sets, because values are OR-ed and reordering is not a change. The cadence group is sent whole, six keys with explicit
nulls, since the API says to send `cadence` with all its fields. An empty patch is not sent.

### is_paused is never in an editor PATCH

Pause goes only through `PauseCoordinator`. On save the draft is forced back to the original pause state before diffing,
so a stale value cannot ride along.

### Changing cadence kind

`withKind()` carries the time across daily, weekly, monthly and yearly, and the day of month across monthly and yearly.
The rest is dropped. The editor fills missing inputs with defaults (minute 0, 09:00, Monday, day 1, January). A new
subscription starts at daily 09:00.

### Surviving rotation and process death

The draft is a `@Serializable` `EditorDraft` of strings and ints, stored as JSON in `SavedStateHandle`. A saved draft wins
over a late `get()`.

### Type-ahead for all nine filters

Each field calls `filter-options?field=&q=` with a 300 ms debounce (none on clear), `distinctUntilChanged`,
`flatMapLatest` and its own error and retry. Labels are keyed `wireName/value`.

### Next fire preview

The editor shows a client-side estimate, labelled as an estimate, using `java.time` rules (a DST gap shifts forward). The
server value stays the authority.

### Delete

Swipe to delete with a single 5 second undo window held in the ViewModel, so it can be tested in virtual time. The row
hides at once. The delete commits on timeout, on a second delete or when the ViewModel is cleared, and a failed commit
restores the row. The commit goes through `SubscriptionControls` so it survives the ViewModel.

## Subscription detail partial failure

The brief asks me to decide this. The subscription and its matches load in parallel as two independent flows.

- If the subscription fails, the screen shows a full error with retry. Matches mean nothing without it.
- If the subscription loads and the matches fail, it shows the subscription and an inline error with its own retry in the
  matches section.
- Retry reloads only the half that failed.

`reduceDetail(sub, matches)` is a pure function, tested for both cases.

## Push

I built the FCM service, the channels, the permission step in onboarding, tap routing, the alerts screen and a debug
console. The app is connected to my Firebase project `threatwatch-sp26`, where the reviewer has Editor access. I sent a
real data message through the FCM HTTP v1 API to an API 37 emulator with the app process killed. The notification posted
and the tap opened the 3 seeded stories. I have not tried a push on a physical phone, or one sent from the Firebase
console form.

### One routing path

Taps go through `AlertLinkBus` and there is no `navDeepLink`, because with both, Navigation would navigate a second time.
`MainActivity` is `singleTop` and publishes a link only on a fresh launch or a new intent. Navigation happens only when
signed in.

### One parser for both payload shapes

Our own notification carries a deep link, and a system-tray push delivers the data map as launcher extras. Both end in
`PushTarget.parse` and then `:feature:alerts`. `matched_count` arrives as a string. The manifest's default channel is the
one the app creates, and `PushPolicyTest` keeps them equal.

### The push service posts and returns

FCM delivers one message at a time, so a title request inside `onMessageReceived` held every later alert back: with a
server that did not answer, five pushes took 20 seconds. The service now posts the basic alert and queues
`AlertTitlesWorker`, which is what the Firebase docs advise for a fetch. A coroutine on the app scope was the other
choice, but nothing keeps the process alive for it once the service returns. The work is expedited from Android 12 only,
because below that expedited work runs as a foreground service. It tries once, stores only the alert's link, and does
nothing for an alert that is no longer showing.

The titles carry no TLP marking, so the alert cannot hold back a restricted headline. I kept them because they are what
tells the analyst whether to open the alert. SECURITY.md states the limit.

### Token registration

`onNewToken` persists the pending token, then enqueues unique WorkManager work with a network constraint. It uses
`runBlocking` for the DataStore write, which is short and local. Durability comes from DataStore and WorkManager, not from
the service staying alive. A token that arrives while signed out is registered after sign in.

### Sign out and device revoke

Sign out sends the DELETE first, while the session still has a token, then clears the local device id and ends the
session. The call gets five seconds and one try, so sign out works offline.

The first version queued the DELETE in WorkManager and ended the session straight away. A job that starts after
that has no token and gets 401. Retrying it later was worse: registering a known FCM token again gives back the same device id, so a late
DELETE after the next sign in would have removed the live registration. The cost of the simpler version is that a failed
revoke leaves the device registered on the server until the token is registered again or FCM reports it invalid.
`SessionActionsTest` covers the order, a failure and a server that never answers.

### Crashlytics

Network failures are reported only for 5xx responses and bodies that do not parse, as `ServerErrorException` or
`ContractBreakException` with no response body in the message, so issues group by type. A failed story cache read or
write is also recorded, and the debug console can send a test non-fatal. Custom keys come from an allow list of six and are written as they change, so a fatal crash carries them.
The user id is an install UUID. Crashlytics received a non-fatal and a fatal, including from an R8 build with the mapping
file uploaded.

### Keep rule for exception names

R8 merged small exception classes, so Crashlytics showed a wrong exception type, and the mapping file cannot undo a merge.
I could have turned off obfuscation or kept whole packages. Instead `app/proguard-rules.pro` keeps only our own
`Throwable` subclasses, with `allowshrinking` so unused ones are still removed.

## Security

The full threat model is in [SECURITY.md](SECURITY.md). The choices:

### HTTPS only

System CAs only, Certificate Transparency enabled where the platform supports it, and OkHttp's `MODERN_TLS` (TLS 1.2 and
1.3). User CAs are trusted only in `liveDebug`, so a reviewer can proxy that build.

### Pinning is off by default

The production host is unknown, and a wrong pin would break every install. Pins come from `-Pthreatwatch.livePins`, and at
least two are required (primary and backup). Pinning has not been tested against a real host.

### Secrets at rest

`SecretBox` is AES-256-GCM with an Android Keystore key and the field name as associated data. I did not use the
deprecated `security-crypto` library and did not add Tink. The access token is kept in memory only, except a
developer token passed with `-Pthreatwatch.liveToken`, which is compiled into that live APK.

### Backups

`allowBackup=false`, plus `dataExtractionRules` and `fullBackupContent` that exclude everything, because
`allowBackup=false` alone still allows device-to-device transfer.

### FLAG_SECURE for restricted stories

It fails closed: AMBER, AMBER+STRICT, RED, an unknown or a missing marking are protected. CLEAR and GREEN are not. A debug
switch turns it off for demos.

### Push and link parsing

`PushTarget.parse` accepts canonical UUIDs only (`UUID.fromString` accepts `1-1-1-1-1`). `ExternalLinks.sanitize` allows
https with a host, no credentials and no whitespace or control characters. Links open in Custom Tabs, never a WebView.

### Release hygiene

R8 removes `Log.v`, `d` and `i` calls, crash keys are an allow list and 16 security lint checks are errors in `:app`. A test
bans the R8 full mode opt-out. I made a `PendingIntent` mutable on purpose and `ManifestPolicyTest` failed.

### Out of scope

Play Integrity, root detection and database encryption. SECURITY.md says why.

### App lock

Off by default. It swaps the whole app for a lock screen, so the navigation host is not composed while locked and a
tapped alert waits until the unlock, then opens its own window. It gates the screen only; a Keystore bound lock would
stop the app working while closed. `androidx.biometric` 1.4.0 is the one library added for it: it takes a
`ComponentActivity` and covers Android 8 to 9 itself.

## Design system and motion

### Material 3 Expressive

`MaterialExpressiveTheme` with `MotionScheme.expressive()`. Dynamic colour is off by default, and the dark and light
palettes are hand-tuned with contrast checked by `PaletteContrastTest`. The experimental loading and pull-to-refresh
indicators are wrapped in one file, `motion/Expressive.kt`.

### Type and TLP badge

Headlines use the system serif (no font files) and data text is monospace. The TLP badge is black with the protocol
colours, and every marking is spelled out, so none relies on colour. Nothing is underlined, because an underline reads as
a link.

### Motion

Reduced motion reads `ANIMATOR_DURATION_SCALE`, and at 0 every effect is a snap or a crossfade. `ScreenStateContent`
crossfades on the kind of state, not the data, so a refresh does not flicker. Shared element scopes are passed as a
nullable parameter, not a `CompositionLocal`, and do nothing under reduced motion. Expanded search results get no scopes
because they would duplicate shared keys. The story route carries the title and section so the transition has a target
while the story loads.

## Sketch characters

### What they are

Pencil-style stick figures (a guard, a detective, a gremlin and others) drawn on a `Canvas`. A figure is a skeleton of 11
joints with more than 40 poses, five expressions and three hats, used with a set of props in 18 scenes.

### Rough.js port

A search of GitHub found no maintained Kotlin or Compose port of rough.js, so the parts in use are ported (double
stroke lines, curves, ellipses, hachure fill). It is MIT licensed and credited in
[THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md).

### Boil

One `withFrameNanos` clock per scene redraws at 8 fps over four seeded variants. It stops under reduced motion and when
the screen is below STARTED. Time is read inside `Canvas` only, so there is no recomposition per frame. Each pen caps its
path cache at 900 entries.

### Placement

Scenes live in `:core:designsystem`, and [DESIGN.md](DESIGN.md) lists the screens that show one. The rule is at most one
full scene and one mini per screen, never blocking input or delaying content. The `sketch:full` and `sketch:mini` test
tags let a test enforce it.

### Minis

Six scenes have a compact form that crops the same drawing: guard asleep, guard waking, shield deflect, offline umbrella,
sweep to bin and shush camera. When two want the slot, the offline banner umbrella comes before the refreshing shield.

## Feed masthead, shortcuts, widget, tablet, profile

### The masthead is the feed's one full scene

My earlier patrol strip was too small to read as a character doing something. The stage is about 230dp tall and drawn in
dp across the masthead behind the title, so the guard is one size on every screen. When the list has its own full scene
(first load, empty search, failure) the stage steps aside and the masthead shrinks to its text. I rejected keeping the
strip and adding a bigger scene, which broke the one-scene rule on the normal path.

### Patrol clock and heartbeat

The patrol clock stops during a 3 s reaction and then resumes from where it stopped, so the guard never teleports.
`PatrolClock` is plain code with a unit test, and a second trigger inside a reaction restarts it. The LIVE dot and the
ping rings read one `rememberHeartbeat()` phase so they cannot drift apart.

### Pencil underlines

Underlines are ornaments, tagged `sketch:ornament` and outside the scene budget, because they are strokes and not
characters. They share one 8 fps boil tick.

### Launcher shortcuts

Each shortcut fires an explicit intent at `MainActivity` with a `threatwatch://open/...` link. `LaunchLinks` checks it
against a whitelist (four destinations, story key limited to `A-Za-z0-9._:~-` and 128 characters). This is separate from
the push path because a story is addressed by its key, not a UUID. "Manage alerts" opens the subscriptions list, since a
static shortcut cannot know the subscription and window ids an alerts screen needs.

### Widget

The widget receiver is the app's second exported component, because Android requires it. Its intent filter lists only
`APPWIDGET_UPDATE`, it takes no data from the sender, and `ManifestPolicyTest` pins the exported list. Tapping a row sends the same validated story link. It
reads the saved copy in Room (`cachedHead(3)`). An hourly WorkManager job, with network required, calls `refreshHead()`,
which fetches page 1 only if the copy is over 15 minutes old, and then updates the widget. The widget does not animate. It
shows saved headlines on the home screen, so anyone who can see the screen can read them. Story cards carry no TLP, so
there is nothing to filter on.

### Per-app language

`locales_config.xml` lists `en` only. That adds the system language picker entry without promising translations I did not
write.

### Tablet layout

`AdaptiveListDetail` wraps `NavigableListDetailPaneScaffold`, and `:app` uses it from 840dp. Below that the phone flow is
unchanged, including the card-to-story shared transition. The panes are plain because `AnimatedPane` inside the shared
transition host drew garbage on an emulator tablet window. The story pane builds its ViewModel from the activity's factory
with the story key as an argument, since the Hilt helper for that is internal.

### Baseline profile

The profile is committed and filtered. The raw output was 4.8 MB and each trimmed file is about 1.3 MB. The filter keeps
the app and a fixed list of libraries, because Compose and lifecycle carry their own. The journey turns
animations on for its run (my emulator ships with them off, which the app treats as reduced motion) and restores the
settings afterwards. [docs/PERFORMANCE.md](docs/PERFORMANCE.md) has what I measured.

## Following a name, and what the app infers

### A tapped name pushes a filtered list

Every name (actor, malware, CVE and so on) opens a new screen with the stories about it. The other option was to add the
name to the main feed's filters. That would change the filters and count the reader set up, and Back would not undo it.
The pushed list has its own count and filters, and Back returns to the story at the same place. If the screen asked for
is the one directly below, the app goes back to it, so two screens cannot stack in a loop.

"Watch" is on the list, not on the chip or the story. Chips need no menu, and a subscription made from every name in one
story would join them with AND and match almost nothing.

### The estimate replays the schedule

Before saving, the editor says what the draft would have sent. It reads the matching stories of the last complete checks
(168 hourly, 7 daily or 4 weekly; 7 days for realtime, 30 days for monthly and yearly) in one request of at most 50, and
groups them by the draft's own check times in its time zone. I rejected asking for the count alone, which cannot say how
the alerts would group. It uses publish times, so late stories can change it, and the screen says so. Above 50 stories it
gives no per alert figure. It never blocks Save.

### What the app refuses to infer

- No trend, surge, percentage, risk or severity. The API has no such data, and TLP is a sharing rule.
- No "first seen". The API gives stories, not the history of a name.
- No "often reported together". The seeded data gives each actor one malware, so it would show the generator.
- No "last changed". `updated_at` may move when a scheduled check runs, and there is no filter history.
- "Why it matched" checks the story against the filters the subscription has now, and says when a category could not be
  checked: a story carries a section label, not a key.
- Radar compares two windows only when both are read completely and the earlier one holds at least 5 stories. It reports
  "new" or "up" with both numbers, and "up" must beat the growth of the window as a whole.

### Restricted text and other accessibility services

The text of an AMBER, AMBER+STRICT, RED or unknown story is marked as sensitive, so from Android 14 only accessibility
tools can read it. Marking a chip or a card does not cover the text inside it, so the mark sits on each text node.

## Testing

### Pure JVM first

`:core:model` and `:core:domain` run without Android. ViewModel tests use `MainDispatcherRule` and virtual time.

### Paging in tests

`asSnapshot` with `cachedIn(viewModelScope)` hung under `MainDispatcherRule`, so I use a `PagingCollector` built on
`AsyncPagingDataDiffer`.

### Proving a test can fail

For the guards that matter, the guard was removed and the test seen to fail: the single-flight mutex, `flatMapLatest` in
search and the immutable `PendingIntent`. The cadence PATCH keys are tested on the wire.

### Data tests use in-memory Room

Mediator, freshness and detail cache tests run against a real database.

### Compose UI and screenshot tests

Robolectric with native graphics at SDK 35, and Roborazzi 1.82.0 for the images. `:core:uitest` holds the shared helpers
(paging items, the sketch budget assertion, the screenshot variants). The variants are light, dark and dark at 2x font,
all with reduced motion on. Baselines are in the repo at mdpi and total under 3 MB. I check them locally with
`verifyRoborazziDebug`. CI (`.github/workflows/ci.yml`) runs `assembleDebug` and the unit tests, including the fake flavor
tests, but not the screenshot verification. CI uploads the fake debug APK as an artifact. It does not build the
R8 release.

## Assumptions where the brief was unclear

- "Latest stable API level" is 37. compileSdk is 37.1 because the Compose BoM in use needs it.
- The user is already signed in. There is no login, so sign out lives in the debug console.
- Both flavors use one application id, so one Firebase Android app covers them. The live flavor differs by base URL and by
  the absent fake module.
- `google-services.json` is committed so that a plain `./gradlew assembleDebug` works. It is client configuration, not a
  secret.
- A window holds at most 200 stories, so the alerts screen loads pages of 50 up to 200 and fails the load if any page
  fails.
- `confidence` is a feed filter but is not in the story payload. The fake keeps a value per story so the filter works.
