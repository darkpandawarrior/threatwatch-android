# ThreatWatch

<picture>
  <source media="(prefers-color-scheme: dark)" srcset="docs/images/banner-dark.svg">
  <img alt="ThreatWatch: a shield with a guard in it" src="docs/images/banner-light.svg">
</picture>

An Android app for security analysts. It shows a feed of cyber threat news, lets you save filters as subscriptions that
send a push on a schedule, and opens the stories behind a notification when you tap it. Kotlin, Jetpack Compose and
Material 3. It runs against a fake backend inside the app by default; another build variant points it at a real one.

## What it does

- **Feed.** Paged, searchable and filterable. A 24 hour watch dial shows the last day's stories at their hour and the
  time to the next alert, with a drawn guard on its rim. While the app is on screen it asks for new stories every
  60 seconds and says when it last got an answer. The plain feed is saved on the phone, so it opens offline.
- **Story.** The takeaway first, then every name involved. A name opens the stories about it. Watch turns a name into a
  subscription. Share and Listen follow the story's TLP marking.
- **Subscriptions.** Save filters, pick a schedule, pause, edit, delete with undo. A scheduled row counts down to its
  next alert. The editor estimates what a draft would have sent.
- **Alerts.** Tapping a push opens the stories behind it. The notification lists up to five story titles and has a
  Pause button.
- **Radar.** Names that are new or up against the window before, the most reported names, and what no subscription
  watches. The phone computes it from the stories in the window.
- **Around the app.** Optional app lock, a Quick Settings tile, a home screen widget that shows only CLEAR and GREEN
  stories, three launcher shortcuts, a navigation rail when the phone is on its side, a two pane layout from 840dp.

[docs/MANUAL.md](docs/MANUAL.md) explains each screen. [DESIGN.md](DESIGN.md) holds the design rules.

## Build and run

JDK 17 (or a current Android Studio) and the Android SDK with platform 37. `minSdk` is 26, `targetSdk` is 37.

```
./gradlew assembleDebug      # both flavors
./gradlew installFakeDebug   # fake backend, on a connected device or emulator
```

`google-services.json` is committed so a plain build works. It is client configuration, not a secret
([SECURITY.md](SECURITY.md)).

