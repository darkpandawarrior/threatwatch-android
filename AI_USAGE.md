# AI usage

AI tools wrote most of the code, tests and documents in this repository. I am responsible for all of it.

## My part

I set the direction and the agents did most of the typing. I sent the first redesign back because it still looked the
same. I asked for code to be reused unless more than 70% of it had to change. I also wanted an architecture simple
enough that I could add a screen or a filter by hand.

## Tools and time

- Claude Code (Anthropic), with Claude Opus for planning and review and Claude Sonnet for most of the building.
- Codex (OpenAI) was tried once, for the domain module. Its sandbox couldn't write to the folder, so it committed
  nothing and Claude Sonnet wrote the module.
- The history starts on 21 December 2026 at 22:15. It has more than 500 commits, 361 of them on 22 December. That pace
  is several agents writing and committing at once, not one person typing.
- A script drove the emulator for the recording. The voice is the Ryan voice of the Qwen3-TTS model, run on my
  computer; it isn't mine. AI wrote the narration, and it says I for what the script did. The terminal text is drawn on afterwards from the
  script's log of the commands it ran.

## How the work was done

- A written plan came first, with module layout, the hard parts, the test to prove each, and a table from each line of the
  task to a proof. I chose the stack from options the AI laid out, and asked for a module layout I
  could explain and change. The AI proposed this one.
- Several agents worked in parallel, each in its own git worktree with a written brief. That's why commits land in
  batches.
- Work was reviewed by a second AI pass, and I read the diffs and reran the tests myself instead of taking the agents'
  word.
- Commit messages and the author email address were tidied before the first push. Nine small fixup
  commits were folded into the commits they fixed. No branch was squashed.
- One commit, `5778cbd`, says it rewrites the prose to read like one engineer. The aim was one consistent voice across
  documents written by several agents. AI did most of that writing.
- Three commits are marked `wip`. Two say they weren't compiled or tested, because the computer was short of disk. The
  combined tree was built and tested afterwards.
- Some code is adapted from my own earlier projects and from open source
  ([THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md)).

## Mistakes that mattered, and how they were found

1. **The app froze, and the emulator got the blame.** "Not responding" dialogs on the emulator were put down to a busy
   machine. A freeze on a real phone then showed an app bug: an elevation on a morphing shape hung the render thread.
   The phone's stack trace is what found it ([DECISIONS.md](DECISIONS.md#a-shadow-that-froze-a-real-phone)).
2. **A fix for a damaged session file signed people in.** The first fix treated an unreadable flag as signed in. A
   verification pass caught it; the test was seen to fail, then pass.
3. **The feed said LIVE and never checked.** It never fetched again by itself, and the fake never published a story, so
   the status was decoration. Reading the code, while planning motion for the screens, turned it up. The status now comes from
   the last answered check.
4. **A redesign that looked still.** I rejected it, and the dial, clock and radar motion followed.
5. **The stick figure guard disappeared** from the feed in a header change and had to be brought back.
6. **The feed jumped away from the row being read** as the saved list grew. The paging proof over 10,000 stories counted
   the jumps.
7. **Alerts and requests had no working ceiling.** Past 50 alerts Android would drop the newest, and a network that
   dropped and returned during an outage could ask again on every return. The seeded push and live check proofs led to
   both fixes.

The attack lab's first runs, in tests, found two more, both repaired: a pause switch left unlike the server when the
reply and the read back were both lost, and a right to left override that reached story and alert titles.

### What the emulator run found that the unit tests had missed

The unit tests were green. Then the device scripts were run on an emulator (Android 17) on the night of 22 to
23 December 2026.

8. **The home screen widget never got a headline.** The app module lacked the Hilt compiler for WorkManager, so the
   refresh worker couldn't be built on a device. The widget tests covered its store and its rows, never the factory.
   `HiltWorkerTest` now makes every `@HiltWorker` through the real one. The device script had passed this widget
   falsely, because it took the footer as success while the widget showed only "No headlines yet".
