# Performance

## On a real phone

### The latest build measured

Build `aec0c7f`, fake flavor, minified release, Galaxy S26 Ultra, Android 17, 23 December 2026 from 18:29 to 18:38 IST.
App code changed a little after it, and the final build `8782e7f` was not timed. The screen was read again and again
until the text was there, so the times for text are upper bounds.

| Measure | Result |
|---|---|
| cold start, five in a row | 287, 151, 130, 125 and 128 ms; the first followed the install |
| 12 quick scroll cycles on Now, 220 frames | 5 janky frames (2.27%), p50 6 ms, p99 8 ms |
| headline on Now written by the model, from launch | within 8.9 s; two sentences shown, one left out by the check |
| typed words to filter chips, the model added names | 6.2 s, and 5.0 s on the build before |
| typed words to filter chips, the model added nothing and the plain reading stayed | 4.1 s |

220 frames is a small sample. Frames drawn while nobody touches the phone, memory and battery were not measured on this
build.

### Older builds

Galaxy S26 Ultra, Android 17, minified release builds, 22 and 23 December 2026. Each row is the build named. `14c9d21`
is the first with the moving watch dial, radar and subscription screens. The `6892dd3` rows are the fake flavor, on
23 December at about 02:20 to 02:30 IST. The `30b2518` rows are the fake flavor, on 23 December from 12:11 to 12:16
IST. App code changed after that build, so its rows do not describe the final app.

| Build | Measure | Result |
|---|---|---|
| `5bbb95e` (before the freeze fix) | scroll cycles | froze in the first cycle, one "not responding" report |
| `3db9e91` (freeze fix) | 60 scroll cycles, 11,781 frames | 0 freezes, 0.77% janky, p50 5 ms, p99 10 ms |
| `5bbb95e`, `3db9e91` | cold start, median | 156 ms, 152 ms |
| `9f4880f` | 20 scroll cycles | 0 freezes, 1.34% janky, p99 10 ms |
| `9f4880f` | frames drawn in 10 s with nobody touching | 627 |
| `ff052c0` | app start | 192 ms |
| `ff052c0` | frames drawn in 10 s with nobody touching | 10 |
| `ff052c0` | 12 scroll cycles | 0 freezes, 2.25% janky, p99 11 ms |
| `14c9d21` | app start | 160 ms |
| `14c9d21` | 30 scroll cycles, 5,969 frames | 0 freezes, 1.76% janky, p50 5 ms, p99 10 ms |
| `14c9d21` | frames drawn in 10 s with nobody touching, two readings | 293, 300 |
| `6892dd3` | cold start, `am start -W` TotalTime after a force stop, one reading | 248 ms |
| `6892dd3` | frames drawn in 10 s while the screen was moving | 300 |
| `6892dd3` | frames drawn in 10 s after a minute untouched, a new story arriving in between | 60 |
| `6892dd3` | 30 scroll cycles, 5,695 frames | 0 freezes, 0.25% janky, p50 5 ms, p95 5 ms, p99 10 ms |
| `30b2518` | cold start, one reading | 259 ms |
| `30b2518` | frames drawn in 10 s while the screen was moving | 302 |
| `30b2518` | frames drawn in 10 s after a minute untouched | 49 |
| `30b2518` | 30 scroll cycles, 5,700 frames | 0 freezes, 1.89% janky, p50 5 ms, p90 7 ms, p95 9 ms, p99 14 ms |

The `14c9d21` frame count with nobody touching is a fault: the screen never rested, because each new story woke it for
60 seconds. A story now wakes it for 6. On `6892dd3` the screen did rest: 60 frames in the 10 s, during which the feed
went from 80 to 81 stories. `30b2518` drew 49; whether a story arrived in that time is not known. A 10 s confirmed to
have no new story was not caught on the phone; the emulator drew 21 frames after a
minute untouched (`505c1f8`, below).

## On an emulator

Emulator, Android 17 (API 37, `google_apis`, no window) on a Mac, the night of 22 to 23 December 2026, build `505c1f8`.
These are not phone numbers: do not compare them with the table above. They were not measured again after the later
widget, offline header and layout fixes.

| Build type | Measure | Result |
|---|---|---|
| release | cold start, `am start` TotalTime, three launches | 191, 167, 148 ms |
| release | frames drawn in 10 s on the freshly opened feed | 290 |
| release | frames drawn in 10 s after a minute untouched | 21 |
| release | 20 scroll cycles, 1,676 frames | 0 freezes, 5.55% janky, p99 32 ms |
| debug | 10,000 stories, 23 scroll cycles, 1,592 frames | 0 freezes, 9.99% janky, p50 17 ms, p99 26 ms |
| debug | stress run over that data, seed 40648 | 200 steps passed, every switch matched the server |

