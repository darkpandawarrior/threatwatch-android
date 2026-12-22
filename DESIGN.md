---
version: alpha
name: ThreatWatch design system
description: A newsroom wire for security analysts, drawn over with a pencil sketchbook.
# Mirrors core/designsystem/.../theme/Palette.kt (dark) and DesignTokens.kt. Code wins on conflict; fix this file.
colors:
  primary: "#5CE1E6"
  on-primary: "#00363A"
  secondary: "#FFB454"
  tertiary: "#9FA8FF"
  surface: "#0F161C"
  on-surface: "#E3EBF0"
  surface-container-high: "#1B2733"
  outline-variant: "#5B6B78"
  error: "#FF6B6B"
rounded: { badge: 8px, chip: 10px, card: 16px }   # dp written as px
spacing: { xs: 4px, s: 8px, m: 12px, l: 16px, xxl: 24px, huge: 32px }
---

# ThreatWatch DESIGN.md

> Inherits: house design standard (AgentHarness skill `design-md`). This file wins on conflict.
> Agents: read this before creating or changing UI. Token source of truth: `core/designsystem/src/main/kotlin/.../theme/`
> (`Palette.kt`, `ThreatColors.kt`, `Type.kt`, `ThemeMode.kt`), `DesignTokens.kt`, `motion/MotionTokens.kt`.
> Reuse components in `core/designsystem/.../component/` and scenes in `.../sketch/` before adding new ones.

## Overview

A threat-intelligence feed for people who read a lot of it: dense serif headlines like a wire service, monospace for the
data (CVE ids, counters, TLP), and a dark control-room surface. Over that sits a hand drawn layer: pencil stick figures
(the Sentinels) that patrol, search, sleep, sweep and ring bells, so the app feels watched over instead of busy. The
figures are the personality; the cards are the product. Dark is the default theme, light is complete.
Dial: ENERGY 3 / RHYTHM 2 / MOTION 3

## Colors

Hand tuned, dynamic colour off. M3 roles through `MaterialTheme.colorScheme`; threat meaning through `ThreatColors`
(`warning`, `danger`, `info`, `success`, `ransomware`) and TLP through `TlpColors`.

- **primary** (cyan) is for the live state and the one main action on a screen. **secondary** (amber) is for selection
  in navigation and for the settings and chaos accents. **tertiary** is a section accent only.
- Section accents on story cards come from `sectionAccent(label)` (primary, info, success, warning, tertiary,
  ransomware), a stable hash of the section name, so a section keeps its colour.
- Contrast is pinned by `PaletteContrastTest` (4.5:1 body, 3:1 components, the TLP badge edge, the sketch ink).
  Dark `outlineVariant` was raised to a 3:1 edge so cards and chips read against the background.
- Never colour alone: TLP has a text label, ransomware has an icon, paused has the word.

## Typography

System serif for display, headline and `titleLarge` (heavy, tight tracking); default sans for reading; monospace for
`labelMedium` and `labelSmall` (data). Sizes are M3 defaults in sp and the layouts survive 200% font. See `Type.kt`.
Story card titles are `titleLarge`; the at-a-glance line is two lines at most.

## Layout

4dp scale in `DesignTokens.Spacing`; a 16dp screen gutter. Cards and rows fill the width. Touch targets are 48dp; the
section chips are drawn 36dp tall inside a 48dp target. Edge to edge with system bar insets handled once in the shell.
The feed shows at least three cards on a 393x852dp screen with the hero, the strip and the chips above them.

## Elevation & Depth

Tonal layers and borders, no shadows. Cards are `surfaceContainerLow` with a 1dp `outlineVariant` border; sheets and the
snackbar use `surfaceContainerHighest` (the sketch ink is drawn for surfaces, never on `inverseSurface`).

## Shapes

`DesignTokens.Shape`: card 16dp, chip 10dp, badge 8dp. The pause switch, buttons and pills use the M3 shapes.

## Components

Use these before writing anything new (all in `core/designsystem`):

- `StoryCard` (left accent bar, one metadata row, serif title), `SectionChipRow` (outlined chips, animated selection),
  `TlpBadge`, `StatusPill`, `PageIndicator`, `HelpSheet`, `SearchPickerSheet`, `Skeleton`, `ErrorState`, `EmptyState`.
- `ScreenStateContent` for loading, content, empty, error and offline; `ErrorState` and `EmptyState` take an
  `illustration` slot, and the default error illustration is the cable repairer (hidden in a box under 300dp).
- `OnboardingScreen` (stateless; `OnboardingDestination` wires the permission) and `SettingsSheet`.
- Test helpers: `TestTheme` (designsystem) and `core/uitest` (`setScreen`, `captureVariants`, `assertSketchBudget`).

