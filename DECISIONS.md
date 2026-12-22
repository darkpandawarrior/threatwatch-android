# Decisions

One entry per significant decision: what I considered, what I chose, why. Where the brief or the API doc was unclear I
say what I assumed. Gaps in the API doc itself are in [API_NOTES.md](API_NOTES.md). Things that need the owner, such as a
real Firebase project, are marked "TODO".

## Architecture and modules

**Module layout.** Options: one `:app` module with packages, or a handful of layers, or a multi module build with a
module per feature. I chose the multi module shape: `:app`, `:core:{model,domain,network,network-fake,data,database,
security,designsystem,testing}` and `:feature:{feed,story,subscriptions,alerts,debug}`. Reasons: the fake backend can
live in its own module and be linked into one flavor only; `:core:model` and `:core:domain` can be plain Kotlin/JVM so
cadence rules and PATCH diffing test in milliseconds; features never depend on each other, so a change such as a new
filter lands in one feature module plus maybe `:core:model`. The cost is more build files, which the convention plugins
absorb. See [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md).

**Convention plugins.** Options: copy plugin blocks into every build file, or a `build-logic` included build. I chose
`build-logic/convention` (application, library, library with Compose, feature, Hilt, JVM library, Firebase). Each module
build file stays a few lines, and the SDK levels (minSdk 26, targetSdk 37) exist in one place.

**Fake only in the fake flavor.** `:app` pulls `:core:network-fake` through `fakeImplementation` only, so the live APK
contains none of it. Switching backend is picking a variant (`fakeDebug` or `liveDebug`), never a code edit. This is
checkable with `./gradlew :app:dependencies`.

**Features do not depend on each other; `:app` owns navigation.** Story detail is its own `:feature:story` module
because feed, subscription matches and push all open it. I first considered putting a story screen in the design
system and rejected it: a design system should not know about a domain screen.

**Hilt, Retrofit, OkHttp, kotlinx.serialization.** I chose the stack I already know best and can defend line by line in
the live session. Alternatives (Koin, Ktor) would have worked; I saw no gain that justified switching.

**Result type.** Options: `kotlin.Result`, exceptions, or my own. I chose `Outcome<T>` with a sealed `DataError`.
`Result` only carries a `Throwable`, so callers cannot match errors exhaustively.

## Fake backend

**In process `MockWebServer` instead of an OkHttp interceptor.** I first sketched an interceptor that returns canned
responses. I dropped it: a short circuited 401 never reaches OkHttp's `Authenticator`, so the real refresh path would not
run, and read timeouts would be simulated rather than real. The fake is now `mockwebserver3` on 127.0.0.1 inside the app
process (fake flavor only), so the real interceptors, `Authenticator`, serialization and timeouts all run.

**One Retrofit instance, base URL swapped per request.** The fake's port is only known at runtime, so Retrofit is built
once against `http://api.invalid/` and a `BaseUrlInterceptor` (first in the chain) rewrites the host for each request.

**Fault order.** auth check, then forced failure (`Once` fires on the next request and resets, `Always` stays), then
latency (default 300 ms), then the handler. A forced 401 also revokes the token the server accepts, so the refresh
really runs.

**Offline mode.** `FailureMode.Offline` closes the socket mid response. The server is on localhost, so airplane mode
cannot exercise the offline UI. My first version closed the connection before sending anything; OkHttp retried it
transparently, so the failure never surfaced. A test caught that and I changed it to close mid response.

**Seed.** 80 stories (77 generated, 3 hand written that sit behind the push window), enough for four visible pages at
limit 20. The seeded window ends 3 hours before now. Fixed ids are in `FakeSeed` and in the README. Subscription changes
live in memory for the process lifetime, as the brief asks.

**Cleartext.** Allowed to 127.0.0.1 in the fake flavor only; the main network security config is HTTPS only.

## Auth

**Token source.** No login screen is in scope, so a `SessionManager` holds the access token in memory. A signed out flag
persists in DataStore; the token does not.

**401 handling.** An OkHttp `Authenticator` (not an interceptor) calls `SessionManager`, which refreshes behind a
single `Mutex`. If the token on the failed request differs from the current one, it retries with the current token
without refreshing. The authenticator gives up when `priorResponse != null`, so a request retries once at most.
A failed refresh keeps the stale token. Ten parallel calls on an expired token produce exactly one refresh
(`TokenAuthenticatorConcurrencyTest`); I removed the guard to confirm three tests fail.

