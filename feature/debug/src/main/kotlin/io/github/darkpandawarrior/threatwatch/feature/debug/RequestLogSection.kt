package io.github.darkpandawarrior.threatwatch.feature.debug

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.darkpandawarrior.threatwatch.core.designsystem.DesignTokens
import io.github.darkpandawarrior.threatwatch.core.designsystem.component.EmptyState
import io.github.darkpandawarrior.threatwatch.core.designsystem.component.StatusPill
import io.github.darkpandawarrior.threatwatch.core.designsystem.component.StatusTone
import io.github.darkpandawarrior.threatwatch.core.designsystem.motion.staggeredEnter
import io.github.darkpandawarrior.threatwatch.core.network.LoggedRequest
import io.github.darkpandawarrior.threatwatch.core.network.RequestLog
import io.github.darkpandawarrior.threatwatch.core.network.RequestLogFormat

@Composable
fun RequestLogSection(
    log: RequestLog,
    onClear: () -> Unit,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
) {
    val entries by log.entries.collectAsStateWithLifecycle()
    val copier = rememberCopier()
    val context = LocalContext.current
    val shareTitle = stringResource(R.string.debug_requests_share_title)
    var openId by remember { mutableLongStateOf(-1L) }
    if (entries.isEmpty()) {
        Box(modifier.fillMaxSize()) {
            EmptyState(title = stringResource(R.string.debug_requests_empty_title), body = stringResource(R.string.debug_requests_empty_body))
        }
        return
    }
    LazyColumn(modifier, contentPadding = contentPadding, verticalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.s)) {
        item(key = "clear") {
            Row(Modifier.fillMaxWidth()) {
                Text(entries.size.toString(), style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1f).padding(top = DesignTokens.Spacing.m))
                TextButton(onClick = { shareText(context, shareTitle, exportText(entries)) }, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text(stringResource(R.string.debug_requests_share))
                }
                TextButton(onClick = onClear, modifier = Modifier.heightIn(min = 48.dp)) { Text(stringResource(R.string.debug_requests_clear)) }
            }
        }
        items(entries, key = { it.id }) { entry ->
            RequestRow(
                entry = entry,
                expanded = openId == entry.id,
                detailKept = log.keepDetail,
                onToggle = { openId = if (openId == entry.id) -1L else entry.id },
                onCopyCurl = { copier.copy("cURL", RequestLogFormat.curl(entry), sensitive = false) },
                modifier = Modifier.staggeredEnter(entries.indexOf(entry)),
            )
        }
    }
}

@Composable
private fun RequestRow(
    entry: LoggedRequest,
    expanded: Boolean,
    detailKept: Boolean,
    onToggle: () -> Unit,
    onCopyCurl: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(modifier.fillMaxWidth(), shape = DesignTokens.Shape.card, color = MaterialTheme.colorScheme.surfaceContainerLow) {
        Column(Modifier.clickable(onClick = onToggle).heightIn(min = 48.dp).padding(DesignTokens.Spacing.m), verticalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.xs)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.s)) {
                StatusPill(entry.status?.toString() ?: stringResource(R.string.debug_requests_failed), statusTone(entry.status))
                Text(entry.method, style = MaterialTheme.typography.labelLarge)
                Text(
                    stringResource(R.string.debug_requests_ms, entry.durationMs),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Text(
                entry.url.substringAfter("//").substringAfter('/'),
                style = MaterialTheme.typography.bodySmall,
                fontFamily = FontFamily.Monospace,
                maxLines = if (expanded) Int.MAX_VALUE else 1,
                overflow = TextOverflow.Ellipsis,
            )
            AnimatedVisibility(expanded) {
                Column(verticalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.xs)) {
                    entry.failure?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error) }
                    if (!detailKept) {
                        Text(stringResource(R.string.debug_requests_detail_off), style = MaterialTheme.typography.bodySmall)
                    } else {
                        entry.headers.forEach { (n, v) -> Mono("$n: $v") }
                        entry.requestBody?.let { Mono(it) }
                        entry.responseBody?.let { Mono(it) }
                    }
                    OutlinedButton(onClick = onCopyCurl, modifier = Modifier.heightIn(min = 48.dp)) { Text(stringResource(R.string.debug_requests_curl)) }
                }
            }
        }
    }
}

@Composable
private fun Mono(text: String) = Text(text, style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace, modifier = Modifier.padding(vertical = 2.dp))

/** 2xx green, 3xx and 4xx amber, 5xx and failures red. */
internal fun statusTone(status: Int?): StatusTone =
    when {
        status == null -> StatusTone.Danger
        status in 200..299 -> StatusTone.Success
        status in 300..499 -> StatusTone.Warning
        else -> StatusTone.Danger
    }
