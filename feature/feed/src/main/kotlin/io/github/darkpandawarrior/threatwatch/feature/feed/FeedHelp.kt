package io.github.darkpandawarrior.threatwatch.feature.feed

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import io.github.darkpandawarrior.threatwatch.core.designsystem.component.HelpIconButton
import io.github.darkpandawarrior.threatwatch.core.designsystem.component.HelpItem

/** What the feed's parts mean. It sits at the end of the search row, so it takes no height from the list. */
@Composable
internal fun FeedHelpButton() {
    HelpIconButton(
        title = stringResource(R.string.feed_title),
        items =
            listOf(
                HelpItem(stringResource(R.string.feed_help_live_heading), stringResource(R.string.feed_help_live_body)),
                HelpItem(stringResource(R.string.feed_help_dial_heading), stringResource(R.string.feed_help_dial_body)),
                HelpItem(stringResource(R.string.feed_help_new_heading), stringResource(R.string.feed_help_new_body)),
                HelpItem(stringResource(R.string.feed_help_sections_heading), stringResource(R.string.feed_help_sections_body)),
                HelpItem(stringResource(R.string.feed_help_search_heading), stringResource(R.string.feed_help_search_body)),
            ),
    )
}
