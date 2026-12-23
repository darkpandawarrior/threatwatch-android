# Reviewer guide

A ten minute tour, then each requirement with its files and proof. [requirements.json](requirements.json) holds the
same rows for tools.

The status column uses four words. Done: in the code, and the Proof column names a test, command or file you can check. Built:
in the code, but no test checks the behaviour on screen. Partial: some of it exists, and the row says what is missing. TODO:
not done yet.

Also here:

- [MASVS.md](MASVS.md): the app read against each OWASP MASVS control.
- [VERIFY_RELEASE.md](VERIFY_RELEASE.md): how to check a downloaded release.
- `scripts/review.sh`: builds, installs and starts the fake debug APK, then lists five things to try.
- `python3 site/build.py`: writes a tour page into `site/dist` from the repository files.

## The ten minute tour

1. **Minute 0 to 2, structure.** Read [ARCHITECTURE.md](ARCHITECTURE.md), mostly the module graph. Then run
   `./gradlew :app:dependencies --configuration liveDebugRuntimeClasspath` and check that `:core:network-fake` is absent
   (it is present in `fakeDebugRuntimeClasspath`).
2. **Minute 2 to 4, the hard parts.** Open these files and their tests:
   - `core/network/.../auth/TokenAuthenticator.kt` and `SessionManager.kt`, test `TokenAuthenticatorConcurrencyTest`.
   - `app/.../ask/AskViewModel.kt` (search while typing), test `AskViewModelTest`; `feature/feed/.../FeedViewModel.kt`
     (the list for the words you pick), test `FeedViewModelTest`.
   - `core/data/.../subscription/PauseCoordinator.kt`, test `PauseCoordinatorTest`.
   - `core/domain/.../SubscriptionPatch.kt`, test `DiffTest`.
3. **Minute 4 to 6, run it.** `./gradlew installFakeDebug`, open the app, watch the status line, scroll the feed (80
   seeded stories), search, open a story and tap a name, open Map, go to Watches, pause a subscription several
   times quickly, swipe a row away and undo, or open one and tap the bin. Stay on the feed for a minute or two and a new story arrives, or publish one from Lab, Tools.
4. **Minute 6 to 8, security.** On the Lab tab, press Attack everything and read what each run measured. Then read
   [../SECURITY.md](../SECURITY.md) and `app/src/test/.../ManifestPolicyTest.kt`.
5. **Minute 8 to 10, decisions.** Skim [../DECISIONS.md](../DECISIONS.md) and [../API_NOTES.md](../API_NOTES.md).

Run the tests: `./gradlew testDebugUnitTest :app:testFakeDebugUnitTest :core:model:test :core:domain:test :core:testing:test`.
The release variants' own unit tests are off by default. This shows the Lab tab present in the fake release and
absent in the live one:

```
./gradlew :app:testFakeReleaseUnitTest --tests '*.DebugMenuTest' :app:testLiveReleaseUnitTest --tests '*.DebugMenuTest' \
  -Pandroid.onlyEnableUnitTestForTheTestedBuildType=false
```

