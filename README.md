# ThreatWatch

An Android app for security analysts. It shows a paged, searchable feed of cyber threat news, lets you save filters as
subscriptions that send a push on a schedule you choose, and opens exactly the stories behind a notification when you
tap it. It is built with Jetpack Compose and Material 3, runs against an in process fake backend by default, and can
point at a real backend by switching a build variant.

## Screenshots

Short recordings of each flow are in [docs/MANUAL.md](docs/MANUAL.md) (`docs/images/`). The design rules and where each
pencil character appears are in [DESIGN.md](DESIGN.md).

## What it does

- **Feed.** Paged, searchable, filterable by category, cached in Room so it works offline. The masthead is a small pencil
  stage: a guard walks the width with a lantern, stops to look through a spyglass, and startles and points at the list
  when new stories arrive or you pull to refresh. Under reduced motion it holds one pose.
- **Subscriptions.** Save filters, pick a schedule, pause, edit, delete with undo. Each one can send a push.
- **Alerts.** A push opens exactly the stories behind it (ids are checked as canonical UUIDs before anything opens).
- **Launcher shortcuts.** Long press the icon: Search threats, New subscription, Manage alerts. They open the same
  screens as the in-app buttons.
- **Home-screen widget.** "Latest threats" lists the three newest saved stories; a tap opens the story. It refreshes
  hourly in the background.
- **Tablets and unfolded foldables.** From 840dp wide the feed and the story sit side by side.
- **Also:** themed (monochrome) launcher icon, predictive back, per-app language declaration (English only), a baseline
  profile and a startup benchmark in `:baselineprofile` (see [docs/PERFORMANCE.md](docs/PERFORMANCE.md)).

## Build and run

Requirements: the latest stable Android Studio, or JDK 17 on the command line, and the Android SDK with platform 37.
`minSdk` is 26 and `targetSdk` is 37.

```
./gradlew assembleDebug            # builds both flavors
./gradlew installFakeDebug         # installs the fake backend build on a connected device or emulator
```

`google-services.json` is committed on purpose so a plain `assembleDebug` works. It is client configuration, not a secret.

## Flavors: fake and live

| Flavor | Backend | Use |
|---|---|---|
| `fake` | an in process `MockWebServer` seeded with 80 stories, subscriptions and one push window | demos, tests, review |
| `live` | a real host over HTTPS | pointing at the real API |

The fake module is linked into the `fake` flavor only; the `live` APK contains none of it. Check with
`./gradlew :app:dependencies`.

Point `live` at a real backend with Gradle properties, with no code change:

```
./gradlew :app:assembleLiveDebug \
  -Pthreatwatch.liveBaseUrl=https://your.host/api/v1/ \
  -Pthreatwatch.liveToken=<dev access token> \
  -Pthreatwatch.livePins=sha256/PRIMARY=,sha256/BACKUP=
```

`livePins` is optional and needs at least two pins. See [SECURITY.md](SECURITY.md) for how pinning works and why it is off
by default.

## Seeded push window

The fake backend always contains this subscription and push window, so a real push can open real data:

| Field | Value |
|---|---|
| `subscription_id` | `8127922c-a1f5-47c1-ac3e-9886058a9dce` |
| `window_id` | `0d6b5c0e-9d57-4c8a-bd5a-6f3a7a3f2b10` |

The window ends 3 hours before the app starts and holds three hand written stories.

### Send a test push

The seeded window exists only in the **fake** flavor, so use a `fake` build. Its ids (also in `FakeSeed`):

| Key | Value |
|---|---|
| `subscription_id` | `8127922c-a1f5-47c1-ac3e-9886058a9dce` |
| `window_id` | `0d6b5c0e-9d57-4c8a-bd5a-6f3a7a3f2b10` |
| `matched_count` | `3` (a string: FCM data values are all strings) |

Three ways, easiest first. Android 13 and up asks for the notification permission on first use; accept it, or use the
banner on the Subscriptions tab.

1. **Debug screen, no network.** Debug tab, Tools, "Fire seeded push locally". It builds the same data payload and posts
   the same notification a real FCM message would (same parser, same notifier). To test the killed case, swipe the app
   from recents first, then tap the notification.
