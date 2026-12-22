# Security

A short threat model for the app and what it does about each threat. The last column of the threat table names the
test or check behind each control. Things the app does not do are under "Out of scope".

## Assets

| Asset | Where it lives | Why it matters |
|---|---|---|
| Access token | memory only (`SessionManager`). A developer token passed with `-Pthreatwatch.liveToken` is the exception: it is compiled into that live APK | grants API access as the user |
| FCM registration token, server device id | the app's copy is in DataStore, sealed with an Android Keystore AES-256-GCM key (the Firebase SDK keeps its own token storage) | lets someone address or revoke this device |
| TLP-restricted reports (AMBER, AMBER+STRICT, RED) | on screen; cached rows in the local database | sharing is limited to a named audience |
| Firebase client config (`google-services.json`) | committed | identifies the Firebase project and grants no admin access. Its API key only works for Firebase APIs. I left it without a package and signing-key restriction so that a build signed with your own debug key still gets push |
| Subscription definitions (actors, malware, sectors being watched) | server, mirrored in the cache | reveals what the analyst is tracking |

## Threats and controls

| Threat | Control | Enforced by |
|---|---|---|
| **Spoofing / MITM** of API traffic | HTTPS only (`cleartextTrafficPermitted=false`; the fake flavor also allows cleartext to `127.0.0.1` and `localhost`), system CAs only, TLS 1.2+ (`ConnectionSpec.MODERN_TLS`), Certificate Transparency required (opt-in on Android 16, default on 17+). Optional SPKI pinning with a mandatory backup pin. | `TransportSecurityTest` (real TLS handshake: good pin connects, wrong pin refused; plain HTTP refused), `ManifestPolicyTest`. Certificate Transparency is set in `network_security_config.xml` and no test checks it |
| User-installed CA used to intercept | trusted only in debug builds, via `<debug-overrides>` (so a reviewer can proxy `liveDebug` with mitmproxy or Charles). Release ignores it, and the fake flavor's config has no override. | `ManifestPolicyTest` (user CA only inside `debug-overrides`) |
| **Token theft** from disk or backup | access token is memory-only; sealed values bound to this device's Keystore key; `allowBackup=false` plus explicit `dataExtractionRules` and `fullBackupContent` excluding every domain, because `allowBackup=false` alone still permits device-to-device transfer on some devices | `SecretBoxTest`, `PushTokenStoreSealedTest` (file on disk has no plaintext), `ManifestPolicyTest` |
| **Screen capture** of restricted reports (screenshot, recording, recents thumbnail, casting) | `FLAG_SECURE` while the story screen shows TLP AMBER, AMBER+STRICT, RED or an unreadable marking; fails closed while loading; CLEAR and GREEN stay capturable. Headlines in lists and the widget are not covered. A switch in the debug console (`SecurityPolicyControls`), which only debug builds list, turns it off for demos. | `SecurityPolicyTest`, `StoryDetailSecureWindowTest` |
| **Malicious deep link or push** (another app firing intents, forged payload) | the launcher activity and the widget receiver are the only exported components; push extras are read in one place (`PushTarget.parse`) and must be canonical UUIDs; shortcut and widget links are read in one place (`LaunchLinks.from`) against a whitelist (four names, story key of `A-Za-z0-9._:~-` up to 128); `threatwatch://alerts` links need canonical UUIDs; everything else opens nothing | `PushTargetTest` (traversal, SQL, oversize, `1-1-1-1-1`), `LaunchLinksTest`, `AlertLinksTest`, `ManifestPolicyTest` |
| **Hostile source link** inside a story | `ExternalLinks.sanitize`: https only, real host, no embedded credentials, no whitespace or control characters; opened in a Custom Tab, never a WebView | `ExternalLinksTest`; `ManifestPolicyTest` forbids `WebView` and JavaScript bridges in source |
| Exported components from libraries | the merged release manifest exports five library components (FCM `FirebaseInstanceIdReceiver`, WorkManager `SystemJobService` and `DiagnosticsReceiver`, `ProfileInstallReceiver`, Glance `GlanceRemoteViewsService`); each is guarded by a permission (`SEND`, `BIND_JOB_SERVICE`, `DUMP`, `DUMP`, `BIND_REMOTEVIEWS`). The app declares exactly two exported components: `MainActivity` and the widget receiver, whose intent filter lists only `APPWIDGET_UPDATE`. The widget shows cached story titles on the home screen (no TLP is available to filter on). | `ManifestPolicyTest` (app manifest), merged-manifest inspection |
| Intent hijack of notification taps | every `PendingIntent` must carry `FLAG_IMMUTABLE` | `ManifestPolicyTest` source scan; lint `UnspecifiedImmutableFlag` is an error |
| **Log leakage** | HTTP console logging only when the APK is debuggable, headers only with `Authorization` redacted, so no body and no push token reaches logcat; R8 deletes `Log.v/d/i` in release; crash report custom keys are limited to `backend`, `screen`, `subscription_id`, `last_http_status`, `endpoint` and `error`, and the user id is an anonymous install id | `ManifestPolicyTest` (log stripping), `CrashReportKeysTest`, `AllowListedErrorReporterTest` |
| **Reverse engineering** | R8 minify + obfuscate + shrink in release, full mode (AGP default; the opt-out property is banned by test), minimal keep rules | `ManifestPolicyTest` |
| Dependency or build drift weakening any of the above | the policy tests read the real manifest, XML configs, proguard file and Gradle files; security-category lint checks are errors | `./gradlew :app:testFakeDebugUnitTest` (run by CI), `:app:lintFakeDebug` (not run by CI) |

## Certificate pinning: how and why it is off

The production host is not known, and a pin to the wrong key bricks every installed copy. So pinning is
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
build itself does not check). The second is a backup key
that is generated and kept offline, not yet deployed on the server. Rotation plan: ship an app release
carrying `old,new`, wait until old versions are a negligible share of traffic, then rotate the server key
and later drop `old`. Pins live in the APK, so an app that never updates after a rotation stops working;
that is the real cost of pinning and the reason it is a deliberate switch, not a default.

## Reviewing a debug build with a proxy

Install the proxy's CA as a user certificate on a device running `liveDebug`. Traffic is then visible. `fakeDebug` talks
to a server inside the app over loopback, so a proxy sees nothing there. A release build refuses it (system CAs only), and with pins set it would also
refuse a system-trusted but wrong certificate.

## Out of scope, and why

- **Play Integrity / app attestation.** Needs a Play Console app and a server that verifies the verdict; a
  client-only check proves nothing. Next step once there is a backend that will enforce it.
- **Root / emulator detection.** Anyone who controls the device can bypass it, and there is no server
  here to check a verdict, so I left it out.
- **Pinning on by default.** See above: host unknown.
- **Biometric app lock.** Listed as the next control: `BiometricPrompt` gating the session and recents
  re-entry, tied to a Keystore key with `setUserAuthenticationRequired`. Not built in this round.
- **Encrypting the local database.** The cached stories are server data that the user is already allowed to
  read, and the app's sandbox plus no-backup rules protect them at rest. SQLCipher would add a dependency
  and a key-management story for a modest gain. This includes restricted stories: any story
  you open, TLP:RED included, is cached unencrypted. Skipping the cache for restricted markings, or encrypting it, is the
  next step.
- **A compromised device or a debugger attached with root.** Code running as the app can call the Keystore.
  The sealing protects the file, not a live process.

## Reporting

Open a private security advisory on the repository, or email the maintainer. Please do not file public issues
for vulnerabilities.
