# Security

This is a threat model for the app, with what it does about each threat. In the threat table, the last column names the
test or check behind each control. What the app doesn't do is under "Out of scope".

The same code read against each OWASP MASVS control, with the ones not met: [docs/MASVS.md](docs/MASVS.md).

## Assets

| Asset | Where it lives | Why it matters |
|---|---|---|
| Access token | memory only (`SessionManager`). A developer token passed with `-Pthreatwatch.liveToken` is the exception: it is compiled into that live APK | grants API access as the user |
| FCM registration token, server device id | the app's copy is in DataStore, sealed with an Android Keystore AES-256-GCM key (the Firebase SDK keeps its own token storage) | lets someone address or revoke this device |
| TLP-restricted reports (AMBER, AMBER+STRICT, RED) | on screen; full stories in the local database, sealed with the same key; titles and takeaways there in the clear | sharing is limited to a named audience |
| Story titles on the home screen | the widget's own preferences file: title, section, publish time and key of up to three CLEAR or GREEN stories | readable by anyone who can see the home screen |
| Firebase client config (`google-services.json`) | committed | identifies the Firebase project and grants no admin access. Its API key only works for Firebase APIs. It has no package or signing key restriction, so that a build signed with your own debug key still gets push |
| Subscription definitions (actors, malware, sectors being watched) | server, mirrored in memory | reveals what the analyst is tracking |

## Threats and controls

