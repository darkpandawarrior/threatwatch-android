# User manual

What each part of the app does.

The bottom bar has Feed, Radar, Subscriptions and, in fake builds and live debug builds, Debug. With the phone on its side the same items
are on a rail at the left. The gear on the feed opens Settings. The
story, subscriptions, subscription detail, editor and Debug screens have an information button that explains them.

## First run

One page: what the app is for, and a button to allow notifications. "Not now" skips it. If Android will no longer show
its permission dialog, the page offers system settings. It appears once; "Show intro again" in Settings brings it back.
Opening the app from a push or a shortcut goes straight there.

## Feed

- **The watch dial.** 24 hours round, midnight at the top. Each dot is a listed story from the last day, at the hour it
  was published, in its section's colour. It shows the local time, a mark at the next alert with a countdown under the
  dial, and a guard pacing the top half of the rim. A new story pings its dot and he lifts his lantern. Offline he stands still and
  there is no sweep. When you scroll, the dial folds into a slim bar.
- **The status line** says how current the list is. LIVE means the server answered less than two minutes ago, with
  "Checked N s ago" beside it. A saved copy says SAVED and its time, with the date if it is not from today. A searched or
  filtered list says when it was loaded and is never called live. A failed check says NOT UPDATED.
- **New stories.** While the app is on screen it checks every 60 seconds. At the top of the list, new stories slide
  in. Further down, the list stays put and a button says how many are new; tap it to go up.
- **The list.** The newest story leads and the rest are compact rows, grouped under day headings you can fold.
- Pull down to refresh, also on an empty or error screen. Section chips filter by section; the filter button adds dates, ransomware, TLP, confidence,
  actors, products, sectors and more.
- Search covers stories, actors and CVEs. Results update as you type, and an older search never replaces a newer one.
  Search and filters ask the server. Only the plain feed is saved for offline use.

## Story

- The title, marking and takeaway come first, then the actions, then one labelled row each for actor, malware,
  exploits, technique, sector and country. Below are the summary, how the attack works, the analyst observation, and the
  tools, vendors and products named. Tap a name to see the stories about it. On that list, Watch starts a subscription
  with its filters filled in. A CVE cannot be watched, because subscriptions have no CVE filter.
- When the report names an actor, the story has its own Watch button.
- A story from the last week counts how long ago it was published.
- A story opened from a subscription or an alert says why it matched.
- The bar at the bottom jumps between sections. "Open source" opens the article in a browser tab inside the app; only
  https links with a real host open.

**Share** sends the marking, the title and the source link. It asks first for AMBER and AMBER+STRICT, and is off for
RED and for a marking the app cannot read.

**Listen** reads CLEAR and GREEN reports aloud with a voice installed on the phone, with pause, stop and speed. It stops
when you leave the screen. Other reports have no Listen button.

A story marked AMBER, AMBER+STRICT, RED or unreadable blocks screenshots while it is open.

## Radar

Pick 24 hours, 7 days or 30 days. The radar shows one dot for each of the most reported names, sized by its stories,
and the number of stories in the window beside the number before it. A dot is named where there is room, and a row
with nothing in the earlier window says "new".

- **New or up** lists a name that had no story in the window before and has at least two now, or has at least three now,
  at least double, and grew faster than the window as a whole. It says when nothing watches that name, and offers Watch.
- It compares only when both windows were read completely (up to 200 stories each) and the earlier one holds at least 5.
  Otherwise it says why.
- **Most reported** ranks actors, malware, CVEs, techniques, sectors or countries.
- Tap a name to see its stories.

These are counts of published reports. They are not a risk score.

## Subscriptions

- A row shows the name, what it watches and its schedule. A scheduled row counts down to the next alert with a draining
  bar. A realtime row has a trace that beats once for each check the server answered. A paused row says nobody is
  watching, and the guard sleeps on one of them.
