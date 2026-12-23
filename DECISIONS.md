# Decisions

Each entry says what was chosen, what was rejected and why. Assumptions about the task or the API are marked. Gaps in
the API description are in [API_NOTES.md](API_NOTES.md).

## Architecture and modules

### Module layout

One module per feature, over `:core` modules, with `:app` owning navigation. Rejected: one `:app` module with packages,
and a few layer modules. With a module per feature, a change such as a new filter stays in one feature plus perhaps
`:core:model`. `:core:model` and `:core:domain` are plain Kotlin/JVM, so cadence rules and PATCH diffing are tested
without Android. The cost is more build files, which the convention plugins absorb.

### Module rules and the test that holds them

No feature depends on another or on `:core:data`, `:core:database`, `:core:network` or `:core:network-fake`
(`:feature:debug` is the exception, because it drives the backend, the session and the push token). The domain and
model modules import no Android or framework types. Rejected: relying on the convention plugins alone, since a build
file can still add a dependency. `ModuleBoundaryTest` in `:core:testing` fails when one does. It reads the module list
from `settings.gradle.kts` and does not look for fully qualified names inside code.

One exception: `Repositories.kt` in the domain returns AndroidX `PagingData`. `paging-common` is plain JVM. A paging
type of our own would rebuild load states, retry and refresh.

### Module placement that is not ideal

- `:core:designsystem` holds the settings, privacy, licences, lock, intro and notification permission screens beside
  the theme and components. They are screens, and belong in features or a settings feature.
- `:core:data` holds the notification code, the Pause receiver and the Quick Settings tile. They are Android entry
  points, not data access.
- The alert and radar features each format a time zone name the same way, because features cannot depend on each other
  and the shared function has not been moved to `:core`.

Rejected for now: moving them. It changes no behaviour and risks breaking a working build late.

### Screen state

Each screen has a ViewModel that exposes `StateFlow`, which Compose collects with the lifecycle; lists are `PagingData`
flows, and the screen calls the ViewModel's functions. Domain holds the rules and repository interfaces, data implements
them. The other option was an MVI framework or one reducer per screen; plain ViewModels need no extra library and are
tested directly on the JVM. The cost is that no single type lists every event a screen can send.

### Convention plugins

A `build-logic/convention` included build, so SDK levels and module setup live in one place. Rejected: copying plugin
blocks into every build file.

### Fake backend only in the fake flavor

`:app` takes `:core:network-fake` through `fakeImplementation`, so the live APK holds none of it. Switching backend is
a variant choice. Rejected: a runtime switch, which would ship the fake in the live app.

### Story detail is its own feature

The feed, subscription matches and alerts all open it. Rejected: putting the screen in the design system, which should
not know a domain screen.

### Hilt, Retrofit, OkHttp, kotlinx.serialization

Chosen as the familiar stack. Koin and Ktor would also work; nothing here justified switching.

### Result type

`Outcome<T>` with a sealed `DataError`. Rejected: `kotlin.Result` and exceptions, because a `Throwable` cannot be matched
exhaustively.

## Fake backend

### A real server inside the app

`mockwebserver3` on 127.0.0.1. Rejected: an OkHttp interceptor with canned answers, because a short circuited 401 never
reaches OkHttp's `Authenticator`, so the refresh path would not run and timeouts would be faked. Retrofit is built once
against `http://api.invalid/` and `BaseUrlInterceptor` rewrites the host, since the port is known only at runtime.

### Faults and offline

The fake checks auth, then applies a forced failure (once or always), then answers, then holds the answer back for the
latency (300 ms by default). A forced 401 also revokes the token, so a refresh really runs. Offline closes the socket
partway through the response. Rejected: closing before any bytes, which OkHttp retried silently, so the failure never
showed.

### The fake publishes new stories

From the first time the feed is read it adds one story about every 45 seconds, from a set of 56 built from the seed's
own templates, each with its own summary line. After the last one the set starts again under new keys. When each story
went out is kept in a file, so a restarted process goes on from the same place; before, it began again at zero while
the app still held the stories, and nothing new showed for minutes. Rejected: a fixed seed only, with which the feed never changes, so checking for new stories and
the radar have nothing to show; and random stories, which tests could not pin. Tests use a fixed clock and see no
change. It sends no scheduled pushes.

