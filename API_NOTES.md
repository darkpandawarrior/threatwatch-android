# API notes

These are the gaps and inconsistencies in the API description the app was built from, with what the app does about each
(the fake backend follows the same choices). Nothing here has been sent to a real backend. If a real one differs, start with the
DTOs in `:core:network` and the mappers in `:core:data`.

## Push payloads

The description shows a title and body beside the data but doesn't say whether the backend sends an FCM
**notification message** or a **data message**. The app accepts both (`PushContent.from`: the notification block wins,
data fills the gaps). Both need `subscription_id` and `window_id` as canonical UUIDs.

| App state | Data message | Notification message |
|---|---|---|
| Foreground | the app builds the notification | the app builds the notification |
| Background | the app builds the notification | the Firebase SDK shows it; a tap arrives as launcher extras |
| Closed (no process) | FCM starts the app, which builds it | the Firebase SDK shows it; a tap starts the app with the extras |
| Force stopped | nothing arrives until the app is opened | nothing arrives until the app is opened |

Only an app built notification gets the story titles and the Pause button. A notification message shown by the SDK has
neither.

Here's what was run on 22 and 23 December 2026. The date of each row follows from its build: `9f4880f` on the 22nd,
`6892dd3`, `30b2518` and `8782e7f` on the 23rd.

| Case | Device | Result |
|---|---|---|
| Data message, app closed, through the FCM HTTP v1 API | Galaxy S26 Ultra, Android 17, release build `9f4880f` | alert within about 3 s including sending, titles about 6 s later; tap opened the 3 seeded stories |
| Notification message, app closed | same phone and build | shown by Android; tap opened the same 3 stories |
| Data message, no process (not force stopped), through the FCM HTTP v1 API | same phone, release build `6892dd3`, fake flavor | shown within 3.3 s including sending, 3 story titles 6 s later; tap, again with no process, opened the alert screen with the right 3 stories |
| The same case again: data message, no process (ended with `am stop-app`, not force stopped), HTTP v1 | same phone, release build `30b2518`, fake flavor | shown within 2.2 s including sending, 3 story titles 6 s later, Pause action present, lock screen version "New threat alert, Unlock to read it"; tap, again with no process, opened the alert screen with the right 3 stories |
| Data message and notification message, app in front and app in the background, HTTP v1 | same phone, release build `8782e7f`, fake flavor | each shown within 3.0 s including sending; a tap opened the right 3 stories. The background data message was sent twice, because the first time the test script did not find the alert to tap |
| Data message, process killed | API 37 emulator | same result as the `9f4880f` rows |
| Tap routing for foreground, background and closed, simulated with `adb shell am start` and the debug button | API 37 emulator | opened the alert screen |

Run on an emulator (Android 17, fake build, release), apart from the phone results above. Each row passed only if the
notification showed and the tap opened the 3 seeded stories.

| Case | Sent by | Build and date |
|---|---|---|
| Data message, app closed | FCM HTTP v1 | `505c1f8`, night of 22 to 23 December 2026; again on `6892dd3`, 23 December |
| Notification message, app in background | FCM HTTP v1 | `505c1f8`, same night |
| Data message, app in foreground | FCM HTTP v1 | `505c1f8`, same night |
| All six pairs of app state and message type | broadcast injected with `adb`, not through FCM | `505c1f8`, same night |

For a notification message with the app closed or in the background there are no story titles in the notification to
compare, so the opened stories were checked by eye.

On the phone, a notification message to a closed app was last sent on `9f4880f`.

Not run: through FCM on this emulator, a notification message to a closed or foreground app or a data message to a background app; a send from the
Firebase console form; a swipe from Recents by hand.

## Auth and errors

1. **No refresh endpoint.** Refresh is the token component's job. The fake simulates it (1 s delay, 120 s token life); a
   live build reads a developer token from `-Pthreatwatch.liveToken`.
2. **No 401 body, and no word on revocation.** The app reads the status code only.
3. **No error body schema.** For a 4xx, `ApiCall` reads `{"detail": "...", "field": "..."}` when present, else the HTTP
   message. The fake sends that shape.
4. **The two DELETE endpoints differ.** A subscription returns 204; a device returns `{"status": "revoked"}`.

## Paging

5. **Pages carry both `page`/`size` and `limit`/`offset`.** The app uses `limit`/`offset`.
6. **`total_pages` for an empty result isn't stated.** The fake returns 0 and the app doesn't read it.
7. **`count` is the only feed total.** It's the count of the current query. Offline, a saved copy under 15 minutes old
   keeps the server's last count; an older one, once its refresh has failed, shows the number of saved stories.
8. **A window holds up to 200 stories but a page up to 50.** The alert loads several pages and fails if any fails.
9. **`offset` stops at 10000.** Paging ends before an offset past that, so a longer result can't be read to the end.

