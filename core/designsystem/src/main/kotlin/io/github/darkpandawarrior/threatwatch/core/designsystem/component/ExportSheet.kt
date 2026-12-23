package io.github.darkpandawarrior.threatwatch.core.designsystem.component

import android.content.ActivityNotFoundException
import android.content.ContentResolver
import android.net.Uri
import android.provider.OpenableColumns
import android.provider.DocumentsContract
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import io.github.darkpandawarrior.threatwatch.core.designsystem.DesignTokens
import io.github.darkpandawarrior.threatwatch.core.designsystem.R
import io.github.darkpandawarrior.threatwatch.core.model.ExportFailure
import io.github.darkpandawarrior.threatwatch.core.model.ExportFormat
import io.github.darkpandawarrior.threatwatch.core.model.ExportSink
import io.github.darkpandawarrior.threatwatch.core.model.ExportState
import io.github.darkpandawarrior.threatwatch.core.model.ExportSummary
import java.io.OutputStream
import java.time.LocalDate

/** The top bar action that opens the export sheet. */
@Composable
fun ExportButton(onClick: () -> Unit) {
    TextButton(onClick = onClick) { Text(stringResource(R.string.ds_export)) }
}

/**
 * The system file picker and the sheet around it, for any screen that lists stories. The picker grants access to
 * the one file the reader names, so no storage permission is asked for. Keep it composed while [state] is null:
 * the picker's answer can arrive in a new activity.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExportHost(
    state: ExportState?,
    onSave: (ExportFormat, ExportSink) -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val resolver = context.applicationContext.contentResolver
    val csv =
        rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(ExportFormat.Csv.mimeType)) { uri ->
            if (uri != null) onSave(ExportFormat.Csv, DocumentSink(resolver, uri))
        }
    val stix =
        rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(ExportFormat.Stix.mimeType)) { uri ->
            if (uri != null) onSave(ExportFormat.Stix, DocumentSink(resolver, uri))
        }
    if (state == null) return
    val noPicker = stringResource(R.string.ds_export_no_picker)
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        ExportSheetContent(
            state = state,
            onPick = { format ->
                try {
                    (if (format == ExportFormat.Csv) csv else stix).launch("threatwatch-${LocalDate.now()}${format.fileSuffix}")
                } catch (_: ActivityNotFoundException) {
                    Toast.makeText(context, noPicker, Toast.LENGTH_LONG).show()
                }
            },
            onClose = onDismiss,
        )
    }
}

/** What the sheet says, apart from the window it sits in. */
@Composable
fun ExportSheetContent(
    state: ExportState,
    onPick: (ExportFormat) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier
            .verticalScroll(rememberScrollState())
            .padding(horizontal = DesignTokens.Spacing.xxl)
            .padding(bottom = DesignTokens.Spacing.l)
            .navigationBarsPadding(),
        verticalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.m),
    ) {
        Text(stringResource(R.string.ds_export_title), style = MaterialTheme.typography.headlineSmall, modifier = Modifier.semantics { heading() })
        when (state) {
            is ExportState.Reading -> {
                Line(stringResource(R.string.ds_export_reading, minOf(state.done + 1, state.total), state.total), announce = false)
                LinearProgressIndicator(progress = { state.done / state.total.coerceAtLeast(1).toFloat() }, modifier = Modifier.fillMaxWidth())
            }
            is ExportState.Ready -> {
                state.failure?.let {
                    val said =
                        when (it) {
                            ExportFailure.FileRemoved -> R.string.ds_export_failed_removed
                            ExportFailure.FileLeft -> R.string.ds_export_failed_left
                            ExportFailure.FileKept -> R.string.ds_export_failed_kept
                        }
                    Line(stringResource(said), error = true)
                }
                Summary(state.summary)
                val enabled = state.summary.included > 0
                Button(onClick = { onPick(ExportFormat.Csv) }, enabled = enabled, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.ds_export_csv))
                }
                Button(onClick = { onPick(ExportFormat.Stix) }, enabled = enabled, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.ds_export_stix))
                }
            }
            is ExportState.Saving -> Line(stringResource(R.string.ds_export_saving))
            is ExportState.Saved -> Line(pluralStringResource(R.plurals.ds_export_saved, state.count, state.count))
            is ExportState.Lost -> {
                val said =
                    when (state.file) {
                        ExportFailure.FileRemoved -> R.string.ds_export_lost_removed
                        ExportFailure.FileLeft -> R.string.ds_export_lost_left
                        ExportFailure.FileKept -> R.string.ds_export_lost_kept
                    }
                Line(stringResource(said), error = true)
            }
        }
        OutlinedButton(onClick = onClose, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.ds_export_close)) }
    }
}

@Composable
private fun Summary(summary: ExportSummary) {
    Line(
        if (summary.included == 0) {
            stringResource(R.string.ds_export_nothing)
        } else {
            pluralStringResource(R.plurals.ds_export_ready, summary.included, summary.included)
        },
    )
    if (summary.amber > 0) Line(stringResource(R.string.ds_export_amber, summary.amber))
    if (summary.amberStrict > 0) Line(stringResource(R.string.ds_export_amber_strict, summary.amberStrict))
    if (summary.red > 0) Line(stringResource(R.string.ds_export_red, summary.red))
    if (summary.unmarked > 0) Line(stringResource(R.string.ds_export_unmarked, summary.unmarked))
    if (summary.unread > 0) Line(stringResource(R.string.ds_export_unread, summary.unread))
    if (summary.total > summary.loaded) Line(stringResource(R.string.ds_export_partial, summary.loaded, summary.total))
}

@Composable
private fun Line(
    text: String,
    error: Boolean = false,
    // Off for the running count, which would otherwise be read out once per story.
    announce: Boolean = true,
) {
    Text(
        text,
        style = MaterialTheme.typography.bodyMedium,
        color = if (error) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = if (announce) Modifier.semantics { liveRegion = LiveRegionMode.Polite } else Modifier,
    )
}

internal class DocumentSink(
    private val resolver: ContentResolver,
    private val uri: Uri,
) : ExportSink {
    override fun open(): OutputStream? = resolver.openOutputStream(uri, "wt")

    override fun isEmpty(): Boolean =
        resolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)?.use {
            it.moveToFirst() && !it.isNull(0) && it.getLong(0) == 0L
        } == true

    override fun delete(): Boolean = DocumentsContract.deleteDocument(resolver, uri)
}
