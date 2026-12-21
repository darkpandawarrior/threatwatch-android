# User manual

What each part of the app does and how to use it. Each flow has a placeholder for a short GIF in `docs/images/`
(all TODO until I record them). Flows that are not built yet say so.

The app has three tabs at the bottom: Feed, Subscriptions and (in debug builds) Debug.

## Sketch characters

The app uses small pencil style stick figures drawn in code. They redraw in a slightly shaky way, like a pencil sketch.
They stop moving when you turn off animations in system settings. At the moment all of them can be seen in the Debug tab
gallery. Placing each one on its screen is TODO; the planned place for each is given under the flows below.

## First run

![First run](images/first-run.gif)

TODO: GIF. Onboarding (three pages: watch the feed, subscribe, get notified) and the notification permission step are
not built yet (lands with the push lane). Planned characters: a sentinel on a watch tower (watch), a figure pinning
sticky notes to a board (subscribe), a paper plane landing in a figure's hands (notify). On first launch the app opens
on the feed.

## Feed, search and filter

![Feed](images/feed.gif)

TODO: GIF.

- The feed lists story cards, newest first, and loads the next page as you scroll. The fake backend has 80 stories.
- Pull down to refresh.
- The row of section chips filters by section. Tap a chip to filter; tap it again to clear.
- Tap the search icon to open the search bar. Results update as you type, after a short pause. A slow earlier search never
  replaces the results of a later one. Clearing the box brings back the full feed at once.
- Search and section filters always ask the server. Only the plain feed is kept for offline use.
- Planned characters: a guard patrolling a line in the feed header, a detective who finds nothing on an empty search,
  a figure chasing a bug with a net while loading.

## Story

![Story](images/story.gif)

TODO: GIF.

Tap a card to open the story. The title and section animate from the card into the page. The page shows the summary, a
TLP badge, and chips for actors, malware, tools, techniques, CVEs, vendors, products, sectors and countries when the story
has them. "Open source" opens the original article in a browser tab inside the app. Only web addresses starting with
https and with a real host open.

Stories marked TLP AMBER, AMBER+STRICT or RED, or with an unreadable marking, block screenshots and screen recording
while open. CLEAR and GREEN stories can be captured. Planned character: a figure shushing a security camera, for
protected stories.

## Subscriptions list

![Subscriptions](images/subscriptions.gif)

TODO: GIF.

Each row shows the name, a plain English schedule such as "Weekly, Mondays 09:00, Asia/Kolkata", and when it fires next,
for example "in 3h 12m". The countdown updates each minute. A paused row shows that it is paused instead.

## Create and edit a subscription

![Editor](images/editor.gif)

TODO: GIF.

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

TODO: GIF.

Use the switch on a row. On means the subscription is active. The switch moves at once. If you tap it many times, the app
sends the latest state and the screen ends up matching the server. If the request fails, the switch shakes and goes back
to what the server last confirmed. Planned characters: a guard asleep beside a padlock for a paused row, who wakes and
stretches on resume.

## Delete and undo

![Delete and undo](images/delete-undo.gif)

TODO: GIF.

Swipe a row to the side. The row disappears and a message offers Undo for 5 seconds. Undo brings the row back. If you do
nothing, or delete another row, or leave the screen, the delete is sent. If the delete fails, the row comes back.
Planned character: a figure sweeping a card into a bin, and the card popping back out on undo.

## Subscription detail

![Detail](images/detail.gif)

TODO: GIF.

Tap a row to see the subscription and a preview of the stories it matches now. Both load at the same time.

- If the subscription fails to load, you get an error with a retry button.
- If the subscription loads but the matches fail, you see the subscription and an error inside the matches section with
  its own retry. Retry reloads only the part that failed.
- Tap a match to open the story.

## Push alert

![Push alert](images/push-alert.gif)

TODO: GIF. Lands with the push lane.

When a subscription fires, you get a notification with the subscription name and the first story title. Tapping it opens
the stories behind that notification, including when the app was not running. Planned character: a figure ringing a
bell with a radar ping behind it, in the alerts header.

## Offline

![Offline](images/offline.gif)

TODO: GIF.

With no connection, the feed shows the stories saved on the device under a banner: "Offline: showing stories from" and the
time they were fetched. A story you opened before also opens offline. Search and filters need a connection and show an
error with a retry. Planned character: a figure under an umbrella while broken messages fall.

## Debug screen

![Debug](images/debug.gif)

TODO: GIF. The tab exists in debug builds and currently shows the sketch character gallery. The real controls land with
the push lane:

- Fake backend controls: latency, force a 401, a 500, a timeout or an offline response, and expire the token now.
- The FCM token and registered device id, copyable.
- A button to force a test crash for Crashlytics.
- A button to post the seeded push locally.

Planned character: a gremlin snipping a cable while failure injection is on.

## Theme

![Theme](images/theme.gif)

TODO: GIF.

The app follows the system light or dark setting and uses its own hand tuned colours, not the wallpaper colours. Headlines
use a serif face and data uses a monospace face. TLP colours follow the TLP protocol. If you turn off animations in the
system settings, motion in the app reduces to simple fades and the sketch characters hold still.
