# ThreatWatch

<picture>
  <source media="(prefers-color-scheme: dark)" srcset="docs/images/banner-dark.svg">
  <img alt="ThreatWatch: a shield with a guard in it" src="docs/images/banner-light.svg">
</picture>

An Android app for security analysts. It shows a paged, searchable feed of cyber threat news, lets you save filters as
subscriptions that send a push on a schedule you choose, and opens exactly the stories behind a notification when you
tap it. It is built with Jetpack Compose and Material 3, runs against an in process fake backend by default, and can
point at a real backend by switching a build variant.

## What it does

- **Feed.** Paged, searchable and filterable by category. The plain feed is cached in Room, so it works offline; search
  and filters need the server. A guard drawn in pencil style patrols the masthead and reacts to new stories and to pull
  to refresh. With system animations off he holds one pose.
- **Story.** The takeaway first, then every name involved. A name opens the stories about it, and Watch on that list
  turns it into a subscription. Share and Listen follow the story's TLP marking.
- **Subscriptions.** Save filters, pick a schedule, pause, edit, delete with undo. The editor estimates what a draft
  would have sent, and asks before dropping unsaved changes.
- **Alerts.** Tapping a push opens the stories behind it, under the subscription's name, with the time range, the reading
  time and a link to the subscription. Both ids must be canonical UUIDs before anything opens.
- **Radar.** Names that are new or up against the window before, the most reported ones, and what no subscription
  watches.
- **Launcher shortcuts.** Long press the icon for Search threats, New subscription or Manage alerts.
- **Home-screen widget.** "Latest threats" lists the three newest saved stories and refreshes about once an hour.
- **Tablets and unfolded foldables.** From 840dp wide the feed and the story sit side by side.
- A themed (monochrome) launcher icon, predictive back, a per-app language declaration (English only), and a baseline
  profile with a startup benchmark in `:baselineprofile` ([docs/PERFORMANCE.md](docs/PERFORMANCE.md)).

Short recordings of most flows are in [docs/MANUAL.md](docs/MANUAL.md). Design rules and the pencil characters are in
[DESIGN.md](DESIGN.md).

## Build and run

You need JDK 17 (or a current Android Studio) and the Android SDK with platform 37. `minSdk` is 26, `targetSdk` is 37.

