# AI usage

I used AI coding tools heavily on this project, and I am responsible for every line in it. This file says how I used
them and lists places where I rejected or corrected what they produced. The examples come from my working logs and the
commit history, not from memory.

## How I worked

- **Planning first.** Before any code I wrote a plan: the module layout, the hard parts (token refresh, search, pause,
  PATCH diffing, partial failure, push routing), what test would prove each one, and a requirement table that maps every
  line of the brief to a lane and a proof. I made the module and stack decisions myself.
- **Parallel implementation lanes.** I split the work into lanes (network and fake backend, domain, feed and design
  system, offline cache, subscription data, subscription UI, security, sketch characters) and gave each lane its own git
  worktree, so lanes could not overwrite each other's files. Each lane had a written brief with the decisions already made
  and the tests it had to add.
- **Review before merge.** No lane's report was taken on trust: every diff was reviewed before it went to main, and its
  tests were rerun on main before the merge. Decisions and API gaps were logged as the work went. DECISIONS.md and API_NOTES.md are built from that log.
- **Proving tests can fail.** For the behaviours the brief cares about most, I removed or broke the guard on purpose and
  checked that the test fails (listed below).
- **Reuse of my own code.** Some design system and test helper code is adapted from my own earlier projects. That
  provenance is in [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md), along with the Apache and MIT sources I adapted.

## Where generated output was wrong and got corrected

1. **Interceptor based fake backend, rejected.** The first design for the fake was an OkHttp interceptor returning canned
   responses. A short circuited 401 never reaches OkHttp's `Authenticator`, so the real refresh path would not have run,
   and timeouts would have been faked. I moved the fake to an in process `MockWebServer`, so the real interceptors,
   `Authenticator`, serialization and read timeouts all run.
2. **"Offline" mode that never failed.** My first offline fake closed the connection before sending a response. OkHttp
   retried it transparently, so a `Once` failure never reached the app. A test caught it, and the fix closes the socket
   mid response.
3. **Paging tests that hung.** `asSnapshot` combined with `cachedIn(viewModelScope)` hung under the main dispatcher rule.
   I switched the tests to a small `AsyncPagingDataDiffer` based collector.
4. **Subscriptions tab crash on a device.** The first repository version combined the cache flow with `Pager.flow`.
   That re emitted `PagingData` and crashed the tab on a device. I changed it to overlay the cache per item, and added a
   regression test (commit "Fix subscriptions list crash").
5. **A story screen inside the design system, rejected.** A proposal put the story detail screen in `:core:designsystem`.
   I rejected it: a design system should not hold a domain screen, and three entry points (feed, matches, push) share it.
   It became its own `:feature:story` module.
## Alternatives I considered and ruled out by design

These were decided before or while writing the code, not fixed after the fact.

6. **Deprecated `security-crypto`.** I did not use it to seal the push token. I wrote `SecretBox`
   (AES-256-GCM, Android Keystore key, field name as associated data) and a test that the file on disk has no plaintext.
7. **`UUID.fromString` for push parsing.** It accepts strings like `1-1-1-1-1`. `PushTarget.parse` uses a
   canonical UUID pattern, and `PushTargetTest` includes that case.
8. **A `SupervisorJob` in a ViewModel for delete.** It dies when the ViewModel clears, so a pending delete
    could be lost. The commit goes through `SubscriptionControls` on the app scope.
9. **A PATCH that could carry `is_paused`.** The editor must not send it. I made the diff never write it
    and forced the original paused value before diffing, with a wire test.

Two patterns I also avoided on purpose, because they are common and wrong here: reverting a failed toggle to `!enabled`
(wrong under rapid taps; `PauseCoordinator` reverts to the last server confirmed value), and debounce then collect for
search (a slow old request can overwrite a newer one; I used `flatMapLatest`).

## Tests I deliberately broke

| Guard I removed or changed | What failed |
|---|---|
| The single flight guard in `SessionManager` | three tests, including the 10 parallel call test |
| `flatMapLatest` swapped for `flatMapMerge` in search | the stale result test |
| A `PendingIntent` made mutable | `ManifestPolicyTest` |
| One colour changed in the dark palette (`primaryContainer`) | `verifyRoborazziDebug`, with the screens that use it listed as failures |

## What I did not verify

- Certificate pinning has not been tested against a real host; the unit test uses a local TLS server.
- Real push delivery from the Firebase console, and the Crashlytics console. Both need a Firebase project of my own;
  the committed `google-services.json` is a placeholder. Everything up to the device was run on the emulator: the seeded
  push fired from the debug console and tapped in the shade, and the links tested in the foreground, in the background
  and force stopped.
- The release build with R8 was launched on the emulator once, after the push work. I have not re-launched it since the
  onboarding and sketch work; the debug builds were.
- Animations were recorded on an emulator. Its GL renderer draws small stray rectangles on some of the pencil lines
  (the Vulkan renderer does not), so I recorded with Vulkan. I have not seen the sketches on a physical phone.
- The jank and ANR questions are not measured. No ANR dialog appeared in this round, but I did not capture a trace.
- The undo bug (an undone delete deleting itself again) was found on a device. I could not make a Robolectric test fail on
  it, so it has no regression test. I checked the fix on the emulator, with the debug logs showing no second delete.
- TalkBack was not walked by hand. Semantics are asserted in the UI tests (descriptions, roles, the scene budget).
