# API notes

Gaps and inconsistencies I found in `news-api.md`, and what the app does about each. The fake backend follows the same
choices, so the app and the fake agree. If the real backend differs, start with the DTOs in `:core:network` and the
mappers in `:core:data`.

## Auth and errors

1. **No refresh endpoint.** The doc says access tokens expire but never says how to get a new one.
   I treat refresh as the token component's own job. The fake simulates it (1 s delay, 120 s token life) and a live build
   reads a dev token from `-Pthreatwatch.liveToken`.
2. **No 401 body.** The doc does not say what a 401 carries or whether the token is revoked server side.
   The app reacts to the status code only. The fake revokes the token on a forced 401 so that a refresh really runs.
3. **No error body schema.** 4xx and 5xx bodies are undocumented.
   For a 4xx, `ApiCall` reads `{"detail": "...", "field": "..."}` when present and otherwise uses the HTTP message. The
   fake sends that shape.
4. **The two DELETE endpoints answer differently.** A subscription delete returns 204 with no body, and a device delete
   returns `{"status": "revoked"}`.
   Each Retrofit method has its own return type, and the 204 counts as success.

## Paging

5. **Every page carries both `page`/`size` and `limit`/`offset`.** The doc does not say which is authoritative.
   I request and compute with `limit`/`offset` and ignore `page` and `size`.
6. **`total_pages` for an empty result is not stated.** The fake returns 0 and the app does not read it.
7. **`count` is the only total on the feed.** There is no separate total for unfiltered news.
   The header count is the `count` of the current query. Offline, it falls back to the number of cached stories.
8. **A push window holds at most 200 stories but a page is capped at 50.** The alerts list needs several calls.
   `windowMatches` loads pages of 50 up to 200 and fails the whole load if any page fails.

## Fields and names

9. **A subscription has `actors` and `ransomware_families`, but the feed query has `actor_names` and `malware`.** The same
   concepts have different names.
   The DTOs keep each wire name and the domain model uses one name per concept. I treat `ransomware_families` as the
   feed's `malware`, so a tapped malware name and the editor's estimate filter on `malware`.
10. **`matched_count` is a string in the push `data` and a number in the window response.**
    The push path parses the string with `toIntOrNull`, `WindowDto` reads a number, and the models hold an `Int`.
11. **`confidence` is a feed filter but no payload has a confidence field, and neither it nor `tlp` lists its values.**
    The app sends `High`, `Medium` or `Low` for confidence and the TLP 2.0 names (`Clear`, `Green`, `Amber`,
    `Amber+Strict`, `Red`) for `tlp`. A story cannot show its confidence. The fake holds a value per story so the
    filter works.
12. **`read_time_minutes` and `at_a_glance` appear in every example, but the doc never says they are guaranteed.**
    Both are optional in the DTOs (nullable, default null).
13. **The categories filter option has `value` where a section has `key`.** Same string, two field names.
    The categories filter sends the section key as the value, as the doc says.
14. **There is no `GET /news-subscriptions/{id}`.** Detail cannot be loaded directly.
    `get(id)` reads the local cache first and otherwise walks the list, up to 20 pages.
15. **`filter-options` has a `sort` parameter but no stated sort key.**
    The fake sorts by the newest story that carries the value. The app sends no `sort` and shows the order it receives.

## Subscriptions and cadence

16. **The `cadence_time` format is given only by example (`09:00:00`).**
    The app writes `HH:mm:ss`, and reads any time `LocalTime.parse` accepts.
17. **`is_expand` changes the response type.** `true` gives full stories and `false` gives cards.
    The flag is fixed in each Retrofit path, so every method has an exact return type. The feed and single story have one
    method for each value.
18. **PATCH with cadence fields but no `cadence` is not described.**
    The fake answers 422. When a cadence field changes, the app always sends `cadence` and the other five cadence keys,
    with explicit nulls for the unused ones.
19. **How `next_fire_at` moves for `realtime` is not stated**, nor what it means while a subscription is paused.
    A realtime subscription reads "As stories publish", with no countdown, and is never listed as due soon. For the
    others the relative text ("in 3h 12m") is computed from the server's value, and a paused state wins over any value.
20. **DST gaps and overlaps in `cadence_time` are not specified** (02:30 does not exist on a spring-forward day).
    The client-side next fire preview uses `java.time` rules (a gap shifts forward) and is labelled an estimate. The
    server value stays the authority.
21. **Day of month is capped at 28**, so a monthly subscription cannot fire on the 29th to 31st.
    The model enforces 1 to 28 and the editor offers a 28-day grid.
22. **Timestamps have mixed precision** (`...:00Z` in stories, microseconds in subscriptions).
    DTOs keep them as strings and the data layer parses them. A bad story timestamp in the feed or matches becomes the
    epoch, so that one bad row does not blank a list. Subscriptions use a strict parser and report the failure.

## Bad wire values

23. **The doc does not say what a client should do with a value it does not recognise.**
    In a subscription or device, an unknown cadence or platform, or a bad time or timezone, throws a
    `WireFormatException`. It maps to `NetworkError.Serialization`, is shown as an error state and is reported as a
    non-fatal. Unknown TLP markings on a story map to `Unknown`, which the security policy treats as restricted.

## Following names and explaining matches

24. **A story has a `section_label` but no section key**, while a subscription's categories are keys.
    "Why it matched" maps keys to labels with the sections list. When a label is missing or fits several keys, it says
    the category could not be checked.
25. **Whether `published_from` and `published_to` are inclusive is not stated.**
    The editor's estimate and the radar compare publish times themselves: a story on the last check time belongs to the
    next window, and a story in both radar windows counts once, in the current one.
26. **`updated_at` does not say what changed it.** It may move when a scheduled check runs, so it is never shown as
    "last changed".
27. **A story opened from an alert can stop matching its subscription.** When
    `GET /news-subscriptions/{id}/matches/{key}` answers 404, the app loads the story from the feed endpoint. Other
    errors stay errors.
28. **A window's `matched_count` and the matches `count` could disagree.** The screen shows what it loaded. When they
    differ and `matched_count` is 200 or less, the app records a non-fatal.