| Threat | Control | Enforced by |
|---|---|---|
| **Spoofing / MITM** of API traffic | HTTPS only (`cleartextTrafficPermitted=false`; the fake flavor also allows cleartext to `127.0.0.1` and `localhost`), system CAs only, TLS 1.3, or TLS 1.2 with ECDHE and an AEAD cipher (`NetworkFactory`), Certificate Transparency required (opt-in on Android 16, default on 17+). Optional SPKI pinning with a mandatory backup pin. | `TransportSecurityTest` (real TLS handshake: good pin connects, wrong pin refused; a CBC suite and plain HTTP refused), `ManifestPolicyTest`. The test reads the Certificate Transparency setting of both flavors; no test connects to a server without it |
| User-installed CA used to intercept | trusted only in debug builds, via `<debug-overrides>` (so a reviewer can proxy `liveDebug` with mitmproxy or Charles). Release ignores it, and the fake flavor's config has no override. | `ManifestPolicyTest` (user CA only inside `debug-overrides`) |
| **Token theft** from disk or backup | access token is memory-only; sealed values bound to this device's Keystore key; `allowBackup=false` plus explicit `dataExtractionRules` and `fullBackupContent` excluding every domain, because `allowBackup=false` alone still permits device-to-device transfer on some devices | `SecretBoxTest`, `PushTokenStoreSealedTest` (file on disk has no plaintext), `ManifestPolicyTest` |
| **Screen capture** of restricted reports (screenshot, recording, recents thumbnail, casting) | `FLAG_SECURE` while the story screen shows TLP AMBER, AMBER+STRICT, RED or an unreadable marking; fails closed while loading; CLEAR and GREEN stay capturable. Lists (headlines and takeaways) are not covered, nor is the headline on Now, which can use the text of AMBER stories. A switch in the Lab tab (`SecurityPolicyControls`) turns it off for demos. Every fake build lists the tab, release included; a live release does not. | `SecurityPolicyTest`, `StoryDetailSecureWindowTest` |
| **Restricted text read by another app's accessibility service** | the story screen marks the title, takeaway, prose, names and matched values of an AMBER, AMBER+STRICT, RED or unknown story as sensitive, so from Android 14 only accessibility tools can read them. Lists, the headline on Now, alerts and older versions are not covered | `StoryDetailSensitiveTextTest`, `SensitiveStoryTest` |
| **Passing on a restricted report** from the story screen | Share sends only the marking, title and safe source link; it asks first for AMBER and AMBER+STRICT and is off for RED and unknown. Listen is offered for CLEAR and GREEN only, with an offline voice; the text goes to the speech engine installed on the phone | `TlpSharingTest`, `StoryActionsBarTest` |
| **Restricted or hostile text in an export file** | Export applies the Share rule: TLP:RED and unreadable markings are never written, AMBER and AMBER+STRICT are named with their audience before saving, and STIX reports carry their marking. CSV cells that start like a formula are made text, including one that would start after a semicolon, tab or line break inside a field. Export deletes a chosen file only if it had begun writing it or the file is empty. The saved file is outside the app: screen protection and sign-out do not reach it | `StoryExportTest`, `ExportSessionTest` |
| **Malicious deep link or push** (another app firing intents, forged payload) | the launcher activity and the widget receiver are the only exported components any app can reach (the tile and app function services admit only the system); push extras are read in one place (`PushTarget.parse`) and must be canonical UUIDs; shortcut and widget links are read in one place (`LaunchLinks.from`) against a whitelist (three names and a story link, key of `A-Za-z0-9._:~-` up to 128); `threatwatch://alerts` links need canonical UUIDs; everything else opens nothing | `PushTargetTest` (traversal, SQL, oversize, `1-1-1-1-1`), `LaunchLinksTest`, `AlertLinksTest`, `ManifestPolicyTest` |
| **Hostile source link** inside a story | `ExternalLinks.sanitize`: https only, real host, no embedded credentials, no whitespace or control characters; opened in a Custom Tab, never a WebView | `ExternalLinksTest`; `ManifestPolicyTest` forbids `WebView` and JavaScript bridges in source |
| **A story or alert title that reads as something else** (right to left marks and overrides) | Unicode's bidirectional controls are taken out of server text where it is mapped (stories and their names, section and filter labels, watch names and filter values, validation messages), of the titles listed in an expanded alert and of push titles and bodies. Right to left letters are unaffected; punctuation that relied on a removed mark can move | `NewsMappersTest`, `AlertTitlesOrderTest`, `PoisonedStoryAttackTest` |
| Exported components from libraries | the merged release manifest exports five library components (FCM `FirebaseInstanceIdReceiver`, WorkManager `SystemJobService` and `DiagnosticsReceiver`, `ProfileInstallReceiver`, Glance `GlanceRemoteViewsService`); each is guarded by a permission (`SEND`, `BIND_JOB_SERVICE`, `DUMP`, `DUMP`, `BIND_REMOTEVIEWS`). The app declares exactly four exported components: `MainActivity`, the widget receiver, whose intent filter lists only `APPWIDGET_UPDATE`, the Quick Settings tile service, which only the system can bind (`BIND_QUICK_SETTINGS_TILE`), and the app function service, which is on from Android 16 and needs `BIND_APP_FUNCTION_SERVICE`. | `ManifestPolicyTest` (app and merged release manifest) |
| **Restricted headlines on the home screen** | the widget draws only its own copy, filled from the newest page of the feed with the stories marked CLEAR or GREEN (a missing or unknown marking is left out). While app lock is on it shows no title and says why. Signing out empties that copy, and the widget fetches nothing while signed out | `NewsRepositoryCacheTest`, `WidgetStoriesTest`, `WidgetRowsTest`, `WidgetSignOutTest` |
| **A push after sign-out** | sign-out asks the server to revoke the device and takes down the alerts on screen. The app then drops any message it receives (`ThreatWatchMessagingService`) and the notifier refuses to post. Notification delegation is off so that Play services hands notification messages to the app. See the limits under this table | `AlertNotifierTest`, `SessionActionsTest`, `MessagingServiceTest`, `PushPolicyTest` |
| **Someone holding the unlocked phone** opens the app | optional app lock, off by default: biometrics or the screen lock on a new process and after a chosen time in the background, and the app's card in Recents is blanked (before Android 13 with `FLAG_SECURE`, which also blocks screenshots). See "What the app lock does not do". | `AppLockTest`, `MainActivityScreenTest`, `ScreenProtectionTest` |
| **Advertising access** added by a library | the three advertising permissions Firebase Analytics brings are removed in the manifest and ad ID collection is off; every remaining permission is listed with its reason on the "Privacy and permissions" page | `ManifestPolicyTest` (merged release manifest) |
| **Hostile story text reaching the model** on the phone | the model has no tools, links or actions; story and typed text go between tags with `&`, `<` and `>` escaped; RED, AMBER+STRICT and unknown markings are never read; a proposed filter must match a server option; a brief sentence is removed when a name, id, number, capitalised word or negation in it is not in the stories it cites, fewer than half of its longer words are, it takes a word from a story it does not cite, or it holds a web address | `OnDeviceAskTest`, `OrdersStoryAttackTest` |
| **An assistant asking for what it should not have** | app functions are off until switched on, and sign-out switches them off; each call checks the switch, and the system is also asked to disable them, which is best effort; refused after sign-out and with the app lock on; only CLEAR and GREEN titles; a watch is found by its exact name only; only the system may bind the service | `AssistantFunctionsTest`, `SignOutCacheTest`, `ManifestPolicyTest` |
| Intent hijack of notification taps | every `PendingIntent` must carry `FLAG_IMMUTABLE` | `ManifestPolicyTest` source scan; lint `UnspecifiedImmutableFlag` is an error |
| **Log leakage** | HTTP console logging only when the APK is debuggable, headers only with `Authorization` redacted, so no body and no push token reaches logcat; the Lab tab's request log stays in memory, keeps headers and bodies only in a build that has the tab, with tokens blanked, and sharing it sends status, timing, method, path and redacted headers, never a body; R8 deletes `Log.v/d/i` in release; a story cache that cannot be read or written is reported by endpoint and exception type only, never the decoder's message, which can quote the story; crash report custom keys are limited to `backend`, `screen`, `subscription_id`, `last_http_status`, `endpoint` and `error`, and the user id is an anonymous install id | `ManifestPolicyTest` (log stripping), `CrashReportKeysTest`, `AllowListedErrorReporterTest`, `RequestLogTest` (console log), `DebugToolsTest` (shared log) |
| **Reverse engineering** | R8 minify + obfuscate + shrink in release, full mode (AGP default; the opt-out property is banned by test), minimal keep rules. It slows reading the code and is not a security boundary | `ManifestPolicyTest` |
| Dependency or build drift weakening any of the above | the policy tests read the real manifest, XML configs, proguard file and Gradle files; security-category lint checks are errors | `./gradlew :app:testFakeDebugUnitTest :app:lintFakeDebug` (both in CI) |