The [v1.0.0 release](https://github.com/darkpandawarrior/threatwatch-android/releases/tag/v1.0.0) has a debug APK ready to install. To build it yourself:

```
./gradlew assembleDebug      # both flavors
./gradlew installFakeDebug   # fake backend build, on a connected device or emulator
```

`google-services.json` is committed so a plain `assembleDebug` works. It is client configuration, not a secret
([SECURITY.md](SECURITY.md)).

## Switch backend

The backend is chosen by build variant, with no code change.

| Flavor | Backend | Use it for |
|---|---|---|
| `fake` (default) | in-process `MockWebServer` seeded with 80 stories, subscriptions and one push window | demos, tests, review |
| `live` | a real host over HTTPS | pointing at the real API |

```
./gradlew :app:installLiveDebug \
  -Pthreatwatch.liveBaseUrl=https://your.host/api/v1/ \
  -Pthreatwatch.liveToken=<dev access token> \
  -Pthreatwatch.livePins=sha256/PRIMARY=,sha256/BACKUP=
```

`livePins` is optional. If you set it, give at least two pins. [SECURITY.md](SECURITY.md) explains pinning and why it is
off by default. Only the `fake` flavor depends on the fake backend module; `./gradlew :app:dependencies` shows this.

The fake keeps its data in the app process. A subscription you create is gone when the process ends, so a screen restored
onto it says it is no longer available.

## Send a test push

Use a `fake` build, because the seeded window exists only there. The window ends 3 hours before the fake backend starts
and holds three hand-written stories.

| Data key | Value |
|---|---|
| `subscription_id` | `8127922c-a1f5-47c1-ac3e-9886058a9dce` |
| `window_id` | `0d6b5c0e-9d57-4c8a-bd5a-6f3a7a3f2b10` |
| `matched_count` | `3` (a string, since FCM data values are strings) |

Allow notifications first (Android 13 and later asks on the third intro page, and a banner on the Subscriptions tab asks
again if needed).

**1. From the app, no network.** Open the Debug tab, Tools, "Fire seeded push locally". It runs the same parser and
notifier as a real data message. To try the killed case, swipe the app from recents, then tap the notification.

**2. With adb, no Firebase.** This tests the tap routing alone. Both commands should open the alerts screen with 3 stories.

```
# the link our own notification carries
adb shell am start -a android.intent.action.VIEW \
  -d threatwatch://alerts/8127922c-a1f5-47c1-ac3e-9886058a9dce/0d6b5c0e-9d57-4c8a-bd5a-6f3a7a3f2b10
# the launcher extras the system tray sends for a notification message
adb shell am start -n io.github.darkpandawarrior.threatwatch/.MainActivity \
  --es subscription_id 8127922c-a1f5-47c1-ac3e-9886058a9dce --es window_id 0d6b5c0e-9d57-4c8a-bd5a-6f3a7a3f2b10
```

**3. A real FCM data message.** The Firebase project id is `threatwatch-sp26` and the reviewer account has the Editor
role. Copy the token from Debug, Tools, press Home, kill the process with
`adb shell am kill io.github.darkpandawarrior.threatwatch`, then call the FCM HTTP v1 API:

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

I checked a real data message sent through this API to an API 37 emulator with the app process killed: the notification
posted and the tap opened the 3 seeded stories. I have not tried a push on a physical phone.

The Firebase console form (Messaging, new campaign, "Send test message", with the three keys as custom data) should also
work, but I have not sent one from it. It sends a notification message: in the background the system shows it and the tap
arrives as launcher extras; in the foreground the app builds the notification itself. A force-stopped app receives
nothing until you open it again, so swipe it from recents instead.

[Screen recording](https://github.com/darkpandawarrior/threatwatch-android/releases/download/v1.0.0/threatwatch-push-demo.mp4) (2:19): a short tour, then the app is swiped away, a
real push arrives, and tapping it opens the stories behind it. The recording and the v1.0.0 APK are older than the
filtered lists, Watch, the radar and the current alert header.

## Check Crashlytics

In Debug, Tools, tap "Record test non-fatal", or "Force crash" and relaunch. Then open Crashlytics in the Firebase
console. Reports carry `backend`, `screen`, `last_http_status` and, on subscription screens, `subscription_id`; the user
id is the install id shown on the same card. Both a non-fatal and a fatal have arrived, including from an R8 build
with its mapping file uploaded. Upload is off unless you build release with `-Pthreatwatch.uploadMapping=true`.

## Tests

```
./gradlew testDebugUnitTest :app:testFakeDebugUnitTest :core:model:test :core:domain:test :core:testing:test
```

CI (`.github/workflows/ci.yml`) runs `assembleDebug` and these tests on pull requests and on pushes to `main`. Compose UI
and screenshot tests (Robolectric, Roborazzi) run with the module tests. `./gradlew verifyRoborazziDebug` compares against
the committed screenshots and `recordRoborazziDebug` re-records them. I run that comparison locally; CI does not. [docs/REVIEWER_GUIDE.md](docs/REVIEWER_GUIDE.md)
maps each requirement to its files and tests.

## Scale proofs

```
./gradlew scaleTest                    # every proof, each under a minute
./gradlew scaleTest -Pscale.seed=1234  # the same proofs from another seed
```

They are the test classes named `*ScaleTest`, and no other test task runs them. They cover token refresh, pause, search,
paging through 10,000 stories, 500 subscriptions, cadence against the fake server, push, the live check and a random walk
over the whole app. Each prints its seed and what it measured. CI does not run them. In a debug build of the fake flavor,
Debug, Tools has "Data size" and "Stress run" to see the same without reading tests.

## Modules

`:app`, `:core:{model, domain, network, network-fake, data, database, security, designsystem, testing, uitest}`,
`:feature:{feed, story, subscriptions, alerts, insights, debug}` and `:baselineprofile`. The diagram and the reasons are in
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
| [docs/PERFORMANCE.md](docs/PERFORMANCE.md) | baseline profile, startup benchmark and the numbers I got |
| [DESIGN.md](DESIGN.md) | design rules, pencil characters, feed masthead animation |
| [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md) | adapted code and libraries, with licences |

## Status

The app runs on an emulator against the fake backend, and FCM and Crashlytics have been checked against the Firebase
project as described above. Checks I have not done are under
"What I did not verify" in [AI_USAGE.md](AI_USAGE.md). Unfinished items are marked TODO or Partial in
[docs/REVIEWER_GUIDE.md](docs/REVIEWER_GUIDE.md).

## Licence

GPL-3.0, see [LICENSE](LICENSE). Third party code and libraries are listed in [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md).