A prebuilt debug APK and a screen recording will be available after publication, on the
[v1.0.0 release](https://github.com/darkpandawarrior/threatwatch-android/releases/tag/v1.0.0).

The release build is minified with R8 and signed with the debug key, so it installs without any signing setup. It is
not a store build. The fake release has the same Debug tab as the debug build. The live release leaves it out.

## Fake and live flavors

| Flavor | Backend | Run it |
|---|---|---|
| `fake` (default) | a `MockWebServer` in the app, seeded with 80 stories, subscriptions and one push window | `./gradlew :app:installFakeDebug` |
| `live` | a real host over HTTPS | see below |

```
./gradlew :app:installLiveDebug \
  -Pthreatwatch.liveBaseUrl=https://your.host/api/v1/ \
  -Pthreatwatch.liveToken=<dev access token> \
  -Pthreatwatch.livePins=sha256/PRIMARY=,sha256/BACKUP=
```

`livePins` is optional; if set, give two pins ([SECURITY.md](SECURITY.md)). Without `liveBaseUrl` the app calls a
placeholder host. The `live` APK does not include the fake backend module. Nothing here has been run against a real
backend. A live build cannot get a new access token: once the one it was built with expires, build it again.

The fake keeps subscriptions in memory, so one you create is gone when the process ends. From the first time the feed
is read it publishes one new story about every 45 seconds, from a set of 56 that starts again after the last one. It
records when each went out, so it goes on from the same place after a restart. It does not send pushes on a schedule.

## Send a test push

Use a `fake` build, because the seeded window exists only there.

| Data key | Value |
|---|---|
| `subscription_id` | `8127922c-a1f5-47c1-ac3e-9886058a9dce` |
| `window_id` | `0d6b5c0e-9d57-4c8a-bd5a-6f3a7a3f2b10` |
| `matched_count` | `3` (a string, because FCM data values are strings) |

Allow notifications first. The intro asks, and a banner on the Subscriptions tab asks again.

**1. From the app.** Debug tab, Tools, "Fire seeded push locally". It runs the same parser and notifier as a real data
message. To try the closed case, swipe the app from Recents, then tap the notification.

**2. With adb.** This tests tap routing alone. Each command opens the alert screen with 3 stories.

```
# the link our own notification carries
adb shell am start -a android.intent.action.VIEW \
  -d threatwatch://alerts/8127922c-a1f5-47c1-ac3e-9886058a9dce/0d6b5c0e-9d57-4c8a-bd5a-6f3a7a3f2b10
# the launcher extras the system sends for a notification message
adb shell am start -n io.github.darkpandawarrior.threatwatch/.MainActivity \
  --es subscription_id 8127922c-a1f5-47c1-ac3e-9886058a9dce --es window_id 0d6b5c0e-9d57-4c8a-bd5a-6f3a7a3f2b10
```

**3. Through FCM.** The project is `threatwatch-sp26` and the reviewer account has the Editor role. Copy the token from
Debug, Tools, press Home, run `adb shell am kill io.github.darkpandawarrior.threatwatch`, then:

```
curl -X POST https://fcm.googleapis.com/v1/projects/threatwatch-sp26/messages:send \
  -H "Authorization: Bearer $(gcloud auth print-access-token)" \
  -H "x-goog-user-project: threatwatch-sp26" \
  -H "Content-Type: application/json" \
  -d '{"message":{"token":"<FCM token>","android":{"priority":"high"},"data":{
        "title":"Incident alert","body":"Ransomware group claims breach of regional hospital network and 2 more",
        "subscription_id":"8127922c-a1f5-47c1-ac3e-9886058a9dce",
        "window_id":"0d6b5c0e-9d57-4c8a-bd5a-6f3a7a3f2b10","matched_count":"3"}}}'
```

A force stopped app receives nothing until it is opened again. [API_NOTES.md](API_NOTES.md#push-payloads) lists which
push cases were tried on a real phone: messages to a closed app (a data message on build `6892dd3`, a notification
message on `9f4880f` only). None was sent there with the app in the foreground or background.

## Check Crashlytics

In a fake build or a live debug build: Debug, Tools, "Record test non-fatal", or "Force crash" and open the app again. Reports carry
`backend`, `screen`, `last_http_status` and, on subscription screens, `subscription_id`. The user id is the install id
shown on the same card.

To see an R8 crash report with readable names, follow
[the steps in the reviewer guide](docs/REVIEWER_GUIDE.md#an-r8-crash-report-with-readable-names).

## Permissions

The app's own manifest asks for internet and notifications. Libraries add the rest (biometrics for the app lock,
network state, wake lock, run after restart, foreground service, push receipt, install referrer). The three advertising
permissions that come with Firebase Analytics are removed. Settings, "Privacy and permissions" lists each one with its
reason, and a test keeps that list equal to the release manifest.

## Tests

```
./gradlew testDebugUnitTest :app:testFakeDebugUnitTest :core:model:test :core:domain:test :core:testing:test
```

CI (`.github/workflows/ci.yml`) runs `assembleDebug`, these tests, `:app:lintFakeDebug` and the R8 build
`:app:assembleFakeRelease`. It does not compare screenshots; `./gradlew verifyRoborazziDebug` does that locally.

## Scale proofs

```
./gradlew scaleTest                    # every proof
./gradlew scaleTest -Pscale.seed=1234  # the same proofs from another seed
```

They are the test classes named `*ScaleTest`, and no other test task runs them. They cover token refresh, pause, search,
paging through 10,000 stories, 500 subscriptions, cadence against the fake server, push, the live check and a random walk
over the whole app. Those that draw a seed print it with what they measured; a walk's seed fixes its choices, not its
timing. CI does not run them. In a fake build, Debug, Tools has "Data size" and "Stress run" to try
large data and a random walk on a device.
Results and limits are in [docs/PERFORMANCE.md](docs/PERFORMANCE.md#scale-proofs).

## Modules

`:app`, `:core:{model, domain, network, network-fake, data, database, security, designsystem, testing, uitest}`,
`:feature:{feed, story, subscriptions, alerts, insights, debug}` and `:baselineprofile`. `insights` is the radar. The
graph is in [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md).

## Documents

| File | What it is |
|---|---|
| [DECISIONS.md](DECISIONS.md) | each significant decision, the option rejected and why |
| [API_NOTES.md](API_NOTES.md) | gaps in the API description, and push behaviour |
| [AI_USAGE.md](AI_USAGE.md) | how AI tools were used and what they got wrong |
| [SECURITY.md](SECURITY.md) | threat model, controls, analytics |
| [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md) | module graph, layers, sequences |
| [docs/REVIEWER_GUIDE.md](docs/REVIEWER_GUIDE.md) | ten minute tour, requirement to file and test |
| [docs/MANUAL.md](docs/MANUAL.md) | each screen |
| [docs/PERFORMANCE.md](docs/PERFORMANCE.md) | measured numbers and the baseline profile |
| [DESIGN.md](DESIGN.md) | design rules, motion, the drawn guard |
| [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md) | adapted code and libraries, with licences |

## Licence

GPL-3.0, see [LICENSE](LICENSE). Third party code is listed in [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md).

Additional permission under GNU GPL version 3 section 7: if you modify this program, or any covered work, by linking or
combining it with the Google Play services and Firebase libraries (or a modified version of them), which are under
Google's own terms, the licensor of this program grants you additional permission to convey the resulting work.
