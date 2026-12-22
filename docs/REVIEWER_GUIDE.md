# Reviewer guide

A ten minute tour, then each requirement with its files and proof.

The status column uses four words. Done: on main, and the Proof column names a test, command or file you can check. Built:
on main, but no test checks the behaviour on screen. Partial: some of it exists, and the row says what is missing. TODO:
not done yet.

## The ten minute tour

1. **Minute 0 to 2, structure.** Read [ARCHITECTURE.md](ARCHITECTURE.md), mostly the module graph. Then run
   `./gradlew :app:dependencies --configuration liveDebugRuntimeClasspath` and check that `:core:network-fake` is absent
   (it is present in `fakeDebugRuntimeClasspath`).
2. **Minute 2 to 4, the hard parts.** Open these files and their tests:
   - `core/network/.../auth/TokenAuthenticator.kt` and `SessionManager.kt`, test `TokenAuthenticatorConcurrencyTest`.
   - `feature/feed/.../FeedViewModel.kt` (search pipeline), test `FeedViewModelTest`.
   - `core/data/.../subscription/PauseCoordinator.kt`, test `PauseCoordinatorTest`.
   - `core/domain/.../SubscriptionPatch.kt`, test `DiffTest`.
3. **Minute 4 to 6, run it.** `./gradlew installFakeDebug`, open the app, scroll the feed (80 stories, four pages), search,
   open a story, go to Subscriptions, pause a subscription several times quickly, swipe a row away and undo.
4. **Minute 6 to 8, security.** Read [../SECURITY.md](../SECURITY.md) and `app/src/test/.../ManifestPolicyTest.kt`.
5. **Minute 8 to 10, decisions.** Skim [../DECISIONS.md](../DECISIONS.md) and [../API_NOTES.md](../API_NOTES.md).

Run the tests: `./gradlew testDebugUnitTest :app:testFakeDebugUnitTest :core:model:test :core:domain:test :core:testing:test`.

## Requirement to file and test

Paths are shortened: `core/network/...` stands for `core/network/src/main/kotlin/io/github/darkpandawarrior/threatwatch/core/network/...`
and tests are under `src/test` in the same module. The ids are my own numbering (C constraints,
A auth, F fake backend, S screens, P push, D debug, E engineering, O optional, X experience, Sub submission).

### Constraints

| # | Requirement | Where | Proof | Status |
|---|---|---|---|---|
| C1 | Kotlin, Compose with Material 3, no XML screens | all modules | no `res/layout` directory exists | Done |
| C2 | minSdk 26, targetSdk 37, plain `./gradlew assembleDebug` | `build-logic/convention/.../ProjectExtensions.kt`, `AndroidApplicationConventionPlugin.kt` | CI runs `assembleDebug` | Done |
| C3 | Own Firebase project, FCM and Crashlytics, reviewer added as Editor, project id in README | `app/google-services.json`, `AndroidApplicationFirebaseConventionPlugin.kt` | Firebase console, project `threatwatch-sp26` | Done |
| C4 | Decisions recorded | [../DECISIONS.md](../DECISIONS.md) | the file | Done |

### Auth and fake backend