Proofs named `*ScaleTest` are not in that command or in CI. Run them with `./gradlew scaleTest`
([results and limits](PERFORMANCE.md#scale-proofs)).

A fresh clone of `2170225` without a local.properties file passed the CI steps on a Mac with JDK 17 in UTC on 24 December
2026: 1,657 tests, none failed. The live release and the release's list of libraries were built there too. An earlier
run, of `4a3e836`, had one failure in the UTC+14 time zone, fixed in `85a3ba6`. That code also ran in Los Angeles time.

## Requirement to file and test

Paths are shortened: `core/network/...` stands for `core/network/src/main/kotlin/io/github/darkpandawarrior/threatwatch/core/network/...`
and tests are under `src/test` in the same module (a few `:app` tests are under `src/testFake`). The ids group the rows (C constraints,
A auth, F fake backend, S screens, P push, D debug, E engineering, O optional, X experience, Sub submission).

### Constraints

| # | Requirement | Where | Proof | Status |
|---|---|---|---|---|
| C1 | Kotlin, Compose with Material 3, no XML screens | all modules | no `res/layout` directory exists | Done |
| C2 | minSdk 26, targetSdk 37, plain `./gradlew assembleDebug` | `build-logic/convention/.../ProjectExtensions.kt`, `AndroidApplicationConventionPlugin.kt` | CI runs `assembleDebug` | Done |
| C3 | Own Firebase project, FCM and Crashlytics, reviewer added as Editor, project id in README | `app/google-services.json`, `AndroidApplicationFirebaseConventionPlugin.kt` | Firebase console, project `threatwatch-sp26` | Done; the Editor role is given with the submission |
| C4 | Decisions recorded | [../DECISIONS.md](../DECISIONS.md) | the file | Done |

### Auth and fake backend

| # | Requirement | Where | Proof | Status |
|---|---|---|---|---|
| A1 | Token component, 401, refresh, retry | `core/network/.../auth/TokenAuthenticator.kt`, `SessionManager.kt` | `TokenAuthenticatorConcurrencyTest` (10 calls, 1 refresh), `SessionManagerTest`, `TokenRefreshScaleTest` (100 calls, 50 rounds) | Done |
| A2 | Fake tokens expire, refresh takes about a second | `core/network-fake/.../FakeAuth.kt` | `FakeAuthAndControlsTest` (token expiry, 1000 ms refresh delay); default TTL 120 s in `BackendConfig` | Done |
| F1 | Fake works at HTTP level | `core/network-fake/.../FakeBackend.kt`, `FakeDispatcher.kt` | `FakeBackendStackTest` | Done |
| F2 | Follows the documented formats | `core/network/.../dto/*` | `DtoRoundTripTest`, `ThreatWatchApiWireTest`, `FakeFeedTest` | Done |
| F3 | At least 60 stories, paging visible | `core/network-fake/.../FakeSeed.kt` | 80 stories; `FakeFeedTest` | Done |
| F4 | Subscription changes live for the process | `core/network-fake/.../FakeStore.kt` | `FakeSubscriptionsTest` | Done |
| F5 | Seeded push window with fixed ids, in README | `FakeSeed.kt` | README section ["Send a test push"](../README.md#send-a-test-push) | Done |
| F6 | Configurable latency | `core/network/.../BackendControls.kt` (`BackendConfig.latencyMs`) | `FakeAuthAndControlsTest`, `DebugViewModelTest` | Done; the slider is on the Lab tab |
| F7 | Trigger 401, 500, timeout from the Lab tab | `BackendControls.kt` (`FailureMode`, `FailureScope`) | `FakeAuthAndControlsTest`, `DebugViewModelTest`, `DebugControlsTest` | Done; the failure mode buttons are on the Lab tab |
| F8 | Real backend by variant or config | `app/build.gradle.kts` (flavors), `app/src/live/.../LiveBackendModule.kt` | `:app:dependencies` for the live flavor lists no fake module | Done; the live token cannot be refreshed, see [known limits](../README.md#known-limits) |

### Screens

| # | Requirement | Where | Proof | Status |
|---|---|---|---|---|
| S1 | Feed cards, paged on scroll | `core/data/.../FeedPagingSource.kt`, `FeedRemoteMediator.kt`, `feature/feed/.../FeedScreen.kt` | `FeedPagingSourceTest` (stops before offset 10000), `FeedRemoteMediatorTest`, `KeepPlacePagingSourceTest`, `PagingScaleTest`, `ScreensScaleTest` | Done |
| S2 | Filter by section | `FeedViewModel.kt` | `FeedViewModelTest` | Done |
| S3 | Results update while typing, debounced, and older never replaces newer. The five newest matches show in the Ask bar; a tap on "Search the text for" fills the list on Now | `app/.../ask/AskViewModel.kt`, `AskCommands.kt`, `feature/feed/.../FeedViewModel.kt` | `AskViewModelTest`, `AskRowsTest`, `JourneyTest` (typing alone brings the story up), `FeedViewModelTest` (one request per burst, slow old query is dropped), `SearchScaleTest` | Done |
| S4 | Pull to refresh, tap opens story | `FeedScreen.kt` | `FeedScreenTest` covers the tap; `PullToRefreshTest` swipes a list with stories, answered and refused; `FeedLayoutTest` pulls an empty and a failed feed | Done; the swipe ran under Robolectric and on an [emulator](#on-an-emulator), not timed or repeated on a phone |
| S5 | Story detail with source link | `feature/story/.../StoryDetailScreen.kt`, `StoryDetailViewModel.kt` | `StoryDetailViewModelTest`, `ExternalLinksTest`, `StoryDetailScreenTest` | Done |
| S6 | Subscriptions list, readable cadence, next fire | `core/domain/.../CadenceFormatter.kt`, `RelativeTime.kt`, `feature/subscriptions/.../SubscriptionsScreen.kt` | `CadenceFormatterTest`, `RelativeTimeTest`, `SubscriptionsViewModelTest`, `DueRunCheckTest` (a passed next run is read again), `SubscriptionsScaleTest`, `CadenceScaleTest` | Done |
| S7 | Pause toggle: instant, reverts, rapid taps agree | `core/data/.../subscription/PauseCoordinator.kt`, `feature/subscriptions/.../PauseSwitch.kt` | `PauseCoordinatorTest`, `SubscriptionsViewModelTest`, `PauseScaleTest` | Done; if replies stay lost for more than 15 s the switch can be wrong until a refresh |
| S8 | Delete with undo, or with a confirmation | `feature/subscriptions/.../SwipeDeleteBox.kt`, `SubscriptionsViewModel.kt`; the bin in `SubscriptionDetailScreen.kt` | `SubscriptionsViewModelTest` (virtual time), `UndoTimeoutTest` (accessibility timeout), `SubscriptionDetailViewModelTest`, `EditorAndDetailScreenTest` | Done |
| S9 | Create and edit: name, filters, cadence, timezone, categories from filter-options | `SubscriptionEditorViewModel.kt`, `SubscriptionEditorScreen.kt` | `SubscriptionEditorViewModelTest`, `EditorScreenTest` | Done |
| S10 | Cadence fields follow the rules, only valid combinations | `core/model/.../Cadence.kt`, `core/domain/.../SubscriptionDraft.kt`, `CadenceEditor.kt` | `CadenceTest`, `SubscriptionDraftTest`, `EditorPureTest`, `CadenceScaleTest` | Done |
| S11 | PATCH carries only what changed | `core/domain/.../SubscriptionPatch.kt`, `core/data/.../subscription/SubscriptionWire.kt` | `DiffTest`, `SubscriptionWireTest` | Done |
| S12 | Form survives rotation and process death | `feature/subscriptions/.../EditorDraft.kt` (JSON in `SavedStateHandle`) | `EditorRestoreTest` (new and edited form after a simulated process death, rotation with the picker open), `SubscriptionEditorViewModelTest` | Done; the process death is simulated under Robolectric, no kill on a device is recorded |
| S13 | Detail loads both in parallel, partial failure documented | `DetailState.kt` (`reduceDetail`), `SubscriptionDetailViewModel.kt` | `SubscriptionDetailViewModelTest` (both failure cases), `MatchesAppendTest` (later pages) | Done |
| S14 | Tap a match opens it | `SubscriptionDetailScreen.kt` (`StoryRow`), `feature/story/.../StoryRoute.kt` | `MatchOpensStoryTest` (taps a match; the matches endpoint is asked, the feed story is not), `StoryDetailViewModelTest` | Done |

### Push and debug

| # | Requirement | Where | Proof | Status |
|---|---|---|---|---|
| P1 | Register FCM token on first launch and on change | `core/data/.../device/DeviceRegistrar.kt`, `DeviceWorkers.kt`, `PushTokenStore.kt` | `DeviceRegistrarTest`, `DeviceRunnerTest`, `PushTokenStoreTest` | Done; `app/.../push/ThreatWatchMessagingService.kt` calls it on a new token |
| P2 | Registration survives teardown | `DeviceWorkers.kt` (unique WorkManager work) | `DeviceRunnerTest` | Done; Hilt WorkManager is wired in the application class |
| P3 | Token before sign in registers once signed in | `DeviceRegistrar.kt` | `DeviceRegistrarTest` | Done |
| P4 | Android 13 permission, including denial | `core/designsystem/.../permission/NotificationPermissionState.kt`, `OnboardingScreen.kt` | `NotificationPermissionStateTest`, `OnboardingScreenTest` (allow, denied and granted paths) | Done; denial never blocks the intro |
| P5 | Notification channels | `core/data/.../push/NotificationChannelManager.kt` | `MessagingServiceTest` (the channel is created), `AlertNotifierTest` (the declared channels) | Done |
| P6 | Tap push opens window stories (foreground, background, killed) | `PushTarget.kt`, `core/data/.../push/AlertLinks.kt`, `MainActivity` | `PushTargetTest`, `AlertLinksTest`, `AlertLinkBusTest`, `MessagingServiceTest`, `MainActivityLaunchTest`, `AlertNavigationTest`, `PushScaleTest` (200 pushes) | Done; on a phone, a data message (`30b2518`) and a notification message (`9f4880f`) sent to a closed app opened the 3 seeded stories, and so did both kinds with the app in front and in the background (`8782e7f`) ([API_NOTES.md](../API_NOTES.md#push-payloads)) |
| D1 | Debug: latency, force 401, 500, timeout | `feature/debug/.../DebugScreen.kt`, `BackendControls.kt` | `DebugViewModelTest`, `DebugControlsTest` | Done |
| D2 | Debug: FCM token and device id, copyable | `ToolsSection.kt` (Push card) | `DebugToolsTest` (both rows are shown, and each copy button puts the whole value on the clipboard), `DebugViewModelTest` | Done; a long value is shown shortened |
| D3 | Debug: force test crash | `DebugViewModel.crashNow()`, asks for confirmation first | `DebugViewModelTest`; a fatal and a non-fatal arrived in the Crashlytics console | Done |
| D4 | Debug, fake flavor: data size and a seeded stress run | `feature/debug/.../ScaleCards.kt`, `StressRun.kt` | `StressRunTest`, `DebugControlsTest` | Done; run on an [emulator](#on-an-emulator), not on a phone |

### Engineering

| # | Requirement | Where | Proof | Status |
|---|---|---|---|---|
| E1 | UI, domain, data separation | module graph | `ModuleBoundaryTest`; only the debug feature depends on `:core:data` and `:core:network` | Done |
| E2 | Dependency injection | Hilt, `threatwatch.hilt` plugin, `*Module.kt` files | build | Done |
| E3 | Coroutines and Flow, lifecycle aware collection | feature screens | `collectAsStateWithLifecycle` is used in 16 source files; the one `collectAsState` call is in the home screen widget, which has no lifecycle | Done |
| E4 | Crashlytics beyond default | `core/data/.../ErrorReporter.kt`, `core/security/.../CrashReportKeys.kt` | `CrashReportKeysTest`, `AllowListedErrorReporterTest`; `FirebaseCrashSink` is in `app/`, mapping upload in `AndroidApplicationFirebaseConventionPlugin.kt` | Done; see [the R8 steps](#an-r8-crash-report-with-readable-names) |
| E5 | Unit tests for ViewModels and data incl. refresh, search, pause | see S and A rows | the test names above, `GraphWalkScaleTest` (random walk over the app) | Done |
| E6 | R8 release that builds and runs | `app/build.gradle.kts` (minify on), `app/proguard-rules.pro` | `ManifestPolicyTest` pins the R8 settings; CI builds `:app:assembleFakeRelease`; release builds were run on a Galaxy S26 Ultra, Android 17, on 22 and 23 December 2026, the latest of them `8782e7f` ([PERFORMANCE.md](PERFORMANCE.md)). Signed with the debug key | Done; what each build was used for is listed [on a phone](#on-a-phone) |

### Optional

| # | Requirement | Where | Proof | Status |
|---|---|---|---|---|
| O1 | Type ahead for other filters | `SubscriptionEditorViewModel.kt` | `SubscriptionEditorViewModelTest` | Done |
| O2 | Offline feed cache | `core/database/*`, `core/data/.../FeedRemoteMediator.kt` | `FeedRemoteMediatorTest`, `FeedDaoTest`, `NewsRepositoryCacheTest`, `SavedFeedStatusTest`, `PagingScaleTest` (restart offline) | Done |
| O3 | Revoke device on sign out | `core/data/.../session/SessionActions.kt` | `SessionActionsTest`, `DeviceRunnerTest` | Done; a registration that outlasts sign out is revoked after it lands, unless the process dies first. The sign out button is on the Lab tab |
| O4 | Multi module | `settings.gradle.kts`, `build-logic/` | the graph | Done |
| O5 | Compose UI tests | `feature/*/src/test`, `core/uitest` | Robolectric semantics tests and Roborazzi screenshots (light, dark, dark at 2x font) | Done |
| O6 | CI workflow | `.github/workflows/ci.yml` | runs `scripts/check-docs.py`, builds the tour page, dry runs `scripts/review.sh`, then `assembleDebug`, the unit tests, `:app:lintFakeDebug` and `:app:assembleFakeRelease`, and uploads the debug APK; no screenshot check | Built; its runs are in the Actions tab |

### Experience and submission

| # | Requirement | Where | Proof | Status |
|---|---|---|---|---|
| X1 | Motion, reduced motion respected | `core/designsystem/.../live/MotionClock.kt`, `WatchDial.kt`, `sketch/*` | `MotionClockTest`, `WatchGuardTest`, `PoseTest`; how it looks is checked by eye | Built |
| X2 | Intro, help, manual | `onboarding/OnboardingScreen.kt`, `component/HelpSheet.kt`, [MANUAL.md](MANUAL.md) | `OnboardingScreenTest`, `SettingsScreenTest`, `FeedScreenTest`, `RadarScreenTest`, `AlertsScreenTest` | Done; tests open the help on the feed, radar and alert screens, not on the story, subscription or debug screens |
| X3 | Feed checks for new stories and says how current it is | `core/data/.../live/LiveFeedCheck.kt`, `feature/feed/.../HeroStatus.kt` | `LiveFeedCheckTest`, `HeroStatusTest`, `FeedLiveTest`, `LiveCheckScaleTest` | Done |
| X4 | Radar | `core/domain/.../insight/Standout.kt`, `feature/insights` | `StandoutTest`, `RadarViewModelTest` | Done |
| X5 | App lock, tile, Listen, Share | `app/.../lock/AppLock.kt`, `core/data/.../tile`, `feature/story/.../StoryActions.kt` | `AppLockTest`, `SubscriptionsTileTest`, `StoryNarratorTest`, `TlpSharingTest` | Built; app lock, tile and Share ran on an [emulator](#on-an-emulator), not on a phone; Listen ran on a [phone](#on-a-phone) with the volume at 0, so the voice was not heard |
| X6 | Widget keeps restricted headlines off the home screen | `app/.../widget/WidgetStories.kt`, `WidgetRows.kt`, `NewsRepositoryImpl.widgetHead` | `NewsRepositoryCacheTest`, `WidgetStoriesTest`, `WidgetRowsTest`, `WidgetSignOutTest`, `HiltWorkerTest` | Done; run on an [emulator](#on-an-emulator), not on a phone |
| X7 | Usable with the phone on its side | `app/.../AppRoot.kt` (navigation rail) | `ShortWindowTest`, `NavSectionsTest`, `FeedLayoutTest` | Done; checked on an [emulator](#on-an-emulator); on a [phone](#on-a-phone) the rail and the list showed |
| X8 | Export the listed stories as CSV or STIX 2.1, under the TLP sharing rule | `core/security/.../export/StoryExport.kt`, `CsvExport.kt`, `StixExport.kt`, `ExportSession.kt`, `core/designsystem/.../component/ExportSheet.kt` | `StoryExportTest`, `ExportSessionTest`, `ExportSheetTest`, `AlertsViewModelTest` | Done; the sheet was seen on a [phone](#on-a-phone) and no file was saved there, and no STIX validator or platform has read a bundle |
| X9 | Matches per day for the last 14 days on the subscription detail | `feature/subscriptions/.../MatchActivity.kt`, `core/designsystem/.../live/Bars.kt` | `MatchActivityTest`, `EditorAndDetailScreenTest` | Done; seen on a [phone](#on-a-phone) with a limit of 50 matches, since raised to 200 |
| X10 | An alert carries a picture of its stories and can be asked for again in an hour | `core/data/.../push/AlertNotifier.kt`, `AlertReminderWorker.kt`, `core/designsystem/.../live/AlertDial.kt`, `app/.../push/AlertDialPicture.kt` | `AlertPictureTest`, `AlertReminderTest`, `AlertDialTest` | Done; a real alert with both actions arrived on a [phone](#on-a-phone), the picture was not looked at there and the reminder was not tapped |
| X11 | The watch dial picks stories: drag, tap, keys, screen reader | `core/designsystem/.../live/DialHand.kt`, `DialTouch.kt`, `feature/feed/.../FeedDial.kt` | `DialTouchTest`, `FeedDialTouchTest` | Done; a scripted drag ran on a [phone](#on-a-phone); the haptic tick, TalkBack and a real keyboard have not been tried. An up or down swipe on a side of the ring turns the hand |
| X12 | Destinations Now, Map, Watches and Lab, and one Ask bar that opens names, watches and screens, pauses and resumes, searches and filters | `app/.../AppRoot.kt`, `ask/AskCommands.kt`, `core/designsystem/.../component/AskBar.kt` | `AskBarTest`, `AskRowsTest`, `CommandBarTest` | Done; the four tabs and typed words ran on a [phone](#on-a-phone); pausing from the bar, TalkBack and a real keyboard have not been tried there |
| X13 | Now opens with a sentence on what changed since the last visit, each part opening its stories | `feature/feed/.../BriefViewModel.kt`, `BriefHeader.kt` | `BriefTest`, `BriefHeaderTest` | Done; the model on a [phone](#on-a-phone) wrote it; opening a sentence was not tried there |
| X14 | Settings show the model state, ask before a download, and hold the assistant switch, off by default | `app/.../ask/AssistantSettings.kt`, `core/data/.../settings/AppSettings.kt` | `AssistantSettingsTest`, `SettingsScreenTest` | Done; state and switch ran on a [phone](#on-a-phone), where the model was already present, so no download has run |
| X15 | Threat map of targeted countries, with replay | `core/domain/.../map`, `feature/insights/.../map`, `RadarHome.kt` | `CountryHeatTest`, `ReplayTest`, `WorldAtlasTest`, `CommandSearchTest`, `ThreatMapScreenTest`, `ThreatMapMotionTest`, `CommandBarTest` | Done; map and country card seen on a [phone](#on-a-phone), the replay not watched to its end there |
| X16 | Typed words become a feed query, new stories a counted brief, by plain code | `core/domain/.../ask/Rules.kt` | `UnderstandByRulesTest`, `BriefByRulesTest` | Done; typed words ran on a [phone](#on-a-phone) |
| X17 | The model on the phone proposes, and each proposal is checked | `core/domain/.../ask/OnDeviceAsk.kt`, `Grounding.kt`, `core/data/.../ask/MlKitPhoneModel.kt` | `OnDeviceAskTest` | Done; ran on one [phone](#on-a-phone), where it picked wrong groups, so it can no longer add one |
| X18 | App functions for an assistant, off by default | `app/.../assistant/AppFunctionsBase.kt`, `core/data/.../assistant/AssistantFunctions.kt` | `AssistantFunctionsTest`, `ManifestPolicyTest` | Partial; two of four answered `adb` on a [phone](#on-a-phone), and no assistant has been seen calling them |
| X19 | What the new libraries add and send is written down | [SECURITY.md](../SECURITY.md#the-model-on-the-phone-and-functions-for-an-assistant), `PermissionCatalog.kt` | `ManifestPolicyTest`, `PermissionRowsTest` | Done; what is sent is from Google's pages, not measured |
| X20 | Attack lab: try to break the app from inside it | `feature/debug/.../lab/AttackLab.kt`, `Attack.kt` | `AttackLabTest`, `LabViewModelTest`, `TokenStormAttackTest`, `ForgedAlertAttackTest`, `LeakStoryAttackTest`, `TapWarAttackTest`, `ServerFireAttackTest`, `AlertFloodAttackTest`, `TamperedSecretAttackTest`, `PoisonedStoryAttackTest`, `OrdersStoryAttackTest`, `NosyAssistantAttackTest`, `StoryExitsTest` | Done; fake builds only; all ten ran on a [phone](#on-a-phone), attack 9 with a stand-in model |
| Sub1 | Public repo with full history | repo | `git log` | Done |
| Sub2 | README, DECISIONS, API_NOTES, AI_USAGE | repo root | the files | Done |
| Sub3 | Debug APK on a GitHub release | [v1.0.0](https://github.com/darkpandawarrior/threatwatch-android/releases/tag/v1.0.0) | install it | Done |
| Sub4 | Recording of a push with the app not running | [the recording](../site/media/threatwatch-push-demo.mp4), 0:10 to 1:05 | watch it: recorded on an API 37 emulator with the fake debug build of `2170225`; that part is uncut, and waits in the other scenes are shortened | Done |

## On a phone

Galaxy S26 Ultra, Android 17, minified release APK of the fake flavor, 23 December 2026: build `8782e7f` from 20:12 to
20:16 IST, `aec0c7f` from 18:29 to
18:38 and 19:03 to 19:05 IST, `be6c535` from 17:21 to 17:26, `30b2518` from 12:11 to 12:16, and `6892dd3` about 02:20 to 02:30. The scripts
are not in the repository.

| What ran | Result | Build |
|---|---|---|
| "hospital" typed in the Ask sheet, nothing pressed | "2 stories" and both titles came up, and "hospital network" narrowed them to one | `8782e7f` |
| "attacks on banks by russian spies" again | no group was named. The model chose Finance, and the United States, which nobody typed; the note asked to check | `8782e7f` |
| The bin on a watch | the dialog asked, and Keep left the watch as it was; Delete was not pressed | `8782e7f` |
| Four pushes through FCM HTTP v1: a data and a notification message, each with the app in front and in the background | each shown within 3.0 s including sending; a tap opened the right 3 stories each time. The first try at tapping the background data message failed, because the script did not find the alert in the panel; it was sent again and opened | `8782e7f` |
| The crash log after this run | no entry for the app | `8782e7f` |
| Five cold starts; 12 scroll cycles on Now ([figures](PERFORMANCE.md#on-a-real-phone)) | 125 to 151 ms, 287 ms the first time; 2.27% janky | `aec0c7f` |
| Attack everything, in Lab | held 8, got through 2: Share of AMBER+STRICT, by choice, and the story that gives orders. 317 shots bounced, 4 got over | `aec0c7f` |
| The headline on Now, with the phone's own model (`nano-v4-fast`, already on the phone) | two sentences, marked as written by the model, one more left out by the check | `aec0c7f` |
| "attacks on banks by russian spies" in the Ask bar | the model added groups nobody typed: APT29 and Sandworm, then FIN7 and BlackCat. A later commit stops that, as the row for `8782e7f` shows | `be6c535`, `aec0c7f` |
| "ransomware on hospitals in India this week" | read by plain rules, one story | both |
| One data push with no app process (ended with `am kill`, not force stopped) | shown within 2.9 s including sending, 3 story titles 6 s later, with Pause watch and Remind me in 1 hour | `aec0c7f` |
| A second push with no process (ended with `am stop-app`), then a tap on the alert, again with no process | shown within 2.4 s; the app opened on the right 3 stories | `aec0c7f` |
| Dragging the dial | the middle named a story and its time, the list moved to it on release, and the hand went back to now | `aec0c7f` |
| Export on a watch | the sheet counted 40 stories, 10 of them TLP:AMBER, and said the list was partly loaded; no file was saved | `aec0c7f` |
| The chart on a watch with 163 matches | every bar but today's was empty, because it read 50 matches. A later commit reads 200 | `aec0c7f` |
| App functions called with `adb`: titles and next alert of a watch | answered with the switch on, refused with it off and for an unknown watch; pausing was not called | `be6c535` |
| Threat map, seven days | 15 countries lit, the United States card opened; the replay was not watched to its end | `be6c535` |
| The crash log after both runs | no entry for the app | both |
| Cold start, one reading; 30 scroll cycles, 5,700 frames ([figures](PERFORMANCE.md#on-a-real-phone)) | 259 ms; 0 freezes, 1.89% janky | `30b2518` |
| Frames in 10 s: moving, then after a minute untouched | 302, then 49 | `30b2518` |
| One data push through FCM HTTP v1 with no app process (ended with `am stop-app`, so not force stopped) | shown within 2.2 s including sending, 3 story titles 6 s later, with the Pause action. Its lock screen version says only "New threat alert, Unlock to read it" | `30b2518` |
| Tap on that alert, again with no process | the alert screen opened with the right 3 stories | `30b2518` |
| Phone on its side | rail and list shown | `30b2518` |
| Lab tab (called Debug then): Sign out, then Sign in | the feed header said SIGNED OUT with no stories, then LIVE with 166 stories | `30b2518` |
| The crash log after this run | no entry for the app | `30b2518` |
| Listen with the Samsung speech engine, volume at 0 | moved from "Sentence 1 of 5" to "2 of 5"; the voice was not listened to | `6892dd3` |

Not done on a phone: saving an export, tapping Remind me in 1 hour, the widget, offline use, app lock, the tile, pressing Delete in the dialog,
TalkBack and the debug controls of the release build other than Sign out and Sign in. No notification message was sent
to `30b2518`.

## On an emulator

Emulator, Android 17 (API 37, `google_apis`), fake flavor. These are scripted checks against the running app. The
scripts are not in the repository. None of this is a phone result; the phone results are [above](#on-a-phone), in
[PERFORMANCE.md](PERFORMANCE.md) and in [API_NOTES.md](../API_NOTES.md#push-payloads).

| What ran | Result | Build and date |
|---|---|---|
| A story opened, then its database row read from outside the app: sealed text, with no title or field name in it. After a forced stop, with the server set to offline, the same story opened and one never opened showed the offline message | passed | `2170225`, 24 December 2026 |
| Widget: three CLEAR or GREEN headlines with ages, each row opening its story (the first from a cold start), none under app lock or after sign-out, back after sign-in | passed | `6892dd3`, 23 December 2026 |
| Airplane mode with the app open, after a cold start and after process death: header says SAVED and the time, LIVE on return; with app data cleared, SAVED | passed | `6892dd3`, 23 December |
| Data push through FCM to a closed app, tap opens the 3 stories | passed | `6892dd3`, 23 December |
| Pause from the notification, app lock with a PIN, Share sheet, injected push after sign-out | passed | `6892dd3`, 23 December |
| Debug screens: help, request log, cURL, share, clear, motion and sketches | passed | `6892dd3`, 23 December |
| Unlabelled controls on feed, radar, subscriptions, story and settings | none found | `6892dd3`, 23 December |
| Sideways and 200% text: section names whole, list header stacked in the narrow pane | checked by eye | `6892dd3`, 23 December |
| Cold start, frames, scrolling, 10,000 stories, stress run ([figures](PERFORMANCE.md#on-an-emulator)) | passed | `505c1f8`, night of 22 to 23 December |
| Push states through FCM and injected ([table](../API_NOTES.md#push-payloads)) | passed | `505c1f8`, same night |
| Quick Settings tile, permission banner after Back twice, debug backend and push tools, forced crash in a debug build | passed | `505c1f8`, same night |
| Debug menu in the minified release: latency, each failure mode, expire token, scenarios, publish, data size, stress run, sign out and in, copies, seeded and expired push, composer, screen protection, diagnostics, non-fatal, forced crash, request details, cURL, share, motion and sketch pages | every control operated, except Offline as the failure mode for the next request only | `3dcbc35`, 23 December |
| Sign-out with stories cached, then sign-in | no old rows on screen; the feed filled within about 1.5 s of signing in | `3dcbc35`, 23 December |
| Notification tapped with no process (ended with `am kill`), from one local push and one injected FCM broadcast, so not a real FCM delivery | the alert opened with the right 3 stories | `3dcbc35`, 23 December |
| Search, the token notice in both orientations, and the pull spinner with server errors and offline | behaved | `3dcbc35`, 23 December |
| The log of that release run | one crash, the forced one; no ANR | `3dcbc35`, 23 December |

On the offline rows: the fake server is on loopback, which airplane mode does not cut, so a story on screen proves
nothing about storage. The proof is the header's time, which after a restart still names a minute from before it.
Offline with nothing saved, against a real server, rests on unit tests only.

Seen and not changed:

- Sideways at 200% text the list shows little until it is scrolled and the header collapses.
- At 200% "Subscriptions" (the tab is now called Watches) was drawn much smaller than the other section names, to keep it on one line.

Still unproven:

- Listen by ear: the emulator image has no speech engine, and the phone run was at volume 0.
- TalkBack: not run.
- The debug controls of the release build on a phone, other than Sign out and Sign in.
- Offline as the failure mode for the next request only, in the release build.
- On a phone: saving an export, tapping Remind me in 1 hour, the widget, offline use, app lock, the tile, and a
  notification message to a closed app on a build later than `9f4880f`.
- An expired window arriving by push: the script for it cannot fail.

## An R8 crash report with readable names

The fake release is minified and has the "Force crash" button, so no code needs changing.

1. Build, upload the mapping file and install (uninstall an earlier debug install first if adb refuses):

   ```
   ./gradlew :app:installFakeRelease -Pthreatwatch.uploadMapping=true
   ```

2. Open the app, then Lab, Tools, "Force crash", "Crash". Open the app again so the report is sent.
3. In the Firebase console, project `threatwatch-sp26`, open Crashlytics. The issue is a `DebugCrashException`,
   "Intentional test crash from the Lab tab". With the mapping applied the stack names `DebugViewModel` and
   `crashNow`. It can take a few minutes to appear.

Without the console, the same mapping is at `app/build/outputs/mapping/fakeRelease/mapping.txt`; R8's `retrace` tool
applies it to a trace copied from `adb logcat`. The exception classes keep their names even without the mapping
(`app/proguard-rules.pro`), because R8 can merge small classes and a mapping cannot undo that.

This was done on 23 December 2026 with build `30b2518` on an emulator, with one change to step 1: the APK was built with
`:app:assembleFakeRelease` and the same property, then installed with `adb`, not `installFakeRelease`. The crash forced
at 03:08:03 UTC is in the console with readable frames: `DebugCrashException`, `DebugViewModel.crashNow` at
`DebugViewModel.kt` line 180. The two reports of the earlier release check (`3dcbc35`, 02:34:42 and 02:35:38 UTC)
arrived too.

The console also lists three groups titled "SourceFile" with short names: they come from test builds made without the
mapping upload, while the published release uploads its mapping (`.github/workflows/release.yml`).

## Running the fake backend demos

The controls sit behind an interface, `BackendControls`. In a fake build, debug or release, they are under Lab,
Tools. "Applies to" picks "Next request" (fires once, then resets) or "Every request" (stays on until you change it).

| Demo | Setting | What you should see |
|---|---|---|
| Latency | set latency to 2000 ms or more | skeleton loaders on the feed, the pause switch shows its syncing state |
| 401 and refresh | "Expire token now", or failure mode 401, Next request | a 401, the refresh runs (about 1 s), the retry succeeds, and the user sees nothing. Failure mode 401 needs a token that is still good (it lasts 120 s): otherwise the forced 401 lands on the retry, that call fails and the next one recovers |
| 500 | failure mode 500, Next request | an error state with a retry button; retry succeeds because the failure has reset |
| Timeout | failure mode Timeout | the read timeout is 10 s, then an error with retry |
| Offline | failure mode Offline | the fake closes the connection mid response; the feed shows the saved stories under an "Offline: showing stories from <time>" banner, with the date if the copy is not from today |
| New story | "Publish a new story now" | the feed checks at once and the story slides in, or a button says one is waiting |
| Pause failure | failure mode 500, Every request, then toggle pause | the switch flips, then shakes and goes back |