**Fake token life.** Access token TTL 120 s, refresh delay 1000 ms, both configurable in `BackendConfig`.

**Assumption.** The brief says tokens come from "a component you design" and the API doc has no refresh endpoint. I
treat refresh as an internal call of that component. In the live flavor the dev token comes from
`-Pthreatwatch.liveToken`.

## Paging and cache

**Offset paging.** The API has `limit`/`offset` and also `page`/`size`. I use `limit`/`offset` and set the initial load
size equal to the page size, so offset equals list position. An empty page with `has_next=true` is treated as the end.
No prepend.

**Offline cache.** Room in `:core:database` with a Paging 3 `RemoteMediator`. A refresh from offset 0 replaces the
cache; append continues from the stored next offset; a cached feed under 15 minutes old skips the refresh. Only the
unfiltered, unsearched feed is cached: a wrong cached search result is worse than an honest error. Story detail is
written through and served from cache only when there is no connection (a 404 or 5xx is never masked, and a corrupt row
counts as a miss). When offline an "Offline: showing stories from <time>" banner appears.
No destructive migration fallback; schema 1 is committed.

**Bad timestamps.** In the feed and matches a bad timestamp becomes the epoch, so one bad row cannot blank the list.
Subscriptions keep a strict parser.

**Subscription cache.** Overlays list items; writes with a stale `updated_at` are ignored. There is no GET for one
subscription, so `get(id)` reads the cache and otherwise walks the list (at most 20 pages).

**Subscriptions list crash.** My first overlay combined the cache flow with the `Pager` flow, which re emitted
`PagingData` and crashed the Subscriptions tab on a device. The overlay is now applied per item, with a regression test.

## Search

**Debounce 300 ms, `distinctUntilChanged`, `flatMapLatest`.** Alternatives: debounce then collect (a slow old request
can overwrite a newer one), or `flatMapMerge`. `flatMapLatest` cancels the old query, which is what "older results never
replace newer" needs. Clearing the box searches at once (zero delay) and a section tap is not debounced. Query and
section live in `SavedStateHandle`. I swapped in `flatMapMerge` to prove the stale result test fails; it does.

## Pause and resume

**`PauseCoordinator`.** Options: send each tap, disable the switch while in flight, or send only the latest desired
state. I chose latest value only. Each subscription has a `Mutex` drain on the app scope: the UI flips immediately, the
coordinator sends the latest desired value after the in flight call, and only server responses update the confirmed
state. On failure the switch reverts to the last confirmed value (not to `!enabled`, which is wrong under rapid taps)
and a `PauseEvent.Failed` fires, unless the user already tapped back.

**Limit I accept.** A request already in flight cannot be unsent, so spaced taps that end on the original value cost up
to two PATCHes; back to back taps cost none. The UI and server still agree at the end.

**Switch meaning.** ON means active (`checked = !paused`).

## Editor and PATCH

**Cadence is a sealed type.** Invalid combinations (a weekly cadence with no weekday) cannot be built. The loose shape
exists only in `SubscriptionDraft`, the form model.

**`diff()` returns `Outcome<SubscriptionPatch>`.** A blank name, no filters left, or an incomplete cadence returns a
validation failure, never a bad PATCH. Filter lists compare as sets (values are OR-ed, so reordering is not a change).
The cadence group is sent whole with explicit nulls (six keys), because the API says to send `cadence` with all its
fields. An empty patch is not sent.

**`is_paused` is never in an editor PATCH.** Pause goes only through `PauseCoordinator`. On save the draft is forced to
the original pause state before diffing, so a stale pause value cannot ride along.

**Changing cadence kind.** `withKind()` carries the time across daily, weekly, monthly and yearly, and day of month
across monthly and yearly; the rest is dropped. Missing required inputs get defaults (minute 0, 09:00, Monday, day 1,
January). A new subscription starts at daily 09:00.

**Survives rotation and process death.** The draft is a `@Serializable` `EditorDraft` of strings and ints, stored as
JSON in `SavedStateHandle`. A saved draft wins over a late `get()`.

