package io.github.darkpandawarrior.threatwatch.core.security

import io.github.darkpandawarrior.threatwatch.core.model.Story

/**
 * One way a story can leave the screen it is read on. The module that owns the way answers with the code its
 * screen runs, so the debug console's attack lab measures what ships. Asking sends, speaks and captures nothing.
 */
interface StoryExit {
    val route: String

    /** What would leave for [story], in words; null when this way refuses. Call from the main thread. */
    fun lets(story: Story): String?
}
