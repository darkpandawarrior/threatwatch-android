# AI usage

AI tools wrote most of the code, tests and documents in this repository. I am responsible for all of it.

## Tools and time

- Claude Code (Anthropic), with Claude Opus for planning and review and Claude Sonnet for most of the building.
- Codex (OpenAI) for the first version of one part, the domain module.
- The history starts on 21 December 2026 at 22:15 and reached 300 commits by 22 December at 20:52, about 22 and a half
  hours later. `git log` has the current figures.

## How the work was done

- A written plan came first: module layout, the hard parts, the test to prove each, and a table from each line of the
  task to a proof. I chose the stack and the multi-module style from options the AI laid out.
- Several agents worked in parallel, each in its own git worktree with a written brief. That is why commits land in
  batches.
- Most review was done by a second AI pass, not by a person. Tests were run again instead of taking the first agent's
  word.
- Commit messages and the author email address were tidied before the first push. No commits were squashed.
- A few commits are marked `wip` and say they were not compiled or tested: the computer ran short of disk, too little to
  build. The combined tree was built and tested afterwards.
- Some code is adapted from my own earlier projects and from open source
  ([THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md)).

## Mistakes that mattered, and how they were found

1. **The app froze, and the emulator got the blame.** "Not responding" dialogs on the emulator were put down to a busy
   machine. A freeze on a real phone then showed an app bug: an elevation on a morphing shape hung the render thread.
   Found from the phone's stack trace ([DECISIONS.md](DECISIONS.md#a-shadow-that-froze-a-real-phone)).
2. **A fix for a damaged session file signed people in.** The first fix treated an unreadable flag as signed in. A
   verification pass caught it; the test was seen to fail, then pass.
3. **The feed said LIVE and never checked.** It never fetched again by itself, and the fake never published a story, so
   the status was decoration. Found by reading the code while planning motion for the screens. The status now comes from
   the last answered check.
4. **A redesign that looked still.** I rejected it, and the dial, clock and radar motion followed.
5. **The guard disappeared** from the feed in a header change and had to be brought back.
6. **The feed jumped away from the row being read** as the saved list grew. The paging proof over 10,000 stories counted
   the jumps.
7. **Alerts and requests had no working ceiling.** Past 50 alerts Android would drop the newest, and a network that
   dropped and returned during an outage could ask again on every return. The seeded push and live check proofs led to
   both fixes.

## Where output was rejected or corrected

- A fake backend built as an OkHttp interceptor: a short circuited 401 never reaches the `Authenticator`, so the refresh
  path would not run. It is now a `MockWebServer`.
- An offline mode that closed the connection before sending: OkHttp retried silently. A test caught it.
- The Subscriptions tab crashed because the cache flow was combined with `Pager.flow`. Fixed per item, with a
  regression test.
- Story detail inside `:core:designsystem` was rejected; it became `:feature:story`.
- Sign out queued the device revoke as background work that would run without a session. A review of documents against
  code caught it; the test had only checked that the job was scheduled.

## Checks that can fail

Each guard was broken on purpose, by an agent, to see a test fail.

| Guard removed or changed | What failed |
|---|---|
| The single flight guard in `SessionManager` | three tests, including ten parallel calls |
| `flatMapLatest` swapped for `flatMapMerge` in search | the stale result test |
| A `PendingIntent` made mutable | `ManifestPolicyTest` |
| One dark palette colour changed | `verifyRoborazziDebug` |

## Not verified

- Certificate pinning against a real host, or anything else against a real backend.
- A real push with the app in the foreground or background on a phone, or from the Firebase console form.
- Pause from the notification, app lock, the tile, Listen, Share and offline use on a phone.
- Performance of the final build on a phone. The moving screens were measured on build `14c9d21`
  ([docs/PERFORMANCE.md](docs/PERFORMANCE.md)); the fix for their not resting was not measured.
- The final build on a phone at all, including the widget, the dropped push after sign out and the sideways layout.
- The scale proofs on a device. They ran on a Mac under the JVM and Robolectric
  ([docs/PERFORMANCE.md](docs/PERFORMANCE.md#scale-proofs)).
- TalkBack walked by hand. Semantics are asserted in UI tests.
- The undo bug (an undone delete deleting itself again) has no regression test; no Robolectric test could be made to
  fail on it. The fix was checked on an emulator.
