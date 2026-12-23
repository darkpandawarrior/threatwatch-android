package io.github.darkpandawarrior.threatwatch.push

import android.content.Context
import android.content.res.Configuration
import android.graphics.Bitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.darkpandawarrior.threatwatch.core.data.push.AlertPicture
import io.github.darkpandawarrior.threatwatch.core.data.push.AlertStory
import io.github.darkpandawarrior.threatwatch.core.designsystem.live.alertDial
import java.time.ZoneId
import javax.inject.Inject
import kotlin.math.roundToInt

/** Android shows a large icon at about this size. */
private const val ICON_DP = 48
private const val MIN_PX = 96

/** ponytail: 144 px is 83 KB, far under what one notification may carry, and sharp up to xxhdpi. */
internal const val MAX_PICTURE_PX = 144

/** The alert's picture: the watch dial, in the theme of the system, which is the theme of the shade. */
class AlertDialPicture
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
    ) : AlertPicture {
        override fun draw(stories: List<AlertStory>): Bitmap {
            val resources = context.resources
            val night = resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
            val size = (ICON_DP * resources.displayMetrics.density).roundToInt().coerceIn(MIN_PX, MAX_PICTURE_PX)
            return alertDial(stories.map { it.publishedAt to it.section }, ZoneId.systemDefault(), night, size)
                .asAndroidBitmap()
        }
    }