Limits of the sign-out rows:

- Sign-out is a button on the Lab tab only, so a live release has none.
- Sign-out deletes the saved feed rows and the stories read in full, TLP:RED included, and doesn't save the answer to a
  request already sent (`SignOutCacheTest`). It deletes rows; it doesn't overwrite the database files. If the process
  dies before the delete, the rows stay until the app next starts. A delete that fails is reported and tried again only
  at a start that is still signed out, so signing in before then keeps those rows.
- Sign-out doesn't clear the screens the app still holds, shown or kept behind another tab. Each keeps what it loaded,
  such as an opened story or a list of search results, until it closes or the process ends. A half typed subscription
  and, in a build with the Lab tab, the request log stay too. The title and section of a story opened from a list
  are also in the saved instance state, which Android can keep after it ends the process.
- If a registration is still in flight when the five seconds are up, the app revokes it after it lands, with the
  token of the ended session. That wait is held in memory. If the process dies first, the server keeps the device.
- A sign-out while offline doesn't revoke, and nothing retries it later. The server keeps sending and the app drops
  what arrives.
- Dropping a message depends on Android delivering it to the app, which is why delegation is off. `MessagingServiceTest`
  drives that drop under Robolectric.

Run on an emulator (Android 17, 23 December 2026, build `6892dd3`), none of it on a phone:

- Sign-out, debug build: a push injected with `adb` showed while signed in. Sign-out cleared it, and a second injected
  data message, sent with the app closed, showed nothing for 10 s. No push through FCM and no notification message was
  tried after sign-out.
- Widget: no title and no age with app lock on (release build) or after sign-out (debug build over it). Headlines came
  back when the lock went off and after signing in. The three shown were each marked CLEAR or GREEN. Only that
  emulator's launcher was tried.

The release builds `6892dd3` and `30b2518` also ran on a Galaxy S26 Ultra on 23 December 2026. Neither of the two
checks above was run there, nor was app lock. On `30b2518`, Sign out on the Lab tab (called Debug then) left the feed reading SIGNED OUT
with no stories, and the alert from one FCM data push carried a lock screen version that says only "New threat alert,
Unlock to read it". No push was sent after that sign-out, and the other debug controls of the release build haven't been
tried on a phone.

The release build type is signed with the debug key so that it installs without signing setup. A real release needs
its own key.

The Lab tab is decided by `BuildConfig.DEBUG_MENU`, not by `android:debuggable`, which stays off in release. The
fake release has it: whoever holds the unlocked phone can copy this install's push token and install id, force a
crash, turn off screenshot blocking and run the attack lab. Its stories are sample data from a server inside the app. The live release
hides the console and has no route to it, though the code is still compiled in.

## Analytics and crash reporting

The app module applies Firebase Analytics and Crashlytics (`AndroidApplicationFirebaseConventionPlugin`). Analytics is
only there because Crashlytics breadcrumb logs (the trail of screens before a crash) need it.

