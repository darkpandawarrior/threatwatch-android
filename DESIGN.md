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

This is a threat intelligence feed for people who read a lot of it: serif headlines, monospace for data, a
dark control room surface and a drawn guard on watch. The words and numbers are the product, and the guard is the
character. Dark is the default, but light is complete too.

<p>
<img src="feature/feed/src/test/screenshots/feed_content_dark.png" width="260" alt="Now in the dark theme: watch dial, section chips and a serif lead headline">
<img src="feature/feed/src/test/screenshots/feed_content_light.png" width="260" alt="The same feed in the light theme">
</p>

The pictures on this page are the screenshot tests' own, taken with reduced motion on.

## Mark

A sketched shield with the guard's cap and face, on a 24 unit grid with a 2 unit round stroke. `ic_stat_alert`, both
launcher layers and the README banner use the same paths. `IconRenderTest` draws every icon to
`app/build/icon-renders/`.

## The watch dial

<p><picture><source media="(prefers-color-scheme: dark)" srcset="feature/feed/src/test/screenshots/feed_content_dark.png"><img src="feature/feed/src/test/screenshots/feed_content_light.png" width="260" align="top" alt="The watch dial at noon with two story dots, the day arc and the guard on the rim holding his lantern"></picture></p>

| Element | Why |
|---|---|
| 24 hour face, midnight at the top | a story sits at the hour it was published |
| One dot per story of the last day, in its section colour | motion and marks carry data; nothing is invented |
| Arc from midnight to now | the part of today already watched |
| Time and day or night watch in the middle | both shrink together when large text would not fit |
| Mark outside the rim, with a countdown under the dial | the next alert (the picture has none scheduled) |
| Guard on the top half of the rim | the dial needs no space under it for him; a large scene behind the title pushed the first story down |
| No sweep and a still guard when offline | nothing moves as if answers were still coming |
| Hand at now, dragged round the ring or sent to a dot | cyan, so it reads as something to take hold of; while it names a story the middle grows to hold the title |
| A screen reader gets one description and two actions, then Go to story and Back to now once a story is named | it is not told about ticks; the named story is the dial's state |

## Colour

The palettes are hand tuned. Wallpaper colours are a setting and off by default. Threat meaning comes from `ThreatColors`, TLP from
`TlpColors`.

- Cyan (`primary`) means you can act on it, or it's selected. Amber means not current. Red means failure. TLP and
  ransomware keep their own colours and always have words. The rest is neutral.
- Never colour alone.
- `PaletteContrastTest` pins contrast (4.5:1 text, 3:1 components).

<p><picture><source media="(prefers-color-scheme: dark)" srcset="core/uitest/src/test/screenshots/gallery_components_dark.png"><img src="core/uitest/src/test/screenshots/gallery_components_light.png" width="260" align="top" alt="Lead story, compact row, section chips, the TLP badges on black, and Active and Paused states"></picture>
<picture><source media="(prefers-color-scheme: dark)" srcset="feature/feed/src/test/screenshots/feed_offline_dark.png"><img src="feature/feed/src/test/screenshots/feed_offline_light.png" width="260" align="top" alt="Offline feed: SAVED and the time in amber, with a banner above the saved stories"></picture></p>

| Meaning | Dark | Light | Why |
|---|---|---|---|
| Act on it, or selected (`primary`) | `#5CE1E6` | `#006874` | one colour answers "what can I tap" and "what is on" |
| Not current (warning) | `#FFB454` | `#8A5100` | a saved copy must not pass for a live one, so selection never uses amber |
| Failure (`error`) | `#FF6B6B` | `#BA1A1A` | kept for things that went wrong |
| TLP badge | on black | on black | the protocol defines its colours for a black background |

## Type, layout, shape

