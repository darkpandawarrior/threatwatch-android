package io.github.darkpandawarrior.threatwatch.core.designsystem.component

import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.darkpandawarrior.threatwatch.core.designsystem.DesignTokens
import io.github.darkpandawarrior.threatwatch.core.designsystem.R

/**
 * One thing the Ask bar can do: [title] is what it is called, [kind] what sort of thing it is. Both are searched.
 * [said] stands in for [kind] on screen and may change while the row stays the same row.
 */
@Immutable
data class AskCommand(
    val title: String,
    val kind: String,
    val said: String = kind,
    val run: () -> Unit,
)

/** What the screen in front of the reader adds to the Ask sheet, over what the app offers everywhere. */
@Stable
class AskRegistry {
    private val offered = mutableStateMapOf<Any, List<AskCommand>>()
    val commands: List<AskCommand> get() = offered.values.flatten()

    internal fun offer(
        owner: Any,
        commands: List<AskCommand>,
    ) {
        offered[owner] = commands
    }

    internal fun withdraw(owner: Any) {
        offered.remove(owner)
    }
}

/** Null where there is no Ask bar, as in a screen shown on its own. */
val LocalAskRegistry = compositionLocalOf<AskRegistry?> { null }

/** Adds [commands] to the Ask sheet for as long as the caller is on screen. */
@Composable
fun OfferAskCommands(commands: List<AskCommand>) {
    val registry = LocalAskRegistry.current ?: return
    val owner = remember { Any() }
    SideEffect { registry.offer(owner, commands) }
    DisposableEffect(registry) { onDispose { registry.withdraw(owner) } }
}

/**
 * The line above the navigation that opens the Ask sheet. It is drawn as a prompt with a small watch mark, not
 * as a box, and sits on the navigation's own surface so the two read as one dock.
 */
@Composable
fun AskBar(
    onOpen: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val label = stringResource(R.string.ask_bar_open)
    Surface(color = scheme.surfaceContainer, modifier = modifier.fillMaxWidth()) {
        Column {
            HorizontalDivider(color = scheme.outlineVariant)
            Row(
                Modifier
                    .fillMaxWidth()
                    .clickable(onClickLabel = label, role = Role.Button, onClick = onOpen)
                    .testTag("ask-bar")
                    .heightIn(min = 48.dp)
                    .padding(horizontal = DesignTokens.Spacing.screen, vertical = DesignTokens.Spacing.xs),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.m),
            ) {
                WatchMark()
                Text(
                    stringResource(R.string.ask_bar_hint),
                    style = MaterialTheme.typography.bodyLarge,
                    color = scheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/** A still radar: two rings, a hand and one contact. */
@Composable
private fun WatchMark() {
    val ring = MaterialTheme.colorScheme.primary
    Canvas(Modifier.size(22.dp)) {
        val stroke = Stroke(1.5.dp.toPx())
        drawCircle(ring, style = stroke)
        drawCircle(ring, radius = size.minDimension / 5f, style = stroke)
        drawLine(ring, center, Offset(size.width * 0.85f, size.height * 0.15f), strokeWidth = 1.5.dp.toPx())
        drawCircle(ring, radius = 2.dp.toPx(), center = Offset(size.width * 0.3f, size.height * 0.68f))
    }
}

/**
 * The Ask sheet: type, then tap a row or press Enter for the first one. [commands] answers with the rows for the
 * words typed so far, best first. The shape (filter a list of entries as you type, then invoke) is adapted from
 * the author's earlier command palette.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AskSheet(
    commands: @Composable (String) -> List<AskCommand>,
    onDismiss: () -> Unit,
    onWords: (String) -> Unit = {},
) {
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        AskList(commands, onDismiss, Modifier.fillMaxSize().imePadding(), onWords)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AskList(
    commands: @Composable (String) -> List<AskCommand>,
    onDone: () -> Unit,
    modifier: Modifier = Modifier,
    onWords: (String) -> Unit = {},
) {
    var query by rememberSaveable { mutableStateOf("") }
    val tell by rememberUpdatedState(onWords)
    LaunchedEffect(query) { tell(query) }
    val found = commands(query)

    fun run(command: AskCommand) {
        onDone()
        command.run()
    }

    fun runFirst() {
        found.firstOrNull()?.let(::run)
    }

    // Rows arrive while the sheet is open. Each has a key, so a press stays with the row it began on. Two watches can
    // share a name, and a list refuses two rows with one key, hence the count.
    val named = mutableMapOf<String, Int>()
    val rows =
        found.map { command ->
            val name = "${command.kind}\n${command.title}"
            val nth = named.getOrDefault(name, 0)
            named[name] = nth + 1
            "$name\n$nth" to command
        }
    val list = rememberLazyListState()
    // A list still at the top stays there: by key alone it would hold its old first row and hide new ones above it.
    SideEffect { if (!list.canScrollBackward) list.requestScrollToItem(0) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    Column(modifier) {
        // A prompt over a line, not a boxed field: the same mark as the bar it opened from.
        TextField(
            value = query,
            onValueChange = {
                query = it
                list.requestScrollToItem(0)
            },
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = DesignTokens.Spacing.xs)
                    .focusRequester(focus)
                    .testTag("command-field")
                    .onPreviewKeyEvent {
                        val enter = it.key == Key.Enter || it.key == Key.NumPadEnter
                        if (enter && it.type == KeyEventType.KeyUp) runFirst()
                        enter
                    },
            textStyle = MaterialTheme.typography.titleLarge,
            placeholder = { Text(stringResource(R.string.ask_bar_hint), style = MaterialTheme.typography.titleLarge) },
            leadingIcon = { WatchMark() },
            singleLine = true,
            colors =
                TextFieldDefaults.colors(
                    focusedContainerColor = Color.Transparent,
                    unfocusedContainerColor = Color.Transparent,
                ),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
            keyboardActions = KeyboardActions(onGo = { runFirst() }),
        )
        LazyColumn(Modifier.fillMaxWidth().padding(top = DesignTokens.Spacing.s), list) {
            items(rows, key = { it.first }) { (_, command) ->
                // What it is sits at the end of the row, and drops under the name when there is no room beside it.
                FlowRow(
                    Modifier
                        .fillMaxWidth()
                        .clickable(role = Role.Button) { run(command) }
                        .semantics(mergeDescendants = true) {}
                        .heightIn(min = 52.dp)
                        .padding(horizontal = DesignTokens.Spacing.screen, vertical = DesignTokens.Spacing.s),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    itemVerticalAlignment = Alignment.CenterVertically,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Text(command.title, Modifier.padding(end = DesignTokens.Spacing.m), style = MaterialTheme.typography.titleMedium)
                    Text(
                        command.said,
                        // Only an answer that lands later is announced.
                        if (command.said == command.kind) Modifier else Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}