2. **adb, no Firebase.** The tap target is a plain link, so the routing is testable on its own:

   ```
   adb shell am start -a android.intent.action.VIEW \
     -d threatwatch://alerts/8127922c-a1f5-47c1-ac3e-9886058a9dce/0d6b5c0e-9d57-4c8a-bd5a-6f3a7a3f2b10
   adb shell am start -n io.github.darkpandawarrior.threatwatch/.MainActivity \
     --es subscription_id 8127922c-a1f5-47c1-ac3e-9886058a9dce --es window_id 0d6b5c0e-9d57-4c8a-bd5a-6f3a7a3f2b10
   ```

   The first is what our own notification carries; the second is what the system tray puts in the launcher intent for a
   notification message in the background or killed. Both must open the alerts screen with 3 new stories.
3. **Firebase console, real push.** Needs your own `app/google-services.json` (the committed one is a placeholder).
   Messaging, new campaign, Notification, "Send test message", paste the token copied from Debug, Tools (the copy button
   marks it sensitive). Under additional options add the three custom data keys above. The console sends a
   *notification* message: with the app in the background or killed the system shows it and the tap arrives as launcher
   extras; in the foreground the app builds the notification itself. "Killed" means swiped from recents, **not** Force
   stop: a force-stopped app receives nothing until it is opened once.

Crashlytics proof (also needs the real `google-services.json`): Debug, Tools, "Force crash" (confirm), relaunch the app,
then look in the Firebase console, Crashlytics. The issue carries `backend`, `screen`, `last_http_status` and, on a
subscription screen, `subscription_id`; the user id is the install id shown on the same card. "Record test non-fatal"
sends a non-fatal without ending the process.

Firebase project id: TODO (the committed `google-services.json` is a placeholder; a real push and the Crashlytics console
need your own)

Screen recording (push while the app is not running): TODO

## Tests

```
./gradlew testDebugUnitTest :app:testFakeDebugUnitTest :core:model:test :core:domain:test
```

CI (`.github/workflows/ci.yml`) runs `assembleDebug` and these tests on every push and pull request. Compose UI tests
and screenshot tests (Robolectric and Roborazzi) run with the module tests; `./gradlew verifyRoborazziDebug` checks the
screenshots against the committed baselines and `recordRoborazziDebug` re-records them. A map of requirement to test is
in [docs/REVIEWER_GUIDE.md](docs/REVIEWER_GUIDE.md).

## Modules

`:app`, `:core:{model, domain, network, network-fake, data, database, security, designsystem, testing, uitest}`,
`:feature:{feed, story, subscriptions, alerts, debug}` and `:baselineprofile`. The diagram and the reasons are in
[docs/ARCHITECTURE.md](docs/ARCHITECTURE.md).

## Documents

| File | What it is |
|---|---|
| [DECISIONS.md](DECISIONS.md) | each significant decision, the options and the reason |
| [API_NOTES.md](API_NOTES.md) | gaps in the API doc and how the app handles each |
| [AI_USAGE.md](AI_USAGE.md) | how I used AI tools and where I corrected them |
| [SECURITY.md](SECURITY.md) | threat model and controls |
| [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md) | module graph, layers, sequence diagrams |
| [docs/REVIEWER_GUIDE.md](docs/REVIEWER_GUIDE.md) | ten minute tour, requirement to file and test |
| [docs/MANUAL.md](docs/MANUAL.md) | user guide per flow |
| [docs/PERFORMANCE.md](docs/PERFORMANCE.md) | how to generate the baseline profile and run the benchmark, with the numbers I got |
| [DESIGN.md](DESIGN.md) | design rules, the pencil characters, the feed masthead choreography |
| [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md) | adapted code and libraries, with licences |

## Status

The feed, story, subscriptions, push, alerts, debug console, onboarding, settings, Crashlytics reporter and the R8 release
build are on main and were launched on an emulator against the fake backend. Real FCM delivery and the Crashlytics
console need your own `google-services.json` and are not proven here. What is still open is listed under "What I did not
verify" in [AI_USAGE.md](AI_USAGE.md).

## Licence

GPL-3.0, see [LICENSE](LICENSE). Third party code and libraries are listed in [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md).
