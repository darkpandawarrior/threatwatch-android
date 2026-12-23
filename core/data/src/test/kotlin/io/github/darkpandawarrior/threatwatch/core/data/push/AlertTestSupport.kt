package io.github.darkpandawarrior.threatwatch.core.data.push

import android.app.Application
import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import io.github.darkpandawarrior.threatwatch.core.data.FakeThreatWatchApi
import io.github.darkpandawarrior.threatwatch.core.data.subscription.RecordingSink
import io.github.darkpandawarrior.threatwatch.core.domain.AlertTarget
import io.github.darkpandawarrior.threatwatch.core.data.device.FlagStore
import io.github.darkpandawarrior.threatwatch.core.network.ThreatWatchApi
import io.github.darkpandawarrior.threatwatch.core.network.auth.SessionFlagStore
import io.github.darkpandawarrior.threatwatch.core.network.dto.StoryCardDto
import io.github.darkpandawarrior.threatwatch.core.network.dto.WindowDto
import io.github.darkpandawarrior.threatwatch.core.network.dto.WindowMatchesDto
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf

internal const val SUB = "8127922c-a1f5-47c1-ac3e-9886058a9dce"
internal const val W1 = "0d6b5c0e-9d57-4c8a-bd5a-6f3a7a3f2b10"
internal const val W2 = "1e7c6d1f-ae68-4d9b-8e6b-7a4b8b4a3c21"
internal const val PICTURE_PX = 96

internal val context: Application get() = RuntimeEnvironment.getApplication()

internal val notificationManager get() = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

internal fun content(
    window: String = W1,
    count: Int = 3,
) = PushContent(AlertTarget(SUB, window), "Ransomware", "Three new stories matched", count)

internal fun allowNotifications() = shadowOf(context).grantPermissions("android.permission.POST_NOTIFICATIONS")

internal fun windowPage(
    titles: List<String>,
    count: Int = titles.size,
) = WindowMatchesDto(
    count = count,
    page = 1,
    size = 5,
    totalPages = 1,
    limit = 5,
    offset = 0,
    hasNext = count > titles.size,
    hasPrevious = false,
    window = WindowDto(W1, "2026-10-23T13:31:00Z", "2026-10-23T13:33:00Z", count, "2026-10-23T17:23:56Z"),
    items = titles.mapIndexed { i, t -> StoryCardDto("k$i", t, publishedTs = "2026-10-23T13:32:00Z", sectionLabel = "Ransomware") },
)

/** Answers the window request with [answer] and records what was asked. */
internal class WindowApi(
    var answer: suspend () -> WindowMatchesDto = { windowPage(listOf("First story", "Second story", "Third story")) },
) : ThreatWatchApi by FakeThreatWatchApi() {
    val asked = mutableListOf<List<Any?>>()

    override suspend fun getWindowMatches(
        id: String,
        windowId: String,
        limit: Int?,
        offset: Int?,
    ): WindowMatchesDto {
        asked += listOf(id, windowId, limit, offset)
        return answer()
    }
}

internal fun notifier(
    api: ThreatWatchApi = WindowApi(),
    session: SessionFlagStore = FlagStore(),
    picture: AlertPicture = AlertPicture { Bitmap.createBitmap(PICTURE_PX, PICTURE_PX, Bitmap.Config.ARGB_8888) },
) = AlertNotifier(context, { AlertTitles(api, RecordingSink()) }, session, picture).apply {
        launchIntent = { Intent(Intent.ACTION_MAIN).setClassName(context.packageName, "x.Main") }
        queueTitles = {} // no WorkManager here: [postThenAddTitles] runs the step itself
    }

/** What a push does in the app, with the queued titles step run straight away. */
internal suspend fun AlertNotifier.postThenAddTitles(content: PushContent): Boolean {
    if (!post(content)) return false
    addTitles(content.target)
    return true
}

/** The alerts showing, without the group summary. */
internal fun alerts(): List<Notification> =
    notificationManager.activeNotifications.filter { it.tag == null }.map { it.notification }

internal fun Notification.lines(): List<String>? = extras.getCharSequenceArray(Notification.EXTRA_TEXT_LINES)?.map { it.toString() }

internal fun Notification.actionTitles(): List<String> = actions.orEmpty().map { it.title.toString() }

/** The buttons of an alert that has not been acted on. */
internal val BOTH_ACTIONS = listOf("Pause subscription", "Remind me in 1 hour")

internal fun Notification.text(key: String): String? = extras.getCharSequence(key)?.toString()
