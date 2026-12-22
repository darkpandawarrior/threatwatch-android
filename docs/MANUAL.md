# User manual

What each part of the app does and how to use it. Most flows have a short GIF in `docs/images/`, recorded on an emulator
with animations on.

The app has three tabs at the bottom: Feed, Subscriptions and (in debug builds) Debug. The gear on the feed opens
settings (theme, and the intro again). The round "i" on every screen opens help for that screen.

## Sketch characters

The app draws small stick figures in code, with a slightly shaky pencil line. They stop moving when you turn off animations in system settings, and then hold a still pose. Each screen shows at most
one big scene and one small one, and they never block a tap or hold up the content. The sections below say where they appear.
The Debug tab, under Sketches, shows them all.

## First run

![First run](images/first-run.gif)

The first launch shows three pages: watch the feed (a sentinel on a watch tower), subscribe (a figure pinning notes to a
board) and get notified (a paper plane landing in a figure's hands). The last page asks for the notification permission.
Once Android will no longer show its permission dialog, the page offers system settings instead. "Get started" works
whether or not you allow notifications, and Skip ends the intro from the first two pages. The intro appears once; "Show
intro again" in settings brings it back. Opening the app from a push skips it.

## Feed, search and filter

![Feed](images/feed.gif)

- The feed lists story cards, newest first, and loads the next page as you scroll. The fake backend has 80 stories.
- Pull down to refresh.
- The row of section chips filters by section. Tap "All" to clear the filter.
- Tap the search icon to open the search bar. Results update as you type, after a short pause. A slow earlier search never
  replaces the results of a later one. Clearing the box brings back the full feed at once.
- Search and section filters always ask the server. Only the plain feed is kept for offline use.
- A guard with a lantern patrols the header. He startles and points at the list when new stories arrive or you pull to
  refresh. He steps aside when the screen has its own large scene (first load, empty search, failed load). While the app
  renews your session, a small shield deflecting an arrow appears.
- A search with no results shows a detective with question marks. The first load shows a figure chasing a bug with a net.
  A failed load shows a figure repairing a cable, with a retry button.

## Story

![Story](images/story.gif)

Tap a card to open the story. The title and section animate from the card into the page. The page shows the summary, a
TLP badge, and chips for actors, malware, tools, techniques, CVEs, vendors, products, sectors and countries when the story
has them. "Open source" opens the original article in a browser tab inside the app. Only web addresses starting with
https and with a real host open.

Stories marked TLP AMBER, AMBER+STRICT or RED, or with an unreadable marking, block screenshots and screen recording
while open. CLEAR and GREEN stories can be captured. A protected story shows a small figure shushing a security camera
and the words "Screen capture blocked".

## Subscriptions list

There is no separate recording; the pause and delete recordings below show the list.

Each row shows the name, a plain English schedule such as "Weekly, Mondays 09:00, Asia/Kolkata", and when it fires next,
for example "in 3h 12m". The countdown updates each minute. A paused row shows that it is paused instead. Below the list
a guard patrols; when every subscription is paused he dozes on a bench. With no subscriptions yet you see a figure pinning
a note to a board.

## Create and edit a subscription

![Editor](images/editor.gif)

- Use the plus button to create one, or tap a subscription and choose edit.
- Name, filters, cadence and timezone are on one form. Categories come from the server. For the other eight filters, type
  to search; suggestions arrive after a short pause.
- You need at least one filter and a name. Save stays unavailable otherwise.
- Pick a cadence: realtime, hourly, daily, weekly, monthly or yearly. The fields below change to match: minute for hourly,
  time for daily, plus weekday for weekly, plus day of month (1 to 28) for monthly, plus month for yearly. Switching cadence
  keeps what still applies and fills a sensible default for what is new.
- A summary card shows the schedule in words with an estimated next fire time. It is an estimate; the server decides.
- Saving an edit sends only the fields you changed.
- What you typed survives rotation and the system closing the app in the background.

## Pause and resume

![Pause](images/pause.gif)

Use the switch on a row. On means the subscription is active. The switch moves at once. If you tap it many times, the app
sends the latest state and the screen ends up matching the server. If the request fails, the switch shakes and goes back
to what the server last confirmed. For a moment the row shows a guard dozing beside a padlock when you pause it, and
waking and stretching when you resume.

## Delete and undo

![Delete and undo](images/delete-undo.gif)

Swipe a row to the side. The row disappears and a message offers Undo for 5 seconds. Undo brings the row back. If you do
nothing, or delete another row, or leave the screen, the delete is sent. If the delete fails, the row comes back.
The message carries a small figure sweeping a card into a bin.

## Subscription detail

There is no recording of this screen yet.

Tap a row to see the subscription and a preview of the stories it matches now. Both load at the same time.

- If the subscription fails to load, you get an error with a retry button.
- If the subscription loads but the matches fail, you see the subscription and an error inside the matches section with
  its own retry. Retry reloads only the part that failed.
- Tap a match to open the story. The matches show section names, not the raw codes.
- If nothing matches yet, a figure waves an all clear.

## Push alert

![Push alert](images/push-alert.gif)

A notification shows the title and text sent with the push, and the number of new stories when the push includes it. On
a locked screen the content is replaced by a generic line. Tapping it opens the stories behind that notification,
including when the app was not running. The alerts header shows a figure ringing a bell, the story count and the time
window in your own timezone. One alert loads at most 200 stories, and the header says so if the window matched more.

## Offline

![Offline](images/offline.gif)

With no connection, the feed shows the stories saved on the device under a banner: "Offline: showing stories from" and the
time they were fetched. A story you opened before also opens offline. Search and filters need a connection and show an
error with a retry. The banner carries a small figure under an umbrella while broken messages fall.

## Launcher shortcuts

Long press the ThreatWatch icon on the home screen for three shortcuts: Search threats (opens the feed with the search
open), New subscription (opens the subscription editor) and Manage alerts (opens the subscriptions list, where each
subscription's alerts live). On Android 13 and later the icon follows your wallpaper colours when themed icons are on.

## Latest threats widget

Add it from the home screen: long press, Widgets, ThreatWatch, Latest threats. It lists the three newest stories saved on
the phone, with their category and age. Tap a row to open that story. It updates about once an hour when the phone has a
connection, and shows "Open ThreatWatch once to load the latest threats." until the app has saved some. It shows story titles on the home
screen, so remove it if others can see your screen.

## Tablets and large windows

From 840dp wide the feed is on the left and the story on the right. Until you pick a story the right side says "Pick a
story". Back closes the story and leaves the list in place. On a phone nothing changes.

## Debug screen

![Debug](images/debug.gif)

The tab exists in debug builds. It has four pages: Tools, Requests, Motion and Sketches.

- Tools: fake backend latency and failures (401, 500, timeout, offline), expire the token, sign out and in, copy the FCM
  token and device id, post the seeded push locally, turn screenshot protection off for demos, record a non-fatal and
  force a crash. A gremlin snipping a cable appears while a failure mode is on.
- Requests: the last 50 requests with status and time, secrets redacted, with "copy as cURL". "Share" sends status, time,
  method, path and headers, without bodies or query strings.
- Motion: the animated parts of the design system.
- Sketches: every character, with a roughness slider and a switch for the line wobble.

## Theme

![Theme](images/theme.gif)

Settings (the gear on the feed) lets you pick System, Dark or Light. Dark is the default. The app uses its own colours and
ignores the wallpaper palette. Headlines use a serif face and data uses a monospace face. TLP colours follow the TLP protocol. If you turn off animations in the
system settings, motion in the app reduces to simple fades and the sketch characters hold still.
