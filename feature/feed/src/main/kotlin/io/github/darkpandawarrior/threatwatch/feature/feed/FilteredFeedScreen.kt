package io.github.darkpandawarrior.threatwatch.feature.feed

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import io.github.darkpandawarrior.threatwatch.core.domain.insight.Watch
import io.github.darkpandawarrior.threatwatch.core.model.StoryCard

/**
 * The destination of [FilteredFeedRoute]. It holds the contract with the app (open a story, watch this list, go
 * back) and so far draws only the way back.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FilteredFeedDestination(
    onBack: () -> Unit,
    onOpenStory: (StoryCard) -> Unit,
    onWatch: (Watch) -> Unit,
    modifier: Modifier = Modifier,
) {
    TopAppBar(
        title = {},
        modifier = modifier,
        navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.feed_search_back)) } },
    )
}
