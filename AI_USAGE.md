# AI usage

I used AI coding tools heavily on this project. They wrote most of the code, tests and docs, and I am responsible for
every line. Below is how I used them and where their output, or an early design, was rejected or corrected. The examples
come from working logs and the commit history.

## How I worked

- Work started from a written plan: the module layout, the hard parts (token refresh, search, pause, PATCH diffing,
  partial failure, push routing), the test that would prove each one, and a table mapping every line of the brief to a
  part of the work and a proof. I made the module and stack decisions.
- Several AI agents worked in parallel on separate parts: network and fake backend, domain, feed and design system,
  offline cache, subscription data, subscription UI, security and the sketch characters. Each had its own copy of the
  checkout, so they could not overwrite each other's files, and a written brief with the decisions already made and the
  tests to add.
- An agent's report of its own work was not accepted as proof. Diffs were reviewed before they went to main, mostly by a
  second AI pass, and the tests were rerun instead of trusting the first agent's result.
- Decisions and API gaps were logged as the work went. [DECISIONS.md](DECISIONS.md) and [API_NOTES.md](API_NOTES.md)
  are built from that log.
- For behaviours the brief cares most about, the guard was broken or removed on purpose, by an agent, to check that a
  test fails (table below).
- Some design system, ViewModel and test helper code is adapted from my own earlier projects.
  [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md) records that, along with the Apache and MIT sources.

## Where output was rejected or corrected

1. The first design for the fake backend was rejected: an OkHttp interceptor returning canned responses. A short-circuited
   401 never reaches OkHttp's `Authenticator`, so the real refresh path would not have run, and timeouts would have been
   faked. The fake is now an in-process `MockWebServer`, so the real interceptors, `Authenticator`, serialization and
   read timeouts all run.
2. The first "offline" fake closed the connection before sending a response. OkHttp retried it transparently, so a
   `Once` failure never reached the app. A test caught it, and the fix closes the socket mid-response.
3. Paging tests hung: `asSnapshot` combined with `cachedIn(viewModelScope)` never finished under the main dispatcher
   rule. They now use a small collector based on `AsyncPagingDataDiffer`.
4. The Subscriptions tab crashed on the emulator. The first repository version combined the cache flow with `Pager.flow`,
   which re-emitted `PagingData`. The cache is now overlaid per item, with a regression test (commit "Fix subscriptions
   list crash").
5. A proposal to put the story detail screen in `:core:designsystem` was rejected. A design system should not hold a
   domain screen, and feed, matches and push all open it. It became its own `:feature:story` module.
6. Device revoke on sign out was queued as background work, which could start after the session had ended and get 401. A review of
   the docs against the code caught it, because the existing test checked only that the job was scheduled. The call now
   completes before the session ends ([DECISIONS.md](DECISIONS.md#sign-out-and-device-revoke)).

## Alternatives ruled out by design

These were decided before or while the code was written, so they were never bugs to fix.

- The deprecated `security-crypto` library is not used. `SecretBox` seals the push token (AES-256-GCM, Android Keystore
  key, field name as associated data), and a test checks that the file on disk has no plaintext.
- `UUID.fromString` is not used to parse push ids, because it accepts strings like `1-1-1-1-1`. `PushTarget.parse` uses
  a canonical UUID pattern, and `PushTargetTest` includes that case.
- A pending delete must not be lost when the ViewModel clears. The normal commit is non-cancellable, and on clear
  `SubscriptionControls.deleteDetached` sends it on the app scope.
- The editor's PATCH must never carry `is_paused`. The editor puts the original value back before diffing, the patch
  serializer never writes the key, and a wire test checks that.
- A failed pause toggle does not revert to `!enabled`, which is wrong under rapid taps. `PauseCoordinator` reverts to the
  last value the server confirmed.
- Search does not debounce and then collect, because a slow old request can overwrite a newer one. It uses
  `flatMapLatest`.

## Tests broken on purpose

| Guard removed or changed | What failed |
|---|---|
| The single-flight guard in `SessionManager` | three tests, including the 10 parallel calls test |
| `flatMapLatest` swapped for `flatMapMerge` in search | the stale result test |
| A `PendingIntent` made mutable | `ManifestPolicyTest` |
| One colour changed in the dark palette (`primaryContainer`) | `verifyRoborazziDebug`, listing the screens that use it |

## What I did not verify

- Certificate pinning has not been tested against a real host. The unit test uses a local TLS server.
- Push on a physical phone, and a push sent from the Firebase console's own form. What was run, by an agent driving
  the emulator: a real FCM data message through the HTTP v1 API, to API 37, with the app process killed. The notification posted, and tapping it
  opened the three seeded stories.
- The R8 release build was run on the emulator, including for the Crashlytics check. I have not walked every screen of it
  since the onboarding and sketch work.
- Animations were recorded on an emulator. Its GL renderer draws small stray rectangles on some of the pencil lines (the
  Vulkan renderer does not), so I recorded with Vulkan. I have not seen the sketches on a physical phone.
- Jank and ANRs are not measured. No ANR dialog appeared in this round, but I did not capture a trace.
- The undo bug (an undone delete deleting itself again) was found on the emulator. No Robolectric test could be made to
  fail on it, so it has no regression test. The fix was checked on the emulator, where the debug logs showed no second delete.
- TalkBack was not walked by hand. Semantics are asserted in the UI tests (descriptions, roles, the scene budget).
