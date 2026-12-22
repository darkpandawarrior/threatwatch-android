package io.github.darkpandawarrior.threatwatch.lock

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Whether the app lock has been passed. A new process starts locked, and so does a return after the chosen time in
 * the background. Only the screen reads this: pushes are received and posted whatever it says.
 *
 * Snapshot state, so the screen follows it in the same frame it changes. Times are `elapsedRealtime`, which keeps
 * counting while the phone sleeps and cannot be moved by changing the clock.
 */
@Singleton
class AppLock
    @Inject
    constructor() {
        var unlocked by mutableStateOf(false)
            private set

        private var lockAt: Long? = null

        fun unlock() {
            unlocked = true
            // The device credential screen can report success before the activity starts again.
            lockAt = null
        }

        fun onStop(
            now: Long,
            lockAfterMillis: Long,
        ) {
            lockAt = now + lockAfterMillis
        }

        fun onStart(now: Long) {
            lockAt?.let { if (now >= it) unlocked = false }
            lockAt = null
        }
    }
