# AGENTS.md

Instructions for AI coding tools that work in this repository. People start at [README.md](README.md).

ThreatWatch is an Android app for security analysts, written in Kotlin with Jetpack Compose and Material 3.
It shows cyber threat news and saves filters as subscriptions, which send a push on a schedule.
The default `fake` flavor runs against a server inside the app, and the `live` flavor calls a real host.

Requirement by requirement evidence is in [docs/REVIEWER_GUIDE.md](docs/REVIEWER_GUIDE.md).
The same rows, for machines, are in [docs/requirements.json](docs/requirements.json).

## Commands

All Gradle commands need JDK 17 and the Android SDK (compileSdk 37.1). No build or test durations are recorded.

| Task | Command | Also needs |
|---|---|---|
| Build | `./gradlew assembleDebug` | nothing |
| Run | `./gradlew installFakeDebug` | a device or emulator |
| Unit tests | `./gradlew testDebugUnitTest :app:testFakeDebugUnitTest :core:model:test :core:domain:test :core:testing:test` | nothing |
| One test, Android module | `./gradlew :feature:feed:testDebugUnitTest --tests '*FeedViewModelTest'` | nothing |
| One test, JVM module | `./gradlew :core:domain:test --tests '*DiffTest'` | nothing |
| One test, app | `./gradlew :app:testFakeDebugUnitTest --tests '*ManifestPolicyTest'` | nothing |
| Compare pictures | `./gradlew verifyRoborazziDebug` | nothing; CI does not run it |
| Record pictures | `./gradlew recordRoborazziDebug` | only for an intended visual change |
| Scale proofs | `./gradlew scaleTest` (seed: `-Pscale.seed=1234`) | nothing; CI does not run them |
| Lint | `./gradlew :app:lintFakeDebug` | nothing |
| Release (R8) | `./gradlew :app:assembleFakeRelease` | nothing; signed with the debug key |
| Docs check | `python3 scripts/check-docs.py` | Python 3 |
| Build, install and start | `scripts/review.sh` (`--dry-run` prints the commands) | a device or emulator |
| Tour page | `python3 site/build.py` | Python 3 |

Pushing a `v*` tag drafts a GitHub release ([docs/VERIFY_RELEASE.md](docs/VERIFY_RELEASE.md)).

