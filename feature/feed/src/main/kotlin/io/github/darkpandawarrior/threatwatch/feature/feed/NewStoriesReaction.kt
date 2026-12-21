package io.github.darkpandawarrior.threatwatch.feature.feed

/**
 * Whether the patrol guard should look up: the story count went UP from a count we had already seen, and the
 * feed is on screen. The first count (previous == null), a drop (a narrower search) and a background refresh
 * are not news.
 */
internal fun shouldReactToTotal(
    previous: Int?,
    current: Int?,
    resumed: Boolean,
): Boolean = resumed && previous != null && current != null && current > previous