### Cleartext

Allowed to 127.0.0.1 and localhost in the fake flavor only.

## Auth

### Token source (assumption)

No login is in scope and the API description has no refresh endpoint, so a token component inside the app owns refresh.
The token stays in memory; a signed out flag is kept in DataStore. In the live flavor the token is
`-Pthreatwatch.liveToken`, and a refresh returns the same one.

### One refresh for many 401s

The OkHttp `Authenticator` calls `SessionManager`, which refreshes behind one `Mutex` and reuses a newer token if the
failed request carried an old one. A request is retried once. Ten parallel calls cause one refresh
(`TokenAuthenticatorConcurrencyTest`). Rejected: refreshing per failed call.

### A damaged session file means signed out

If the stored flag cannot be read, the app starts signed out. Rejected: crashing on every launch, and treating it as
signed in. The first version of the fix signed people in; a review pass caught it, and `DamagedSessionFileTest` now
holds the direction. A damaged settings file starts the app locked, for the same reason.

## Feed, cache and search

### Offset paging

`limit` and `offset`, with the first load the same size as a page. Rejected: `page` and `size`, which the API also
returns. An empty page with `has_next=true` ends the list.

### Offline cache

Room, filled by a Paging `RemoteMediator`. A cache under 15 minutes old is shown without a request. Only the plain feed
is cached. Rejected: caching searches, because a wrong cached result is worse than an honest error. A story's detail is
read back only when there is no connection, so a 404 or 5xx is never hidden. A corrupt row is a miss.
With no network the header says the list is the saved copy, and from when, even if no request has failed: the phone's
connectivity decides that, not the last answer. Rejected: asking the server to find out, which a fresh copy avoids.

### The saved feed keeps the reader's place

Room rewrites the table on every appended page, and Paging then reads the list again. Without placeholders, Paging counts
the reader's place from the first row it holds and Room counts it from the top of the table, so the row being read left
the screen. `KeepPlacePagingSource` adds the rows above. Each re-read takes three pages, because with one the rows on a
tall screen did not all fit in the new window. Rejected: Room's refresh key as it is.

### No limit on pages held

The saved feed once dropped pages past 200 stories (`maxSize`). With pages dropped, the feed screen never settled, so the
limit is gone. The cost: memory has no fixed cap. The list can grow to the whole saved copy when read offline or back up.

### Bad timestamps and the subscription cache

A bad story time becomes the epoch so one row cannot blank the list; subscriptions are parsed strictly. There is no
single subscription endpoint, so `get(id)` reads the cache and otherwise walks the list. The cache is overlaid on list
items one by one; combining it with the `Pager` flow re-emitted `PagingData` and crashed the tab.

### Search

Debounce 300 ms, `distinctUntilChanged`, `flatMapLatest`. Rejected: collecting after the debounce, or `flatMapMerge`,
where a slow old request can overwrite a newer one. Clearing the box and tapping a section are not debounced.

## Live check

### Every 60 seconds, only while looked at

The app asks for the first page of the feed every 60 seconds while it is on screen, online and signed in. Rejected:
pull to refresh only, under which the feed claimed to be live while never asking again; a background job, which costs
battery for a list nobody is reading; and a new endpoint, which the API does not have. Failures double the wait up to
10 minutes and `Retry-After` is obeyed; a check asked for during that wait runs when it ends. LIVE shows only after an answer less than two intervals old, and never on a
searched or filtered list, which the check does not read.

No check the app starts on its own begins within 60 seconds of the one before, even one cut off by leaving the app. In a
long outage the last answer stays old, and a network that dropped and came back used to mean a request on every return.

### Nothing moves under a reader

New stories slide in only at the top of the list. Further down, a button says how many are waiting. Rejected: inserting
them where the reader is.

## Motion

### One motion clock that rests

The dial, radar sweep, countdown bars and ticking text share one clock per screen. It ticks at most 30 times a second,
drops to once a second after a minute without a touch, stands still under reduced motion, battery saver or a sheet over
the screen, and stops when nothing reads it. It is read while drawing, so nothing recomposes. Rejected: an animation
loop per part, which redraws at the display rate for as long as it is visible.

