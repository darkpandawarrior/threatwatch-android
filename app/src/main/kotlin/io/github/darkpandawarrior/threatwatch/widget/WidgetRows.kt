package io.github.darkpandawarrior.threatwatch.widget

import io.github.darkpandawarrior.threatwatch.core.domain.RelativeTime
import io.github.darkpandawarrior.threatwatch.core.model.StoryCard
import java.time.Instant

/** What the widget draws for one story: the key to open it with, its headline and a "section, age" line. */
internal data class WidgetRow(
    val activityKey: String,
    val title: String,
    val section: String,
    val age: String,
)

/** What goes under the widget's title. */
internal sealed interface WidgetBody {
    /** The app lock is on, so no headline goes on the home screen. */
    data object Locked : WidgetBody

    /** Nothing is kept for a reader who has signed out. */
    data object SignedOut : WidgetBody

    /** No refresh has reached the server yet. */
    data object NotLoaded : WidgetBody

    /** Every story of the last refresh was marked for restricted sharing. */
    data object NoneAllowed : WidgetBody

    data class Stories(val rows: List<WidgetRow>) : WidgetBody
}

internal const val WIDGET_ROWS = 3

/** [stories] is what the last refresh said may be shown, or null when there has been none. */
internal fun widgetBody(
    locked: Boolean,
    stories: List<StoryCard>?,
    now: Instant,
    signedOut: Boolean = false,
): WidgetBody =
    when {
        signedOut -> WidgetBody.SignedOut
        locked -> WidgetBody.Locked
        stories == null -> WidgetBody.NotLoaded
        stories.isEmpty() -> WidgetBody.NoneAllowed
        else ->
            WidgetBody.Stories(
                stories.take(WIDGET_ROWS).map {
                    WidgetRow(it.activityKey, it.title, it.sectionLabel, RelativeTime.ago(now, it.publishedAt))
                },
            )
    }
