# Security

A short threat model for the app and what it does about each threat. Every control below is enforced by
code or by a test named in the last column; nothing here is aspirational unless it is under "Out of scope".

## Assets

| Asset | Where it lives | Why it matters |
|---|---|---|
| Access token | memory only (`SessionManager`); never written to disk | grants API access as the user |
| FCM registration token, server device id | DataStore, sealed with an Android Keystore AES-256-GCM key | lets someone address or revoke this device |
| TLP-restricted reports (AMBER, AMBER+STRICT, RED) | on screen; cached rows in the local database | sharing is limited to a named audience |
| Firebase client config (`google-services.json`) | committed | identifies the Firebase project and grants no admin access. Its API key only works for Firebase APIs. I left it without a package and signing-key restriction so that a build signed with your own debug key still gets push |
| Subscription definitions (actors, malware, sectors being watched) | server, mirrored in the cache | reveals what the analyst is tracking |

## Threats and controls (STRIDE-ish)

| Threat | Control | Enforced by |
|---|---|---|
| **Spoofing / MITM** of API traffic | HTTPS only (`cleartextTrafficPermitted=false`), system CAs only, TLS 1.2+ (`ConnectionSpec.MODERN_TLS`), Certificate Transparency required (opt-in on Android 16, default on 17+). Optional SPKI pinning with a mandatory backup pin. | `TransportSecurityTest` (real TLS handshake: good pin connects, wrong pin refused, cleartext refused), `ManifestPolicyTest` |
| User-installed CA used to intercept | trusted in **debug builds only** via `<debug-overrides>` (so a reviewer can proxy a debug build with mitmproxy or Charles). Release ignores it. | `ManifestPolicyTest` (user CA only inside `debug-overrides`) |
| **Token theft** from disk or backup | access token is memory-only; sealed values bound to this device's Keystore key; `allowBackup=false` plus explicit `dataExtractionRules` and `fullBackupContent` excluding every domain, because `allowBackup=false` alone still permits device-to-device transfer on some devices | `SecretBoxTest`, `PushTokenStoreSealedTest` (file on disk has no plaintext), `ManifestPolicyTest` |
| **Screen capture** of restricted reports (screenshot, recording, recents thumbnail, casting) | `FLAG_SECURE` while a story with TLP AMBER, AMBER+STRICT, RED or unreadable marking is on screen; fails closed while loading; CLEAR and GREEN stay capturable. A debug switch (`SecurityPolicyControls`) turns it off for demos only. | `SecurityPolicyTest`, `StoryDetailSecureWindowTest` |
| **Malicious deep link or push** (another app firing intents, forged payload) | the launcher activity and the widget receiver are the only exported components; push extras are read in one place (`PushTarget.parse`) and must be canonical UUIDs; shortcut and widget links are read in one place (`LaunchLinks.from`) against a whitelist (four names, story key of `A-Za-z0-9._:~-` up to 128); everything else opens nothing | `PushTargetTest` (traversal, SQL, oversize, `1-1-1-1-1`), `LaunchLinksTest`, `ManifestPolicyTest` |
| **Hostile source link** inside a story | `ExternalLinks.sanitize`: https only, real host, no embedded credentials, no whitespace or control characters; opened in a Custom Tab, never a WebView | `ExternalLinksTest`; `ManifestPolicyTest` forbids `WebView` and JavaScript bridges in source |
| Exported components from libraries | the merged release manifest exports four library components (FCM `FirebaseInstanceIdReceiver`, WorkManager `SystemJobService` and `DiagnosticsReceiver`, `ProfileInstallReceiver`); each is guarded by a system-only permission (`SEND`, `BIND_JOB_SERVICE`, `DUMP`). The app declares exactly two exported components: `MainActivity` and the widget receiver, which accepts only `APPWIDGET_UPDATE`. The widget shows cached story titles on the home screen (no TLP is available to filter on). | `ManifestPolicyTest` (app manifest), merged-manifest inspection |
| Intent hijack of notification taps | every `PendingIntent` must carry `FLAG_IMMUTABLE` | `ManifestPolicyTest` source scan; lint `UnspecifiedImmutableFlag` is an error |
| **Log leakage** | HTTP body logging only when the APK is debuggable, `Authorization` redacted; R8 deletes `Log.v/d/i` in release; crash reports may only carry `backend`, `screen`, `subscription_id`, `last_http_status` | `ManifestPolicyTest`, `CrashReportKeysTest` |
| **Reverse engineering** | R8 minify + obfuscate + shrink in release, full mode (AGP default; the opt-out property is banned by test), minimal keep rules | `ManifestPolicyTest` |
| Dependency or build drift weakening any of the above | the policy tests read the real manifest, XML configs, proguard file and Gradle files; security-category lint checks fail the build | `./gradlew :app:testFakeDebugUnitTest`, `:app:lintFakeDebug` |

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

Rules: **at least two pins** (the build refuses fewer: `CertificatePins.parse`). The second is a backup key
that is generated and kept offline, not yet deployed on the server. Rotation plan: ship an app release
carrying `old,new`, wait until old versions are a negligible share of traffic, then rotate the server key
and later drop `old`. Pins live in the APK, so an app that never updates after a rotation stops working;
that is the real cost of pinning and the reason it is a deliberate switch, not a default.

## Reviewing a debug build with a proxy

Install the proxy's CA as a user certificate on a device running a debug build (`fakeDebug` or `liveDebug`).
Traffic is then visible. A release build refuses it (system CAs only), and with pins set it would also
refuse a system-trusted but wrong certificate.

## Out of scope, and why

- **Play Integrity / app attestation.** Needs a Play Console app and a server that verifies the verdict; a
  client-only check proves nothing. Next step once there is a backend that will enforce it.
- **Root / emulator detection.** Bypassable by anyone who controls the device, so without a server-side
  verdict it is theatre. Not implemented rather than implemented badly.
- **Pinning on by default.** See above: host unknown.
- **Biometric app lock.** Listed as the next control: `BiometricPrompt` gating the session and recents
  re-entry, tied to a Keystore key with `setUserAuthenticationRequired`. Not built in this round.
- **Encrypting the local database.** The cached stories are server data that the user is already allowed to
  read, and the app's sandbox plus no-backup rules protect them at rest. SQLCipher would add a dependency
  and a key-management story for a modest gain. Revisit if TLP:RED content is cached.
- **A compromised device or a debugger attached with root.** Code running as the app can call the Keystore.
  The sealing protects the file, not a live process.

## Reporting

Open a private security advisory on the repository, or email the maintainer. Please do not file public issues
for vulnerabilities.
