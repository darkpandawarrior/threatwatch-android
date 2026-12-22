---
version: alpha
name: ThreatWatch design system
description: A security watch for analysts, drawn over with a pencil sketchbook.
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

# ThreatWatch design

Read before changing UI. Tokens live in `core/designsystem/src/main/kotlin/.../theme/`, `DesignTokens.kt` and
`motion/MotionTokens.kt`. Reuse `component/`, `live/` and `sketch/` before adding new ones.

## Overview

A threat intelligence feed for people who read a lot of it: serif headlines, monospace for data, a dark control room
surface, and a drawn guard on watch. The words and numbers are the product; the guard is the character. Dark is the
default, light is complete.

## Mark

A sketched shield with the guard's cap and face, on a 24 unit grid with a 2 unit round stroke. `ic_stat_alert`, both
launcher layers and the README banner use the same paths. `IconRenderTest` draws every icon to
`app/build/icon-renders/`.

## Colour

Hand tuned. Wallpaper colours are a setting and off by default. Threat meaning comes from `ThreatColors`, TLP from
`TlpColors`.

- Cyan (`primary`) means you can act on it, or it is selected. Amber means not current. Red means failure. TLP and
  ransomware keep their own colours and always have words. The rest is neutral.
- Never colour alone.
- `PaletteContrastTest` pins contrast (4.5:1 text, 3:1 components).

## Type, layout, shape

System serif for headlines, default sans for reading, monospace for data. No font files. 4dp scale, 16dp gutter, 48dp
touch targets. Tonal layers and borders more than shadows. Never put elevation on a shape that is not convex
([DECISIONS.md](DECISIONS.md#a-shadow-that-froze-a-real-phone)).

## Components

- `LeadStory` and `StoryRow`: one lead story, then compact rows with a coloured section name.
- `PivotChip`: every name that can be followed.
- `SectionIndexBar`: tabs that jump within one screen.
- `ScreenStateContent`, `ErrorState`, `EmptyState`, `Skeleton`, `SectionChipRow`, `TlpBadge`, `SearchPickerSheet`,
  `HelpSheet`, `CollapsibleSection`.
- `live/`: `WatchDial`, `RadarSweep`, the bars, `CountingNumber`, `CheckPulse`, `TickingText`, all on `MotionClock`.
- Tests: `TestTheme`, and `core/uitest` (`setScreen`, `captureVariants`, `assertSketchBudget`).

## Motion

Motion carries data: a dot per story, a countdown, a beat per answered check. Nothing is invented.

- Parts in `live/`, and the scenes that keep watch, read one `MotionClock`: at most 30 frames a second, once a second
  after 60 seconds without a touch, still under reduced motion, battery saver or a sheet. A touch or new data wakes it.
- New data moves things for 6 seconds, a touch for 60.
- Read the clock inside draw blocks only.
- Other scenes run their own clock at 20 a second and rest after 15 seconds.
- Reduced motion (the system setting, or Reduced in Settings) turns transitions into snaps or crossfades and scenes into
  a still pose. Motion never carries the only signal, and TalkBack is not told about ticks.

## The guard and the scenes

A figure is an 11 joint skeleton drawn with a rough.js style double stroke on a `Canvas`.

At most one large scene and one small one on a screen (test tags `sketch:full` and `sketch:mini`). A scene never blocks
input or delays content.

| Where | What |
|---|---|
| Feed | the guard pacing the top half of the watch dial; a bug hunt on first load, a detective for no results, a cable repairer for a failure |
| Intro | a paper plane landing |
| Cold start | a shield drawing itself |
| Story | a camera being shushed when capture is blocked; a shield where sharing is off |
| Radar | the guard watching the sweep |
| Subscriptions | guard asleep on a paused row or waking; a figure pinning a note when empty; rounds under the list when all are active; sweeping to a bin after delete |
| Subscription detail | an all clear wave when nothing matches |
| Alert | the guard ringing the bell |
| Offline banner | an umbrella |
| Session refreshing | a shield deflecting |
| Debug | a gremlin while a failure mode is on; the Sketches page shows the scenes |

The widget has a static drawn guard.

## Rules

- Keep sketch ink on surface colours; it vanishes on `inverseSurface`.
- Keep per row swipe state out of `rememberSaveable`, or an undone delete comes back swiped.
- No UI text in code.
- Both themes stay complete and screenshot tested.

## Responsive

Phones first. A window under 480dp high and at least 600dp wide (a phone on its side) puts the sections on a
navigation rail. From 840dp the feed list and story sit side by side; before a pick the right pane says "Pick a story". No
`AnimatedPane`, which drew garbage inside the shared transition host on an emulator.

## Working on the UI

`./gradlew verifyRoborazziDebug` compares screenshots; record with `recordRoborazziDebug` only after looking at the new
picture. `grep -rn 'Text("' --include=*.kt feature/*/src/main core/designsystem/src/main app/src/main` must print
nothing.

## Known gaps

The tablet layout covers the feed and story only. No per section counts on the chips. Strings are English only, and some
relative time and validation messages are built in code.