| # | Requirement | Where | Proof | Status |
|---|---|---|---|---|
| A1 | Token component, 401, refresh, retry | `core/network/.../auth/TokenAuthenticator.kt`, `SessionManager.kt` | `TokenAuthenticatorConcurrencyTest` (10 calls, 1 refresh), `SessionManagerTest` | Done |
| A2 | Fake tokens expire, refresh takes about a second | `core/network-fake/.../FakeAuth.kt` | `FakeAuthAndControlsTest` (token expiry, 1000 ms refresh delay); default TTL 120 s in `BackendConfig` | Done |
| F1 | Fake works at HTTP level | `core/network-fake/.../FakeBackend.kt`, `FakeDispatcher.kt` | `FakeBackendStackTest` | Done |
| F2 | Follows the documented formats | `core/network/.../dto/*` | `DtoRoundTripTest`, `ThreatWatchApiWireTest`, `FakeFeedTest` | Done |
| F3 | At least 60 stories, paging visible | `core/network-fake/.../FakeSeed.kt` | 80 stories; `FakeFeedTest` | Done |
| F4 | Subscription changes live for the process | `core/network-fake/.../FakeStore.kt` | `FakeSubscriptionsTest` | Done |
| F5 | Seeded push window with fixed ids, in README | `FakeSeed.kt` | README section ["Send a test push"](../README.md#send-a-test-push) | Done |
| F6 | Configurable latency | `core/network/.../BackendControls.kt` (`BackendConfig.latencyMs`) | `FakeAuthAndControlsTest`, `DebugViewModelTest` | Done; the slider is on the debug console |
| F7 | Trigger 401, 500, timeout from a debug screen | `BackendControls.kt` (`FailureMode`, `FailureScope`) | `FakeAuthAndControlsTest`, `DebugViewModelTest` | Done; the failure mode buttons are on the debug console |
| F8 | Real backend by variant or config | `app/build.gradle.kts` (flavors), `app/src/live/.../LiveBackendModule.kt` | `:app:dependencies` for the live flavor lists no fake module | Done |

### Screens

| # | Requirement | Where | Proof | Status |
|---|---|---|---|---|
| S1 | Feed cards, paged on scroll | `core/data/.../FeedPagingSource.kt`, `FeedRemoteMediator.kt`, `feature/feed/.../FeedScreen.kt` | `FeedPagingSourceTest`, `FeedRemoteMediatorTest` | Done |
| S2 | Filter by section | `FeedViewModel.kt` | `FeedViewModelTest` | Done |
| S3 | Debounced search, older never replaces newer | `FeedViewModel.kt` | `FeedViewModelTest` (one request per burst, slow old query is dropped) | Done |
| S4 | Pull to refresh, tap opens story | `FeedScreen.kt` | `FeedScreenTest` covers the tap; no test drives the pull gesture | Built |
| S5 | Story detail with source link | `feature/story/.../StoryDetailScreen.kt`, `StoryDetailViewModel.kt` | `StoryDetailViewModelTest`, `ExternalLinksTest` | Done |
| S6 | Subscriptions list, readable cadence, next fire | `core/domain/.../CadenceFormatter.kt`, `RelativeTime.kt`, `feature/subscriptions/.../SubscriptionsScreen.kt` | `CadenceFormatterTest`, `RelativeTimeTest`, `SubscriptionsViewModelTest` | Done |
| S7 | Pause toggle: instant, reverts, rapid taps agree | `core/data/.../subscription/PauseCoordinator.kt`, `feature/subscriptions/.../PauseSwitch.kt` | `PauseCoordinatorTest`, `SubscriptionsViewModelTest` | Done |
| S8 | Delete with undo | `feature/subscriptions/.../SwipeDeleteBox.kt`, `SubscriptionsViewModel.kt` | `SubscriptionsViewModelTest` (virtual time) | Done |
| S9 | Create and edit: name, filters, cadence, timezone, categories from filter-options | `SubscriptionEditorViewModel.kt`, `SubscriptionEditorScreen.kt` | `SubscriptionEditorViewModelTest` | Done |
| S10 | Cadence fields follow the rules, only valid combinations | `core/model/.../Cadence.kt`, `core/domain/.../SubscriptionDraft.kt`, `CadenceEditor.kt` | `CadenceTest`, `SubscriptionDraftTest`, `EditorPureTest` | Done |
| S11 | PATCH carries only what changed | `core/domain/.../SubscriptionPatch.kt`, `core/data/.../subscription/SubscriptionWire.kt` | `DiffTest`, `SubscriptionWireTest` | Done |
| S12 | Form survives rotation and process death | `feature/subscriptions/.../EditorDraft.kt` (JSON in `SavedStateHandle`) | `SubscriptionEditorViewModelTest` | Done at ViewModel level; no on device kill test recorded |
| S13 | Detail loads both in parallel, partial failure documented | `DetailState.kt` (`reduceDetail`), `SubscriptionDetailViewModel.kt` | `SubscriptionDetailViewModelTest` (both failure cases) | Done |
| S14 | Tap a match opens it | `MatchRow.kt`, `feature/story/.../StoryRoute.kt` | `StoryDetailViewModelTest` | Built |

### Push and debug

| # | Requirement | Where | Proof | Status |
|---|---|---|---|---|
| P1 | Register FCM token on first launch and on change | `core/data/.../device/DeviceRegistrar.kt`, `DeviceWorkers.kt`, `PushTokenStore.kt` | `DeviceRegistrarTest`, `DeviceRunnerTest`, `PushTokenStoreTest` | Done; `app/.../push/ThreatWatchMessagingService.kt` calls it on a new token |
| P2 | Registration survives teardown | `DeviceWorkers.kt` (unique WorkManager work) | `DeviceRunnerTest` | Done; Hilt WorkManager is wired in the application class |
| P3 | Token before sign in registers once signed in | `DeviceRegistrar.kt` | `DeviceRegistrarTest` | Done |
| P4 | Android 13 permission, including denial | `core/designsystem/.../permission/NotificationPermissionState.kt`, `OnboardingScreen.kt` (page three) | `NotificationPermissionStateTest`, `OnboardingScreenTest` (allow, denied and granted paths) | Done; denial never blocks the intro |
| P5 | Notification channels | `core/data/.../push/NotificationChannelManager.kt` | `PushPolicyTest` keeps the manifest default channel equal to the one created | Done |
| P6 | Tap push opens window stories (foreground, background, killed) | `PushTarget.kt`, `core/data/.../push/AlertLinks.kt`, `MainActivity` | `PushTargetTest`, `AlertLinksTest`, `AlertLinkBusTest` | Done; a real FCM data message sent to the emulator with the process killed posted the notification, and its tap opened the 3 seeded stories. Not tried on a physical phone |
| D1 | Debug: latency, force 401, 500, timeout | `feature/debug/.../DebugScreen.kt`, `BackendControls.kt` | `DebugViewModelTest` | Done |
| D2 | Debug: FCM token and device id, copyable | `ToolsSection.kt` (Push card) | `DebugViewModelTest` | Done |
| D3 | Debug: force test crash | `DebugViewModel.crashNow()`, asks for confirmation first | `DebugViewModelTest`; a fatal and a non-fatal arrived in the Crashlytics console | Done |

### Engineering

| # | Requirement | Where | Proof | Status |
|---|---|---|---|---|
| E1 | UI, domain, data separation | module graph | [ARCHITECTURE.md](ARCHITECTURE.md); feed, story, subscriptions and alerts have no dependency on `:core:data` or `:core:network` (the debug console does) | Done |
| E2 | Dependency injection | Hilt, `threatwatch.hilt` plugin, `*Module.kt` files | build | Done |
| E3 | Coroutines and Flow, lifecycle aware collection | feature screens | `collectAsStateWithLifecycle` is used in 12 files; no `collectAsState()` call exists | Done |
| E4 | Crashlytics beyond default | `core/data/.../ErrorReporter.kt`, `core/security/.../CrashReportKeys.kt` | `CrashReportKeysTest`, `AllowListedErrorReporterTest`; `FirebaseCrashSink` is in `app/`, mapping upload in `AndroidApplicationFirebaseConventionPlugin.kt` | Done; the console received a non-fatal and a fatal, also from an R8 build with the mapping uploaded |
| E5 | Unit tests for ViewModels and data incl. refresh, search, pause | see S and A rows | the test names above | Done |
| E6 | R8 release that builds and runs | `app/build.gradle.kts` (minify on), `app/proguard-rules.pro` | `ManifestPolicyTest` pins the R8 posture; I launched the release build on the emulator, and an R8 build reported to Crashlytics | Done |

### Optional

| # | Requirement | Where | Proof | Status |
|---|---|---|---|---|
| O1 | Type ahead for other filters | `SubscriptionEditorViewModel.kt` | `SubscriptionEditorViewModelTest` | Done |
| O2 | Offline feed cache | `core/database/*`, `core/data/.../FeedRemoteMediator.kt` | `FeedRemoteMediatorTest`, `FeedDaoTest`, `NewsRepositoryCacheTest` | Done |
| O3 | Revoke device on sign out | `core/data/.../device/DeviceRepositoryImpl.kt` | `DeviceRunnerTest`, `SessionActionsTest` (scheduled while signed in) | Partial; the revoke is scheduled on sign out, but if the job runs after the session has ended it gets 401, so the server may not be told. See [DECISIONS.md](../DECISIONS.md#sign-out-and-device-revoke). The sign out button is on the debug console |
| O4 | Multi module | `settings.gradle.kts`, `build-logic/` | the graph | Done |
| O5 | Compose UI tests | `feature/*/src/test`, `core/uitest` | Robolectric semantics tests and Roborazzi screenshots (light, dark, dark at 2x font) for the feed, story, subscriptions, editor, detail, onboarding, settings and the component and scene galleries | Done |
| O6 | CI workflow | `.github/workflows/ci.yml` | runs `assembleDebug` and unit tests; a release build and APK artifact are TODO | Partial |

### Experience and submission

| # | Requirement | Where | Proof | Status |
|---|---|---|---|---|
| X1 | Motion and aliveness, reduced motion respected | `core/designsystem/.../motion/*`, `sketch/*` | `PaletteContrastTest`, `PoseTest`, `TimelineTest`, `RoughGeneratorTest`; motion itself is checked by eye | Built |
| X2 | Onboarding, per screen help, manual | `onboarding/OnboardingScreen.kt`, `settings/SettingsSheet.kt`, `component/HelpSheet.kt`, [MANUAL.md](MANUAL.md) | `OnboardingScreenTest`, `SettingsAndGalleryTest`; the manual has recordings for most flows | Done |
| Sub1 | Public repo with full history, no company name | repo | `git log` | TODO: the repo is not public yet |
| Sub2 | README, DECISIONS, API_NOTES, AI_USAGE | repo root | the files | Done |
| Sub3 | Debug APK on a GitHub release or under `/apk` | none yet | none | TODO |
| Sub4 | Recording of a push with the app not running | README link | none | TODO |

## Running the fake backend demos

The controls sit behind an interface, `BackendControls`. In a debug build they are under Debug, Tools. "Applies to" picks
"Next request" (fires once, then resets) or "Every request" (stays on until you change it).

| Demo | Setting | What you should see |
|---|---|---|
| Latency | set latency to 2000 ms or more | skeleton loaders on the feed, the pause switch shows its syncing state |
| 401 and refresh | "Expire token now", or failure mode 401 | the next request gets a real 401, the refresh runs (about 1 s), the request succeeds, and the user sees nothing |
| 500 | failure mode 500, Next request | an error state with a retry button; retry succeeds because the failure has reset |
| Timeout | failure mode Timeout | the read timeout is 10 s, then an error with retry |
| Offline | failure mode Offline | the fake closes the connection mid response; the feed shows the cached stories under an "Offline: showing stories from <time>" banner |
| Pause failure | failure mode 500, Every request, then toggle pause | the switch flips, then shakes and goes back |