**Type ahead for all nine filters.** `filter-options?field=&q=` per field, with debounce 300 (zero on clear),
`distinctUntilChanged` and `flatMapLatest`, per field error and retry. Labels are keyed `wireName/value`.

**Next fire preview.** The editor shows a client side estimate, labelled as an estimate, using `java.time` rules (a gap
shifts forward). The server stays the authority.

**Delete.** I chose swipe to delete with a single 5 second undo window held in the ViewModel (testable in virtual time).
The row hides at once; the delete commits on timeout, a second delete, or ViewModel clear, and a commit failure restores
the row. The commit goes through `SubscriptionControls` so it survives the ViewModel.

## Subscription detail partial failure

The brief asks me to decide. The subscription and its matches load in parallel as two independent flows.

- Subscription fails: full error with retry. The matches mean nothing without it.
- Subscription loads, matches fail: show the subscription and an inline error with its own retry in the matches section.
- Retry reloads only the half that failed.

This is a pure function, `reduceDetail(sub, matches)`, tested for both cases. The matches section has four states:
loading, loaded, empty, inline error.

## Push

Built: the FCM service, the channel, the permission step in onboarding, tap routing, the alerts screen and the debug
console. Real delivery from the Firebase console is the one thing I could not prove (it needs my own project), so it is
listed as not verified in [AI_USAGE.md](AI_USAGE.md).

- **One routing path.** Taps go through `AlertLinkBus`, not `navDeepLink`: both would navigate, so the screen opened
  twice. `MainActivity` is `singleTop`, publishes a link only on a fresh launch, and navigation acts only when signed in.
- **Both payload shapes.** A notification message and a data message are both accepted, and `matched_count` arrives as a
  string. The manifest default channel equals the channel created in `onCreate`; `PushPolicyTest` keeps them equal.
- **Token writes.** `onNewToken` uses `runBlocking` for a DataStore write and one unique work request. That is short and
  bounded, and durability comes from DataStore and WorkManager, not from the service staying alive.
- **Crashlytics.** Only an allow listed set of errors is reported, as `ServerErrorException` or `ContractBreakException`
  with no response body in the message, so issues group by type. Keys are written as they change, so a fatal crash
  carries them, and the user id is the install UUID.

- Token registration: persist the pending token, then enqueue unique WorkManager work with a network constraint, so it
  completes even if the FCM service is torn down. A token that arrives before sign in is registered once signed in.
- Sign out revokes the device by id. The local id is cleared first, then the DELETE runs, so a late DELETE cannot hit a
  re-registered device. A 404 on revoke counts as done; the retry cap is 8; a 4xx other than 401 gives up.
- Tap routing: both the data payload (own notification with a deep link) and the notification payload (killed or
  background, launcher extras) go through one parser, `PushTarget.parse`, to `:feature:alerts`.
- Only 5xx and serialization errors go to Crashlytics as non fatals, with the four allow listed keys.

## Security

Full threat model in [SECURITY.md](SECURITY.md). The choices:

- **HTTPS only**, system CAs, Certificate Transparency required, TLS 1.2 and 1.3 (`MODERN_TLS`). User CAs are trusted in
  debug builds only, so a reviewer can proxy a debug build.
- **Pinning is a switch, off by default.** The production host is unknown and a wrong pin bricks every install. Pins come
  from `-Pthreatwatch.livePins`; at least two are required (primary and backup). It has not been tested against a real
  host.
- **Secrets at rest.** `SecretBox` is AES-256-GCM with an Android Keystore key and the field name as associated data.
  I did not use the deprecated `security-crypto` library and did not add Tink. The access token is memory only.
- **Backups.** `allowBackup=false` plus `dataExtractionRules` and `fullBackupContent` excluding everything, because
  `allowBackup=false` alone still allows device to device transfer.
- **`FLAG_SECURE` for restricted stories**, failing closed: AMBER, AMBER+STRICT, RED, unknown or missing marking are
  protected; CLEAR and GREEN are not. A debug switch turns it off for demos.
- **Push and link parsing.** `PushTarget.parse` accepts canonical UUIDs only (`UUID.fromString` accepts `1-1-1-1-1`).
  `ExternalLinks.sanitize` allows https with a real host, no credentials, no whitespace or control characters, and links
  open in Custom Tabs, never a WebView.