Limits: not everything is on it. Some drawn scenes have their own clock (20 a second, at rest after 15 seconds), and
loading skeletons and Material transitions animate at the display rate.

A new story moves things for 6 seconds, a touch keeps them moving for 60. Stories arrive about once a minute, so a full
minute for each meant a phone never rested: about 300 frames in 10 seconds with nobody touching. On a phone with the fix
(build `6892dd3`) 10 seconds after a minute untouched drew 60 frames, with a new story arriving in between. A fully
quiet 10 seconds was not caught there ([docs/PERFORMANCE.md](docs/PERFORMANCE.md#on-a-real-phone)).

### The guard's place

The guard paces the top half of the watch dial's rim, so the dial needs no space under it for him. He reacts to new stories, stands by the radar, rings the alert bell and sleeps
on a paused subscription. Rejected: a large scene behind the feed title, which pushed the first story down, and no
guard in the header, which lost the character. At most one large scene and one small one show on a screen.

### A shadow that froze a real phone

The scroll to top button morphs from a star to a circle. With an elevation on that shape, the platform computes a
concave shadow, and on a Galaxy S26 Ultra with Android 17 that call
(`SkBaseShadowTessellator::computeConcaveShadow`) hung the render thread: the whole app stopped. Earlier "not responding" dialogs on an
emulator had been put down to the emulator. The phone's stack trace showed where the render thread was. Fix: no elevation on the morphing shape, and a plain circular shadow (`MorphingFab`). Rejected: dropping the
animation. Before the fix the release build froze in the first scroll cycle; after it, 60 cycles ran with no freeze.

### Material 3 Expressive, type, TLP badge

`MaterialExpressiveTheme` with hand tuned dark and light palettes; wallpaper colours are a setting and off by default.
Contrast is checked by `PaletteContrastTest`. System serif for headlines and monospace for data, with no font files.
TLP is always spelled out, never colour alone.

### Drawn scenes

Stick figures drawn on a `Canvas`. No maintained Kotlin port of rough.js was found, so the parts in use were ported
(MIT, see [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md)). Rejected: image or animation files, which would not follow
the theme.

## Radar and inference

### The radar is computed on the phone

The API has no trends, so the phone reads both windows as full stories and counts names. Rejected: showing a trend,
percentage or risk score, and asking for an endpoint that does not exist. Limits: it compares only windows of up to 200
stories that were read completely (up to four pages of 50), needs at least 5 earlier stories, and is wrong by as much as
publish times are late. It counts reports, not attacks.

### What the app refuses to infer

No severity or risk, no "first seen", no "often reported together" (the seeded data gives each actor one malware, so it
would show the generator), and no "last changed" (`updated_at` may move on a scheduled check). "Why it matched" uses the
subscription's filters as they are now and says when a category could not be checked.

### The estimate replays the schedule

Before saving, the editor reads up to 50 matching stories of recent checks and groups them by the draft's own check
times. Rejected: a count alone, which cannot say how alerts would group. It never blocks Save.

### A tapped name pushes a filtered list

Rejected: adding the name to the feed's filters, which would change what the reader set up and Back would not undo it.
Watch sits on that list, and on a story only for its actors: one subscription from every name in a story would join them
with AND and match almost nothing.

### A phone on its side gets a rail

In a window under 480dp high and at least 600dp wide the bottom bar becomes a navigation rail and the newest story is a
plain row. With the portrait layout only the top edge of the first story showed. The title shares a row with the search
box only where the list itself is at least 600dp wide: beside a story it is not, and a shared row cut both.

A section name that does not fit under its icon is made smaller instead of broken in two, so at large text
"Subscriptions" stays small while the others grow. Rejected: a shorter name for the tab than for the screen.

## Subscriptions and editor

### Pause sends the latest state

One `Mutex` drain per subscription on the app scope: the switch moves at once, the latest wish is sent after the call in
flight, and only server answers confirm it. Rejected: sending every tap, and disabling the switch while waiting. A
failed call goes back to the last confirmed value, not `!enabled`, which is wrong under rapid taps. Spaced taps that end
where they began can cost two PATCHes. Pause from an alert always sends, since the local copy may be old.
When a write lands but its reply is lost, the switch can be wrong until the next refresh.

### PATCH sends only changes

`diff()` returns a validation failure for a blank name, no filters or an incomplete cadence. Filter lists compare as
sets. The cadence group is sent whole with explicit nulls. `is_paused` is never in an editor PATCH, so a stale value
cannot ride along.

### Cadence is a sealed type

Invalid combinations cannot be built; the loose shape exists only in the form's `SubscriptionDraft`. The draft is kept
as JSON in `SavedStateHandle` and wins over a late load. The next fire preview is a labelled `java.time` estimate.

An hourly time follows the local clock: it runs when the clock shows its minute. A skipped time has no run and a repeated
time has two, including where the offset changes by part of an hour. Rejected: adding an hour to the last run, which could
give a time already past. The API does not say what its server does here.

### A save finishes, and Back waits for it

A create or edit runs in the app scope, so leaving the screen cannot cancel it. While it runs, Back and the arrow are
held: a reader who cannot see whether it saved tries again. The API has no idempotency key, so a create whose answer
was lost is looked for in the list before it is sent again. The memory of that attempt is not saved, so a retry after
process death can still create a duplicate, as can a draft changed between the two tries. A create or edit is given up
after 20 seconds in total, because a read timeout never ends a reply that trickles in. The form then stays, Back works
again, and the message says the save may or may not have happened. Rejected: letting the screen leave at once, and
sending the create again without looking.

### A draft nobody touched is not saved

The form is written to `SavedStateHandle` only once it has been edited. An untouched copy used to win over newer server
data after process death, and Save wrote the old values back.

### Delete and undo

One undo window in the ViewModel, testable in virtual time: 5 seconds, or longer when the phone's accessibility "time to
take action" setting asks for it. The commit goes through `SubscriptionControls`, so it survives the ViewModel. A
failed delete brings the row back.
A process killed during the undo window sends no delete, so the subscription is kept.

### Next runs are read again when they pass

When a shown `next_fire_at` is in the past, the list and the detail ask the server again, on return and as minutes pass.
A time the server does not move is asked about after one minute, then two, four and so on up to an hour.

### Detail partial failure (the task left this open)

Subscription and matches load in parallel. If the subscription fails, the screen is an error with retry. If only the
matches fail, the subscription shows with its own retry in that section.

## Push

### One routing path

Taps go through `AlertLinkBus`, with no `navDeepLink`, which would navigate a second time. `PushTarget.parse` accepts
canonical UUIDs only, for both the system tray extras and the app's own link.

### The push service posts and returns

FCM delivers one message at a time, so a title request inside `onMessageReceived` delayed every later alert.
`AlertTitlesWorker` adds the titles afterwards. Rejected: a coroutine on the app scope, which nothing keeps alive once
the service returns.

### Alert titles carry no TLP marking

The alert lists up to five titles even though the window response gives no marking for them, so a restricted headline
cannot be held back. They are kept because they are what tells the analyst whether to open the alert. A lock screen set
to hide private content shows a generic line. [SECURITY.md](SECURITY.md) states the limit.

### At most 24 alerts

Android drops a new notification once an app has 50 showing, which loses the newest. The app takes down its oldest alert
so that at most 24 show. 24 is a fixed number well under that limit. The app keeps no list of past alerts.

### Listen only for CLEAR and GREEN

Speech goes to the speech engine installed on the phone and can be heard by anyone nearby. Rejected: reading AMBER
aloud after a confirmation. Only an offline voice is used.

### Device registration and sign out

A new token is saved and registered by unique WorkManager work. Sign out sends the DELETE first, with five seconds and
one try. Rejected: queueing the DELETE, which could run after the session ended and get 401; and retrying it later,
since registering the same token returns the same device id and a late DELETE would remove the live registration.

A registration in flight holds a lock that sign out waits on. If it outlasts the five seconds, sign out goes ahead and
queues behind it, then revokes the new device id with the token of the ended session. The queue is in memory, so a
process death in those seconds leaves the device registered.

### No push after sign out

The messaging service drops a message when the saved flag says signed out, and the notifier refuses to post. Android
would otherwise show some notification messages without running the app, so notification delegation is off.
Rejected: relying on the revoke, which fails offline. Not tried on a phone ([SECURITY.md](SECURITY.md)).

## Data belongs to one backend

Both flavors share an application id, so an install can change from the fake backend to a real one. The push
registration, the saved stories and the widget's titles are kept per configured base URL. Rejected: a second application
id, which needs its own Firebase app, and the request address, because the fake's port changes on every start.

## Crash reporting

From the network, only 5xx responses and unreadable bodies are reported, with no response body. One exception: each time
device registration gives up, that is reported by error kind and status, because it silently stops every alert. A story cache that
cannot be read or written is reported by endpoint and exception type only: a decoder's message quotes the text it
failed on, which may be a restricted story. Custom keys come from an allow list of six. R8 merged small exception classes, which a mapping file cannot undo, so `proguard-rules.pro` keeps the app's own
`Throwable` subclasses. Rejected: turning off obfuscation.

## Security

The threat model is [SECURITY.md](SECURITY.md).

- **HTTPS only**, system CAs, TLS 1.3 or TLS 1.2 with ECDHE and an AEAD cipher; user CAs trusted only in debug builds.
  A server with neither is refused. Android has the TLS 1.2 suites on every version from `minSdk`.
- **The fake release has the debug menu**, so a reviewer can use it in the minified build too. The controls act on the
  server inside the app and on this phone, with one exception: a forced crash or test non-fatal is sent to the author's
  Firebase project. The price: anyone holding the phone can copy its push token, add such reports or turn off
  screenshot blocking, and the release carries the menu's code. The live release leaves the menu out. Android's
  debuggable flag stays off in both.
- **Pinning off by default.** The production host is unknown and a wrong pin bricks installs.
- **Secrets at rest** with an Android Keystore AES-256-GCM key. Rejected: the deprecated `security-crypto` library.
- **No backups:** `allowBackup=false` alone still permits device to device transfer, so extraction rules exclude all.
- **`FLAG_SECURE`** fails closed for AMBER and above and unknown markings.
- **App lock is a screen gate**, off by default. Rejected: a Keystore bound lock, which would stop the push path working
  while the app is closed.
- **Analytics stays** because Crashlytics breadcrumbs need it; its advertising permissions are removed.

## Other platform choices

- **Widget** shows only stories marked CLEAR or GREEN, and none while app lock is on. It has its own small store,
  filled hourly by a worker from the newest page of the feed. Rejected: reading the saved feed, whose cards carry no
  marking, and fetching inside the widget. Signing out empties the store. The refresh never replaces a list that is open,
  because rows would move under the reader.
- **Shortcuts** use `threatwatch://open/...` links checked against a whitelist, separate from push links.
- **Tablet layout** uses plain panes, because `AnimatedPane` inside the shared transition host drew garbage on an
  emulator.
- **Baseline profile** is committed and filtered to the app and the libraries without their own.

## Testing

Pure JVM tests where possible; ViewModels use virtual time. `asSnapshot` with `cachedIn` hung under the main dispatcher
rule, so paging tests use `PagingCollector`. Data tests use in memory Room. UI tests run on Robolectric with Roborazzi
screenshots, compared locally and not in CI. For the main guards, the guard was removed and the test seen to fail
([AI_USAGE.md](AI_USAGE.md#checks-that-can-fail)).

The scale proofs are a separate task, `./gradlew scaleTest`: the classes named `*ScaleTest`, which every other test task
leaves out. They are long and seeded, and would slow each normal run. CI does not run them. What they measured and do
not prove is in [docs/PERFORMANCE.md](docs/PERFORMANCE.md#scale-proofs).

## Assumptions

- "Latest stable API level" is 37; `compileSdk` is 37.1 because the Compose BOM needs it.
- The user is already signed in, so sign out lives in the debug console, which a live release does not have.
- Both flavors share one application id, so one Firebase app covers them.
- A window holds at most 200 stories; the alert screen loads pages of 50 and fails if any page fails.
- `confidence` is a filter but not in the story payload; the fake keeps a value so the filter works.
