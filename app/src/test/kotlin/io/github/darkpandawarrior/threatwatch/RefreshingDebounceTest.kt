package io.github.darkpandawarrior.threatwatch

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalCoroutinesApi::class)
class RefreshingDebounceTest {
    @Test
    fun `a refresh shorter than the delay never shows the shield`() =
        runTest {
            val source = MutableStateFlow(false)
            val seen = mutableListOf<Boolean>()
            backgroundScope.launch { source.showAfter(300).collect { seen += it } }
            runCurrent()

            source.value = true
            advanceTimeBy(100)
            source.value = false
            advanceTimeBy(1_000)

            assertEquals(listOf(false), seen)
        }

    @Test
    fun `a long refresh shows the shield after the delay and hides it at once`() =
        runTest {
            val source = MutableStateFlow(false)
            val seen = mutableListOf<Boolean>()
            backgroundScope.launch { source.showAfter(300).collect { seen += it } }
            runCurrent()

            source.value = true
            advanceTimeBy(299)
            assertEquals(listOf(false), seen)
            advanceTimeBy(2)
            assertEquals(listOf(false, true), seen)

            source.value = false
            runCurrent()
            assertEquals(listOf(false, true, false), seen)
        }
}
