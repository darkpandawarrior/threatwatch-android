# User manual

Here's what each part of the app does. The pictures come from the screenshot tests, with reduced motion on and sample data.

The bottom bar has Feed, Radar, Subscriptions and, in fake builds and live debug builds, Debug. Turn the phone on its side and the same items
move to a rail at the left. The gear on the feed opens Settings. The feed, radar, alert, story, subscriptions, subscription
detail, editor and Debug screens have an information button that explains them. On the feed it's at the end of the search row.

<p><picture><source media="(prefers-color-scheme: dark)" srcset="../core/designsystem/src/test/screenshots/nav_bar_dark.png"><img src="../core/designsystem/src/test/screenshots/nav_bar_light.png" width="393" align="top" alt="Bottom bar with Feed, Radar, Subscriptions selected, and Debug"></picture></p>

## First run

<p><picture><source media="(prefers-color-scheme: dark)" srcset="../core/uitest/src/test/screenshots/onboarding_dark.png"><img src="../core/uitest/src/test/screenshots/onboarding_light.png" width="240" align="top" alt="First run page: a figure with a paper plane, the title Hear about it first, Allow notifications and Not now"></picture></p>

It's one page that says what the app is for and has a button to allow notifications. "Not now" skips it. If Android will no longer show
its permission dialog, the page offers system settings. It appears once; "Show intro again" in Settings brings it back.
Opening the app from a push goes straight to the alert.

## Feed

<p>
<picture><source media="(prefers-color-scheme: dark)" srcset="../feature/feed/src/test/screenshots/feed_content_dark.png"><img src="../feature/feed/src/test/screenshots/feed_content_light.png" width="240" align="top" alt="Feed marked LIVE with the watch dial, search, section chips and stories grouped under Today and Yesterday"></picture>
<picture><source media="(prefers-color-scheme: dark)" srcset="../feature/feed/src/test/screenshots/feed_filter_sheet_dark.png"><img src="../feature/feed/src/test/screenshots/feed_filter_sheet_light.png" width="240" align="top" alt="Filter sheet with Ransomware only, published range, TLP marking, confidence and a button showing 12 stories"></picture>
<picture><source media="(prefers-color-scheme: dark)" srcset="../feature/feed/src/test/screenshots/feed_filtered_dark.png"><img src="../feature/feed/src/test/screenshots/feed_filtered_light.png" width="240" align="top" alt="Filtered feed marked LOADED, with removable filter chips and Clear all"></picture>
</p>

### The watch dial

| Part | What it shows |
|---|---|
| Face | 24 hours round, midnight at the top, and the local time |
| Dot | each listed story from the last day, at the hour it was published, in its section's colour |
| Mark on the rim | the next alert, with a countdown under the dial |
| Guard | paces the top half of the rim; a new story pings its dot and he lifts his lantern |

Offline he stands still and there's no sweep. When you scroll, the dial folds into a slim bar.

### The status line

It tells you how current the list is.

| It says | Meaning |
|---|---|
| LIVE, "Checked N s ago" | the server answered less than two minutes ago |
| SAVED and a time | a saved copy, with the date if it is not from today |
| the time it was loaded | a searched or filtered list, which is never called live |
| NOT UPDATED | a check failed |

### The list

- **New stories.** While the app is on screen it checks every 60 seconds. If you're at the top of the list, new stories slide
  in. Further down, the list stays put and a button says how many are new, so tap it to go up.
- **Order.** The newest story leads and the rest are compact rows, grouped under day headings you can fold.
- Pull down to refresh, also on an empty or error screen. Section chips filter by section; the filter button adds dates, ransomware, TLP, confidence,
  actors, products, sectors and more.
- Search covers stories, actors and CVEs. Results update as you type, and an older search never replaces a newer one.
  Search and filters ask the server. Only the plain feed is saved for offline use.

## Story

<p>
<picture><source media="(prefers-color-scheme: dark)" srcset="../feature/story/src/test/screenshots/story_loaded_dark.png"><img src="../feature/story/src/test/screenshots/story_loaded_light.png" width="240" align="top" alt="Story marked TLP:AMBER with title, takeaway, Watch and Share, and rows of actor, malware, CVE, technique and sector"></picture>
<picture><source media="(prefers-color-scheme: dark)" srcset="../feature/story/src/test/screenshots/story_restricted_dark.png"><img src="../feature/story/src/test/screenshots/story_restricted_light.png" width="240" align="top" alt="Story marked TLP:RED with screen capture blocked, Share disabled and a note that sharing is off"></picture>
<picture><source media="(prefers-color-scheme: dark)" srcset="../feature/story/src/test/screenshots/story_from_alert_dark.png"><img src="../feature/story/src/test/screenshots/story_from_alert_light.png" width="240" align="top" alt="Story that says it fits the subscription named Watch because of the actor Qilin, with a link to open it"></picture>
</p>