## Scale proofs

Long seeded tests, run with `./gradlew scaleTest`. These results are from the code of commit `7bb961c` on 23 December
2026, run on a Mac with JDK 25: plain JVM and Robolectric. They are not device timings.

| Proof | What was done | Result | Seed |
|---|---|---|---|
| Paging, `PagingScaleTest` | 10,000 stories served, read down to the 2,000th, back up, again after a restart offline, then to the end, with 12 published while reading | 9,988 saved, 4,060 KB, at most 2,028 rows held, 0 jumps | 6006 |
| Search, `SearchScaleTest` | 2,000 changing queries with slow replies | 0 stale answers shown | 7007 |
| Token refresh, `TokenRefreshScaleTest` | 50 rounds of 100 parallel calls | one refresh in each round | 1001 |
| Pause, `PauseScaleTest` | 1,000 taps with 18 restarts, 37 rejected writes and 124 lost replies | 0 switches wrong after a refresh, 10 wrong before one | 2002 |
| Subscriptions, `SubscriptionsScaleTest` | 500 on the list screen | 5 rows built, one ticker | 8008 |
| Cadence, `CadenceScaleTest` | 604 time zones, 175,480 cases | 0 differences between the preview and the fake server | 3003 |
| Push, `PushScaleTest` | 200 pushes | at most 24 alerts shown | 4004 |
| Live check, `LiveCheckScaleTest` | 10 days on virtual time | 399 to 802 requests a day, never under 60 s apart | 5005 |
| Whole app, `GraphWalkScaleTest` | 250 screen steps beside a stress run | no crash | 9009 |

`ScreensScaleTest` also puts 10,000 stories and 500 subscriptions through the real screens: 250 scroll steps with no
jump, at most 26 cards built at once, then a filter, a sort and a search from the Ask bar. It takes no seed.

What they do not prove:

- Nothing about speed, frames, memory use or battery on a phone. The phone figures [above](#on-a-real-phone) come from
  other runs, and none of them measured memory or battery or used this much data.
- Nothing about a real backend. The server is the fake one, written for this app, so the cadence result says that two
  pieces of our own code agree.
- A seed fixes the choices a walk makes. How replies interleave is real time, so two runs of one seed can differ.
- The feed has no fixed cap on stories held in memory. It held 2,028 at most here, and can grow to the whole saved copy.
- A switch can show the wrong state until the next refresh when the reply to a write is lost.
- CI does not run them.

## Baseline profile and startup benchmark

The `:baselineprofile` module holds one scripted journey and one startup benchmark. Both need a device or an emulator.

### What the journey does

`Journey.kt` covers a reader's first minute: launch (skipping the intro the first time), scroll the feed down and up,
pull to refresh, open a story and go back, open the Watches tab and return to Now. It turns the
system animation scales on for the run and restores them afterwards. The emulator used had them off, which the app treats as
reduced motion, so the animated drawing code would have been missing from the profile.

The committed profile was generated before the current feed, radar and subscription screens, and before the Ask bar.

### Generate the profile

```
./gradlew :app:generateBaselineProfile        # needs a running device or emulator
python3 baselineprofile/trim-profile.py       # keeps our code and libraries without their own profile
```

The result is committed at `app/src/main/generated/baselineProfiles/` (`baseline-prof.txt` and `startup-prof.txt`, about
1.2 MB and 11,574 lines each after trimming; about 4.8 MB before). The two files are identical, so the startup profile
adds nothing over the baseline profile. It ships in both flavors because the classes are the
same. The journey runs on the fake flavor, so it needs no server.

### Run the benchmark

```
./gradlew :baselineprofile:connectedBenchmarkReleaseAndroidTest \
  -Pandroid.testInstrumentationRunnerArguments.androidx.benchmark.suppressErrors=EMULATOR
```

The benchmark library refuses to run on an emulator because the numbers are not representative. The flag overrides that
check; leave it off on a real device.

### Benchmark results on an emulator

API 37 arm64 emulator on a Mac, release build, cold start, `timeToInitialDisplayMs`, 5 iterations each:

| Run | Without profile (median / min / max) | With profile (median / min / max) |
|---|---|---|
| Profile from the journey with animations off (first recording) | 267.2 / 243.7 / 277.8 ms | 267.3 / 246.6 / 461.0 ms |
| Profile from the final journey (animations on, pull to refresh) | 311.4 / 287.8 / 369.7 ms | 254.7 / 225.0 / 356.2 ms |

No speed up is claimed from this. The first pair is a tie. In the second, the profile's median is about 18% lower, but
the 57 ms gap is smaller than the spread inside each set (82 ms without, 131 ms with). The median without a profile also
moved 44 ms between the two sessions. The profile is in place; the gain is unproven until it is measured on a real device
with more iterations.