- The app's code never calls Analytics: no custom events and no user properties.
- Analytics still does its automatic collection, which Google
  [lists](https://support.google.com/firebase/answer/9234069): for example first open, app updates, sessions, screen
  views and notification events, with app and device details under an app instance id.
- The manifest sets `google_analytics_adid_collection_enabled` to false and removes the `AD_ID`,
  `ACCESS_ADSERVICES_AD_ID` and `ACCESS_ADSERVICES_ATTRIBUTION` permissions. No other collection switch is set, so there
  is no consent screen and no opt out in the app.
- Crashlytics collects crash and non-fatal reports with the custom keys below and an anonymous install id.

The privacy page in Settings says that crash reports and usage statistics go to Google Firebase, and that the app
registers for alerts on its own, which sends the phone's maker and model and the push token to the alert server. A real
release would need a consent choice.

## The model on the phone, and functions for an assistant

Words can be turned into filters, and new stories into a short brief, by Gemini Nano through the ML Kit GenAI Prompt
API. Plain code does both on a phone without the model. The Ask sheet sends typed words to it, and Now asks it for the
headline; each says whether the model or plain rules wrote the answer.

What the check on a brief proves is narrow. A sentence is removed when a name, id, number, capitalised word or
negation in it is not written in the stories it cites, when fewer than half of its words of four letters or more are, or
when a word of three letters or more that those stories lack is written in another story the model read. When one cited
story holds the whole sentence, only that story is credited. This shows where words came from. It doesn't show that the
sentence is true. The price is that an honest sentence that rewords its story with another story's words is removed too;
plain rules write the brief when nothing is left.

What still gets through, measured by attack 9 in the lab against a stand-in model that obeys the story:

- What a hostile story says, shown as that story's own sentence, a lie in ordinary words included. It is what the story
  says, and the check cannot know that it is false. An order that closes the text markers gets its sentence shown this
  way, though the markers hold.
- A claim put on another story in words no story holds, up to half of its longer words. A story gets this by spelling
  its order so that the words can't be matched, which a model may still read. A model's own paraphrase passes the same way.

Not played by the attack: a sentence that cites several stories can join a name from one to a name from another, a
number or a word can be one the cited story uses for something else, words of one or two letters are not traced, and
the number "one" isn't checked.

The query prompt also holds the server's section and filter names, which carry no TLP marking. Prompts and answers
aren't logged or stored; one brief is held in memory and dropped at sign-out. There's no cloud fallback.

From Android 16 the app also declares four app functions: when a watch's next alert is due, its latest titles, and
pause and resume by exact name. A caller needs `EXECUTE_APP_FUNCTIONS`, and who can hold it depends on the Android
version. In the API 36 and 37.0 platform images it is internal and privileged, so an app a user installs can't get it.
The 37.1 image also gives it to apps signed with certificates the platform lists. In the 37.2 image it is a normal
permission, which any app can hold. The 37.1 platform source also describes access granted per agent; what gates a
caller on 37.2 has not been checked, so treat the switch as letting other apps on the phone ask. What a function answers leaves the app, and the caller may send it elsewhere. On a phone two of the four
answered `adb`. No assistant has been seen calling them.

### What the libraries add to the release manifest

| Added by | What |
|---|---|
| ML Kit | the permission `com.google.android.apps.aicore.service.BIND_SERVICE`, a package query for `com.google.android.aicore`, a provider that starts with the app and a component discovery service, neither exported |
| AppFunctions | an optional `uses-library` (`com.android.extensions.appfunctions`) and a receiver that isn't exported |
| This app | the `ThreatWatchAppFunctionService` service, exported behind `BIND_APP_FUNCTION_SERVICE` and enabled from Android 16 |

No new runtime permission. The fake release APK is 5,397,634 bytes, about 0.1 MB more than a
build of an earlier commit without these libraries, so the difference is approximate. Both numbers were taken before any
screen called the model, so R8 had removed much of its client. The size has not been measured since.

### What the libraries send to Google

Google's [terms for ML Kit](https://developers.google.com/ml-kit/terms) say that input and output are processed on the
phone and aren't sent to Google, and that the library may contact Google for fixes and model updates and sends metrics.
Its [data disclosure page](https://developers.google.com/ml-kit/android-data-disclosure) lists what is collected:
device information, package name and app version, identifiers (for generative AI features, including user, device or
other identifiers and per installation ids), latency, API configuration, input and output sizes, feature version, event
types and error codes, sent over HTTPS for diagnostics and usage analytics and not passed to third parties. The model
itself is downloaded by Google's AICore, and only after the user asks for it.

## What an alert shows

An expanded alert lists up to 5 story titles. The window response carries no TLP marking for them, so the app can't
hold back a restricted headline. A lock screen set to hide sensitive content shows a generic version instead. A
notification listener that has been granted access, or a paired watch, can read the titles.

The alert's Pause and reminder actions go to a receiver that isn't exported, through an immutable explicit
`PendingIntent`. From Android 12 the system asks for an unlock first, and below that the app does nothing while the
phone is locked (`AlertActionReceiverTest`, `AlertReminderTest`).

A pending reminder keeps the push's title, body and story count in WorkManager's database, which is app private and not
encrypted by the app. Once it has run, WorkManager keeps the finished row for about a day.
Sign out cancels pending reminders and prunes these rows. The picture on an alert is drawn from
publication times and category names, and the lock screen version has no picture (`AlertPictureTest`).

## What the app lock does not do

The app lock gates the screen. **It doesn't encrypt anything.** Your cached stories and settings are
stored exactly as they are with the lock off, and someone who can read the app's files doesn't meet it.

It doesn't stop pushes either, so alerts are received and posted whatever its state. That means the alert text, its Pause action, the
home screen widget (which shows no titles while the lock is on) and the Quick Settings tile's count of active subscriptions are all reachable without passing it. If the phone's screen lock is removed, the app opens without
asking, because there's nothing left to ask for.

## Certificate pinning: how and why it is off

The production host isn't known, and a pin to the wrong key bricks every installed copy. So pinning is
empty by default and turns on with a Gradle property:

```
./gradlew :app:assembleLiveRelease \
  -Pthreatwatch.liveBaseUrl=https://api.example.org/api/v1/ \
  -Pthreatwatch.livePins=sha256/PRIMARY_BASE64=,sha256/BACKUP_BASE64=
```

Get a pin from the live certificate chain (pin the leaf's public key, or an intermediate for easier rotation):

```
openssl s_client -connect api.example.org:443 -servername api.example.org </dev/null 2>/dev/null \
  | openssl x509 -pubkey -noout | openssl pkey -pubin -outform der \
  | openssl dgst -sha256 -binary | openssl enc -base64
```

Give at least two pins. With only one, `CertificatePins.parse` throws when the live app creates its HTTP client (the
build itself doesn't check). The second is a backup key
that's generated and kept offline, not yet deployed on the server. Rotation plan: ship an app release
carrying `old,new`, wait until old versions are a negligible share of traffic, then rotate the server key
and later drop `old`. Pins live in the APK, so an app that never updates after a rotation stops working;
that's the real cost of pinning and the reason it's a deliberate switch, not a default.

## Reviewing a debug build with a proxy

Install the proxy's CA as a user certificate on a device running `liveDebug`, and you can see the traffic. `fakeDebug` talks
to a server inside the app over loopback, so a proxy sees nothing there. A release build refuses it (system CAs only), and with pins set it would also
refuse a system-trusted but wrong certificate.

## Out of scope, and why

- **Play Integrity / app attestation.** Needs a Play Console app and a server that verifies the verdict; a
  client-only check proves nothing. Next step once there's a backend that will enforce it.
- **Root / emulator detection.** Anyone who controls the device can bypass it, and there's no server
  here to check a verdict, so it's left out.
- **Pinning on by default.** See above: host unknown.
- **A lock that protects the data itself.** The app lock is a gate on the screen. Tying it to a Keystore key with
  `setUserAuthenticationRequired` would make the data unreadable without the user, but the access token and the
  push path have to work while the app is closed.
- **Encrypting the local database.** The cached stories are server data that the user is already allowed to
  read. The app's sandbox and no-backup rules keep them from other apps and backups, not from someone who can
  read the app's files. SQLCipher would add a dependency
  and a key-management story for a modest gain. Full stories are the exception: each one is
  sealed with the Keystore key before it is saved, whatever its marking, and one that can't be sealed is not saved. That
  covers the stories you open and the new ones Now reads for its headline. The saved list isn't sealed: it holds titles
  and takeaways until you sign out, and the API sends no marking with a list row, so the app can't tell which are
  restricted.
- **Gradle dependency verification.** There's no `verification-metadata.xml`, so library and plugin downloads aren't
  checked against recorded checksums or signatures. Versions are fixed in `gradle/libs.versions.toml`, the Gradle
  distribution is checked by SHA-256 and CI pins its actions by commit. Recording the checksums is the next step.
- **A compromised device or a debugger attached with root.** Code running as the app can call the Keystore.
  The sealing protects the file, not a live process.

## Reporting

Open a private security advisory on the repository. Please don't file public issues
for vulnerabilities.
