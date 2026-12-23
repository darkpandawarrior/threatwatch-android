package io.github.darkpandawarrior.threatwatch.core.data.push

import android.graphics.Bitmap
import java.time.Instant

/** When one of the listed stories came out, and the section it is in. No story text. */
data class AlertStory(
    val publishedAt: Instant,
    val section: String,
)

/**
 * Draws the alert's large picture. `:app` implements it with the design system, which this module cannot see.
 * Called off the main thread.
 */
fun interface AlertPicture {
    fun draw(stories: List<AlertStory>): Bitmap
}
