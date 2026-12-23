# Decisions

Most entries say what was chosen, what was rejected and why. Assumptions about the task or the API are
marked, and the gaps in the API description are in [API_NOTES.md](API_NOTES.md).

## Start here

These eight shape most of the app. The rest is for looking things up.

| Question | Chosen | Instead of |
|---|---|---|
| [How is the code split?](#module-layout) | a module per feature, plain Kotlin rules | one app module, or a few layer modules |
| [How is the backend faked?](#a-real-server-inside-the-app) | a real HTTP server in the app | an interceptor with canned answers |
| [Many calls get a 401 at once?](#one-refresh-for-many-401s) | one refresh that answers all of them | a refresh for each failed call |
| [Can an old search beat a newer one?](#search) | no, `flatMapLatest` cancels it | `flatMapMerge` |
| [Fast taps on pause?](#pause-sends-the-latest-state) | send the latest wish, trust only the server's answer | sending each tap, or disabling the switch |
| [One of two requests fails?](#detail-partial-failure-the-task-left-this-open) | keep the subscription, retry the matches; no subscription, no screen | one error screen for either failure |
| [How does a tapped push find its screen?](#one-routing-path) | one path, held until sign in | `navDeepLink`, which navigates twice |
| [Can the model on the phone be trusted?](#the-model-proposes-and-plain-code-checks) | it proposes, plain code checks | trusting the schema, or a cloud model |

## Architecture and modules

### Module layout

There's one module per feature over the `:core` modules, and `:app` owns navigation. The alternatives were one
`:app` module with packages, or a few layer modules. With a module per feature, screen work stays in one module. A new
feed filter still crosses the layers, about 16 files ([the recipe](docs/EXTENDING.md#add-a-filter-to-the-feed)). `:core:model` and `:core:domain` are plain Kotlin/JVM, so you can test cadence rules and PATCH
diffing without Android. The cost is more build files, but the convention plugins absorb that.

### Module rules and the test that holds them

No feature depends on another or on `:core:data`, `:core:database`, `:core:network` or `:core:network-fake`
(`:feature:debug` is the exception, because it drives the backend, the session and the push token). The domain and
model modules import no Android or framework types. Rejected: relying on the convention plugins alone, since a build
file can still add a dependency. `ModuleBoundaryTest` in `:core:testing` fails when one does. It reads the module list
from `settings.gradle.kts`, but it doesn't look for fully qualified names inside code.

One exception: `Repositories.kt` in the domain returns AndroidX `PagingData`. `paging-common` is plain JVM, and a paging
type of our own would mean rebuilding load states, retry and refresh.

### Module placement that is not ideal

- `:core:designsystem` holds the settings, privacy, licences, lock, intro and notification permission screens beside
  the theme and components. They're screens, so they belong in features (or a settings feature).
- `:core:data` holds the notification code, the Pause receiver and the Quick Settings tile. They're Android entry
  points, not data access.
- The alert and radar features each format a time zone name the same way, because features can't depend on each other
  and the shared function hasn't been moved to `:core`.

Rejected for now: moving them. It changes no behaviour and risks breaking a working build late.

### Screen state

Each screen has a ViewModel that exposes `StateFlow`, which Compose collects with the lifecycle. Lists are `PagingData`
flows, and the screen just calls the ViewModel's functions. Domain holds the rules and repository interfaces, and data
implements them. The other option was an MVI framework or one reducer per screen, but plain ViewModels need no extra
library and you can test them directly on the JVM. The cost is that no single type lists every event a screen can send.

### Convention plugins

SDK levels and module setup live in one place, a `build-logic/convention` included build. The other way was copying
plugin blocks into every build file.

### Fake backend only in the fake flavor

`:app` takes `:core:network-fake` through `fakeImplementation`, so the live APK holds none of it and you switch backend by
picking a variant. A runtime switch would have shipped the fake in the live app.

### Story detail is its own feature

The feed, subscription matches and alerts all open it. It could have gone in the design system, but that should not know
a domain screen.

### Hilt, Retrofit, OkHttp, kotlinx.serialization

It's the familiar stack. Koin and Ktor would also work, but nothing here justified switching.

### Result type

`Outcome<T>` with a sealed `DataError`. Rejected: `kotlin.Result` and exceptions, because a `Throwable` can't be matched
exhaustively.

## Fake backend

### A real server inside the app

`mockwebserver3` on 127.0.0.1. An OkHttp interceptor with canned answers would be a
shortcut, but a short circuited 401 never reaches OkHttp's `Authenticator`, so the refresh path wouldn't run and
timeouts would be faked. Retrofit is built once against `http://api.invalid/` and `BaseUrlInterceptor` rewrites the host, since the port is known only at runtime.

### Faults and offline

The fake checks auth, then applies a forced failure (once or always), then answers, then holds the answer back for the
latency (300 ms by default). A forced 401 also revokes the token, so you see a real refresh. Offline closes the socket
partway through the response. Closing before any bytes didn't work, because OkHttp retried silently and the failure
never showed.

### The fake publishes new stories

From the first time the feed is read it adds one story about every 45 seconds, from a set of 56 built from the seed's
own templates, each with its own summary line. After the last one the set starts again under new keys. When each story
went out is kept in a file, so a restarted process goes on from the same place; before, it began again at zero while
the app still held the stories, and nothing new showed for minutes. With only a fixed seed the feed never changes, so checking for new
stories and the radar have nothing to show, and tests couldn't pin random stories. Tests use a fixed clock and see no
change. It sends no scheduled pushes.

### Cleartext

Allowed to 127.0.0.1 and localhost in the fake flavor only.

## Auth

### Token source (assumption)

No login is in scope and the API description has no refresh endpoint, so a token component inside the app owns refresh.
The token stays in memory; a signed out flag is kept in DataStore. In the live flavor the token is
`-Pthreatwatch.liveToken`, and a refresh returns the same one.

### One refresh for many 401s

The OkHttp `Authenticator` calls `SessionManager`, which refreshes behind one `Mutex` and reuses a newer token if the
failed request carried an old one. A request is retried once. Ten parallel calls cause one refresh
(`TokenAuthenticatorConcurrencyTest`). Rejected: refreshing once per failed call.

One refresh answers everyone queued behind it, whether it worked or not, even when the source hands back the same
token, as the live flavor's does. Comparing tokens alone would make each queued 401 refresh in turn
(`SessionManagerTest`).

### A damaged session file means signed out

If the stored flag can't be read, the app starts signed out. Rejected: crashing on every launch, and
treating it as signed in. The first version of the fix signed people in; a review pass caught it, and `DamagedSessionFileTest` now
holds the direction. A damaged settings file starts the app locked, for the same reason.

## Feed, cache and search

### Offset paging

`limit` and `offset`, with the first load the same size as a page. Rejected: `page` and `size`, which the API also
returns. An empty page with `has_next=true` ends the list.

### Offline cache

Room, filled by a Paging `RemoteMediator`. A cache under 15 minutes old is shown without a request. Only the plain feed
is cached, not searches, because a wrong cached result is worse than an honest error. A story's detail is
read back only when there's no connection, so a 404 or 5xx is never hidden. A corrupt row is a miss.
A story is sealed with the Keystore key before it is saved, because Now reads new stories in full and may save a
restricted one nobody opened. Rejected: sealing only restricted markings, which adds a rule to get wrong, and SQLCipher,
a dependency for one column.
With no network the header says the list is the saved copy, and from when, even if no request has failed: the phone's
connectivity decides that, not the last answer. Asking the server to find out would be the very request a fresh copy avoids.

### The saved feed keeps the reader's place

Room rewrites the table on every appended page, and Paging then reads the list again. Without placeholders, Paging counts
the reader's place from the first row it holds and Room counts it from the top of the table, so the row being read left
the screen. `KeepPlacePagingSource` adds the rows above. Rejected: using Room's refresh key as it is. Each re-read takes three pages,
because with one the rows on a tall screen didn't all fit in the new window.

### No limit on pages held

The saved feed once dropped pages past 200 stories (`maxSize`). With pages dropped, the feed screen never settled, so the
limit is gone. The cost: memory has no fixed cap. The list can grow to the whole saved copy when read offline or when scrolling back up.

### Bad timestamps and the subscription cache

A bad story time becomes the epoch so one row can't blank the list; subscriptions are parsed strictly. There's no
single subscription endpoint, so `get(id)` reads the cache and otherwise walks the list. The cache is overlaid on list
items one by one; combining it with the `Pager` flow re-emitted `PagingData` and crashed the tab.

### Search

Debounce 300 ms, `distinctUntilChanged`, `flatMapLatest`. Collecting after the debounce, or using `flatMapMerge`,
can let a slow old request overwrite a newer one. Clearing the box and tapping a section aren't debounced.

Search opens from the Ask bar, not from a field on the feed. The five newest matches update as you type, and "Search the
text for" puts all of them in the list on Now. One bar on every main screen means one place to type; the price is that
the list on Now waits for a tap.

## Live check

### Every 60 seconds, only while looked at

The app asks for the first page of the feed every 60 seconds while it's on screen, online and signed in. With pull
to refresh only, the feed claimed to be live while never asking again. A background job would cost battery for a list
nobody is reading. A new endpoint is out too, because the API doesn't have one. Failures double the wait up to
10 minutes and `Retry-After` is obeyed; a check asked for during that wait runs when it ends. LIVE shows only after an answer less than two intervals old, and never on a
searched or filtered list, which the check doesn't read.

No check the app starts on its own begins within 60 seconds of the one before, even one cut off by leaving the app. In a
long outage the last answer stays old, and a network that dropped and came back used to mean a request on every return.

### Nothing moves under a reader

New stories slide in only at the top of the list. Further down, a button tells you how many are waiting, because inserting
them where you're reading would move the list under you.

## Motion

### One motion clock that rests

The dial, radar sweep, countdown bars and ticking text share one clock per screen. It ticks at most 30 times a second,
drops to once a second after a minute without a touch, stands still under reduced motion, battery saver or a sheet over
the screen, and stops when nothing reads it. It's read while drawing, so nothing recomposes. An animation loop per part
would redraw at the display rate for as long as it is visible.

Limits: not everything is on it. Some drawn scenes have their own clock (20 a second, at rest after 15 seconds), and
loading skeletons and Material transitions animate at the display rate.

A new story moves things for 6 seconds, a touch keeps them moving for 60. Stories arrive about once a minute, so a full
minute for each meant a phone never rested: about 300 frames in 10 seconds with nobody touching. On a phone with the fix
(build `6892dd3`) 10 seconds after a minute untouched drew 60 frames, with a new story arriving in between. A fully
quiet 10 seconds wasn't caught there ([docs/PERFORMANCE.md](docs/PERFORMANCE.md#on-a-real-phone)).

### The guard's place

The guard paces the top half of the watch dial's rim, so the dial needs no space under it for him. He reacts to new stories, stands by the radar, rings the alert bell and sleeps
on a paused subscription. A large scene behind the feed title pushed the first story down, and with no
guard in the header the character was lost. At most one large scene and one small one show on a screen.

### The dial picks stories

The hand takes only a touch that starts on the ring and moves round it more than across it, decided once the finger
passes touch slop. A movement across is never consumed, so anything that scrolls around the dial gets it. Round is up or
down within 45 degrees of level with the centre, on both sides (03:00 to 09:00 and 15:00 to 21:00 on the face). So on
half the ring a vertical swipe turns the hand, and lifting moves the list to the story it names. In the feed the dial
sits above the list, so a swipe on it never scrolled or refreshed the list; the cost is that jump. A minimum
distance round the ring before a pick counts would ignore short swipes, but short drags would then do nothing. It has
not been tried.

The middle names the publication day and time of the story, not the hour under the hand. With no limit on how far the
nearest story may be, the hand's hour over a title would read as when it was published. The weekday is there because the
face holds a day of stories, so an afternoon hour can be yesterday's.

The geometry is plain Kotlin (`DialTouch`), the state and input are one class (`DialHand`), and the feed only says where
a picked story goes. The dots are still painted on one canvas, so a screen reader gets actions on the dial, not a node
per dot. A story named by an action stays named until Go to story or Back to now, with no timeout to race. Dots that can
be picked are spread by story key, or a new arrival would move all the others.

### A shadow that froze a real phone

The scroll to top button morphs from a star to a circle. With an elevation on that shape, the platform computes a
concave shadow, and on a Galaxy S26 Ultra with Android 17 that call
(`SkBaseShadowTessellator::computeConcaveShadow`) hung the render thread: the whole app stopped. Earlier "not responding" dialogs on an
emulator had been put down to the emulator. The phone's stack trace showed where the render thread was. The fix is no elevation on the morphing shape and a plain circular shadow (`MorphingFab`), so the animation stays. Before the fix the release build froze in the first scroll cycle; after it, 60 cycles ran with no freeze.

### Material 3 Expressive, type, TLP badge

`MaterialExpressiveTheme` with hand tuned dark and light palettes; wallpaper colours are a setting and off by default.
Contrast is checked by `PaletteContrastTest`. System serif for headlines and monospace for data, with no font files.
TLP is always spelled out, never colour alone.

### Drawn scenes

Stick figures drawn on a `Canvas`. No maintained Kotlin port of rough.js was found, so the parts in use were ported
(MIT, see [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md)). Image or animation files wouldn't follow the theme.

## Radar and inference

### The radar is computed on the phone

The API has no trends, so the phone reads both windows as full stories and counts names. Rejected: showing a trend,
percentage or risk score, and asking for an endpoint that doesn't exist. It has limits: it compares only windows of up to 200
stories that were read completely (up to four pages of 50), needs at least 5 earlier stories, and is wrong by as much as
publish times are late. It counts reports, not attacks.

### The threat map shows targets, never attacks

The Map tab opens on a world map that lights each country the window's stories name in `target_countries`. The data
says who is targeted and nothing about where an attack came from, so there are no arrows, routes or origins. The
colour is the section with the most of that country's stories, and brightness follows the count. It counts reports,
not attacks, over the same window and the same 200 story limit as the radar, and says when it counted only a part.
While a replay runs, the map and the numbers above it follow, cut at the hour the screen names; the list under it does
not follow. Past 200 stories the list and the country card say they count the newest ones only.

The map is dots on a `Canvas`, a 2 degree grid generated from Natural Earth (public domain) by
`scripts/make-world-map.py`. Rejected: a map library, which needs a new dependency and tiles from a network, and the
land mask of the earlier code it is adapted from, whose source artwork has no licence on record. Natural Earth shows
borders as held on the ground. India is the exception: its outline comes from Natural Earth's India point of view file,
because the author works in India and its official map is the one expected there. A country too small for a cell is
one dot, and a name with no position is listed with a note.

### What the app refuses to infer

No severity or risk, no "first seen", no "often reported together" (the seeded data gives each actor one malware, so it
would show the generator), and no "last changed" (`updated_at` may move on a scheduled check). "Why it matched" uses the
subscription's filters as they are now and says when a category couldn't be checked.

### The estimate replays the schedule

Before saving, the editor reads up to 50 matching stories of recent checks and groups them by the draft's own check
times. A count alone can't say how alerts would group. The estimate never blocks Save.

### A tapped name pushes a filtered list

Adding the name to the feed's filters would change what you set up, and Back wouldn't undo it.
Watch sits on that list, and on a story only for its actors: one subscription from every name in a story would join them
with AND and match almost nothing.

### A phone on its side gets a rail

In a window under 480dp high and at least 600dp wide the bottom bar becomes a navigation rail and the newest story is a
plain row. With the portrait layout only the top edge of the first story showed. The title shares a row with the
headline only where the list itself is at least 600dp wide: beside a story it isn't, and a shared row cut both.

A section name that doesn't fit under its icon is made smaller instead of broken in two, so at large text
a long name stays small while the others grow.

## Attack lab

### It measures, it does not act

The Lab tab's first page attacks the server inside the app: a refresh stampede, forged alerts, a restricted
report, a pause tap war, a server on fire, an alert flood, a tampered secret, a poisoned story, a story that gives the
model orders and a nosy assistant. Every verdict is
measured in that run on the code that ships, and an attack can win. There is no scripted demo, because a result that
cannot come out wrong tells a reader nothing. Each attack is one class behind `Attack`, bound into a Hilt set in its own
file, so adding one touches no list. Its words live in that file and not in resources, for the same reason.

Held needs a working control in the same run and at least one shot that met the defence; otherwise the card says Not
tested. A shot the run could not judge on its own stays unjudged instead of taking the colour of the verdict.
AMBER+STRICT through Share is reported as "Gets through, by choice", with the reason. The list of known gaps below the
cards is written by hand and labelled so, apart from measured results.

The story that gives orders still gets through, and that is the finding: three of its nine orders reach the brief. What a
hostile story says is shown under its own name, and a claim spelled so that no story holds its words can be put on
another story. The check traces words to stories and cannot say whether they are true
([SECURITY.md](SECURITY.md#the-model-on-the-phone-and-functions-for-an-assistant)).

Features stay independent: Share, Listen and the screenshot rule answer through `StoryExit` in `:core:security`, with
the functions their own screen calls. A run puts back the server settings, the pause switch and the alerts, also after
a failure or a cancel. Its alerts carry a marked window id and are taken down on the next start. The flood does not run
while another alert is showing, because the cap would take that one down first. The assistant attack reads its switch
from a settings file of its own, so the user's settings are not written. The first runs found two faults, both repaired: a pause switch left unlike the server
when the reply and the read back were lost, and a right to left override that reached story and alert titles.

## Subscriptions and editor

### Pause sends the latest state

One `Mutex` drain per subscription on the app scope: the switch moves at once, the latest wish is sent after the call in
flight, and only server answers confirm it. The app doesn't send every tap, and it doesn't disable the switch while waiting. A
failed call goes back to the last confirmed value, not `!enabled`, which is wrong under rapid taps. Spaced taps that end
where they began can cost two PATCHes. Pause from an alert always sends, since the local copy may be old.
A write that lands while its reply is lost is read back. When that answer is lost too, the server is asked again after
1, 2, 4 and 8 seconds. An outage longer than that leaves the switch wrong until the next refresh.

### PATCH sends only changes

`diff()` returns a validation failure for a blank name, no filters or an incomplete cadence. Filter lists compare as
sets. The cadence group is sent whole with explicit nulls. `is_paused` is never in an editor PATCH, so a stale value
can't ride along.

### Cadence is a sealed type

Invalid combinations can't be built; the loose shape exists only in the form's `SubscriptionDraft`. The draft is kept
as JSON in `SavedStateHandle` and wins over a late load. The next fire preview is a labelled `java.time` estimate.

An hourly time follows the local clock: it runs when the clock shows its minute. A skipped time has no run and a repeated
time has two, including where the offset changes by part of an hour. Adding an hour to the last run could give a time
already past. The API doesn't say what its server does here.

### A save finishes, and Back waits for it

A create or edit runs in the app scope, so leaving the screen can't cancel it. While it runs, Back and the arrow are
held: a reader who can't see whether it saved tries again. The API has no idempotency key, so a create whose answer
was lost is looked for in the list before it's sent again. The memory of that attempt isn't saved, so a retry after
process death can still create a duplicate, as can a draft changed between the two tries. A create or edit is given up
after 20 seconds in total, because a read timeout never ends a reply that trickles in. The form then stays, Back works
again, and the message says the save may or may not have happened. Rejected: letting the screen leave at once, and
sending the create again without looking.

### A draft nobody touched is not saved

The form is written to `SavedStateHandle` only once it has been edited. An untouched copy used to win over newer server
data after process death, and Save wrote the old values back.

### Delete and undo

One undo window in the ViewModel, testable in virtual time: 5 seconds, or longer when the phone's accessibility "time to
take action" setting asks for it. The commit goes through `SubscriptionControls`, so it survives the ViewModel. A
failed delete brings the row back.
A process killed during the undo window sends no delete, so the subscription is kept.

A swipe can't be seen, and a keyboard can't make one, so a watch's own page also has a bin. It asks first and has no undo:
the page it was on is gone, and one safety step is enough. While the delete runs the dialog can't be closed, so a failure
is always shown, with the button ready to try again.

### Next runs are read again when they pass

When a shown `next_fire_at` is in the past, the list and the detail ask the server again, on return and as minutes pass.
A time the server doesn't move is asked about after one minute, then two, four and so on up to an hour.

### Detail partial failure (the task left this open)

Subscription and matches load in parallel. If the subscription fails, the screen is an error with retry. If only the
matches fail, the subscription shows with its own retry in that section. One error screen for both would hide a
subscription that had loaded.

## Export

CSV and STIX are built on the phone from the full stories and written through the system file picker, so no storage
permission is needed. The rule is the one Share uses, applied again inside both writers. A list row has no marking, so
each listed story is read first (four at a time), and one that cannot be read is left out.

In STIX there is one report per story and one object per name, with no relationships, because the API states none. Ids
are UUIDv5 under a namespace of the app's own. A report or name id is made from the whole object, marking included,
because STIX 2.1 section 3.6 lets one id and `modified` stand for one content only and the API does not say when a story
changed. The same object keeps its id across exports. A re-marked or edited one is a second object that a platform keeps
beside the first, so it never replaces a stricter marking with a weaker one. Markings are those of STIX 2.1, which are
TLP 1.0, so CLEAR is written as white. TLP 1.0 has no AMBER+STRICT: such a report carries TLP:AMBER and also the
AMBER+STRICT marking of the OASIS TLP 2.0 extension. In CSV a cell that starts like a formula gets a leading apostrophe,
also where a semicolon, tab or line break inside a field would start a cell in a spreadsheet that does not split on
commas. A script reading the file has to allow for it. A write that fails deletes the file it had begun, or says it
could not. A file that was never opened for writing is deleted only if it is empty, because the picker also lets the
reader choose a file they already had.

## Push

### One routing path

Taps go through `AlertLinkBus`, with no `navDeepLink`, which would navigate a second time. `PushTarget.parse` accepts
canonical UUIDs only, for both the system tray extras and the app's own link.

### The push service posts and returns

FCM delivers one message at a time, so a title request inside `onMessageReceived` delayed every later alert.
`AlertTitlesWorker` adds the titles afterwards. A coroutine on the app scope wouldn't do, since nothing keeps it alive once
the service returns.

### The alert's picture and its reminder

The picture is the watch dial, drawn with the titles as a large icon. `BigPictureStyle` would show it larger and drop
the list of titles, which matter more. A custom layout with both was rejected: five titles at large text
already fill the height Android allows. A large icon has no description of its own, so the alert's summary line says
what the dial shows.

"Remind me in 1 hour" takes the alert down and hands it to delayed WorkManager work, so it survives the process. It
needs an unlock, as Pause does. The work keeps the push's title and body, which nothing else still has, and sign out
deletes it. An hour later the app asks the server first: a paused or deleted subscription stays quiet, and so does one
the server can't answer for after five tries. A missed reminder was preferred to one for a subscription that was
paused.

No Live Update: Android's guidance keeps them for ongoing activities the user started and lists alerts as
inappropriate. No new channel either, so sound and importance stay where the user set them.

### Alert titles carry no TLP marking

The alert lists up to five titles even though the window response gives no marking for them, so a restricted headline
can't be held back. They stay, because they're what tells you whether to open the alert. A lock screen set
to hide private content shows a generic line. [SECURITY.md](SECURITY.md) states the limit.

### At most 24 alerts

Android drops a new notification once an app has 50 showing, which loses the newest. The app takes down its oldest alert
so that at most 24 show. 24 is a fixed number well under that limit. The app keeps no list of past alerts.

### Listen only for CLEAR and GREEN

Speech goes to the speech engine installed on the phone and can be heard by anyone nearby. Rejected: reading AMBER
aloud after a confirmation. Only an offline voice is used.

### Device registration and sign out

A new token is saved and registered by unique WorkManager work. Sign out sends the DELETE first, with five seconds and
one try. A queued DELETE could run after the session ended and get 401. Retrying it later was rejected too,
since registering the same token returns the same device id and a late DELETE would remove the live registration.

A registration in flight holds a lock that sign out waits on. If it outlasts the five seconds, sign out goes ahead and
queues behind it, then revokes the new device id with the token of the ended session. The queue is in memory, so a
process death in those seconds leaves the device registered.

### Sign-out deletes the saved stories

Once the session has ended, sign-out deletes the saved feed rows, the opened stories and the held subscriptions, and
does it again at the next start that's signed out, in case the process died first. An answer to a request sent before
the delete isn't saved. A failed token refresh keeps the session, so it keeps the cache too. Keeping the rows was the
earlier behaviour, and it left TLP:RED stories on the phone after sign-out (`SignOutCacheTest`).

### No push after sign out

The messaging service drops a message when the saved flag says signed out, and the notifier refuses to post. Android
would otherwise show some notification messages without running the app, so notification delegation is off.
Relying on the revoke alone would fail offline. Not tried on a phone ([SECURITY.md](SECURITY.md)).

## Data belongs to one backend

Both flavors share an application id, so an install can change from the fake backend to a real one. The push
registration, the saved stories and the widget's titles are kept per configured base URL. A second application
id would need its own Firebase app, and keying by request address won't work, because the fake's port changes on every start.

## Crash reporting

From the network, only 5xx responses and unreadable bodies are reported, with no response body. One exception: each time
device registration gives up, that's reported by error kind and status, because it silently stops every alert. A story cache that
can't be read or written is reported by endpoint and exception type only: a decoder's message quotes the text it
failed on, which may be a restricted story. Custom keys come from an allow list of six. R8 merged small exception classes, which a mapping file can't undo, so `proguard-rules.pro` keeps the app's own
`Throwable` subclasses. Rejected: turning off obfuscation.

## Security

The threat model is [SECURITY.md](SECURITY.md).

- **HTTPS only**, system CAs, TLS 1.3 or TLS 1.2 with ECDHE and an AEAD cipher; user CAs trusted only in debug builds.
  A server with neither is refused. Android has the TLS 1.2 suites on every version from `minSdk`.
- **The fake release has the debug menu**, so a reviewer can use it in the minified build too. The controls act on the
  server inside the app and on this phone, with one exception: a forced crash or test non-fatal is sent to my
  Firebase project. The price: anyone holding the phone can copy its push token, add such reports or turn off
  screenshot blocking, and the release carries the menu's code. The live release hides the tab and has no route to it, though the code is still compiled in. Android's
  debuggable flag stays off in both.
- **Pinning off by default.** The production host is unknown and a wrong pin bricks installs.
- **Secrets at rest** with an Android Keystore AES-256-GCM key. Not the deprecated `security-crypto` library.
- **No backups:** `allowBackup=false` alone still permits device to device transfer, so extraction rules exclude all.
- **`FLAG_SECURE`** fails closed for AMBER and above and unknown markings.
- **App lock is a screen gate**, off by default. A Keystore bound lock would stop the push path working while
  the app is closed.
- **Analytics stays** because Crashlytics breadcrumbs need it; its advertising permissions are removed.

## Other platform choices

- **Widget** shows only stories marked CLEAR or GREEN, and none while app lock is on. It has its own small store,
  filled hourly by a worker from the newest page of the feed. It doesn't read the saved feed (those cards carry no
  marking) or fetch inside the widget. Signing out empties the store. The refresh never replaces a list that's open,
  because rows would move under the reader.
- **Shortcuts** use `threatwatch://open/...` links checked against a whitelist, separate from push links.
- **Tablet layout** uses plain panes, because `AnimatedPane` inside the shared transition host drew garbage on an
  emulator.
- **Baseline profile** is committed and filtered to the app and the libraries without their own.

## Now, Map, Watches, Lab and one Ask bar

The four destinations keep their route ids, so deep links, the widget, the tile, the shortcuts and saved state still land
where they did. Only names, icons and the first screen's layout changed. Search, filter and help moved from Now's header
into the Ask sheet, which is one component in `:core:designsystem`. A screen adds its own rows with `OfferAskCommands`, so
the map's command list and the app's are one sheet. The cost: a filter is one tap further away. While you type, the
sheet shows the newest five stories that hold the words, and one more tap lists them all on Now.

The screens use one `AskEngine`, `OnDeviceAsk`, bound in `:core:data`. Plain code answers wherever the model can't, and
the screen says which of the two wrote a line.

"Since you last looked" is the time the answer on screen was read, saved when the reader leaves Now with it in front of
them. An answer a search or a filter hid saves nothing. An answer stays for ten minutes, so reading a story and coming
back does not replace it with "nothing new". Sign-out deletes the time, drops the held answer, and turns the assistant
switch off, so none of the three carries to the next account.

On screen a saved filter is a watch. The code and the API keep the name subscription.

In the Ask sheet a pause or a resume is listed after the typed words, so Enter never changes a watch.

## Testing

Pure JVM tests where possible; ViewModels use virtual time. `asSnapshot` with `cachedIn` hung under the main dispatcher
rule, so paging tests use `PagingCollector`. Data tests use in memory Room. UI tests run on Robolectric with Roborazzi
screenshots, compared locally and not in CI. For the main guards, the guard was removed and the test seen to fail
([AI_USAGE.md](AI_USAGE.md#checks-that-can-fail)).

The scale proofs are a separate task, `./gradlew scaleTest`: the classes named `*ScaleTest`, which every other test task
leaves out. They're long and seeded, and would slow each normal run. CI doesn't run them. What they measured and do
not prove is in [docs/PERFORMANCE.md](docs/PERFORMANCE.md#scale-proofs).

## Assumptions

- "Latest stable API level" is 37; `compileSdk` is 37.1 because the Compose BOM needs it.
- The user is already signed in, so sign out lives in the Lab tab, which a live release doesn't have.
- Both flavors share one application id, so one Firebase app covers them.
- A window holds at most 200 stories; the alert screen loads pages of 50 and fails if any page fails.
- `confidence` is a filter but not in the story payload; the fake keeps a value so the filter works.

## Asking in words, and the functions for an assistant

### Plain code reads words before any model does

`understandByRules` turns typed words into a `FeedQuery` from the server's own sections and filter options, and reads
dates and ids itself. It works on every phone and in tests. The server matches search text as one phrase, so only the
longest run of unknown words is searched and the other runs are listed as dropped. A name after "not" is listed too,
because the API can't leave a value out. Rejected: a model only design, which would leave most phones with nothing.

### The model proposes and plain code checks

`OnDeviceAsk` uses ML Kit's Prompt API (`genai-prompt` 1.0.0, structured output, which the library marks as
experimental) through the `PhoneModel` interface, so tests run against a fake that lies, hangs and throws. A proposed
name counts only when the server offers it. A brief sentence stays only when its names and numbers are in the stories it
cites. Rejected: trusting the schema, which fixes the shape of an answer and says nothing about its content. Rejected: a
cloud model, which would send story text off the phone. The check removes some true sentences, for example one that
counts the stories. That's the preferred mistake.

Runs on a phone changed two rules. For "attacks on banks by russian spies" the model copied the rest of the sentence as
search text, no story held that phrase, and the list was empty. Now, when the model adds a name, its leftover words are
listed as left out and not searched. It also named groups nobody had typed: APT29 and Sandworm in one run, FIN7 and
BlackCat in the next. Who did it is a claim that plain code can't check, so the model may add a section, a sector or a
country, and never a group, a malware family or an id. The cost is that a nickname the server doesn't know stays unread.
The model can still pick the wrong sector, so the note under the chips asks the reader to check.

### App functions are off until switched on

`androidx.appfunctions` 1.0.0, declared with `isEnabled = false` and switched in the system from the stored setting
(`AssistantAccess`). Each call checks the switch, the session and the app lock again, because the system's state can lag.
Titles are limited to CLEAR and GREEN, stricter than the headline on Now, because the answer leaves the app. Rejected: functions
that create or delete a watch, and matching a name loosely.

### What the two libraries cost

ML Kit and AppFunctions add one permission, some components and size, listed in
[SECURITY.md](SECURITY.md#what-the-libraries-add-to-the-release-manifest), and ML Kit reports metrics to Google. Rejected:
a hand written binding to AICore, which isn't a public API. The generated answer classes are kept with `@Keep`, since the
library builds them by name.
