package io.github.darkpandawarrior.threatwatch.widget

import io.github.darkpandawarrior.threatwatch.core.network.auth.SessionFlagStore
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.ColorFilter
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.color.ColorProvider
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import io.github.darkpandawarrior.threatwatch.MainActivity
import io.github.darkpandawarrior.threatwatch.R
import io.github.darkpandawarrior.threatwatch.core.data.settings.AppSettings
import io.github.darkpandawarrior.threatwatch.launch.LaunchLinks
import io.github.darkpandawarrior.threatwatch.launch.LaunchTarget
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.time.Instant

@EntryPoint
@InstallIn(SingletonComponent::class)
internal interface WidgetEntryPoint {
    fun stories(): WidgetStories

    fun settings(): AppSettings

    fun session(): SessionFlagStore
}

/**
 * "Latest threats": the three newest stories that are marked TLP CLEAR or GREEN, and none while the app lock is on,
 * because a home screen is read without it. It reads [WidgetStories] only (the periodic [WidgetRefreshWorker] is what
 * fills that), draws no animation (a widget cannot run Canvas scenes) and opens a story by sending [MainActivity] a
 * `threatwatch://open/story/{key}` link, which the app validates like any other launch.
 */
class ThreatsWidget : GlanceAppWidget() {
    override suspend fun provideGlance(
        context: Context,
        id: GlanceId,
    ) {
        val app = EntryPointAccessors.fromApplication(context.applicationContext, WidgetEntryPoint::class.java)
        val state = combine(app.settings().prefs.map { it.appLock }, app.stories().stories, app.session().signedOut, ::Triple)
        val first = state.first()
        // Collected inside the composition: an update of a widget that is still live does not run this function again.
        provideContent {
            val (locked, stories, signedOut) = state.collectAsState(first).value
            WidgetContent(context, widgetBody(locked, stories, Instant.now(), signedOut))
        }
    }
}

// Palette: the app's dark surface and cyan, with a light pair so the widget follows the system theme.
private val Surface = ColorProvider(day = Color(0xFFF2F6F8), night = Color(0xFF0F161C))
private val Ink = ColorProvider(day = Color(0xFF10181E), night = Color(0xFFE3EBF0))
private val Quiet = ColorProvider(day = Color(0xFF4C5C68), night = Color(0xFF9FB0BC))
private val Accent = ColorProvider(day = Color(0xFF00696E), night = Color(0xFF5CE1E6))

@Composable
private fun WidgetContent(
    context: Context,
    body: WidgetBody,
) {
    val openApp = actionStartActivity(Intent(context, MainActivity::class.java).setAction(Intent.ACTION_MAIN))
    Column(GlanceModifier.fillMaxSize().background(Surface).cornerRadius(24.dp).padding(12.dp)) {
        Row(GlanceModifier.fillMaxWidth().clickable(openApp), verticalAlignment = Alignment.CenterVertically) {
            Image(
                ImageProvider(R.drawable.ic_widget_sentinel),
                contentDescription = null,
                modifier = GlanceModifier.size(32.dp),
                colorFilter = ColorFilter.tint(Ink),
            )
            Spacer(GlanceModifier.width(8.dp))
            Text(context.getString(R.string.widget_title), style = TextStyle(color = Accent, fontSize = 16.sp, fontWeight = FontWeight.Bold))
        }
        // Says why this list can differ from the feed.
        if (body != WidgetBody.Locked && body != WidgetBody.SignedOut) Text(context.getString(R.string.widget_marking), style = TextStyle(color = Quiet, fontSize = 11.sp))
        Spacer(GlanceModifier.size(6.dp))
        if (body is WidgetBody.Stories) {
            body.rows.forEach { row -> StoryRow(context, row) }
        } else {
            val why =
                when (body) {
                    WidgetBody.SignedOut -> R.string.widget_signed_out
                    WidgetBody.Locked -> R.string.widget_locked
                    WidgetBody.NoneAllowed -> R.string.widget_none_allowed
                    else -> R.string.widget_empty
                }
            Text(
                context.getString(why),
                modifier = GlanceModifier.fillMaxWidth().padding(vertical = 8.dp).clickable(openApp),
                style = TextStyle(color = Quiet, fontSize = 13.sp),
            )
        }
    }
}

@Composable
private fun StoryRow(
    context: Context,
    row: WidgetRow,
) {
    val open =
        actionStartActivity(
            Intent(context, MainActivity::class.java)
                .setAction(Intent.ACTION_VIEW)
                .setData(Uri.parse(LaunchLinks.uri(LaunchTarget.Story(row.activityKey)))),
        )
    Column(GlanceModifier.fillMaxWidth().padding(vertical = 5.dp).clickable(open)) {
        Text(row.title, maxLines = 2, style = TextStyle(color = Ink, fontSize = 14.sp, fontWeight = FontWeight.Medium))
        Text(
            context.getString(R.string.widget_story_meta, row.section, row.age),
            maxLines = 1,
            style = TextStyle(color = Quiet, fontSize = 11.sp),
        )
    }
}
