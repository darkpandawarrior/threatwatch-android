package io.github.darkpandawarrior.threatwatch.feature.debug

import android.content.ClipData
import android.content.ClipDescription
import android.os.Build
import android.os.PersistableBundle
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.LocalClipboard
import kotlinx.coroutines.launch

/** Copies [text] to the clipboard. A secret is flagged sensitive (Android 13+) so the system hides it from the paste preview. */
fun interface Copier {
    fun copy(label: String, text: String, sensitive: Boolean)
}

@Composable
fun rememberCopier(): Copier {
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()
    return remember(clipboard) {
        Copier { label, text, sensitive ->
            val clip = ClipData.newPlainText(label, text)
            if (sensitive && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                clip.description.extras = PersistableBundle().apply { putBoolean(ClipDescription.EXTRA_IS_SENSITIVE, true) }
            }
            scope.launch { clipboard.setClipEntry(ClipEntry(clip)) }
        }
    }
}