The live flavor takes `-Pthreatwatch.liveBaseUrl`, `-Pthreatwatch.liveToken` and `-Pthreatwatch.livePins`
([README.md](README.md#fake-and-live-flavors)).

## Modules

| Module | Holds | May depend on |
|---|---|---|
| `:app` | navigation, Android entry points, flavor wiring | any `:core` and `:feature`; the fake server in `fake` only |
| `:feature:feed`, `:feature:story`, `:feature:subscriptions`, `:feature:alerts`, `:feature:insights` | screens and ViewModels | `:core:designsystem`, `:core:domain`, `:core:model`; story, alerts and subscriptions also `:core:security` |
| `:feature:debug` | debug screen | also `:core:network`, `:core:data`, `:core:security` |
| `:core:data` | repositories, live check, push code | domain, model, network, database, security |
| `:core:network` | Retrofit, auth, error mapping | domain, model |
| `:core:network-fake` | the fake server | network |
| `:core:database` | Room | no project module |
| `:core:security` | push ids, links, TLP policy, export, crash keys | domain, model |
| `:core:designsystem` | theme, components, some screens | model |
| `:core:domain`, `:core:model` | rules and types, plain JVM | domain depends on model only |
| `:core:testing`, `:core:uitest`, `:baselineprofile` | test fakes, UI tests, profile and benchmark | tests only |

A feature never depends on another feature. The full graph is in [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md).

## Where to look

To add a screen, a feed filter, a card field or an endpoint, follow [docs/EXTENDING.md](docs/EXTENDING.md).

Paths are under `src/main/kotlin/`; `...` stands for the package folders.

- Auth refresh: `core/network/.../auth/TokenAuthenticator.kt`, `SessionManager.kt`.
- Paging: `core/data/.../FeedPagingSource.kt`, `FeedRemoteMediator.kt`, `KeepPlacePagingSource.kt`.
- Threat map: counting, replay, search and the country grid in `core/domain/.../map`; drawing and controls in
  `feature/insights/.../map`; the tab's two views in `feature/insights/.../RadarHome.kt`; the command list in
  `RadarCommands.kt`; a screen the Ask sheet can go to in `app/.../ask/AskCommands.kt` and `app/.../AppRoot.kt`.
- Ask and the headline on Now: `core/domain/.../ask/OnDeviceAsk.kt` (the model proposes, plain code checks,
  `Rules.kt` answers without it), `core/data/.../ask/MlKitPhoneModel.kt` (the only ML Kit code), `app/.../ask`,
  `feature/feed/.../BriefViewModel.kt`, `BriefHeader.kt`.
- App functions (Android 16 and later, off until switched on): `app/.../assistant`,
  `core/data/.../assistant/AssistantFunctions.kt`.
- Live check: `core/data/.../live/LiveFeedCheck.kt`, `core/domain/.../LiveCheck.kt`.
- Pause: `core/data/.../subscription/PauseCoordinator.kt`, `feature/subscriptions/.../PauseSwitch.kt`.
- Editor and PATCH: `feature/subscriptions/.../SubscriptionEditorViewModel.kt`, `EditorDraft.kt`, `core/domain/.../SubscriptionDraft.kt`,
  `SubscriptionPatch.kt`, `core/data/.../subscription/SubscriptionWire.kt`.
- Push, message to screen, in order: `app/.../push/ThreatWatchMessagingService.kt`,
  `core/data/.../push/PushContent.kt`, `AlertNotifier.kt`, `AlertTitlesWorker.kt`, `AlertReminderWorker.kt`; on tap `app/.../MainActivity.kt`,
  `core/data/.../push/AlertLinks.kt`, `core/security/.../PushTarget.kt`, `core/domain/.../AlertTarget.kt` (holds
  `AlertLinkBus`), `app/.../ShellViewModel.kt`, `AppRoot.kt`, `AlertNavigation.kt`,
  `feature/alerts/.../AlertsViewModel.kt`.
- Fake backend: `core/network-fake/.../FakeBackend.kt`, `FakeDispatcher.kt`, `FakeStore.kt`, `FakeSeed.kt`,
  `FakeAuth.kt`; its controls are `core/network/.../BackendControls.kt`.
- Attack lab: `feature/debug/.../lab/`. `Attack.kt` is the interface; add an attack as one file that implements it and
  binds itself into the set. A verdict is measured in its run, and whatever an attack changes it puts back.
- Crash reporting: `core/data/.../ErrorReporter.kt`, `core/security/.../CrashReportKeys.kt`,
  `app/.../push/FirebaseCrashSink.kt`, `app/.../CrashContext.kt`.
- App lock and TLP: `app/.../lock/AppLock.kt`, `core/security/.../SecurityPolicy.kt`, `SecureWindow.kt`,
  `TlpSharing.kt`, `feature/story/.../SensitiveStory.kt`, `app/.../widget/WidgetStories.kt`.

## Invariants

Keep each rule. Run the named test after a change near it.

| Rule | Guard |
|---|---|
| Parallel 401 responses cause one token refresh when the source issues a new token, those queued behind a running refresh share it, and a request retries once | `TokenAuthenticatorConcurrencyTest`, `SessionManagerTest` |
| Results of an older search never replace results of a newer one | `FeedViewModelTest` |
| After rapid pause taps, the switch and the server agree; replies lost for more than 15 s can break this until a refresh | `PauseCoordinatorTest` |
| A PATCH holds only changed fields, and the editor never sends `is_paused` | `DiffTest`, `SubscriptionWireTest` |
| Features stay independent; `:core:model` and `:core:domain` import no Android, except `PagingData` for `:core:domain` | `ModuleBoundaryTest` |
| Push and alert links accept canonical UUIDs only | `PushTargetTest`, `AlertLinksTest` |
| Immutable `PendingIntent`, no `WebView`, only the listed exported components | `ManifestPolicyTest` |
| Crash reports carry only allow-listed keys | `CrashReportKeysTest`, `AllowListedErrorReporterTest` |
| AMBER, RED and unknown stories block screenshots and limit Share | `SecurityPolicyTest`, `StoryDetailSecureWindowTest`, `TlpSharingTest` |
| The widget shows only CLEAR and GREEN stories | `NewsRepositoryCacheTest` |
| The model has no tools; what it proposes is checked, and RED, AMBER+STRICT and unknown stories never reach it | `OnDeviceAskTest` |
| App functions answer only while switched on, signed in and unlocked, with CLEAR and GREEN titles only | `AssistantFunctionsTest` |
| Sign-out turns the assistant switch off and forgets the last visit | `SignOutCacheTest` |
| Enter in the Ask sheet never pauses or resumes a watch | `AskRowsTest` |
| No alert shows after sign-out | `MessagingServiceTest`, `AlertNotifierTest` |
| Sign-out deletes the saved stories | `SignOutCacheTest` |
| Fake builds have the debug menu; a live release does not | `DebugMenuTest` |
| The `live` APK holds no fake server code | no test; compare `./gradlew :app:dependencies` for both flavors |

`DebugMenuTest` on release variants needs `-Pandroid.onlyEnableUnitTestForTheTestedBuildType=false`.

## Conventions

- Put shared build setup in `build-logic/convention`, and versions in `gradle/libs.versions.toml`.
- Return `Outcome<T>` with a `DataError` from the data layer. Do not throw errors to the UI.
- Expose screen state from a ViewModel as `StateFlow`, and collect it with `collectAsStateWithLifecycle`.
- Name a long seeded proof `*ScaleTest`, so only `scaleTest` runs it.
- Write commit subjects as `type(scope): what changed`.
- When code changes a requirement, update the reviewer guide and `docs/requirements.json` together.
- When a security control changes, update its row in [docs/MASVS.md](docs/MASVS.md).
- `site/dist` is generated by `site/build.py`. Change the sources, not the output.

## Do not

- Do not add a feature to feature dependency, or a data layer dependency to a feature other than debug.
- Do not reach `:core:network-fake` from anything other than `fakeImplementation` or tests.
- Do not log response bodies, access tokens or push tokens.
- Do not record pictures only to make a failing comparison pass.
- Do not state that something ran on a device unless the documents record the run.

## Known limits

- Nothing has run against a real backend ([API_NOTES.md](API_NOTES.md)).
- The model on the phone and the app functions have run only against fakes in tests, not on a device, and no assistant
  has been seen calling the functions ([SECURITY.md](SECURITY.md#the-model-on-the-phone-and-functions-for-an-assistant)).
  TODO-PHONE
- The current screens, their speed and the attack lab have not been run or measured on a phone. TODO-PHONE
- A brief sentence is checked for where its words came from, not whether they are true. A planted story can pass a
  claim in ordinary words, or an address with no scheme.
- A live build cannot get a new access token ([README.md](README.md#fake-and-live-flavors)). Its token source
  returns the same token, so a 401 that arrives after a refresh has ended calls it again.
- A live release has no sign-out button, because it has no debug screen.
- TalkBack, some push cases and features have not run on a phone
  ([not verified](AI_USAGE.md#not-verified)).
- CI has not run on GitHub yet, and it compares no pictures ([guide, row O6](docs/REVIEWER_GUIDE.md#optional)).
- The app caches restricted stories unencrypted ([SECURITY.md](SECURITY.md#out-of-scope-and-why)).
- Alert titles carry no TLP marking ([SECURITY.md](SECURITY.md#what-an-alert-shows)).
- Some screens and Android entry points sit in the wrong module
  ([DECISIONS.md](DECISIONS.md#module-placement-that-is-not-ideal)).
