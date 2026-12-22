package io.github.darkpandawarrior.threatwatch.core.data.tile

import android.app.StatusBarManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.drawable.Icon
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.core.net.toUri
import io.github.darkpandawarrior.threatwatch.core.data.R

/** What the system answered to [SubscriptionsTile.requestAdd]. */
enum class AddTileResult { Added, AlreadyAdded, NotAdded, Failed }

/** The parts of the Quick Settings tile that the app itself calls. */
object SubscriptionsTile {
    /** The subscriptions launch link. A test in `:app` holds it to `LaunchLinks`. */
    const val LINK = "threatwatch://open/subscriptions"

    fun openIntent(context: Context): Intent? =
        context.packageManager.getLaunchIntentForPackage(context.packageName)?.apply {
            data = LINK.toUri()
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }

    /** Asks the system to offer the tile to the user. The system only answers while the app is on screen. */
    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    fun requestAdd(
        context: Context,
        onResult: (AddTileResult) -> Unit,
    ) {
        context.getSystemService(StatusBarManager::class.java).requestAddTileService(
            ComponentName(context, SubscriptionsTileService::class.java),
            context.getString(R.string.tile_label),
            Icon.createWithResource(context, R.drawable.ic_stat_alert),
            context.mainExecutor,
        ) { code -> onResult(resultOf(code)) }
    }

    /** Every code that is not one of the three answers is one of the platform's errors. */
    internal fun resultOf(code: Int): AddTileResult =
        when (code) {
            StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ADDED -> AddTileResult.Added
            StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ALREADY_ADDED -> AddTileResult.AlreadyAdded
            StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_NOT_ADDED -> AddTileResult.NotAdded
            else -> AddTileResult.Failed
        }
}
