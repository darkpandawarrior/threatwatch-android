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

internal const val WIDGET_ROWS = 3

internal fun widgetRows(
    stories: List<StoryCard>,
    now: Instant,
): List<WidgetRow> =
    stories.take(WIDGET_ROWS).map {
        WidgetRow(it.activityKey, it.title, it.sectionLabel, RelativeTime.ago(now, it.publishedAt))
    }