- The title, marking and takeaway come first, then the actions, then one labelled row each for actor, malware,
  exploits, technique, sector and country. Below are the summary, how the attack works, the analyst observation, and the
  tools, vendors and products named. Tap a name to see the stories about it. On that list, Watch starts a subscription
  with its filters filled in. A CVE can't be watched, because subscriptions have no CVE filter.
- When the report names an actor, the story has its own Watch button.
- A story from the last week counts how long ago it was published.
- A story opened from a subscription or an alert says why it matched.
- The bar at the bottom jumps between sections. "Open source" opens the article in a browser tab inside the app; only
  https links with a real host open.

**Share** sends the marking, the title and the source link. **Listen** reads the report aloud with a voice installed on
the phone, with pause, stop and speed, and stops when you leave the screen. Both depend on the marking.

| Marking | Share | Listen button | Screenshots while open |
|---|---|---|---|
| CLEAR, GREEN | on | yes | allowed |
| AMBER, AMBER+STRICT | asks first | no | blocked |
| RED | off | no | blocked |
| one the app cannot read | off | no | blocked |

## Threat map

<p>
<picture><source media="(prefers-color-scheme: dark)" srcset="../feature/insights/src/test/screenshots/map_content_dark.png"><img src="../feature/insights/src/test/screenshots/map_content_light.png" width="240" align="top" alt="Threat map for seven days: nine countries lit as dots in their category colours, the time bar and the newest headline"></picture>
<picture><source media="(prefers-color-scheme: dark)" srcset="../feature/insights/src/test/screenshots/map_replay_dark.png"><img src="../feature/insights/src/test/screenshots/map_replay_light.png" width="240" align="top" alt="A replay part way through the week, with fewer countries lit and the later columns of the time bar dimmed"></picture>
<picture><source media="(prefers-color-scheme: dark)" srcset="../feature/insights/src/test/screenshots/map_country_dark.png"><img src="../feature/insights/src/test/screenshots/map_country_light.png" width="240" align="top" alt="The map zoomed on India with its card: 9 stories, See stories and Watch"></picture>
</p>

The Radar tab opens on the map. **Radar**, at the top, shows the radar below; **Map** comes back.

- A country lights when a story in the window names it as a target. More stories make it brighter. The colour is the
  section most of those stories are in, and the key under the map names each colour. The map shows targets only, never
  where an attack came from.
- **Replay** plays the window from its start. You can also drag the time bar, which shows one column of stories per
  slice of the window. The counts, the date and the newest headline follow, and the phone ticks on
  each new day, or each hour in the 24 hour window.
- Tap a country, on the map or in the list, for its count and the actors and malware most named there. **See stories**
  opens the feed filtered to it, and **Watch** starts a subscription for it.
- The search button opens the command bar. Type a country, actor, malware, CVE, subscription or screen, then tap a row
  or press Enter for the first one. It also pauses and resumes subscriptions and changes the window.

With reduced motion the map is still, and a replay steps a day (or an hour) at a time.

## Radar

<p>
<picture><source media="(prefers-color-scheme: dark)" srcset="../feature/insights/src/test/screenshots/radar_content_dark.png"><img src="../feature/insights/src/test/screenshots/radar_content_light.png" width="240" align="top" alt="Radar for seven days with dots for Scattered Spider, Akira and Qilin, the guard watching, 21 stories and the New or up list"></picture>
<picture><source media="(prefers-color-scheme: dark)" srcset="../feature/insights/src/test/screenshots/radar_whole_dark.png"><img src="../feature/insights/src/test/screenshots/radar_whole_light.png" width="240" align="top" alt="The whole radar page: New or up entries with Watch and Open subscription, then Most reported actors with bars"></picture>
</p>

Pick 24 hours, 7 days or 30 days. The radar shows one dot for each of the most reported names, sized by its stories,
and the number of stories in the window beside the number before it. A dot is named where there's room, and a row
with nothing in the earlier window says "new".

- **New or up** lists a name that had no story in the window before and has at least two now, or has at least three now,
  at least double, and grew faster than the window as a whole. It says when nothing watches that name, and offers Watch.
- It compares only when both windows were read completely (up to 200 stories each) and the earlier one holds at least 5.
  Otherwise it says why.
- **Most reported** ranks actors, malware, CVEs, techniques, sectors or countries.
- Tap a name to see its stories.

These are counts of published reports, not a risk score.

## Subscriptions

