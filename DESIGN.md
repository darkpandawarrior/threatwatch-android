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

> Read this before creating or changing UI. Token source of truth: `core/designsystem/src/main/kotlin/.../theme/`
> (`Palette.kt`, `ThreatColors.kt`, `Type.kt`, `ThemeMode.kt`), `DesignTokens.kt`, `motion/MotionTokens.kt`.
> Reuse components in `core/designsystem/.../component/` and scenes in `.../sketch/` before adding new ones.

## Overview

A threat-intelligence feed for people who read a lot of it: dense serif headlines like a wire service, monospace for the
data (CVE ids, counters, TLP), and a dark control-room surface. Over that sits a hand drawn layer: pencil stick figures
(the Sentinels) that patrol, search, sleep, sweep and ring bells, so the app feels watched over instead of busy. The
figures are the personality; the cards are the product. Dark is the default theme, light is complete.

## Mark

One mark: the sketched shield with the guard's cap and face in it, on a 24 unit grid with a 2 unit round stroke.
`ic_stat_alert` (status bar, notification actions, Quick Settings tile), both launcher layers and the README banner
use the same three paths. The launcher layers scale them by 2.6 to stay inside the 66dp safe circle. Shortcut glyphs
use the same stroke on a 44dp disc. `IconRenderTest` draws every icon to `app/build/icon-renders/`; look at it after
changing one.

## Colors

Hand tuned, dynamic colour off. M3 roles through `MaterialTheme.colorScheme`; threat meaning through `ThreatColors`
(`warning`, `danger`, `info`, `success`, `ransomware`) and TLP through `TlpColors`.

- **Colour rule.** Cyan (`primary`) means "you can act on this" or "this is selected". Amber (`ThreatColors.warning`)
  means "not current". Red means failure. TLP and ransomware keep their own colours and always have words. Everything
  else is neutral. Two states are cyan without being controls: the LIVE status and the count in a fold heading.
- Story cards carry no colour of their own. The section chip is `onSurfaceVariant` on `surfaceContainerHighest` and the
  read time is neutral, so the headline is the loudest thing on a card.
- Contrast is pinned by `PaletteContrastTest` (4.5:1 body, 3:1 components, the TLP badge edge, the sketch ink).
  Dark `outlineVariant` was raised to a 3:1 edge so cards and chips read against the background.
- Never colour alone: TLP has a text label, ransomware and paused have the word.

## Typography

System serif for display, headline and `titleLarge` (heavy, tight tracking); default sans for reading; monospace for
`labelMedium` and `labelSmall` (data). Sizes are M3 defaults in sp and the layouts survive 200% font. See `Type.kt`.
Story card titles are `titleLarge`; the at-a-glance line is two lines at most.

## Layout

4dp scale in `DesignTokens.Spacing`; a 16dp screen gutter. Cards and rows fill the width. Touch targets are 48dp; the
section chips are drawn 36dp tall inside a 48dp target. Edge to edge with system bar insets handled once in the shell.

## Elevation & Depth

Tonal layers and borders. Cards are `surfaceContainerLow` with a 1dp `outlineVariant` border; the delete snackbar uses
`surfaceContainerHighest` (the sketch ink is drawn for surfaces, never on `inverseSurface`).

## Shapes

`DesignTokens.Shape`: card 16dp, chip 10dp, badge 8dp. The pause switch, buttons and pills use the M3 shapes.

## Components

Use these before writing anything new (all in `core/designsystem`):

- `StoryCard`: one metadata row (section chip, age, read time), serif title, two line teaser. `showSection = false`
  where the list around it already names the section.
- `PivotChip`: every name the reader can follow (actor, malware, CVE, technique, vendor and so on). Outlined, no fill,
  no underline, 48dp. TalkBack reads "Show stories about ...". Monospace for CVE and technique ids only. A long name
  takes a second line.
- `SectionIndexBar`: text tabs that jump within one screen, the current one in `primary` with a 2dp underline and a fade
  before the menu. It has no outline or fill, so it does not read as a row of filters.
- `SectionChipRow` (outlined chips, animated selection), `TlpBadge`, `StatusPill`, `PageIndicator`, `HelpSheet`,
  `SearchPickerSheet`, `Skeleton`, `ErrorState`, `EmptyState` (its action is a filled button).
- `ScreenStateContent` for loading, content, empty, error and offline; `ErrorState` and `EmptyState` take an
  `illustration` slot, and the default error illustration is the cable repairer (hidden in a box under 300dp).
- `OnboardingScreen` (stateless; `OnboardingDestination` wires the permission) and `SettingsScreen`, whose groups are
  `CollapsibleSection`s.
- Test helpers: `TestTheme` (designsystem) and `core/uitest` (`setScreen`, `captureVariants`, `assertSketchBudget`).

### The Sentinels (`sketch/`)

A figure is an 11 joint skeleton with about 50 poses, drawn with a rough.js style double stroke on a `Canvas` and redrawn
on an 8 fps "boil" clock over four seeded variants. Under reduced motion the clock stops and the scene holds a key pose.

Rules, enforced by the `sketch:full` and `sketch:mini` test tags:

1. At most one full scene and one mini per screen. When two want the mini slot: the offline banner umbrella, then the
   refreshing shield. A pencil underline is an ornament (`sketch:ornament`), not a scene, and is outside the budget.
2. A scene never blocks input and never delays content; content loads first and the scene fills the gap.
3. Descriptions are string resources (`strings_sketch.xml`); a scene inside a labelled control passes `description = null`.
4. A full scene is hidden when the screen is in a tight box, while search is expanded, or while the splash or intro is up.