### The Sentinels (`sketch/`)

A figure is a 12 joint skeleton with about 45 poses, drawn with a rough.js style double stroke on a `Canvas` and redrawn
on an 8 fps "boil" clock over four seeded variants. Under reduced motion the clock stops and the scene holds a key pose.

Rules, enforced by the `sketch:full` and `sketch:mini` test tags:

1. At most one full scene and one mini per screen. When two want the mini slot: the offline banner umbrella, then the
   refreshing shield, then the patrol strip.
2. A scene never blocks input and never delays content; content loads first and the scene fills the gap.
3. Descriptions are string resources (`strings_sketch.xml`); a scene inside a labelled control passes `description = null`.
4. A full scene is hidden when the screen is in a tight box, while search is expanded, or while the splash or intro is up.

| Screen or state | Full scene | Mini |
|---|---|---|
| Splash (cold start) | ShieldDrawOn | none |
| Onboarding pages 1 to 3 | OnboardWatch, OnboardSubscribe, OnboardNotify | none |
| Feed, loading first page | BugHunt | none |
| Feed, content | none | SentinelPatrol strip (looks up on new stories) |
| Feed, offline with a saved copy | none | OfflineUmbrella in the banner |
| Feed, no search results | DetectiveSearch | none |
| Feed, failed load or no network and nothing saved | WireFixer | none |
| Story, protected (TLP amber or red) | none | ShushCamera chip |
| Story, failed load | WireFixer | none |
| Subscriptions, list | SentinelPatrol, or GuardAsleep when all paused | row toggle: GuardAsleep or GuardWakes for 2.5 s |
| Subscriptions, empty | OnboardSubscribe | none |
| Subscriptions, delete | none | SweepToBin in the snackbar |
| Subscription detail, no matches | AllClearWave | none |
| Alerts header | AlarmBell | none |
| Debug, Tools page | ChaosMonkey | none |
| Debug, Sketches page | every scene | every mini |
| Session refreshing (any screen) | none | ShieldDeflect, after 300 ms |

## Motion

Durations and easings from `MotionTokens` (M3 expressive: spatial and effects springs). Lists enter staggered; the pause
switch moves at once and shakes on failure; shared bounds carry a card into its story. Reduced motion
(`ANIMATOR_DURATION_SCALE` 0) turns every effect into a snap or crossfade and every scene into a still pose. Motion never
carries the only signal.

## Do's and Don'ts

- Do read `LocalFullSceneBusy` and `LocalSessionRefreshing` before adding a scene; they are how one screen keeps to
  one full and one mini.
- Do keep sketch ink on surface colours. Drawn on `inverseSurface` (the default snackbar) it vanished; the delete
  snackbar now sets a surface container.
- Do hold the pen width above zero: a stage measured at scale 0 produced a screen sized black block until
  `penWidthUnits` clamped it.
- Do keep per-row swipe state out of `rememberSaveable`: a lazy list keeps it for a row that left, so an undone delete
  came back already swiped and deleted itself again.
- Don't add a second dark-only or light-only feature; both themes are complete and screenshot tested.
- Don't write UI text in code; every string is a resource (plurals for counts, one string per sentence).
- Don't take the status slot on a row with a layout that changes its height; the toggle mini lives in the status slot so
  the list does not jump.

## Responsive Behavior

Phones first. Scenes cap at `SCENE_MAX_WIDTH` and centre on wide screens. The chip row scrolls sideways; the editor and
cards reflow at 200% font. No tablet layout yet.

## Agent notes

- Check after UI edits: `./gradlew verifyRoborazziDebug` (screenshots), `:feature:<x>:testDebugUnitTest`, and the grep
  `grep -rn 'Text("' --include=*.kt feature core/designsystem app/src/main` must print nothing.
- Re-record baselines with `recordRoborazziDebug` only after looking at the new picture.
- Unsure about a token? Propose it, do not invent it.

## Known Gaps

- No tablet or foldable layout. No font files (system serif and monospace).
- Section counts on the feed chips are not built: the API gives no per-section count without another request.
- Strings are English only; the structure (resources, plurals) is ready for a translator.
- `RelativeTime` and `DataError` validation messages still produce English in code.
- The sketches were reviewed on an emulator, not a physical phone.

## Changelog

- 2026-12-22 | First DESIGN.md, with the sketch placement table and the screenshot gate | placement, onboarding, settings and theme landed | session

## Open questions

- Should the debug console's Motion page show the Sentinels' boil rate as a control for reviewers?