- **Release hygiene.** R8 strips `Log.v/d/i`; crash keys are an allow list; 16 security lint checks are errors in `:app`.
  A test bans the R8 full mode opt out. I changed a `PendingIntent` to mutable on purpose and `ManifestPolicyTest` failed.
- **Out of scope**, stated plainly in SECURITY.md: Play Integrity, root detection, biometric lock, database encryption.

## Design system and motion

- **Material 3 Expressive**, `MaterialExpressiveTheme` with `MotionScheme.expressive()`. Dynamic colour is off; dark and
  light palettes are hand tuned and contrast is pinned by `PaletteContrastTest`. Experimental APIs
  (`LoadingIndicator`, the pull to refresh indicator) are wrapped in one file, `motion/Expressive.kt`.
- **Type.** System serif for headlines (no font files), monospace for data text.
- **TLP badge** is black with protocol colours; AMBER+STRICT is also underlined so it is not colour only.
- **Reduced motion** reads `ANIMATOR_DURATION_SCALE`. Every effect is a snap or crossfade when it is 0.
- **Screen state.** `ScreenStateContent` crossfades on the kind of state, not on the data, so a refresh does not flicker.
- **Shared element transitions** pass the scopes as a nullable parameter, not a `CompositionLocal`; they are a no-op
  under reduced motion. Expanded search results get no scopes, because they would duplicate shared keys.
- **Story route** carries title and section as hints so the transition has a target while the story loads.

## Sketch characters

- **What.** Pencil style stick figures (a guard, a detective, a gremlin and others) drawn on a `Canvas`. A figure is a
  12 joint skeleton with about 45 poses, five expressions and four hats, with 18 props and 17 scenes.
- **Rough.js port.** I searched GitHub for a maintained Kotlin or Compose port of rough.js and found none, so I ported
  the parts I use (double stroke lines, curves, ellipses, hachure fill). MIT licence, credited in
  [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md).
- **Boil.** One `withFrameNanos` clock per scene redraws at 8 fps over four seeded variants. It is frozen under reduced
  motion and when the screen is below STARTED. Time is read inside `Canvas` only, so there is no recomposition per frame.
  The path cache is capped at 900 entries per pen.
- **Placement.** Scenes live in `:core:designsystem` and every screen that shows one is in the table in
  [DESIGN.md](DESIGN.md). The rule is at most one full scene and one mini per screen, never blocking input or delaying
  content. `sketch:full` and `sketch:mini` test tags make the rule a test, not a habit.
- **Minis.** Six scenes have a compact form that crops the same drawing (guard asleep and waking, shield deflect, offline
  umbrella, sweep to bin, shush camera), and the patrol has a 40dp strip that looks up when new stories arrive. When two
  want the slot, the order is the offline banner umbrella, then the refreshing shield (the patrol strip is gone; see "Feed masthead").
- **Descriptions** are string resources (`strings_sketch.xml`), so a translator sees them.

## Feed masthead, shortcuts, widget, tablet, profile

- **The masthead is the feed's one full scene.** The old 56dp patrol strip was too small to read as a character doing
  something. The stage is about 230dp, drawn in dp across the whole masthead behind the title, so the guard is one size
  on every screen. When the list has its own full scene (first load, empty search, failure) the stage steps aside and the
  masthead shrinks to its text, which keeps the one-full-plus-one-mini rule. Rejected: keeping the strip and adding a
  bigger scene, which broke the rule on the happy path.
- **The patrol clock stops during a reaction.** A reaction takes 3 s and the patrol resumes from where it stopped, so the
  guard never teleports. `PatrolClock` is plain code with a unit test. A second trigger inside a reaction restarts it.
- **The LIVE dot and the ping rings share one heartbeat.** `rememberHeartbeat()` returns one phase; both read it. Two
  separate animations drifted apart within a minute.
- **Pencil underlines and accent bars are ornaments.** They get a `sketch:ornament` tag and are outside the scene budget,
  because they are drawn strokes and not characters. The boil is one shared 8 fps tick, not a clock per card.
