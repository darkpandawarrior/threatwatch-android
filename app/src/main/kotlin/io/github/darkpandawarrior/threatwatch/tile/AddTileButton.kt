package io.github.darkpandawarrior.threatwatch.tile

import android.content.Context
import android.os.Build
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.darkpandawarrior.threatwatch.R
import io.github.darkpandawarrior.threatwatch.core.data.tile.AddTileResult
import io.github.darkpandawarrior.threatwatch.core.data.tile.SubscriptionsTile

/**
 * Offers to add the Quick Settings tile. Draws nothing before Android 13, which has no way to ask; there the tile
 * is added by editing Quick Settings. [request] is replaced in tests.
 */
@Composable
fun AddTileButton(
    modifier: Modifier = Modifier,
    request: (Context, (AddTileResult) -> Unit) -> Unit = { context, onResult ->
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) SubscriptionsTile.requestAdd(context, onResult)
    },
) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
    val context = LocalContext.current
    var result by rememberSaveable { mutableStateOf<AddTileResult?>(null) }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        OutlinedButton(onClick = { request(context) { result = it } }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
            Text(stringResource(R.string.tile_add))
        }
        result?.let {
            Text(
                stringResource(it.message),
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            )
        }
    }
}

private val AddTileResult.message: Int
    get() =
        when (this) {
            AddTileResult.Added -> R.string.tile_added
            AddTileResult.AlreadyAdded -> R.string.tile_already_added
            AddTileResult.NotAdded -> R.string.tile_not_added
            AddTileResult.Failed -> R.string.tile_add_failed
        }