<p>
<picture><source media="(prefers-color-scheme: dark)" srcset="../feature/subscriptions/src/test/screenshots/subs_content_dark.png"><img src="../feature/subscriptions/src/test/screenshots/subs_content_light.png" width="240" align="top" alt="Subscriptions list with filter chips, a realtime row, an hourly row counting down and a paused row"></picture>
<picture><source media="(prefers-color-scheme: dark)" srcset="../feature/subscriptions/src/test/screenshots/subs_paused_dark.png"><img src="../feature/subscriptions/src/test/screenshots/subs_paused_light.png" width="240" align="top" alt="All three subscriptions paused, each saying nobody is watching, with the guard asleep on the first"></picture>
</p>

A row shows the name, what it watches and its schedule.

| Row or control | What it does |
|---|---|
| Scheduled row | counts down to the next alert with a draining bar |
| Realtime row | has a trace that beats once for each check the server answered |
| Paused row | says nobody is watching, and the guard sleeps on one of them |
| Filter | All, Active, Paused or Due soon |
| Sort | newest, next to fire or name |
| Switch | pauses and resumes; it moves at once, and goes back if the server says no |
| Swipe left | deletes, with Undo for 5 seconds, or longer if your accessibility settings give you more time to act |

When a next run time passes, the app asks the server for the new one.

## Create and edit a subscription

<p>
<picture><source media="(prefers-color-scheme: dark)" srcset="../feature/subscriptions/src/test/screenshots/editor_prefilled_dark.png"><img src="../feature/subscriptions/src/test/screenshots/editor_prefilled_light.png" width="240" align="top" alt="New subscription filled in from a ransomware name, with a note that the name is not in the server's list"></picture>
<picture><source media="(prefers-color-scheme: dark)" srcset="../feature/subscriptions/src/test/screenshots/editor_estimate_dark.png"><img src="../feature/subscriptions/src/test/screenshots/editor_estimate_light.png" width="240" align="top" alt="Editor with a daily schedule, time zone UTC, next run and the estimate for the last seven checks"></picture>
</p>

- It's one form with name, filters, schedule and time zone, and you need a name and at least one filter.
- Schedules are realtime, hourly, daily, weekly, monthly or yearly; the fields change to match.
- An hourly schedule follows the local clock: no run at a time the clocks skip, two at a time they repeat.
- The form says when it would next fire and what the draft would have sent. Both are estimates, because the server decides.
- Saving an edit sends only what changed. What you typed survives rotation and the system closing the app, and leaving
  with unsaved changes asks first.
- While a save is running, Back waits for it, for 20 seconds at most. After that the form stays and tells you the save
  may or may not have happened; saving it again unchanged looks for the first copy before sending. If the system closes the app during a create whose answer never arrived,
  saving again can make a second copy.
- If the server rejects a field, its message shows on the form.

## Subscription detail

<p>
<picture><source media="(prefers-color-scheme: dark)" srcset="../feature/subscriptions/src/test/screenshots/subdetail_partial_error_dark.png"><img src="../feature/subscriptions/src/test/screenshots/subdetail_partial_error_light.png" width="240" align="top" alt="Subscription detail where the matching stories failed to load and show their own Try again"></picture>
<picture><source media="(prefers-color-scheme: dark)" srcset="../feature/subscriptions/src/test/screenshots/subdetail_no_matches_dark.png"><img src="../feature/subscriptions/src/test/screenshots/subdetail_no_matches_light.png" width="240" align="top" alt="Subscription detail with no matching stories yet, an all clear scene and an Edit filters button"></picture>
</p>

The subscription and the stories it matches load together. If only the matches fail, the subscription stays and
the matches section has its own retry. Matches look like the story rows of the feed, later pages load as you scroll,
and "Active" is written beside the switch when it's on.

## Push alert

<p><picture><source media="(prefers-color-scheme: dark)" srcset="../feature/alerts/src/test/screenshots/alerts_grouped_dark.png"><img src="../feature/alerts/src/test/screenshots/alerts_grouped_light.png" width="240" align="top" alt="An opened alert: three new stories with their time range and reading time, a link to the subscription, and the stories grouped by category"></picture></p>

A notification shows the text sent with the push, then up to five story titles a moment later. **Pause subscription**
pauses it from the notification; a locked phone asks you to unlock first. A lock screen set to hide private content
shows a generic line.
At most 24 alerts show at once; a new one takes down the oldest.

Tapping it opens the stories behind that alert, including when the app was closed. The screen shows the time range, how
late it was sent, the reading time, a link to the subscription, and the stories grouped by category.

## App lock

<p>
<picture><source media="(prefers-color-scheme: dark)" srcset="../core/uitest/src/test/screenshots/lock_dark.png"><img src="../core/uitest/src/test/screenshots/lock_light.png" width="240" align="top" alt="Lock screen saying ThreatWatch is locked, with an Unlock button"></picture>
<picture><source media="(prefers-color-scheme: dark)" srcset="../core/uitest/src/test/screenshots/settings_security_dark.png"><img src="../core/uitest/src/test/screenshots/settings_security_light.png" width="240" align="top" alt="Settings with Security open: App lock switched on and the choices for locking after leaving the app"></picture>
</p>