- **Launcher shortcuts reuse the app's own screens, through one parser.** Each shortcut fires an explicit intent at
  `MainActivity` with a `threatwatch://open/...` link, parsed by `LaunchLinks` against a whitelist (four names, story key
  limited to `A-Za-z0-9._:~-`, 128 long). Nothing else opens anything. It is separate from the push path
  (`PushTarget`, which wants UUIDs) because a story is addressed by its key, not a UUID. "Manage alerts" opens the
  subscriptions list, because an alerts screen needs a subscription id and a window id that a static shortcut cannot know.
- **The widget is a second exported component.** Android needs the receiver exported. It accepts only
  `APPWIDGET_UPDATE` and `ManifestPolicyTest` pins that. Tapping a row sends the same validated story link.
- **The widget reads Room and never draws animation.** `NewsRepository.cachedHead(3)` reads the saved copy;
  `refreshHead()` fetches page 1 only if the saved copy is over 15 minutes old. An hourly WorkManager job (network
  required) calls it and then updates the widget. The header glyph is a static vector. It shows saved headlines on the
  home screen, so anyone who can see the screen can read them; the cards carry no TLP, so there is nothing to filter on.
- **Per-app language declares English only.** `locales_config.xml` lists `en`, which turns on the system language picker
  entry without promising translations I did not write.
- **Tablet layout is a thin wrapper.** `AdaptiveListDetail` wraps `NavigableListDetailPaneScaffold` and switches at
  840dp. Below that the phone flow is unchanged, with its card-to-story shared transition. The panes are plain because
  `AnimatedPane` inside the shared-transition host drew garbage on an emulator tablet window. The story pane builds
  its ViewModel from the activity's factory with the story key as an argument, since the Hilt helper for that is internal.
- **Baseline profile is committed, filtered.** The raw profile was 4.4 MB per file. A filter keeps the app, Paging, Room,
  WorkManager, DataStore, Glance, OkHttp, Okio, Retrofit, Dagger and serialization (about 1 MB), because Compose and
  lifecycle ship their own. The journey turns animations on for its run (the emulator ships with them off, which this app
  treats as reduced motion) and puts the settings back. See docs/PERFORMANCE.md for what I measured.

## Testing

- **Pure JVM first.** `:core:model` and `:core:domain` run without Android. ViewModels use `MainDispatcherRule` and
  virtual time.
- **Paging in tests.** `asSnapshot` plus `cachedIn(viewModelScope)` hung under `MainDispatcherRule`. I use an
  `AsyncPagingDataDiffer` based `PagingCollector` instead.
- **Prove a test can fail.** For the guards that matter I removed the guard and watched the test fail: the single flight
  mutex, `flatMapLatest` in search, a mutable `PendingIntent`. The cadence PATCH keys are wire tested.
- **Data tests use in memory Room.** Mediator, freshness and detail cache run against a real database, not mocks.
- **Compose UI tests and screenshot tests.** Robolectric with native graphics, and Roborazzi 1.82.0 for the pictures, at
  SDK 35 because that is the Android jar Robolectric 4.17 ships. A new `:core:uitest` module holds the helpers (paging
  items, the sketch budget assertion, the three screenshot variants) so the feature modules share them. Variants are
  light, dark and dark at 2x font; reduced motion is on in all of them, so a dark reduced motion variant would repeat
  dark. Baselines live in the repo at mdpi and stay under 3 MB in total. `verifyRoborazziDebug` is part of the gate.
  CI runs `assembleDebug`, the unit tests and the fake flavor tests (`.github/workflows/ci.yml`); a release build and APK
  artifact step is TODO.

## Assumptions where the brief was unclear

- "Latest stable API level" is 37; compileSdk is 37.1 because the Compose BoM in use needs it.
- Signed in is assumed. There is no login, so sign out lives in the debug console.
- The same application id is used for both flavors so one Firebase Android app covers both. The live flavor differs by
  base URL and by the absent fake module.
- `google-services.json` is committed so a plain `./gradlew assembleDebug` works. It is client configuration, not a secret.
- A window holds at most 200 stories, so the alerts screen loads pages of 50 up to 200 and fails the load if any page
  fails.
- `confidence` is a filter on the feed but is not in the story payload. The fake keeps it internally so the filter works.
