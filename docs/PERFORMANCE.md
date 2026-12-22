# Performance

## On a real phone

Galaxy S26 Ultra, Android 17, minified release builds, 22 December 2026. Each row is the build named. `14c9d21` is the
first with the moving watch dial, radar and subscription screens. The final build is measured separately and its numbers
are not here yet.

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

The last row is a fault: the screen never rested, because each new story woke it for 60 seconds. A story now wakes it
for 6. That change has not been measured on a phone.

## Baseline profile and startup benchmark

The `:baselineprofile` module holds one scripted journey and one startup benchmark. Both need a device or an emulator.

### What the journey does

`Journey.kt` covers a reader's first minute: launch (skipping the intro the first time), scroll the feed down and up,
pull to refresh, open a story and go back, open the Subscriptions tab and return to Feed. It turns the
system animation scales on for the run and restores them afterwards. The emulator used had them off, which the app treats as
reduced motion, so the animated drawing code would have been missing from the profile.

The committed profile was generated before the current feed, radar and subscription screens.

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

### Emulator results

API 37 arm64 emulator on a Mac, release build, cold start, `timeToInitialDisplayMs`, 5 iterations each:

| Run | Without profile (median / min / max) | With profile (median / min / max) |
|---|---|---|
| Profile from the journey with animations off (first recording) | 267.2 / 243.7 / 277.8 ms | 267.3 / 246.6 / 461.0 ms |
| Profile from the final journey (animations on, pull to refresh) | 311.4 / 287.8 / 369.7 ms | 254.7 / 225.0 / 356.2 ms |

No speed up is claimed from this. The first pair is a tie. In the second, the profile's median is about 18% lower, but
the 57 ms gap is smaller than the spread inside each set (82 ms without, 131 ms with). The median without a profile also
moved 44 ms between the two sessions. The profile is in place; the gain is unproven until it is measured on a real device
with more iterations.
