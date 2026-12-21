# API notes

Gaps and inconsistencies I found in `news-api.md`, and what the app does about each. Each entry is one line for the
problem and one for the handling. The fake backend follows the same choices, so the app and the fake agree. If the real
backend turns out different, the places to change are the DTOs in `:core:network` and the mappers in `:core:data`.

## Auth and errors

1. **No refresh endpoint.** The doc says access tokens expire but never says how to get a new one.
   `SessionManager` treats refresh as the token component's own job; the fake simulates it (1 s delay, 120 s token life)
   and a live build reads a dev token from `-Pthreatwatch.liveToken`.
2. **No 401 body.** The doc does not say what a 401 carries or whether the token is revoked server side.
   The app reacts to the status code only; the fake revokes the token on a forced 401 so refresh really runs.
3. **No error body schema at all.** 4xx and 5xx bodies are undocumented.
   `ApiCall` reads `{"detail": "...", "field": "..."}` when present and falls back to the HTTP message. The fake sends
   that shape.
4. **204 on DELETE has no body, but DELETE of a device returns `{"status": "revoked"}`.** Two delete endpoints, two
   response styles. Each Retrofit method has its own return type; the 204 is treated as success with no body.

## Paging

5. **Both `page`/`size` and `limit`/`offset` appear in every page.** It is unclear which is authoritative.
   I request and compute by `limit`/`offset` only and ignore `page` and `size`.
6. **`total_pages` for an empty result is not stated.** The fake returns 0; the app does not read it.
7. **The feed has `count` as the only total.** There is no total across filters or a separate total for unfiltered news.
   The header count is the `count` of the current query; when offline it falls back to the cached count.
8. **A push window holds at most 200 stories, but pages are capped at 50.** The alerts list needs several calls.
   `windowMatches` loads pages of 50 up to 200 and fails the whole load if any page fails.

## Fields and names

9. **`actors` and `ransomware_families` on a subscription, but `actor_names` and `malware` on the feed query.** The same
    concepts have different names. The DTOs keep each wire name; the domain model uses one name per concept.
10. **`matched_count` is a string in the push `data` and a number in the window response.** `PushDtos` reads a string,
    `WindowDto` reads a number, and the model exposes an `Int`.
11. **`confidence` is a feed filter, but no payload has a confidence field.** The app does not use the filter. The fake
    holds a confidence value per story so the query parameter works.
12. **`read_time_minutes` and `at_a_glance` are shown in every example, but the doc never says they are guaranteed.**
    Both are optional in the DTOs (nullable, default null).
13. **The filter for categories uses `value` (the section key) while sections use `key`.** Same string, two field names.
    The categories filter sends the section key as the value, as the doc says.
14. **There is no `GET /news-subscriptions/{id}`.** Detail cannot be loaded directly.
    `get(id)` reads the local cache first, and otherwise walks the list (at most 20 pages).
15. **`filter-options` has a `sort` parameter, but the sort key is not stated.** The fake sorts by the newest story that
    carries the value; the app sends no `sort` and shows the order it receives.

## Subscriptions and cadence

16. **`cadence_time` format is given only by example (`09:00:00`).** The app writes and parses `HH:mm:ss`.
17. **The `is_expand` parameter changes the response type.** `true` gives full stories, `false` gives cards.
    Each such endpoint has two Retrofit methods with exact return types.
18. **PATCH with cadence fields but no `cadence`** is not described. The fake answers 422; the app always sends `cadence`
    with all six cadence keys (explicit nulls) when any cadence field changes.
19. **How `next_fire_at` moves for `realtime` is not stated**, and neither is what it means while a subscription is
    paused. The relative text ("in 3h 12m") is computed from the server's value, and a paused state wins over any value.
20. **DST gaps and overlaps in `cadence_time` are not specified** (02:30 on a spring forward day does not exist).
    The client side next fire preview uses `java.time` rules (a gap shifts forward) and is labelled an estimate. The
    server value stays the authority.
21. **Day of month is capped at 28**, so a monthly subscription cannot fire on the 29th to 31st. The model enforces 1 to 28 and the editor offers
    a 28 day grid.
22. **Timestamps have mixed precision** (`...:00Z` in stories, microseconds in subscriptions).
    DTOs keep timestamps as strings and the data layer parses them. A bad timestamp becomes the epoch in the feed and
    matches (one bad row must not blank a list); subscriptions use a strict parser and report the failure.

## Bad wire values

23. **Any value the app cannot read** (unknown cadence, bad time) throws a `WireFormatException`, which maps to
    `NetworkError.Serialization`. It is shown as an error state and reported as a non fatal. Unknown TLP markings map to
    `Unknown`, which the security policy treats as restricted.
