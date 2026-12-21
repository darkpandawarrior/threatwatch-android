package io.github.darkpandawarrior.threatwatch.feature.feed

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class NewStoriesReactionTest {
    @Test
    fun aRiseWhileResumedReacts() = assertTrue(shouldReactToTotal(previous = 80, current = 83, resumed = true))

    @Test
    fun theFirstCountIsNotNews() = assertFalse(shouldReactToTotal(previous = null, current = 80, resumed = true))

    @Test
    fun aDropFromANarrowerSearchDoesNotReact() = assertFalse(shouldReactToTotal(previous = 80, current = 12, resumed = true))

    @Test
    fun noChangeDoesNotReact() = assertFalse(shouldReactToTotal(previous = 80, current = 80, resumed = true))

    @Test
    fun aRiseWhileBackgroundedDoesNotReact() = assertFalse(shouldReactToTotal(previous = 80, current = 90, resumed = false))
}
