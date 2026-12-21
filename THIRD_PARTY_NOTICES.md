# Third-party notices

Code adapted from other projects, and libraries this app ships. Each entry names the source, the licence and what
was changed. Code from the author's own repositories (kmp-toolkit, Doori) is listed for provenance only; it carries
no third-party licence.

## Adapted source files

| File here | Source | Licence | Change |
|---|---|---|---|
| `feature/feed/.../FeedScreen.kt` (search bar and pull-to-refresh wiring) | AndroidX Material 3 samples: `SearchBarSamples.kt` (`SimpleSearchBarSample`), `PullToRefreshSamples.kt` | Apache-2.0, Copyright The Android Open Source Project | Input field bound to a `TextFieldState` that feeds the ViewModel; results are the paged feed; expressive refresh indicator |
| `feature/subscriptions/.../SwipeDeleteBox.kt` | compose-samples `Jetsnack/.../cart/SwipeDismissItem.kt`; AndroidX Material 3 samples `SwipeToDismissSamples.kt` (`onDismiss`, `targetValue`) | Apache-2.0, Copyright The Android Open Source Project | Row hidden by the ViewModel (undo), one direction, animated red background and bin, `onDismiss` reports the delete |
| `feature/subscriptions/.../CadenceEditor.kt` (kind and weekday toggle rows) | AndroidX Material 3 samples `ButtonGroupSamples.kt` (`SingleSelectConnectedButtonGroupSample`), `ListSamples.kt` (expand in place) | Apache-2.0, Copyright The Android Open Source Project | Two fixed rows of connected `ToggleButton`s instead of one `FlowRow`, theme spring for the reveal |

Licence text: https://www.apache.org/licenses/LICENSE-2.0

## Own code, adapted (no third-party licence)

| File here | Source | Change |
|---|---|---|
| `core/designsystem/.../DesignTokens.kt`, `motion/MotionTokens.kt`, `component/Skeleton.kt`, `component/Primitives.kt`, `component/StatusPill.kt`, `component/StatusTone.kt`, `theme/ThreatColors.kt` | kmp-toolkit `designsystem` | Package renamed, KMP removed, trimmed to used tokens, expressive springs, resource strings |
| `core/designsystem/.../motion/ReducedMotion.kt` | kmp-toolkit `designsystem` (`ReducedMotion` + android actual) | Live `ANIMATOR_DURATION_SCALE` observer, expect/actual removed |
| `core/designsystem/.../state/ScreenStateContent.kt` | Doori `ScreenStateContent` and kmp-toolkit `ScreenState` | Kind-keyed cross-fade, Android string resources, trimmed states |
| `core/designsystem/.../motion/SharedBounds.kt`, `app/.../AppRoot.kt` (shared transition layout) | Doori `WhatsNewSharedBounds`, `MilewayAppRoot` | Story keys, `SharedScopes` holder, reduced-motion no-op |
| `core/testing/.../MainDispatcherRule.kt` | Doori `MainDispatcherRule` | Package renamed |
| `core/designsystem/.../component/SearchPickerSheet.kt` | Doori `SearchablePickerSheet` (`PickerScaffold`) | Made public and stateless (the ViewModel owns the query), local-filter and async variants dropped, resource strings |
| `feature/subscriptions/.../SubscriptionsViewModel.kt` (undo window) | HireSignal `PipelineViewModel` (`beginPendingTriage`) | The commit goes through `SubscriptionControls` so it survives the ViewModel; the snackbar is a function of the pending state; failure restores the row |
| `feature/subscriptions/.../SubscriptionEditorViewModel.kt` (type-ahead `options`) | Doori `MasterSearchViewModel` | One query flow per filter field, `flatMapLatest` over `NewsRepository.filterOptions`, per-field failure and retry |

## Libraries added in this lane

| Library | Version | Licence |
|---|---|---|
| `androidx.graphics:graphics-shapes` | 1.1.0 | Apache-2.0 |
| `androidx.core:core-splashscreen` | 1.2.0 | Apache-2.0 |