9. **Offline, the header stayed on "loading".** A saved copy under 15 minutes old makes no request, and the live check
   runs only online, so nothing told the header anything. Each half behaved as its own tests said.
   `SavedFeedStatusTest` covers the two together. The offline script had passed too: it didn't check the header.
10. **After signing in again the widget still said "signed out"** until the next hourly refresh. Found while rerunning
    the widget script for the first fix.

The run also showed a tab name broken mid word and a sideways header with little room for the list. Both are fixed.

### In the tests themselves

11. **One failed UI test failed every test after it.** It read as a feed that never loads and was first taken for an app
    fault. Frame work lost with one test's looper left Compose's main dispatcher waiting for good. `DrainFrames` now runs
    those frames, and `DrainFramesTest` covers it.
12. **A feed test was tied to 22 December.** It fixed "now" on that day while the screen takes "Today" from the phone's
    clock, so it would have failed from the next day. It now takes noon of the real day. A test of a long day also
    failed in the UTC+14 time zone, in a run from a fresh clone; `85a3ba6` keeps it on one day in every zone.

## Where output was rejected or corrected

- A fake backend built as an OkHttp interceptor: a short circuited 401 never reaches the `Authenticator`, so the refresh
  path wouldn't run. It's now a `MockWebServer`.
- An offline mode that closed the connection before sending: OkHttp retried silently. A test caught it.
- The Subscriptions tab crashed because the cache flow was combined with `Pager.flow`. Fixed per item, with a
  regression test.
- Story detail inside `:core:designsystem` was rejected; it became `:feature:story`.
- Sign out queued the device revoke as background work that would run without a session. A review of documents against
  code caught it; the test had only checked that the job was scheduled.

## Checks that can fail

An agent broke these four guards on purpose to see a test fail.

| Guard removed or changed | What failed |
|---|---|
| The single flight guard in `SessionManager` | three tests, including ten parallel calls |
| `flatMapLatest` swapped for `flatMapMerge` in search | the stale result test |
| A `PendingIntent` made mutable | `ManifestPolicyTest` |
| One dark palette colour changed | `verifyRoborazziDebug` |

## Not verified

What did run on an emulator, and on which build, is in the
[reviewer guide](docs/REVIEWER_GUIDE.md#on-an-emulator). An emulator isn't a phone. What did run on a phone, on builds
`6892dd3`, `30b2518`, `be6c535`, `aec0c7f` and `8782e7f`, is [there too](docs/REVIEWER_GUIDE.md#on-a-phone).

These did not run, or were not checked:

- On a phone: a finished map replay, a file saved by export, and Remind me in 1 hour after a tap.
- The model on the phone against hostile stories. Attack 9 uses a stand-in model that obeys the attacker.
- How often the model on the phone is right. A few questions and headlines were read, which isn't a measurement.
- An assistant calling the app functions. Only `adb` has called them.
- The debug controls in the release build on a phone, other than Sign out and Sign in (`30b2518`).
- The date on an old saved copy, seen on a phone.
- The voice of Listen. On the phone (`6892dd3`, volume at 0) it moved from sentence 1 to sentence 2 of 5, and nobody
  listened. The emulator image has no speech engine.
- TalkBack. It hasn't been run. UI tests assert semantics, and a script looked for unlabelled controls on the emulator.
- Certificate pinning against a real host, anything else against a real backend, and the `live` flavour on a device.
- A push from the Firebase console form, and a notification message to a closed app on a build later than `9f4880f`.
- Pause from the notification, app lock, the tile, Share, offline use, the widget and the dropped push after sign out
  on a phone.
- A fully quiet 10 seconds on a phone, to count the frames of a resting screen. Cold start on `6892dd3` is one reading,
  248 ms, and on `30b2518` one reading, 259 ms
  ([docs/PERFORMANCE.md](docs/PERFORMANCE.md#on-a-real-phone)).
- The scale proofs on a phone. They ran on a Mac under the JVM and Robolectric
  ([docs/PERFORMANCE.md](docs/PERFORMANCE.md#scale-proofs)).
- The undo bug (an undone delete deleting itself again) has no regression test; no Robolectric test could be made to
  fail on it. The fix was checked on an emulator.
