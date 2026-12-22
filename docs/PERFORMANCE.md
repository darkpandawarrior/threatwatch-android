# Performance: baseline profile and startup benchmark

The `:baselineprofile` module holds one recorded journey and one startup benchmark. Both need a device or an emulator.

## What the journey does

`Journey.kt` runs the first minute of a reader: launch (skipping the intro the first time), scroll the feed down and up,
pull to refresh so the guard reacts, open a story and go back, open the Subscriptions tab and return to Feed. It turns the
system animation scales on for the run and puts them back after, because the emulator I used ships with them off, which the
app treats as reduced motion and so would leave the animated drawing code out of the profile.

## Generate the profile

```
./gradlew :app:generateBaselineProfile        # about 10 minutes the first time, emulator running
python3 baselineprofile/trim-profile.py       # keeps our code and libraries without their own profile
```

The result is committed at `app/src/main/generated/baselineProfiles/` (`baseline-prof.txt` and `startup-prof.txt`, about
1.3 MB each after trimming, 11,574 lines; the raw output was 43,914 lines and 4.8 MB). It ships in both flavors because the
classes are the same; the journey runs on the fake flavor so no server is needed.

## Run the benchmark

```
./gradlew :baselineprofile:connectedBenchmarkReleaseAndroidTest \
  -Pandroid.testInstrumentationRunnerArguments.androidx.benchmark.suppressErrors=EMULATOR
```

The benchmark library refuses to run on an emulator because the numbers are not representative. The flag overrides that
check; leave it off on a real device.

## What I measured

Emulator `harness_api37` (API 37, arm64, host Mac), release build, cold start, `timeToInitialDisplayMs`, 5 iterations each:

| Run | Without profile (median / min / max) | With profile (median / min / max) |
|---|---|---|
| Profile from the journey with animations off (first recording) | 267.2 / 243.7 / 277.8 ms | 267.3 / 246.6 / 461.0 ms |
| Profile from the final journey (animations on, pull to refresh) | 311.4 / 287.8 / 369.7 ms | 254.7 / 225.0 / 356.2 ms |

I do not claim a speed-up from this. The first pair is a tie. The second pair shows the profile about 18% faster at the
median, but the spread inside each set (up to 100 ms) is larger than I can separate with five runs, and the without
profile median moved 44 ms between the two sessions with no change to that build. An emulator is not a phone. Treat the
profile as in place and the gain as unproven until it is run on a real device with more iterations.
