package io.github.darkpandawarrior.threatwatch.ask

import android.text.format.Formatter
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.darkpandawarrior.threatwatch.R
import io.github.darkpandawarrior.threatwatch.core.designsystem.DesignTokens
import io.github.darkpandawarrior.threatwatch.core.designsystem.settings.SwitchRow
import io.github.darkpandawarrior.threatwatch.core.domain.AssistantAccess
import io.github.darkpandawarrior.threatwatch.core.domain.ask.AskEngine
import io.github.darkpandawarrior.threatwatch.core.domain.ask.ModelState
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@HiltViewModel
internal class AssistantViewModel
    @Inject
    constructor(
        private val engine: AskEngine,
        private val access: AssistantAccess,
    ) : ViewModel() {
        val model = engine.model

        /** False where Android has no app functions, and then no switch is shown. */
        val functionsSupported = access.supported

        val functionsOn: StateFlow<Boolean> = access.enabled.stateIn(viewModelScope, SharingStarted.Eagerly, false)

        fun setFunctions(on: Boolean) {
            viewModelScope.launch { access.setEnabled(on) }
        }

        fun refresh() {
            viewModelScope.launch { engine.refreshModel() }
        }

        /** Only ever called after the reader has agreed. */
        fun download() {
            viewModelScope.launch { engine.downloadModel() }
        }
    }

/** The model on this phone, and what the phone's assistant may do with the app. */
@Composable
internal fun AssistantSettings(
    model: ModelState,
    functionsSupported: Boolean,
    functionsOn: Boolean,
    onDownload: () -> Unit,
    onFunctions: (Boolean) -> Unit,
) {
    var asking by rememberSaveable { mutableStateOf(false) }
    val context = LocalContext.current
    val words =
        when (model) {
            ModelState.Unsupported -> stringResource(R.string.assistant_model_unsupported)
            ModelState.Downloadable -> stringResource(R.string.assistant_model_downloadable)
            is ModelState.Downloading ->
                stringResource(R.string.assistant_model_downloading, Formatter.formatShortFileSize(context, model.bytes))
            is ModelState.Ready -> stringResource(R.string.assistant_model_ready, model.name)
            ModelState.Resting -> stringResource(R.string.assistant_model_resting)
        }
    Text(words, Modifier.padding(horizontal = DesignTokens.Spacing.screen), style = MaterialTheme.typography.bodyLarge)
    if (model == ModelState.Downloadable) {
        OutlinedButton(onClick = { asking = true }, modifier = Modifier.padding(horizontal = DesignTokens.Spacing.screen)) {
            Text(stringResource(R.string.assistant_download))
        }
    }
    if (functionsSupported) {
        SwitchRow(
            title = stringResource(R.string.assistant_functions),
            detail = stringResource(R.string.assistant_functions_detail),
            checked = functionsOn,
            onChange = onFunctions,
        )
    }
    if (asking) {
        AlertDialog(
            onDismissRequest = { asking = false },
            title = { Text(stringResource(R.string.assistant_download_title)) },
            text = { Text(stringResource(R.string.assistant_download_body)) },
            confirmButton = {
                TextButton(onClick = {
                    asking = false
                    onDownload()
                }) { Text(stringResource(R.string.assistant_download_yes)) }
            },
            dismissButton = { TextButton(onClick = { asking = false }) { Text(stringResource(R.string.assistant_download_no)) } },
        )
    }
}