- Filter by All, Active, Paused or Due soon, and sort by newest, next to fire or name.
- **Pause and resume** with the switch. It moves at once. If the server says no, it goes back.
- **Delete** by swiping a row to the left. Undo is offered for 5 seconds, or longer if your accessibility settings give
  you more time to act.
- When a next run time passes, the app asks the server for the new one.

## Create and edit a subscription

- One form: name, filters, schedule and time zone. You need a name and at least one filter.
- Schedules are realtime, hourly, daily, weekly, monthly or yearly; the fields change to match.
- An hourly schedule follows the local clock: no run at a time the clocks skip, two at a time they repeat.
- The form says when it would next fire and what the draft would have sent. Both are estimates; the server decides.
- Saving an edit sends only what changed. What you typed survives rotation and the system closing the app, and leaving
  with unsaved changes asks first.
- While a save is running, Back waits for it, for 20 seconds at most. After that the form stays and tells you the save
  may or may not have happened; saving it again unchanged looks for the first copy before sending. If the system closes the app during a create whose answer never arrived,
  saving again can make a second copy.
- If the server rejects a field, its message shows on the form.

## Subscription detail

The subscription and the stories it matches load together. If only the matches fail, the subscription stays and
the matches section has its own retry. Matches look like the story rows of the feed, later pages load as you scroll,
and "Active" is written beside the switch when it is on.

## Push alert

A notification shows the text sent with the push, then up to five story titles a moment later. **Pause subscription**
pauses it from the notification; a locked phone asks you to unlock first. A lock screen set to hide private content
shows a generic line.
At most 24 alerts show at once; a new one takes down the oldest.

Tapping it opens the stories behind that alert, including when the app was closed. The screen shows the time range, how
late it was sent, the reading time, a link to the subscription, and the stories grouped by category.

## App lock

Settings, Security. Off by default. It asks for your fingerprint, face or screen lock when the app starts and after the
time you choose away from it, and blanks the app in Recents. It does not encrypt data, and alerts still arrive.

## Settings

Theme (dark by default), wallpaper colours, compact story cards, reduced motion, start screen, notification settings,
app lock, the Quick Settings tile, privacy and permissions, licences.

## Outside the app

- **Quick Settings tile:** how many subscriptions are active; a tap opens them. Over the lock screen it shows no count.
- **Widget, "Latest threats":** up to three of the newest stories marked CLEAR or GREEN, refreshed about once an hour and after signing in.
  With app lock on, or after signing out, it shows no titles.
- **Shortcuts:** long press the icon for Search threats, New subscription or Manage alerts.

## Offline

The feed shows the saved stories under a banner with the time they were fetched. A story you opened before also opens.
Search, filters and the radar need a connection.

## The guard and reduced motion

The stick figures are drawn in code. Moving parts run at up to 30 frames a second and drop to once a second after a
minute without a touch. With animations removed, reduced motion picked in Settings, or battery saver on, there is no
sweep or walking and the numbers still update.

## Debug screen

Every fake build has it, release included. A live build has it only as a debug build.

- **Tools:** latency and failures (401, 500, timeout, offline), ready made scenarios, expire the token, sign out and
  in, publish a new story now (fake build),
  push token and device id, fire or compose a push, copy diagnostics, test crash reporting, and switch off
  screenshot blocking for demos.
- **Data size** (in Tools, fake build): the server holds 80, 1,000 or 10,000 stories and 3, 50 or 500 subscriptions. The
  extra stories are older than the first 80. Pull down on the feed or the subscriptions to load the new size.
- **Stress run** (in Tools, fake build): a random walk of 200 steps over reads, pause taps, creates, deletes, expired
  tokens and new stories, with faults on. It passes when nothing threw or hung and every switch matches the server, then
  deletes what it created and restores the pause states. The same seed makes the same choices, not the same timing.
- **Requests:** the last 50 requests, secrets redacted, with copy as cURL. Share leaves out bodies and query strings.
- **Motion:** the watch dial, radar sweep, bars, countdown, check pulse and guard on sample data, with smaller motion
  parts below. **Sketches:** the drawn scenes.