| Screen or state | Full scene | Mini |
|---|---|---|
| Splash (cold start) | ShieldDrawOn | none |
| Onboarding pages 1 to 3 | OnboardWatch, OnboardSubscribe, OnboardNotify | none |
| Feed, loading first page | BugHunt (the masthead shrinks to its text) | none |
| Feed, content | SentinelHero, the masthead stage (reacts to new stories and to a pull to refresh) | none |
| Feed, offline with a saved copy | SentinelHero | OfflineUmbrella in the banner |
| Feed, no search results | DetectiveSearch (the masthead shrinks to its text) | none |
| Feed, failed load or no network and nothing saved | WireFixer (the masthead shrinks to its text) | none |
| Story, protected (TLP amber, red or unreadable) | none | ShushCamera chip |
| Story, failed load | WireFixer | none |
| Subscriptions, list with rows | none | row toggle: GuardAsleep or GuardWakes for 2.5 s |
| Subscriptions, empty | OnboardSubscribe | none |
| Subscriptions, delete | none | SweepToBin in the snackbar |
| Subscription detail, no matches | AllClearWave | none |
| Alerts header | AlarmBell, 160dp wide beside the count (above it at large text) | none |
| Radar | none | none |
| Debug, Tools page while a failure mode is on | ChaosMonkey | none |
| Debug, Sketches page | every scene | every mini |
| Session refreshing (any screen) | none | ShieldDeflect, after 300 ms |
| Home-screen widget | none (a static drawn guard, no animation) | none |

### The feed masthead (SentinelHero)

The feed opens on a stage about 230dp tall that sits behind the title. It shows only over the whole feed: with a section,
a filter or a search on, the masthead is 128dp and has no scene. It is the screen's one full scene, so when the
list brings its own (the first load's bug hunt, the empty search's detective, a failure's wire fixer) the stage steps
aside and the masthead shrinks to its text. It is drawn in dp over the whole masthead, so the guard is the same size on
a phone and a tablet and only the walk gets longer.

The patrol is a 15.2 s loop of one guard with a lantern in his back hand:

| Time | What happens |
|---|---|
| 0 to 2.6 s | walks right to 46% of the width |
| 2.6 to 6.3 s | stands the lantern on the ground, raises a spyglass and sweeps it about 9 degrees either side, then picks the lantern up |
| 6.3 to 9.0 s | walks right to the far edge |
| 9.3 to 10.3 s | shades his eyes, then turns |
| 10.4 to 15.0 s | walks all the way back, turns again at the left edge |

A reaction (the story count went up while the screen is on top, or the user pulled to refresh) takes 3 s and freezes the
patrol clock: the guard startles, a thought bubble draws on with a bang in it, he points down and two chevrons bob over
the list, then the patrol resumes from the spot where it stopped (`PatrolClock`, unit tested). The bubble goes to the
side of the head that is clear of the title.

The status word says how current the list is:

| State | Words | Colour | Dot and rings | Count |
|---|---|---|---|---|
| First load, nothing shown | LOADING | neutral | still | hidden |
| Up to date | LIVE | cyan | pulsing | shown |
| Saved copy | SAVED and the time | amber | still | shown |
| Refresh failed, stories shown | NOT UPDATED | amber | still | shown |
| Refresh failed, nothing shown | NOT CONNECTED or NOT LOADED | neutral | still | hidden |

The LIVE dot and the pencil ping rings under the title read one shared `rememberHeartbeat()` value, so they pulse
together. Three pencil stars twinkle in the sky. Under reduced motion nothing moves and the stage holds one key pose
(spyglass up, lantern on the ground, no rings).

Ambient life that sits outside the stage: a pencil underline draws on under the feed title and the subscription
matches heading (once per screen, then it boils); the story count counts up from 0 the first time it shows; cards enter
in a stagger of 70 ms.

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

Phones first. Scenes cap at `SCENE_MAX_WIDTH` and centre on wide screens (the masthead stage is the exception: it
fills its box). The chip row scrolls sideways; the editor and cards reflow at 200% font.

From 840dp wide (tablet, unfolded foldable, desktop window) the feed route shows the feed list on the left and the
story on the right in a Material 3 `ListDetailPaneScaffold`; before a story is picked the right pane says "Pick a
story". Below 840dp nothing changes: the story is its own route and the card flies into it. The panes are plain
(no `AnimatedPane`): inside the app's shared-transition host it drew garbage on an emulator tablet window.

## Working on the UI

- Check after UI edits: `./gradlew verifyRoborazziDebug` (screenshots), `:feature:<x>:testDebugUnitTest`, and the grep
  `grep -rn 'Text("' --include=*.kt feature/*/src/main core/designsystem/src/main app/src/main` must print nothing.
- Re-record baselines with `recordRoborazziDebug` only after looking at the new picture.

## Known Gaps

- The tablet layout covers the feed and the story only. Subscriptions and alerts stay single pane. No font files (system
  serif and monospace).
- Section counts on the feed chips are not built: the API gives no per-section count without another request.
- Strings are English only; the structure (resources, plurals) is ready for a translator.
- `RelativeTime` and `DataError` validation messages still produce English in code.
- The sketches were reviewed on an emulator, not a physical phone.

## Changelog

- 2026-12-22 | First DESIGN.md, with the sketch placement table and the screenshot gate | placement, onboarding, settings and theme landed
- 2026-12-22 | Colour rule, neutral story cards, `PivotChip`, text tab index, masthead status words | names became the way to move between stories

## Open questions

- Should the debug console's Motion page show the Sentinels' boil rate as a control for reviewers?
