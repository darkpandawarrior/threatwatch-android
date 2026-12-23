package io.github.darkpandawarrior.threatwatch.ask

import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalResources
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.darkpandawarrior.threatwatch.R
import io.github.darkpandawarrior.threatwatch.core.designsystem.component.AskRegistry
import io.github.darkpandawarrior.threatwatch.core.designsystem.component.AskSheet
import io.github.darkpandawarrior.threatwatch.core.domain.insight.EntityField
import io.github.darkpandawarrior.threatwatch.core.model.StoryCard
import kotlinx.coroutines.launch

/**
 * The one Ask sheet, over whichever screen opened it, and the message for a pause it could not make.
 * [onAsked] brings up Now, where the answer is shown.
 */
@Composable
internal fun AskHost(
    viewModel: AskViewModel,
    registry: AskRegistry,
    open: Boolean,
    onClose: () -> Unit,
    messages: SnackbarHostState,
    places: List<AskPlace>,
    goTo: (AskPlace) -> Unit,
    openWatch: (String) -> Unit,
    openName: (EntityField, String) -> Unit,
    openStory: (StoryCard) -> Unit,
    onAsked: () -> Unit,
) {
    val watches by viewModel.watches.collectAsStateWithLifecycle()
    val names by viewModel.names.collectAsStateWithLifecycle()
    val matches by viewModel.matches.collectAsStateWithLifecycle()
    val failed by viewModel.pauseFailed.collectAsStateWithLifecycle()
    val resources = LocalResources.current
    val scope = rememberCoroutineScope()

    LaunchedEffect(failed) {
        val (id, name) = failed ?: return@LaunchedEffect
        messages.currentSnackbarData?.dismiss()
        // Not in this effect: forgetting the failure ends it, and would take the message with it.
        scope.launch { messages.showSnackbar(resources.getString(R.string.ask_pause_failed, name)) }
        viewModel.onPauseFailureShown(id)
    }

    if (!open) return
    LaunchedEffect(Unit) { viewModel.open() }
    val moves =
        AskMoves(
            goTo = goTo,
            openWatch = openWatch,
            setPaused = { id, name, paused ->
                viewModel.setPaused(id, name, paused)
                val said = if (paused) R.string.ask_pausing else R.string.ask_resuming
                scope.launch { messages.showSnackbar(resources.getString(said, name)) }
            },
            openName = openName,
            understand = { words ->
                viewModel.understand(words)
                onAsked()
            },
            search = { words ->
                viewModel.search(words)
                onAsked()
            },
            openStory = openStory,
        )
    AskSheet(
        commands = { words -> askRows(words, registry.commands, places, watches, names, moves, matches) },
        onDismiss = onClose,
        onWords = viewModel::onWords,
    )
}