## Fields, filters and names

10. **The subscription says `actors` and `ransomware_families`; the feed query says `actor_names` and `malware`.** The
   DTOs keep each wire name and the app treats `ransomware_families` as `malware`.
11. **What `q` searches isn't stated.** The fake matches title, at a glance, summary, actor names, malware and CVEs,
    ignoring case. A real server may search other fields, so what a search finds depends
    on the server. The app does no matching of its own.
12. **`matched_count` is a string in push data and a number in the window response.** Both are read into an `Int`.
13. **`confidence` is a filter but no payload has it, and neither it nor `tlp` lists its values.** The app sends `High`,
    `Medium`, `Low` and the TLP 2.0 names in title case (`Clear`, `Green`, `Amber`, `Amber+Strict`, `Red`), with no `TLP:`
    prefix. It reads a story's marking the same way, ignoring case and punctuation.
14. **`read_time_minutes` and `at_a_glance` are never said to be guaranteed.** Both are optional.
15. **A category filter option has `value` where a section has `key`.** Same string.
16. **No `GET /news-subscriptions/{id}`.** The app reads its cache, else walks the list, up to the API's last offset of 10000.
17. **`filter-options` has `sort` but no sort key.** The app sends none and shows the order received.

18. **Three parameters aren't offered in the app.** `source`: `filter-options` gives no list of source values to
    pick from. `has_actor`: a yes or no switch beside the actor filter adds little for a reader. `sort` on sections
    (`asc` or `desc` by newest story): the app sends none, so the chips keep the alphabetical default.

## Subscriptions and cadence

19. **`cadence_time` format is given only by example.** The app writes `HH:mm:ss`.
20. **`is_expand` changes the response type.** Each Retrofit method fixes it, so return types are exact.
21. **A PATCH with cadence fields must also send `cadence`, but the answer when it doesn't isn't given.** The fake
    answers 422; the app always sends `cadence` with the other five keys.
22. **How `next_fire_at` moves for `realtime`, or while paused, isn't stated.** Realtime reads "As it happens" with no
    countdown; paused wins over any value.
23. **DST gaps and overlaps aren't specified.** The preview uses `java.time` rules and is labelled an estimate. An hourly time runs when the
    local clock shows its minute, so a skipped time has none and a repeated time has two.
24. **Day of month stops at 28**, so no monthly send on the 29th to 31st.
25. **Timestamps have mixed precision.** A bad story time becomes the epoch; a bad subscription time is an error.

## Unknown values

26. **What to do with an unrecognised value isn't stated.** An unknown cadence, platform, time or zone throws a
    `WireFormatException`, shown as an error and reported as a non-fatal. An unknown TLP marking is treated as
    restricted.

## Following names and explaining matches

27. **A story has a section label but no section key**, while a subscription's categories are keys. "Why it matched"
    maps them through the sections list and says when it can't.
28. **Whether `published_from` and `published_to` are inclusive isn't stated.** The estimate and the radar compare
    publish times themselves, so a story on a boundary counts once.
29. **`updated_at` doesn't say what changed it**, so it's never shown as "last changed".
30. **A story opened from an alert can stop matching.** When the match endpoint answers 404 the app loads the story from
    the feed.
31. **A window's `matched_count` and the matches `count` could disagree.** The screen shows what it loaded and records a
    non-fatal when they differ and `matched_count` is 200 or less.

## Examples and rules that don't agree

32. **A PATCH that changes the cadence has two rules that clash.** An omitted field is left alone, but a cadence field the
    new cadence doesn't use must be unset. The `hourly` example sends only `cadence_minute`, so an old `cadence_time`
    could stay behind. The app sends the unused ones as `null`. The fake takes both forms.
33. **The examples for one window don't agree.** The push for window `0d6b5c0e` says 3 matches, the window response says 1.
    The alert screen takes its count and its stories from the window response, not from the push.
34. **The window example was sent almost four hours after its range ended**, though due subscriptions are checked every
    minute. When the gap is five minutes or more, the alert screen says how late it was sent.
35. **A story that reaches the server late can be missed.** Windows go by `published_ts`, so one published inside a range
    that was already sent never causes a push. The app can't tell. The story still shows in the feed and in the matches.
36. **The order of the feed isn't stated**, only that subscriptions come newest first. The app keeps the server's order and
    checks the top of the feed for new stories, so it expects newest first there too.
37. **A story published while you scroll moves every offset.** The next page can repeat a story, so the app lists each
    key once. If a story is taken away, one can be skipped until the next refresh.
38. **CVEs filter the feed but not a subscription.** When a watch is made from a feed filter, the app names what it had to
    leave out.
39. **How long a window is kept isn't stated.** A 404 shows "This alert is no longer available" and offers no retry.