System serif for headlines, default sans for reading, monospace for data. No font files. 4dp scale, 16dp gutter, 48dp
touch targets. Tonal layers and borders more than shadows. Never put elevation on a shape that isn't convex
([DECISIONS.md](DECISIONS.md#a-shadow-that-froze-a-real-phone)).

<p><picture><source media="(prefers-color-scheme: dark)" srcset="feature/story/src/test/screenshots/story_loaded_dark.png"><img src="feature/story/src/test/screenshots/story_loaded_light.png" width="260" align="top" alt="A story: serif headline, sans body text, monospace date line and CVE chips"></picture>
<img src="feature/story/src/test/screenshots/story_loaded_dark_2x.png" width="260" alt="The same story at twice the font size, with the headline and body wrapping and the section bar scrolling"></p>

| Choice | Why |
|---|---|
| System serif for headlines | a newspaper masthead look |
| Monospace for TLP labels, CVE ids and counters | they are data |
| No font files | the APK ships none, and text renders the same offline |
| No elevation on a shape that is not convex | its shadow hung the render thread on a real phone |

## Components

- `LeadStory` and `StoryRow`: one lead story, then compact rows with a coloured section name.
- `PivotChip`: every name that can be followed.
- `SectionIndexBar`: tabs that jump within one screen.
- `ScreenStateContent`, `ErrorState`, `EmptyState`, `Skeleton`, `SectionChipRow`, `TlpBadge`, `SearchPickerSheet`,
  `HelpSheet`, `CollapsibleSection`.
- `live/`: `WatchDial`, `RadarSweep`, the bars, `CheckPulse`, `TickingText`, all on `MotionClock`.
- Tests: `TestTheme`, and `core/uitest` (`setScreen`, `captureVariants`, `assertSketchBudget`).

## Motion

Motion carries data: a dot per story, a countdown, a beat per answered check. Nothing is invented.

- Parts in `live/`, and the scenes that keep watch, read one `MotionClock`: at most 30 frames a second, once a second
  after 60 seconds without a touch, still under reduced motion, battery saver or a sheet. A touch or new data wakes it.
- New data moves things for 6 seconds, a touch for 60.
- Read the clock inside draw blocks only.
- Other scenes run their own clock at 20 a second and rest after 15 seconds.
- Reduced motion (the system setting, or Reduced in Settings) turns transitions into snaps or crossfades and scenes into
  a still pose. Motion never carries the only signal, and TalkBack isn't told about ticks.

## The guard and the scenes

Each figure is an 11 joint skeleton drawn with a rough.js style double stroke on a `Canvas`.

At most one large scene and one small one on a screen (test tags `sketch:full` and `sketch:mini`). A scene never blocks
input or delays content.

| Where | What |
|---|---|
| Now | the guard pacing the top half of the watch dial; a bug hunt on first load, a detective for no results, a cable repairer for a failure |
| Intro | a paper plane landing |
| Cold start | a shield drawing itself |
| Story | a camera being shushed when capture is blocked; a shield where sharing is off |
| Map | the guard watching the sweep |
| Watches | guard asleep on a paused row or waking; a figure pinning a note when empty; rounds under the list when all are active; sweeping to a bin after delete |
| Subscription detail | an all clear wave when nothing matches |
| Alert | the guard ringing the bell |
| Offline banner | an umbrella |
| Session refreshing | a shield deflecting |
| Lab | in the attack lab, a gremlin shooting at the guard on his wall, with an arrow for each real shot; a gremlin while a failure mode is on; the Sketches page shows the scenes |

The widget has a static drawn guard.

<table>
<tr>
<td width="33%" valign="top"><picture><source media="(prefers-color-scheme: dark)" srcset="feature/feed/src/test/screenshots/feed_loading_dark.png"><img src="feature/feed/src/test/screenshots/feed_loading_light.png" width="240" align="top" alt="A figure hunting a bug above placeholder cards"></picture><br>First load: a bug hunt.</td>
<td width="33%" valign="top"><picture><source media="(prefers-color-scheme: dark)" srcset="feature/feed/src/test/screenshots/feed_empty_search_dark.png"><img src="feature/feed/src/test/screenshots/feed_empty_search_light.png" width="240" align="top" alt="The guard as a detective with question marks"></picture><br>No results: a detective.</td>
<td width="33%" valign="top"><picture><source media="(prefers-color-scheme: dark)" srcset="feature/feed/src/test/screenshots/feed_error_dark.png"><img src="feature/feed/src/test/screenshots/feed_error_light.png" width="240" align="top" alt="A figure repairing a broken cable above a Try again button"></picture><br>A failure: a cable repairer.</td>
</tr>
<tr>
<td valign="top"><picture><source media="(prefers-color-scheme: dark)" srcset="core/uitest/src/test/screenshots/onboarding_dark.png"><img src="core/uitest/src/test/screenshots/onboarding_light.png" width="240" align="top" alt="A figure with a paper plane on the first run page"></picture><br>Intro: a paper plane landing.</td>
<td valign="top"><picture><source media="(prefers-color-scheme: dark)" srcset="feature/story/src/test/screenshots/story_restricted_dark.png"><img src="feature/story/src/test/screenshots/story_restricted_light.png" width="240" align="top" alt="A figure holding a shield beside the note that sharing is off"></picture><br>Sharing off: a shield.</td>
<td valign="top"><picture><source media="(prefers-color-scheme: dark)" srcset="feature/insights/src/test/screenshots/radar_content_dark.png"><img src="feature/insights/src/test/screenshots/radar_content_light.png" width="240" align="top" alt="The guard standing beside the radar"></picture><br>Radar: the guard watching.</td>
</tr>
<tr>
<td valign="top"><picture><source media="(prefers-color-scheme: dark)" srcset="feature/subscriptions/src/test/screenshots/subs_paused_dark.png"><img src="feature/subscriptions/src/test/screenshots/subs_paused_light.png" width="240" align="top" alt="The guard asleep on a bench in a paused subscription row"></picture><br>Paused: asleep.</td>
<td valign="top"><picture><source media="(prefers-color-scheme: dark)" srcset="feature/subscriptions/src/test/screenshots/subs_empty_dark.png"><img src="feature/subscriptions/src/test/screenshots/subs_empty_light.png" width="240" align="top" alt="A figure pinning a note to a board"></picture><br>No subscriptions: pinning a note.</td>
<td valign="top"><picture><source media="(prefers-color-scheme: dark)" srcset="feature/subscriptions/src/test/screenshots/subdetail_no_matches_dark.png"><img src="feature/subscriptions/src/test/screenshots/subdetail_no_matches_light.png" width="240" align="top" alt="A figure beside a radar with a tick"></picture><br>No matches: an all clear wave.</td>
</tr>
</table>

A scene sits where there's nothing to read, or beside the words that carry the message.

## Rules

- Keep sketch ink on surface colours; it vanishes on `inverseSurface`.
- Keep per row swipe state out of `rememberSaveable`, or an undone delete comes back swiped.
- No UI text in code.
- Both themes stay complete and screenshot tested.

## Now and Ask

Now opens with a headline set straight on the background with no card: the first sentence in `headlineSmall`, the next
in `titleMedium`. Each sentence is its own button, at least 48dp tall, with a chevron and no underline. The room for two
sentences and a two line caption is kept in every state, so nothing under it moves when the answer arrives. In a short
window the sentences stand side by side, in the room the title leaves. More text opens only when the reader taps
"Read all".

The Ask bar is a line on the navigation's own surface with a small still radar mark, not a box. It is one component and one
sheet for every main screen; a screen adds rows with `OfferAskCommands`. Search, filter and help live there, not in the
screen's header.

## Responsive

Phones come first. A window under 480dp high and at least 600dp wide (a phone on its side) puts the sections on a
navigation rail. From 840dp the feed list and story sit side by side; before a pick the right pane says "Pick a story". No
`AnimatedPane`, which drew garbage inside the shared transition host on an emulator.

<p><picture><source media="(prefers-color-scheme: dark)" srcset="docs/images/layouts-dark.svg"><img src="docs/images/layouts-light.svg" width="760" alt="Upright phone: one list and a bottom bar. Sideways phone under 480dp high: a rail and one list. From 840dp wide: list and story side by side."></picture></p>

| Layout | Why |
|---|---|
| Rail under 480dp high | with the portrait layout only the top edge of the first story showed; the newest story is also a plain row there |
| Plain panes, no `AnimatedPane` | it drew garbage inside the shared transition host |

## Working on the UI

`./gradlew verifyRoborazziDebug` compares screenshots; record with `recordRoborazziDebug` only after looking at the new
picture. `grep -rn 'Text("' --include=*.kt feature/*/src/main core/designsystem/src/main app/src/main` must print
nothing.

## Known gaps

The tablet layout only covers the feed and story, and there are no per section counts on the chips. Strings are English
only, and some relative time and validation messages are built in code.
