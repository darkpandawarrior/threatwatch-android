# Performance: baseline profile and startup benchmark

The `:baselineprofile` module holds one scripted journey and one startup benchmark. Both need a device or an emulator.

## What the journey does

`Journey.kt` covers a reader's first minute: launch (skipping the intro the first time), scroll the feed down and up,
pull to refresh so the guard reacts, open a story and go back, open the Subscriptions tab and return to Feed. It turns the
system animation scales on for the run and restores them afterwards. My emulator had them off, which the app treats as
reduced motion, so the animated drawing code would have been missing from the profile.

## Generate the profile

```
./gradlew :app:generateBaselineProfile        # needs a running device or emulator
python3 baselineprofile/trim-profile.py       # keeps our code and libraries without their own profile
```

The result is committed at `app/src/main/generated/baselineProfiles/` (`baseline-prof.txt` and `startup-prof.txt`, about
1.3 MB and 11,574 lines each after trimming; about 4.8 MB before). It ships in both flavors because the classes are the
same. The journey runs on the fake flavor, so it needs no server.

## Run the benchmark

```
./gradlew :baselineprofile:connectedBenchmarkReleaseAndroidTest \
  -Pandroid.testInstrumentationRunnerArguments.androidx.benchmark.suppressErrors=EMULATOR
```

The benchmark library refuses to run on an emulator because the numbers are not representative. The flag overrides that
check; leave it off on a real device.

## What I measured

API 37 arm64 emulator on a Mac, release build, cold start, `timeToInitialDisplayMs`, 5 iterations each:

| Run | Without profile (median / min / max) | With profile (median / min / max) |
|---|---|---|
| Profile from the journey with animations off (first recording) | 267.2 / 243.7 / 277.8 ms | 267.3 / 246.6 / 461.0 ms |
| Profile from the final journey (animations on, pull to refresh) | 311.4 / 287.8 / 369.7 ms | 254.7 / 225.0 / 356.2 ms |

I do not claim a speed-up from this. The first pair is a tie. In the second, the profile's median is about 18% lower, but
the 57 ms gap is smaller than the spread inside each set (82 ms without, 131 ms with). The median without a profile also
moved 44 ms between the two sessions. The profile is in place; the gain is unproven until it is measured on a real device
with more iterations.
