package io.github.darkpandawarrior.threatwatch.feature.insights.map

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import io.github.darkpandawarrior.threatwatch.core.designsystem.DesignTokens
import io.github.darkpandawarrior.threatwatch.core.domain.map.cveIn
import io.github.darkpandawarrior.threatwatch.core.domain.map.searchCommands
import io.github.darkpandawarrior.threatwatch.feature.insights.R

/** One thing the bar can do: [title] is what it is called, [kind] what sort of thing it is. Both are searched. */
@Immutable
internal data class Command(
    val title: String,
    val kind: String,
    val run: () -> Unit,
)

/**
 * The command bar in a sheet: type, then tap a row or press Enter for the first one. A whole CVE id that no
 * loaded story names still opens the feed for it, through [onCve]. The shape (filter a list of entries as you
 * type, then invoke) is adapted from the author's earlier command palette.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun CommandSheet(
    commands: List<Command>,
    onCve: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        CommandList(commands, onCve, onDismiss, Modifier.fillMaxSize().imePadding())
    }
}

@Composable
internal fun CommandList(
    commands: List<Command>,
    onCve: (String) -> Unit,
    onDone: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var query by rememberSaveable { mutableStateOf("") }
    val cve = cveIn(query)?.takeIf { id -> commands.none { it.title.equals(id, ignoreCase = true) } }
    val searched = stringResource(R.string.radar_kind_cve)
    val search = cve?.let { Command(stringResource(R.string.command_search_cve, it), searched) { onCve(it) } }
    val found = listOfNotNull(search) + searchCommands(commands, query) { "${it.title} ${it.kind}" }

    fun run(command: Command) {
        onDone()
        command.run()
    }

    fun runFirst() {
        found.firstOrNull()?.let(::run)
    }

    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    Column(modifier) {
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = DesignTokens.Spacing.screen)
                    .focusRequester(focus)
                    .testTag("command-field")
                    .onPreviewKeyEvent {
                        val enter = it.key == Key.Enter || it.key == Key.NumPadEnter
                        if (enter && it.type == KeyEventType.KeyUp) runFirst()
                        enter
                    },
            label = { Text(stringResource(R.string.command_hint)) },
            leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
            keyboardActions = KeyboardActions(onGo = { runFirst() }),
        )
        if (found.isEmpty()) {
            Note(stringResource(R.string.command_nothing), Modifier.padding(DesignTokens.Spacing.screen))
        }
        LazyColumn(Modifier.fillMaxWidth().padding(top = DesignTokens.Spacing.s)) {
            items(found) { command ->
                Column(
                    Modifier
                        .fillMaxWidth()
                        .clickable(role = Role.Button) { run(command) }
                        .heightIn(min = 56.dp)
                        .padding(horizontal = DesignTokens.Spacing.screen, vertical = DesignTokens.Spacing.s),
                    verticalArrangement = Arrangement.Center,
                ) {
                    Text(command.title, style = MaterialTheme.typography.bodyLarge)
                    Text(command.kind, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}
