package io.github.darkpandawarrior.threatwatch

import io.github.darkpandawarrior.threatwatch.lock.AppLock
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class AppLockTest {
    private val lock = AppLock()

    @Test
    fun `a new process starts locked`() = assertFalse(lock.unlocked)

    @Test
    fun `a short absence keeps it unlocked and one as long as the delay locks it`() {
        lock.unlock()
        lock.onStop(now = 1_000, lockAfterMillis = 60_000)
        lock.onStart(now = 60_999)
        assertTrue(lock.unlocked)

        lock.onStop(now = 100_000, lockAfterMillis = 60_000)
        lock.onStart(now = 160_000)
        assertFalse(lock.unlocked)
    }

    @Test
    fun `immediately locks on any return`() {
        lock.unlock()
        lock.onStop(now = 5_000, lockAfterMillis = 0)
        lock.onStart(now = 5_000)
        assertFalse(lock.unlocked)
    }

    @Test
    fun `an unlock reported before the activity is back is not undone by that return`() {
        lock.onStop(now = 0, lockAfterMillis = 0)
        lock.unlock()
        lock.onStart(now = 1)
        assertTrue(lock.unlocked)
    }

    @Test
    fun `a start that no stop preceded changes nothing`() {
        lock.unlock()
        lock.onStart(now = Long.MAX_VALUE)
        assertTrue(lock.unlocked)
    }
}
