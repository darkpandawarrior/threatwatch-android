# Third-party notices

Code adapted from other projects, and two libraries added for the UI. Each entry names the source, the licence and what
was changed. Code from the author's own projects ([kmp-toolkit](https://github.com/darkpandawarrior/kmp-toolkit),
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

Licence text: https://www.apache.org/licenses/LICENSE-2.0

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

## Libraries added for the UI

The other dependencies are listed in `gradle/libs.versions.toml`.

| Library | Version | Licence |
|---|---|---|
| `androidx.graphics:graphics-shapes` | 1.1.0 | Apache-2.0 |
| `androidx.core:core-splashscreen` | 1.2.0 | Apache-2.0 |

## Sketch engine (hand-drawn look)

| File here | Source | Licence | Change |
|---|---|---|---|
| `core/designsystem/.../sketch/RoughGenerator.kt` | rough.js: `src/renderer.ts` (`line`, `linearPath`, `polygon`, `rectangle`, `curve`, `ellipse`, `_doubleLine`, `_line`, `_curve`, `_computeEllipsePoints`), `src/math.ts` (`Random`), `src/fillers/hachure-filler.ts`, `src/fillers/scan-line-hachure.ts` | MIT, Copyright (c) 2019 Preet Shihn | Ported to Kotlin; output is a flat float op list instead of SVG ops; one generator instance owns the seeded random stream; arcs, SVG path input and the other fill styles were not ported |
| `core/designsystem/.../sketch/RoughGenerator.kt` (`HachureFill`) | hachure-fill: `src/hachure.ts` (`hachureLines`) | MIT, Copyright (c) 2023 Preet Shihn | Ported to Kotlin; rotation works on copies instead of mutating the input polygons |

No maintained Kotlin or Compose port of rough.js exists on GitHub (searched at the time of writing), so the port is from the
JavaScript sources. Everything else under `sketch/` (pen and path cache, boil clock, draw-on, skeleton and pose library,
props, scenes) is original to this app.

rough.js licence text (hachure-fill is identical apart from the year):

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