You'll find it under Settings, Security, and it's off by default. It asks for your fingerprint, face or screen lock when the app starts and after the
time you choose away from it, and blanks the app in Recents. It doesn't encrypt data, and alerts still arrive.

## Settings

<p>
<picture><source media="(prefers-color-scheme: dark)" srcset="../core/uitest/src/test/screenshots/settings_dark.png"><img src="../core/uitest/src/test/screenshots/settings_light.png" width="240" align="top" alt="Settings with Appearance open: theme, wallpaper colours, story cards and motion"></picture>
<picture><source media="(prefers-color-scheme: dark)" srcset="../core/uitest/src/test/screenshots/privacy_dark.png"><img src="../core/uitest/src/test/screenshots/privacy_light.png" width="240" align="top" alt="Privacy and permissions: each permission with its state and reason, then the protections in force"></picture>
</p>

Theme (dark by default), wallpaper colours, compact story cards, reduced motion, start screen, notification settings,
app lock, the Quick Settings tile, privacy and permissions, licences.

## Outside the app

| Place | What it shows |
|---|---|
| Quick Settings tile | how many subscriptions are active; a tap opens them. Over the lock screen it shows no count. |
| Widget, "Latest threats" | up to three of the newest stories marked CLEAR or GREEN, refreshed about once an hour and after signing in. With app lock on, or after signing out, it shows no titles. |
| Shortcuts | long press the icon for Search threats, New subscription or Manage alerts |

## Offline

<p><picture><source media="(prefers-color-scheme: dark)" srcset="../feature/feed/src/test/screenshots/feed_offline_older_dark.png"><img src="../feature/feed/src/test/screenshots/feed_offline_older_light.png" width="240" align="top" alt="Offline feed: the header says SAVED with a date and time, and a banner offers Try again above the saved stories"></picture></p>

The feed shows the saved stories under a banner with the time they were fetched, and a story you opened before still
opens. Search, filters and the radar need a connection.

## The guard and reduced motion

<p>
<picture><source media="(prefers-color-scheme: dark)" srcset="../feature/feed/src/test/screenshots/feed_loading_dark.png"><img src="../feature/feed/src/test/screenshots/feed_loading_light.png" width="240" align="top" alt="First load: a figure hunting a bug above placeholder cards"></picture>
<picture><source media="(prefers-color-scheme: dark)" srcset="../feature/feed/src/test/screenshots/feed_empty_search_dark.png"><img src="../feature/feed/src/test/screenshots/feed_empty_search_light.png" width="240" align="top" alt="A search with no results: the guard as a detective, and a Clear search button"></picture>
</p>

The stick figures are drawn in code. Moving parts run at up to 30 frames a second and drop to once a second after a
minute without a touch. With animations removed, reduced motion picked in Settings, or battery saver on, there's no
sweep or walking and the numbers still update.

## Debug screen

<p>
<picture><source media="(prefers-color-scheme: dark)" srcset="../feature/debug/src/test/screenshots/debug_tools_dark.png"><img src="../feature/debug/src/test/screenshots/debug_tools_light.png" width="240" align="top" alt="Debug Tools page: publish a story, scenarios, latency slider, failure mode, expire token and data size"></picture>
<picture><source media="(prefers-color-scheme: dark)" srcset="../feature/debug/src/test/screenshots/debug_requests_dark.png"><img src="../feature/debug/src/test/screenshots/debug_requests_light.png" width="240" align="top" alt="Debug Requests page: three logged requests with status, method, time and path, and Share and Clear"></picture>
</p>

Every fake build has it (release included), but a live build only has it as a debug build.

| Page | What it holds |
|---|---|
| Tools | latency and failures (401, 500, timeout, offline), ready made scenarios, expire the token, sign out and in, publish a new story now (fake build), push token and device id, fire or compose a push, copy diagnostics, test crash reporting, and switch off screenshot blocking for demos |
| Requests | the last 50 requests, secrets redacted, with copy as cURL. Share leaves out bodies and query strings. |
| Motion | the watch dial, radar sweep, bars, countdown, check pulse and guard on sample data, with smaller motion parts below |
| Sketches | the drawn scenes |

Two cards in Tools appear in the fake build:

- **Data size:** the server holds 80, 1,000 or 10,000 stories and 3, 50 or 500 subscriptions. The
  extra stories are older than the first 80. Pull down on the feed or the subscriptions to load the new size.
- **Stress run:** a random walk of 200 steps over reads, pause taps, creates, deletes, expired
  tokens and new stories, with faults on. It passes when nothing threw or hung and every switch matches the server, then
  deletes what it created and restores the pause states. The same seed makes the same choices, not the same timing.
