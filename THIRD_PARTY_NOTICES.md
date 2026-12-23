# Third-party notices

Code adapted from other projects, and the notices for what ships in the APK. Each adapted entry names the source, the
licence and what was changed. Code from the author's own projects ([kmp-toolkit](https://github.com/darkpandawarrior/kmp-toolkit),
[Doori](https://github.com/darkpandawarrior/Doori) (formerly Mileway),
[PaymentsLab-KMP](https://github.com/darkpandawarrior/PaymentsLab-KMP) and a private project of the author) is listed for provenance only; it carries no
third-party licence.

## Adapted source files

| File here | Source | Licence | Change |
|---|---|---|---|
| `feature/feed/.../FeedScreen.kt` (search bar and pull-to-refresh wiring) | AndroidX Material 3 samples: `SearchBarSamples.kt` (`SimpleSearchBarSample`), `PullToRefreshSamples.kt` | Apache-2.0, Copyright The Android Open Source Project | Input field bound to a `TextFieldState` that feeds the ViewModel; results are the paged feed; expressive refresh indicator |
| `feature/subscriptions/.../SwipeDeleteBox.kt` | compose-samples `Jetsnack/.../cart/SwipeDismissItem.kt`; AndroidX Material 3 samples `SwipeToDismissSamples.kt` (`onDismiss`, `targetValue`) | Apache-2.0, Copyright The Android Open Source Project | Row hidden by the ViewModel (undo), one direction, animated red background and bin, `onDismiss` reports the delete |
| `feature/subscriptions/.../CadenceEditor.kt` (kind and weekday toggle rows) | AndroidX Material 3 samples `ButtonGroupSamples.kt` (`SingleSelectConnectedButtonGroupSample`), `ListSamples.kt` (expand in place) | Apache-2.0, Copyright The Android Open Source Project | Two fixed rows of connected `ToggleButton`s instead of one `FlowRow`, theme spring for the reveal |
| `core/data/.../FeedRemoteMediator.kt` | Android Paging codelab, [`GithubRemoteMediator.kt`](https://github.com/android/codelab-android-paging/blob/main/advanced/end/app/src/main/java/com/example/android/codelabs/paging/data/GithubRemoteMediator.kt) | Apache-2.0, Copyright (C) 2020 The Android Open Source Project | Offset in place of page number as the stored key, no prepend, a freshness window, offline fallback and error mapping |
| `feature/debug/.../ConnectedChoice.kt` | AndroidX Material 3 samples `ButtonGroupSamples.kt` (`SingleSelectConnectedButtonGroupSample`); the section switcher in `DebugScreen.kt` follows `FloatingToolbarSamples.kt` (`HorizontalFloatingToolbar` usage) | Apache-2.0, Copyright The Android Open Source Project | Generic over the option type, caller-supplied labels, 48dp minimum height, radio-button semantics |

Apache License 2.0 text: https://www.apache.org/licenses/LICENSE-2.0

## Own code, adapted (no third-party licence)

| File here | Source | Change |
|---|---|---|
| `core/designsystem/.../DesignTokens.kt`, `motion/MotionTokens.kt`, `component/Skeleton.kt`, `component/Primitives.kt`, `component/StatusPill.kt`, `theme/ThreatColors.kt` | kmp-toolkit `designsystem` | Package renamed, KMP removed, trimmed to used tokens, expressive springs, resource strings |
| `core/designsystem/.../component/StatusTone.kt` | PaymentsLab-KMP | Ported |
| `core/data/.../push/NotificationChannelManager.kt` | kmp-toolkit feedback module (channel manager) | Ported |
| `core/designsystem/.../motion/ReducedMotion.kt` | kmp-toolkit `designsystem` (`ReducedMotion` + android actual) | Live `ANIMATOR_DURATION_SCALE` observer, expect/actual removed |
| `core/designsystem/.../state/ScreenStateContent.kt` | Doori `ScreenStateContent` and kmp-toolkit `ScreenState` | Kind-keyed cross-fade, Android string resources, trimmed states |
| `core/designsystem/.../motion/SharedBounds.kt`, `app/.../AppRoot.kt` (shared transition layout) | Mileway `WhatsNewSharedBounds`, `MilewayAppRoot` | Story keys, `SharedScopes` holder, reduced-motion no-op |
| `core/uitest/.../BannerLiveRegionTest.kt` (`liveRegion` matcher) | kmp-toolkit `designsystem` (`StatusBannerUiTest`) | Matcher copied; the test renders this app's error state and banners with the JUnit 4 rule on Robolectric |
| `core/testing/.../MainDispatcherRule.kt` | Doori `MainDispatcherRule` | Package renamed |
| `core/designsystem/.../component/SearchPickerSheet.kt` | Doori `SearchablePickerSheet` (`PickerScaffold`) | Made public and stateless (the ViewModel owns the query), local-filter and async variants dropped, resource strings |
| `feature/subscriptions/.../SubscriptionsViewModel.kt` (undo window) | A private project of the author, `PipelineViewModel` (`beginPendingTriage`) | The commit goes through `SubscriptionControls` so it survives the ViewModel; the snackbar is a function of the pending state; failure restores the row |
| `feature/subscriptions/.../SubscriptionEditorViewModel.kt` (type-ahead `options`) | Doori `MasterSearchViewModel` | One query flow per filter field, `flatMapLatest` over `NewsRepository.filterOptions`, per-field failure and retry |

## What ships in the APK

The same list as the app's "Open source licences" page, taken from the release runtime classpath of both flavors.
The Android Software Development Kit License is at https://developer.android.com/studio/terms.
Versions are in `gradle/libs.versions.toml`. Code vendored inside Google's Play services and Firebase libraries is
covered by the notices in those libraries and is not listed here.

| Component | Licence |
|---|---|
| AndroidX (including `graphics-shapes` and `core-splashscreen`), Jetpack Compose and Material components | Apache-2.0 |
| Kotlin, kotlinx.coroutines, kotlinx.serialization and the JetBrains annotations | Apache-2.0 |
| Dagger and Hilt, `javax.inject`, Jakarta Dependency Injection | Apache-2.0 |
| OkHttp, Okio, Retrofit, and MockWebServer (fake flavor only) | Apache-2.0 |
| Firebase Cloud Messaging, Crashlytics and Google DataTransport | Apache-2.0 |
| Guava, JSpecify, Error Prone annotations, J2ObjC annotations, FindBugs JSR-305 annotations | Apache-2.0 |
| Google Analytics for Firebase and Google Play services | Android Software Development Kit License |
| ML Kit GenAI Prompt API and the ML Kit common libraries | [ML Kit Terms of Service](https://developers.google.com/ml-kit/terms) |
| ML Kit GenAI schema | Android Software Development Kit License |
| rough.js and hachure-fill (Kotlin ports, below) | MIT |
| Checker Framework qualifiers (`checker-qual`), Copyright 2004-present by the Checker Framework developers | MIT |
| Protocol Buffers Lite (`protobuf-lite`), repackaged by AndroidX DataStore and Glance, Copyright 2008 Google Inc. | BSD-3-Clause |
| [Public Suffix List](https://publicsuffix.org/list/public_suffix_list.dat), compiled and bundled by OkHttp | Mozilla Public License 2.0 |

protobuf-lite licence text:

```
Copyright 2008 Google Inc.  All rights reserved.

Redistribution and use in source and binary forms, with or without
modification, are permitted provided that the following conditions are
met:

    * Redistributions of source code must retain the above copyright
notice, this list of conditions and the following disclaimer.
    * Redistributions in binary form must reproduce the above
copyright notice, this list of conditions and the following disclaimer
in the documentation and/or other materials provided with the
distribution.
    * Neither the name of the copyright holder nor the names of its
contributors may be used to endorse or promote products derived from
this software without specific prior written permission.

THIS SOFTWARE IS PROVIDED BY THE COPYRIGHT HOLDERS AND CONTRIBUTORS
"AS IS" AND ANY EXPRESS OR IMPLIED WARRANTIES, INCLUDING, BUT NOT
LIMITED TO, THE IMPLIED WARRANTIES OF MERCHANTABILITY AND FITNESS FOR
A PARTICULAR PURPOSE ARE DISCLAIMED. IN NO EVENT SHALL THE COPYRIGHT
HOLDER OR CONTRIBUTORS BE LIABLE FOR ANY DIRECT, INDIRECT, INCIDENTAL,
SPECIAL, EXEMPLARY, OR CONSEQUENTIAL DAMAGES (INCLUDING, BUT NOT
LIMITED TO, PROCUREMENT OF SUBSTITUTE GOODS OR SERVICES; LOSS OF USE,
DATA, OR PROFITS; OR BUSINESS INTERRUPTION) HOWEVER CAUSED AND ON ANY
THEORY OF LIABILITY, WHETHER IN CONTRACT, STRICT LIABILITY, OR TORT
(INCLUDING NEGLIGENCE OR OTHERWISE) ARISING IN ANY WAY OUT OF THE USE
OF THIS SOFTWARE, EVEN IF ADVISED OF THE POSSIBILITY OF SUCH DAMAGE.
```

## Sketch engine (hand-drawn look)

| File here | Source | Licence | Change |
|---|---|---|---|
| `core/designsystem/.../sketch/RoughGenerator.kt` | rough.js: `src/renderer.ts` (`line`, `linearPath`, `polygon`, `rectangle`, `curve`, `ellipse`, `_doubleLine`, `_line`, `_curve`, `_computeEllipsePoints`), `src/math.ts` (`Random`), `src/fillers/hachure-filler.ts`, `src/fillers/scan-line-hachure.ts` | MIT, Copyright (c) 2019 Preet Shihn | Ported to Kotlin; output is a flat float op list instead of SVG ops; one generator instance owns the seeded random stream; arcs, SVG path input and the other fill styles were not ported |
| `core/designsystem/.../sketch/RoughGenerator.kt` (`HachureFill`) | hachure-fill: `src/hachure.ts` (`hachureLines`) | MIT, Copyright (c) 2023 Preet Shihn | Ported to Kotlin; rotation works on copies instead of mutating the input polygons |

No maintained Kotlin or Compose port of rough.js exists on GitHub (searched at the time of writing), so the port is from the
JavaScript sources. Everything else under `sketch/` (pen and path cache, boil clock, draw-on, skeleton and pose library,
props, scenes) is original to this app.

rough.js licence text (hachure-fill and checker-qual are identical apart from the copyright line):

```
MIT License

Copyright (c) 2019 Preet Shihn

Permission is hereby granted, free of charge, to any person obtaining a copy
of this software and associated documentation files (the "Software"), to deal
in the Software without restriction, including without limitation the rights
to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
copies of the Software, and to permit persons to whom the Software is
furnished to do so, subject to the following conditions:

The above copyright notice and this permission notice shall be included in all
copies or substantial portions of the Software.

THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE
SOFTWARE.
```
