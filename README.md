# ThreatWatch

An Android app for security analysts. It shows a paged, searchable feed of cyber threat news, lets you save filters as
subscriptions that send a push on a schedule you choose, and opens exactly the stories behind a notification when you
tap it. It is built with Jetpack Compose and Material 3, runs against an in process fake backend by default, and can
point at a real backend by switching a build variant.

## Screenshots

TODO: add screenshots under `docs/images/` (feed, story, subscriptions, editor, detail, alerts, debug).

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

Firebase console, Messaging, new notification. Fill in a title and body, choose the Android app, and under additional
options add these custom data keys:

| Key | Value |
|---|---|
| `subscription_id` | `8127922c-a1f5-47c1-ac3e-9886058a9dce` |
| `window_id` | `0d6b5c0e-9d57-4c8a-bd5a-6f3a7a3f2b10` |
| `matched_count` | `3` |

Send it to the device's FCM token (copy it from the debug screen). Tapping it opens the stories behind the window,
whether the app is in the foreground, the background or killed. This flow lands with the push lane.

Without the console: the debug screen will have a button that posts the same notification locally (lands with the push
lane).

Firebase project id: TODO

Screen recording (push while the app is not running): TODO

## Tests

```
./gradlew testDebugUnitTest :app:testFakeDebugUnitTest :core:model:test :core:domain:test
```

CI (`.github/workflows/ci.yml`) runs `assembleDebug` and these tests on every push and pull request. Compose UI tests and
screenshot tests are TODO. A map of requirement to test is in [docs/REVIEWER_GUIDE.md](docs/REVIEWER_GUIDE.md).

## Modules

`:app`, `:core:{model, domain, network, network-fake, data, database, security, designsystem, testing}` and
`:feature:{feed, story, subscriptions, alerts, debug}`. The diagram and the reasons are in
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
| [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md) | adapted code and libraries, with licences |

## Status

Not everything is built. The push flow (FCM service, notification channels, permission, alerts screen), the debug screen,
Crashlytics reporting, onboarding, Compose UI tests and a launched R8 release build are marked TODO or "lands with the
push lane" in the documents above.

## Licence

GPL-3.0, see [LICENSE](LICENSE). Third party code and libraries are listed in [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md).
