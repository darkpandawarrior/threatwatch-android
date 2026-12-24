<picture>
  <source media="(prefers-color-scheme: dark)" srcset="docs/images/banner-dark.svg">
  <img alt="ThreatWatch: a shield with a guard in it" src="docs/images/banner-light.svg">
</picture>

# ThreatWatch

[![CI](https://github.com/darkpandawarrior/threatwatch-android/actions/workflows/ci.yml/badge.svg)](https://github.com/darkpandawarrior/threatwatch-android/actions/workflows/ci.yml)
[![Release](https://img.shields.io/github/v/release/darkpandawarrior/threatwatch-android?color=006874)](https://github.com/darkpandawarrior/threatwatch-android/releases/latest)
[![Licence: GPL-3.0](https://img.shields.io/badge/licence-GPL--3.0-blue)](LICENSE)
![minSdk 26](https://img.shields.io/badge/minSdk-26-3DDC84?logo=android&logoColor=white)
![Kotlin 2.5.0](https://img.shields.io/badge/Kotlin-2.5.0-7F52FF?logo=kotlin&logoColor=white)

It's an Android app for security analysts. You read cyber threat news, save a filter as a watch and get a push on a
schedule, and tapping it opens the stories behind it. Kotlin, Jetpack Compose and Material 3.

**[Watch the demo](https://darkpandawarrior.github.io/threatwatch-android/media/threatwatch-push-demo.mp4)** ·
**[Download the APK](https://github.com/darkpandawarrior/threatwatch-android/releases/latest)** ·
**[Take the tour](https://darkpandawarrior.github.io/threatwatch-android/)** ·
**[Reviewer guide](docs/REVIEWER_GUIDE.md)** ·
**[Decisions](DECISIONS.md)**

<table>
<tr>
<td width="320" valign="top"><img src="docs/images/tour.gif" width="300" alt="Four times real speed: a search, a story, a new watch and the threat map"></td>
<td valign="top">

**Read.** One headline says what changed since you last looked, and a 24 hour dial shows when each story landed.

**Ask.** Type "ransomware on hospitals in India this week" and the words become filters. Gemini Nano reads them on a
phone that has it, plain rules do on the rest, and the screen says which.

**Watch.** Save the filter and choose when to hear about it, from realtime to yearly.

**Get the alert.** It arrives with the app closed, and a tap opens exactly the stories that set it off.

**See the pattern.** A replayable map of targeted countries, and a radar of names on the rise.

**Attack it.** The Lab fires ten attacks at the app you're holding and shows which ones win.

</td>
</tr>
</table>

The [recording](site/media/threatwatch-push-demo.mp4) is 2:35, on an emulator, with a generated voice and captions. From 0:10 to 1:05 it's one uncut take:
the app is swiped away, no process is left, a real push arrives, and a tap opens its stories.

## The hard parts

| What goes wrong | What the app does | Proof |
|---|---|---|
| 100 requests get a 401 at once | One refreshes the token, the rest wait for its answer. If it fails, they don't each try again | [50 rounds, 1 refresh in each](core/network-fake/src/test/kotlin/io/github/darkpandawarrior/threatwatch/core/networkfake/TokenRefreshScaleTest.kt) |
| A push arrives and the app isn't running | The tap loads that alert's own stories by id. It doesn't search again, because the feed has moved on | [Uncut recording](https://darkpandawarrior.github.io/threatwatch-android/media/threatwatch-push-demo.mp4), from 0:10 |
| New stories land while you're reading | They wait behind a button, so the row under your eyes stays put | [10,000 stories, 0 jumps](core/data/src/test/kotlin/io/github/darkpandawarrior/threatwatch/core/data/PagingScaleTest.kt) |
| You tap pause five times and the reply is lost | The switch moves at once, sends only the last choice, then takes the server's word | [1,000 taps, 0 wrong after a refresh](core/data/src/test/kotlin/io/github/darkpandawarrior/threatwatch/core/data/subscription/PauseScaleTest.kt) |
| A slow search answers after a newer one | The old search is cancelled, so its answer never reaches the screen | [2,000 searches, 0 stale answers](feature/feed/src/test/kotlin/io/github/darkpandawarrior/threatwatch/feature/feed/SearchScaleTest.kt) |
| A report is marked TLP:RED | Share is off, screenshots are blocked and the full story is encrypted on disk. A marking it can't read counts as restricted | [Window](feature/story/src/test/kotlin/io/github/darkpandawarrior/threatwatch/feature/story/StoryDetailSecureWindowTest.kt) and [storage](core/data/src/test/kotlin/io/github/darkpandawarrior/threatwatch/core/data/NewsRepositoryCacheTest.kt) tests |

The numbers come from seeded tests against the server built into the app. [How they were run, and what they don't
prove](docs/PERFORMANCE.md#scale-proofs).

## Two minutes

The backend runs inside the app, so there is no server to start and no key to add.

```
./gradlew installFakeDebug
```

1. **Now.** Read what changed, drag the dial's hand, type into the Ask bar to search.
2. **Lab.** Press **Attack everything** and try to break it. Ten attacks run against the server inside the app, in
   fake builds only. An attack can win.

A watch is what the API calls a subscription. The debug screen is **Lab**, then **Tools**: latency, 401, 500, timeout,
push token, device id and test crash.

Then: [each requirement, its files and its test](docs/REVIEWER_GUIDE.md), or [AGENTS.md](AGENTS.md) for AI tools.

Every story in the fake build is invented. Real vendor, product and group names are there so the filters have
something real to match; none of these events happened.

## What it does

<table>
<tr>
<td width="33%" valign="top"><picture><source media="(prefers-color-scheme: dark)" srcset="feature/feed/src/test/screenshots/now_dark.png"><img src="feature/feed/src/test/screenshots/now_light.png" width="250" align="top" alt="Now: the headline 6 new stories, Qilin is named in 2 of them, counted by plain rules; the 24 hour dial; the newest story; the Ask bar above four tabs"></picture><br><b>Now.</b> A headline from the phone's model, or plain rules, then the dial and list.</td>
<td width="33%" valign="top"><picture><source media="(prefers-color-scheme: dark)" srcset="feature/story/src/test/screenshots/story_loaded_dark.png"><img src="feature/story/src/test/screenshots/story_loaded_light.png" width="250" align="top" alt="A story marked TLP:AMBER with its title, takeaway, Watch and Share buttons, and rows of actor, malware and CVE chips"></picture><br><b>Story.</b> Tap any name; Watch the actor. Share and Listen follow the TLP marking.</td>
<td width="33%" valign="top"><picture><source media="(prefers-color-scheme: dark)" srcset="feature/subscriptions/src/test/screenshots/subdetail_activity_dark.png"><img src="feature/subscriptions/src/test/screenshots/subdetail_activity_light.png" width="250" align="top" alt="A watch named Qilin watch, switched on, with an Export button, bars of matches per day for 14 days and its matching stories"></picture><br><b>Watches.</b> Match chart; CSV and STIX 2.1 export by TLP.</td>
</tr>
<tr>
<td valign="top"><picture><source media="(prefers-color-scheme: dark)" srcset="feature/subscriptions/src/test/screenshots/editor_estimate_dark.png"><img src="feature/subscriptions/src/test/screenshots/editor_estimate_light.png" width="250" align="top" alt="The subscription editor with schedule, time zone, next run and an estimate of what the last seven daily checks would have sent"></picture><br><b>Editor.</b> Next run and what you'd have been sent, both estimates.</td>
<td valign="top"><picture><source media="(prefers-color-scheme: dark)" srcset="feature/insights/src/test/screenshots/map_content_dark.png"><img src="feature/insights/src/test/screenshots/map_content_light.png" width="250" align="top" alt="Threat map for seven days: 35 stories, 9 countries targeted, India lit most, a Replay button over a bar for each step of time, and countries ranked below"></picture><br><b>Map.</b> Targeted countries with replay, and a radar of rising names.</td>
<td valign="top"><picture><source media="(prefers-color-scheme: dark)" srcset="feature/debug/src/test/screenshots/lab_held_dark.png"><img src="feature/debug/src/test/screenshots/lab_held_light.png" width="250" align="top" alt="Attack lab: held 8, got through 2; the first attack held, with 5 refused calls, 1 token refresh and 100 of 100 calls answered"></picture><br><b>Lab.</b> Attacks, then fault tools.</td>
</tr>
<tr>
<td valign="top" colspan="3"><b>Alert.</b> Up to five story titles, a small dial picture, Pause watch and Remind me in 1 hour.</td>
</tr>
<tr>
<td valign="top" colspan="3"><b>Ask.</b> One bar opens names, watches and screens, pauses a watch, and turns words into filters that plain code checks.</td>
</tr>
</table>

From Android 16, four app functions for the phone's assistant, off by default. There's also an app lock, a tile, a
widget (CLEAR and GREEN stories only), launcher shortcuts and a tablet layout.
[docs/MANUAL.md](docs/MANUAL.md) explains each screen.

## Modules

```mermaid
graph LR
    app[":app"] --> feature[":feature:*"]
    app --> data[":core:data"]
    app -. "fake flavor only" .-> fake[":core:network-fake"]
    feature --> ds[":core:designsystem"]
    feature --> domain[":core:domain and :core:model"]
    data --> domain
    data --> net[":core:network"]
    data --> db[":core:database"]
    data --> sec[":core:security"]
    fake --> net
    net --> domain
    sec --> domain
    ds --> domain
```

This is simplified. [Every module and arrow](docs/ARCHITECTURE.md#module-graph).

## What was measured

The phone rows name their build. The scripts that took them aren't in the repository.

| Claim | Number | Source |
|---|---|---|
| 50 rounds of 100 parallel calls | 1 refresh in each round | [scale proofs](docs/PERFORMANCE.md#scale-proofs) |
| Galaxy S26 Ultra, fake build `aec0c7f`, cold start | 125 to 151 ms, and 287 ms first after the install | [on a real phone](docs/PERFORMANCE.md#on-a-real-phone) |
| The same phone and build, all ten lab attacks | held 8, got through 2 | [phone run](docs/REVIEWER_GUIDE.md#on-a-phone) |
| The same phone, older fake build `30b2518`, 30 scroll cycles | 0 freezes, 1.89% janky frames | [on a real phone](docs/PERFORMANCE.md#on-a-real-phone) |

The scale proof ran at `2170225` on a Mac, so it says nothing about speed on a phone. [More proofs](docs/PERFORMANCE.md#scale-proofs).

## Known security gaps

- **Prompt injection.** A planted story can get a claim into the headline, in ordinary words.
  The check shows where words came from, not that they're true. Tested with a stand-in model that
  obeys the attacker, not with Gemini Nano itself.
- **AMBER+STRICT leaves the app** by choice: Share sends its title and link after a question, and Export writes its
  summary and names to a file after naming the audience.
- The saved list keeps titles and takeaways unencrypted until you sign out. Full stories are encrypted. Alert titles
  carry no TLP marking.
- No certificate pinning until a real host is known.

The Lab and [SECURITY.md](SECURITY.md) list more.

## Known limits

- The model picks wrong filters at times. On a phone it named groups nobody typed, so now it can't add one.
- Nothing has run against a real backend, and a live build can't get a new access token.
- TalkBack hasn't been run ([not verified](AI_USAGE.md#not-verified)).
- A live release has no sign-out button.

## Build and run

JDK 17 (or a current Android Studio) and the Android SDK with platform 37.1. `minSdk` is 26, `targetSdk` is 37.

```
./gradlew assembleDebug      # both flavors
./gradlew installFakeDebug   # fake backend, on a connected device or emulator
scripts/review.sh            # build, ask, install, start
```

`google-services.json` is committed so a plain build works. It's client configuration, not a secret
([SECURITY.md](SECURITY.md)).

A prebuilt debug APK and the recording are on the
[v1.0.0 release](https://github.com/darkpandawarrior/threatwatch-android/releases/tag/v1.0.0)
([check a download](docs/VERIFY_RELEASE.md)).

The release build is minified with R8 and signed with the debug key, so you can install it with no signing setup (it
isn't a store build). The live release has no Lab tab.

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

`livePins` is optional, but if you set it, give two pins ([SECURITY.md](SECURITY.md)). Without `liveBaseUrl` the app calls a
placeholder host. The `live` APK doesn't include the fake backend module. Build it again when your token expires.

The fake keeps watches in memory, so one you create is gone when the process ends. It publishes a new story about every
45 seconds and sends no pushes on a schedule.

## Send a test push

```mermaid
flowchart TD
    push["FCM push"] -->|"data message, or app in front"| svc["app posts the notification, a worker adds story titles"]
    push -->|"notification message, app in background"| tray["Android shows the notification"]
    svc --> tap["reader taps"]
    tray --> tap
    tap --> check{"two canonical UUIDs?"}
    check -->|no| drop["nothing opens"]
    check -->|yes| bus["held until signed in"]
    bus --> screen["alert screen reads that window's matches"]
```

Use a `fake` build, because the seeded window only exists there.

| Data key | Value |
|---|---|
| `subscription_id` | `8127922c-a1f5-47c1-ac3e-9886058a9dce` |
| `window_id` | `0d6b5c0e-9d57-4c8a-bd5a-6f3a7a3f2b10` |
| `matched_count` | `3` (a string, because FCM data values are strings) |

Allow notifications first (the intro asks, and a banner on the Watches tab asks again).

**1. From the app.** Lab tab, Tools, "Fire seeded push locally". It runs the same parser and notifier as a real data
message. For the closed case, swipe the app from Recents, then tap the notification.

**2. With adb.** This only tests tap routing. Each command opens the alert screen with 3 stories.

```
# the link our own notification carries
adb shell am start -a android.intent.action.VIEW \
  -d threatwatch://alerts/8127922c-a1f5-47c1-ac3e-9886058a9dce/0d6b5c0e-9d57-4c8a-bd5a-6f3a7a3f2b10
# the launcher extras the system sends for a notification message
adb shell am start -n io.github.darkpandawarrior.threatwatch/.MainActivity \
  --es subscription_id 8127922c-a1f5-47c1-ac3e-9886058a9dce --es window_id 0d6b5c0e-9d57-4c8a-bd5a-6f3a7a3f2b10
```

**3. Through FCM.** The project is `threatwatch-sp26` and the reviewer account gets the Editor role with the submission. Copy the token from
Lab, Tools, press Home, run `adb shell am kill io.github.darkpandawarrior.threatwatch`, then:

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

A force stopped app gets nothing until you open it again. [API_NOTES.md](API_NOTES.md#push-payloads) lists which
push cases were tried on a real phone: messages to a closed app (a data message on build `30b2518`, a notification
message on `9f4880f` only), and both kinds with the app in front and in the background (`8782e7f`).

## Check Crashlytics

In a fake build or a live debug build: Lab, Tools, "Record test non-fatal", or "Force crash" and open the app again. What a report carries is in [SECURITY.md](SECURITY.md).

To see an R8 crash report with readable names, follow
[the steps in the reviewer guide](docs/REVIEWER_GUIDE.md#an-r8-crash-report-with-readable-names).

## Tests

```
./gradlew testDebugUnitTest :app:testFakeDebugUnitTest :core:model:test :core:domain:test :core:testing:test
./gradlew scaleTest           # long seeded proofs; add -Pscale.seed=1234 for another seed
./gradlew verifyRoborazziDebug   # compare screenshots
```

[CI](.github/workflows/ci.yml) checks documents and scripts, then runs `assembleDebug`, the first command, lint and the
release build. It doesn't run the other two.

## Documents

| Read this | For |
|---|---|
| [Reviewer guide](docs/REVIEWER_GUIDE.md) | Each requirement, its files, its test and what ran on a phone |
| [Decisions](DECISIONS.md) | What was chosen and what was turned down |
| [Architecture](docs/ARCHITECTURE.md) and [extending](docs/EXTENDING.md) | Module graph, data flow, and how to add a screen or a filter |
| [Security](SECURITY.md) and [MASVS](docs/MASVS.md) | Threats, defences and gaps |
| [API notes](API_NOTES.md) | What the API leaves open and what the app assumes |
| [AI usage](AI_USAGE.md) | How AI tools were used and what they got wrong |
| [Performance](docs/PERFORMANCE.md) | Phone timings and scale proofs |
| [Manual](docs/MANUAL.md) and [design](DESIGN.md) | Each screen, and why it looks that way |

`python3 site/build.py` writes the tour page.

## Licence

GPL-3.0, see [LICENSE](LICENSE). Third party code is listed in [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md).

Additional permission under GNU GPL version 3 section 7: if you modify this program, or any covered work, by linking or
combining it with the Google Play services and Firebase libraries (or a modified version of them), which are under
Google's own terms, the licensor of this program grants you additional permission to convey the resulting work.
