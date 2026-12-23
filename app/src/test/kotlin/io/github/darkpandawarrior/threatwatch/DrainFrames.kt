package io.github.darkpandawarrior.threatwatch

import android.os.Looper
import org.junit.rules.ExternalResource
import org.robolectric.Shadows.shadowOf
import java.time.Duration

/**
 * Runs the frames still queued on the main looper before Robolectric throws the looper away with them. Use it as
 * the outermost rule, so that it runs after the activity is closed.
 *
 * Compose's main dispatcher is one per process, and paged lists run on it. Frame work lost with a looper leaves it
 * waiting for good, and no later test in the process shows a paged list. So one test that fails, or ends in the
 * middle of a frame, looks like every test after it failing too.
 */
class DrainFrames : ExternalResource() {
    override fun after() = repeat(FRAMES) { shadowOf(Looper.getMainLooper()).idleFor(FRAME) }

    private companion object {
        const val FRAMES = 60
        val FRAME: Duration = Duration.ofMillis(16)
    }
}
