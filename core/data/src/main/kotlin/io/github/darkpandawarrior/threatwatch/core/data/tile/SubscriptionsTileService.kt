package io.github.darkpandawarrior.threatwatch.core.data.tile

import android.app.PendingIntent
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import androidx.core.service.quicksettings.PendingIntentActivityWrapper
import androidx.core.service.quicksettings.TileServiceCompat
import dagger.hilt.android.AndroidEntryPoint
import io.github.darkpandawarrior.threatwatch.core.data.R
import io.github.darkpandawarrior.threatwatch.core.model.DataError
import io.github.darkpandawarrior.threatwatch.core.model.Outcome
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * The Quick Settings tile: how many subscriptions are active, and a tap opens them. Only the system can bind it
 * (`BIND_QUICK_SETTINGS_TILE`). It reads the count each time the panel opens. Over the lock screen it asks for
 * nothing and shows no count, and a tap unlocks first.
 */
@AndroidEntryPoint
class SubscriptionsTileService : TileService() {
    @Inject lateinit var subscriptions: ActiveSubscriptions

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var refresh: Job? = null

    override fun onStartListening() {
        refresh?.cancel()
        if (isLocked) {
            show(getString(R.string.tile_locked), active = false)
            return
        }
        refresh =
            scope.launch {
                val result = subscriptions.count()
                show(detail(result), active = result is Outcome.Success && result.value > 0)
            }
    }

    override fun onStopListening() {
        refresh?.cancel()
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    override fun onClick() {
        if (isLocked) unlockAndRun(::open) else open()
    }

    private fun detail(result: Outcome<Int>): String =
        when (result) {
            is Outcome.Success ->
                if (result.value == 0) {
                    getString(R.string.tile_none)
                } else {
                    resources.getQuantityString(R.plurals.tile_active, result.value, result.value)
                }
            is Outcome.Failure ->
                getString(if (result.error == DataError.Network.Unauthorized) R.string.tile_signed_out else R.string.tile_unavailable)
        }

    private fun show(
        detail: String,
        active: Boolean,
    ) {
        val tile = qsTile ?: return
        val name = getString(R.string.tile_label)
        tile.state = if (active) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        // No subtitle before Android 10, so the label has to carry the count.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            tile.label = name
            tile.subtitle = detail
        } else {
            tile.label = getString(R.string.tile_label_with_detail, detail)
        }
        tile.contentDescription = getString(R.string.tile_description, name, detail)
        tile.updateTile()
    }

    private fun open() {
        val intent = SubscriptionsTile.openIntent(this) ?: return
        // Takes the PendingIntent form from Android 14, which no longer accepts a plain Intent here.
        TileServiceCompat.startActivityAndCollapse(
            this,
            PendingIntentActivityWrapper(this, 0, intent, PendingIntent.FLAG_UPDATE_CURRENT, false),
        )
    }
}
