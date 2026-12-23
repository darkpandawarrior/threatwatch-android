package io.github.darkpandawarrior.threatwatch.core.data.push

import android.Manifest
import android.annotation.SuppressLint
import android.app.Notification
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.text.format.DateFormat
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import dagger.Lazy
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.darkpandawarrior.threatwatch.core.data.R
import io.github.darkpandawarrior.threatwatch.core.domain.AlertTarget
import io.github.darkpandawarrior.threatwatch.core.network.auth.SessionFlagStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import java.time.Instant
import java.util.Date
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

/** Posts an alert. The Lab tab's tests fake it instead of using a real notification manager. */
fun interface AlertPoster {
    /** True when a notification was handed to the system. */
    fun post(content: PushContent): Boolean

    /** [post], then asks for whatever more detail the alert can be given. Nothing slow is waited for. */
    fun deliver(content: PushContent): Boolean = post(content)

    /** Takes down every alert that is showing. */
    fun clear() = Unit

    /** The alerts showing now. */
    fun showing(): List<AlertTarget> = emptyList()

    /** Takes down these alerts and no others. */
    fun remove(targets: Collection<AlertTarget>) = Unit

    /** Notes what shows now. Calling the result shows again whatever of it has been taken down since. */
    fun keep(): () -> Unit = {}
}

/**
 * Shows the notification for one push. The FCM service calls [deliver]: the basic alert goes out at once, and
 * [AlertTitlesWorker] later posts the same notification again with the story titles. The service never waits for
 * them, because FCM hands over one message at a time and the next alert would wait too.
 *
 * The tap opens the app's launcher activity with `threatwatch://alerts/{subscription}/{window}` as data, so
 * this module needs no `:app` class. The notification id AND the PendingIntent request code come from the
 * window id: a constant would make two windows share one PendingIntent, and the second tap would open the
 * first window. The PendingIntent is immutable (a lint error otherwise) and the notification hides its
 * content on the lock screen behind a generic public version, because the text names a threat topic.
 *
 * Alerts share one group. A summary is added once two are showing.
 *
 * With the titles comes a large picture from [AlertPicture], and two actions: Pause, and a reminder in one hour
 * ([AlertReminderWorker]). The lock screen version has neither the picture nor the titles.
 */
@Singleton
class AlertNotifier
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
        // Lazy: nothing of the network stack is built until the alert is already out.
        private val titles: Lazy<AlertTitles>,
        private val session: SessionFlagStore,
        private val picture: AlertPicture,
    ) : AlertPoster {
        /** Where a tap goes. Overridable in tests, which have no launcher activity to resolve. */
        internal var launchIntent: () -> Intent? = { context.packageManager.getLaunchIntentForPackage(context.packageName) }

        /** How the titles step is started. Overridable in tests, which call [addTitles] themselves. */
        internal var queueTitles: (AlertTarget) -> Unit = { AlertTitlesWorker.enqueue(context, it) }

        /** How "Remind me in 1 hour" is kept. It returns once the work is saved, and throws when it cannot be. */
        internal var queueReminder: (PushContent) -> Unit = { AlertReminderWorker.enqueue(context, it) }

        internal var cancelReminders: () -> Unit = { AlertReminderWorker.cancelAll(context) }

        private val manager get() = NotificationManagerCompat.from(context)

        /** Where each alert's Pause action got to, so adding the titles later cannot undo it. Also the post lock. */
        private val pauseStatuses = mutableMapOf<Int, PauseStatus>()

        /** False when it could not be shown (signed out, permission off, no launcher). */
        override fun post(content: PushContent): Boolean {
            if (!permitted()) return false
            val id = idFor(content.target)
            synchronized(pauseStatuses) {
                // Read under the lock clear() takes. Sign-out saves the flag before it clears, so a push that
                // races it is either refused here or taken down there.
                if (runBlocking { session.signedOut.first() }) return false
                pauseStatuses.remove(id)
                val notification = build(content) ?: return false
                makeRoom(id)
                show(id, notification)
                // Grouping is cosmetic: it must never cost the alert.
                runCatching { updateSummary(id) }
            }
            return true
        }

        override fun deliver(content: PushContent): Boolean {
            if (!post(content)) return false
            // The alert is already out. The class only: the message can carry ids.
            runCatching { queueTitles(content.target) }
                .onFailure { Log.w(TAG, "Could not queue story titles (${it.javaClass.simpleName})") }
            return true
        }

        override fun clear() {
            synchronized(pauseStatuses) {
                pauseStatuses.clear()
                manager.cancelAll()
                // A reminder must not outlive the session, and it holds the text of its push.
                runCatching { cancelReminders() }
                    .onFailure { Log.w(TAG, "Could not cancel reminders (${it.javaClass.simpleName})") }
            }
        }

        override fun showing(): List<AlertTarget> = alerts().mapNotNull { AlertLinks.fromUri(it.notification.extras.getString(EXTRA_LINK)) }

        override fun remove(targets: Collection<AlertTarget>) {
            synchronized(pauseStatuses) {
                val gone = targets.map(::idFor).toSet()
                gone.forEach {
                    pauseStatuses.remove(it)
                    manager.cancel(it)
                }
                // cancel() is asynchronous, so what is gone is left out by hand.
                if (alerts().count { it.id !in gone } < 2) manager.cancel(SUMMARY_TAG, SUMMARY_ID)
            }
        }

        override fun keep(): () -> Unit {
            val kept = alerts()
            return {
                synchronized(pauseStatuses) {
                    // Sign-out may have come in between, and nothing shows after it.
                    if (permitted() && !runBlocking { session.signedOut.first() }) {
                        kept.filter { active(it.id) == null }.forEach { show(it.id, it.notification) }
                        if (kept.size > 1) runCatching { updateSummary(kept.first().id) }
                    }
                }
            }
        }

        /** Rewrites a showing alert for its Pause action. One the user has swiped away stays away. */
        internal fun showPauseStatus(
            target: AlertTarget,
            status: PauseStatus,
        ) {
            val id = idFor(target)
            synchronized(pauseStatuses) {
                pauseStatuses[id] = status
                val extras = active(id)?.extras ?: return
                if (!permitted()) return
                build(extras.content(target), extras.listed(), status, arrivedAt(id))?.let { show(id, it) }
            }
        }

        /**
         * Takes a showing alert down and keeps it for one hour. The work is saved before the alert goes, so one
         * that cannot be saved stays where it is. One no longer showing is left alone.
         */
        internal fun remindLater(target: AlertTarget) {
            val id = idFor(target)
            synchronized(pauseStatuses) {
                val extras = active(id)?.extras ?: return
                // Under the lock, so that a sign-out's cancel cannot run before the work it has to cancel exists.
                runCatching { queueReminder(extras.content(target)) }.onFailure {
                    Log.w(TAG, "Could not set a reminder (${it.javaClass.simpleName})")
                    return
                }
                pauseStatuses.remove(id)
                manager.cancel(id)
                if (alerts().none { it.id != id }) manager.cancel(SUMMARY_TAG, SUMMARY_ID)
            }
        }

        /**
         * Posts a showing alert again with its story titles. It may run long after the push, in another process,
         * so everything but the titles is read back from the alert. One that is no longer showing was dismissed,
         * opened or cleared by sign out: nothing is asked for it and it does not come back.
         */
        internal suspend fun addTitles(target: AlertTarget) {
            val id = idFor(target)
            // notify() is asynchronous, so a very quick start can get here before the alert is listed.
            if (active(id) == null) delay(SETTLE)
            if (active(id) == null) return
            try {
                val found = withTimeoutOrNull(TITLES_TIMEOUT) { titles.get().of(target) } ?: return
                synchronized(pauseStatuses) {
                    val extras = active(id)?.extras ?: return
                    if (!permitted()) return
                    val status = pauseStatuses[id] ?: PauseStatus.entries.firstOrNull { it.name == extras.getString(EXTRA_STATUS) }
                    build(extras.content(target), found, status, arrivedAt(id))?.let { show(id, it) }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // The alert is already out. The class only: the message can carry a URL with ids in it.
                Log.w(TAG, "Could not add story titles (${e.javaClass.simpleName})")
            }
        }

        /** What a showing alert was built from. */
        private fun Bundle.content(target: AlertTarget) =
            PushContent(
                target = target,
                title = getCharSequence(Notification.EXTRA_TITLE)?.toString(),
                body = getString(EXTRA_BODY),
                matchedCount = getInt(EXTRA_COUNT),
            )

        /** The titles a showing alert lists, with what its picture was drawn from. */
        private fun Bundle.listed(): WindowTitles? {
            val lines = getStringArray(EXTRA_LINES) ?: return null
            val sections = getStringArray(EXTRA_SECTIONS).orEmpty()
            val times = getLongArray(EXTRA_TIMES) ?: LongArray(0)
            val stories = times.toList().zip(sections) { time, section -> AlertStory(Instant.ofEpochMilli(time), section) }
            return WindowTitles(lines.toList(), getInt(EXTRA_TOTAL), stories)
        }

        private fun permitted(): Boolean =
            (
                Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
                    ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
            ) && manager.areNotificationsEnabled()

        @SuppressLint("MissingPermission") // every caller has checked permitted()
        private fun show(
            id: Int,
            notification: Notification,
            tag: String? = null,
        ) = manager.notify(tag, id, notification)

        private fun alerts() = manager.activeNotifications.filter { it.tag == null && it.notification.group == GROUP }

        private fun active(id: Int): Notification? = alerts().firstOrNull { it.id == id }?.notification

        /** When a showing alert's push arrived, which a rewrite of it keeps. */
        private fun arrivedAt(id: Int): Long = active(id)?.`when` ?: System.currentTimeMillis()

        /**
         * Takes down the oldest alerts, so that the one about to be shown is at most the [MAX_ALERTS]th. Android
         * drops a new notification once an app has 50 showing, so without this the newest alert is the one lost.
         */
        private fun makeRoom(newId: Int) {
            alerts().filter { it.id != newId }.sortedBy { it.notification.`when` }.dropLast(MAX_ALERTS - 1).forEach {
                pauseStatuses.remove(it.id)
                manager.cancel(it.id)
            }
        }

        private fun updateSummary(newId: Int) {
            // The alert just posted may not be listed yet, so its id is added by hand.
            if ((alerts().map { it.id } + newId).distinct().size < 2) {
                manager.cancel(SUMMARY_TAG, SUMMARY_ID) // one left over from alerts that are gone
                return
            }
            val launch = launchIntent() ?: return
            launch.flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            val open =
                PendingIntent.getActivity(context, SUMMARY_ID, launch, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            // No auto-cancel: cancelling a summary takes its alerts with it.
            val summary =
                NotificationCompat.Builder(context, ThreatWatchChannels.ALERTS)
                    .setSmallIcon(R.drawable.ic_stat_alert)
                    .setContentTitle(context.getString(R.string.alert_summary_title))
                    .setGroup(GROUP)
                    .setGroupSummary(true)
                    .setGroupAlertBehavior(NotificationCompat.GROUP_ALERT_CHILDREN)
                    .setOnlyAlertOnce(true)
                    .setContentIntent(open)
                    .build()
            show(SUMMARY_ID, summary, SUMMARY_TAG)
        }

        private fun build(
            content: PushContent,
            listed: WindowTitles? = null,
            status: PauseStatus? = null,
            arrived: Long = System.currentTimeMillis(),
        ): Notification? {
            val launch = launchIntent() ?: return null
            val target = content.target
            val tap =
                PendingIntent.getActivity(
                    context,
                    idFor(target),
                    launch.apply {
                        data = AlertLinks.uri(target)
                        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                    },
                    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
                )
            val title = content.title ?: context.getString(R.string.alert_default_title)
            val body = content.body ?: context.getString(R.string.alert_default_body)
            val statusText = status?.let { context.getString(it.text) }
            val countLabel =
                content.matchedCount.takeIf { it > 0 }?.let { context.resources.getQuantityString(R.plurals.alert_new_stories, it, it) }
            val public =
                NotificationCompat.Builder(context, ThreatWatchChannels.ALERTS)
                    .setSmallIcon(R.drawable.ic_stat_alert)
                    .setContentTitle(context.getString(R.string.alert_public_title))
                    .setContentText(context.getString(R.string.alert_public_body))
                    .build()
            // What showPauseStatus and addTitles need to rebuild this alert, in a new process too.
            val kept =
                Bundle().apply {
                    putString(EXTRA_LINK, AlertLinks.uri(target).toString())
                    putString(EXTRA_BODY, content.body)
                    putInt(EXTRA_COUNT, content.matchedCount)
                    status?.let { putString(EXTRA_STATUS, it.name) }
                    listed?.let {
                        putStringArray(EXTRA_LINES, it.lines.toTypedArray())
                        putInt(EXTRA_TOTAL, it.total)
                        putLongArray(EXTRA_TIMES, it.stories.map { story -> story.publishedAt.toEpochMilli() }.toLongArray())
                        putStringArray(EXTRA_SECTIONS, it.stories.map { story -> story.section }.toTypedArray())
                    }
                }
            // A large icon and not BigPictureStyle: that style would take the place of the list of titles.
            // The picture is only worth having, so failing to draw it must not cost the titles.
            val stories = listed?.stories.orEmpty()
            val drawn =
                stories.takeIf { it.isNotEmpty() }?.let {
                    runCatching { picture.draw(it) }
                        .onFailure { e -> Log.w(TAG, "Could not draw the alert picture (${e.javaClass.simpleName})") }
                        .getOrNull()
                }
            return NotificationCompat.Builder(context, ThreatWatchChannels.ALERTS)
                .setSmallIcon(R.drawable.ic_stat_alert)
                .setLargeIcon(drawn)
                .setContentTitle(title)
                .setContentText(statusText ?: body)
                .setStyle(style(body, listed, statusText, drawn?.let { describe(stories) }))
                .apply { countLabel?.let(::setSubText) }
                .setNumber(content.matchedCount)
                .setCategory(NotificationCompat.CATEGORY_RECOMMENDATION)
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
                .setPublicVersion(public)
                .setContentIntent(tap)
                .setAutoCancel(true)
                .setOnlyAlertOnce(true)
                .setWhen(arrived)
                .setShowWhen(true)
                .setGroup(GROUP)
                .setGroupAlertBehavior(NotificationCompat.GROUP_ALERT_CHILDREN)
                .addExtras(kept)
                .apply {
                    if (status?.offersPause != false) {
                        addAction(action(target, AlertActionReceiver.ACTION_PAUSE, R.string.alert_action_pause))
                        addAction(action(target, AlertActionReceiver.ACTION_REMIND, R.string.alert_action_remind))
                    }
                }
                .build()
        }

        private fun style(
            body: String,
            listed: WindowTitles?,
            statusText: String?,
            pictured: String?,
        ): NotificationCompat.Style {
            // A status has to be readable when expanded, so it leads the text in place of the inbox list.
            if (statusText != null) {
                val rest = listed?.lines ?: listOf(body)
                val text = (listOf(statusText) + rest).joinToString("\n")
                val big = NotificationCompat.BigTextStyle().bigText(text)
                pictured?.let { big.setSummaryText(it) }
                return big
            }
            if (listed == null) return NotificationCompat.BigTextStyle().bigText(body)
            val inbox = NotificationCompat.InboxStyle()
            listed.lines.forEach(inbox::addLine)
            val more = listed.total - listed.lines.size
            val moreText = if (more > 0) context.resources.getQuantityString(R.plurals.alert_more, more, more) else null
            val summary = listOfNotNull(moreText, pictured).joinToString(" \u00b7 ")
            if (summary.isNotEmpty()) inbox.setSummaryText(summary)
            return inbox
        }

        /** The picture in words. Android gives a large icon no description, so the alert's summary line says it. */
        private fun describe(stories: List<AlertStory>): String {
            val clock = DateFormat.getTimeFormat(context)
            val byTime = stories.sortedBy { it.publishedAt }
            val sections = byTime.map { it.section }.distinct().joinToString(", ")
            val first = clock.format(Date.from(byTime.first().publishedAt))
            val last = clock.format(Date.from(byTime.last().publishedAt))
            return if (first == last) {
                context.getString(R.string.alert_picture_at, sections, first)
            } else {
                context.getString(R.string.alert_picture_span, sections, first, last)
            }
        }

        /** From API 31 the system asks for an unlock first; [PauseFromAlert] checks the lock itself below that. */
        private fun action(
            target: AlertTarget,
            name: String,
            label: Int,
        ): NotificationCompat.Action {
            val intent =
                Intent(context, AlertActionReceiver::class.java)
                    .setAction(name)
                    .setData(AlertLinks.uri(target))
            val send =
                PendingIntent.getBroadcast(context, idFor(target), intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            return NotificationCompat.Action.Builder(R.drawable.ic_stat_alert, context.getString(label), send)
                .setAuthenticationRequired(true)
                .build()
        }

        companion object {
            private const val TAG = "AlertNotifier"
            private const val GROUP = "io.github.darkpandawarrior.threatwatch.ALERTS"

            /** The summary has its own tag, so its id can never be taken by a window. */
            internal const val SUMMARY_TAG = "summary"
            internal const val SUMMARY_ID = 1

            private const val EXTRA_LINK = "threatwatch.link"
            private const val EXTRA_BODY = "threatwatch.body"
            private const val EXTRA_COUNT = "threatwatch.count"
            private const val EXTRA_LINES = "threatwatch.lines"
            private const val EXTRA_TOTAL = "threatwatch.total"
            private const val EXTRA_STATUS = "threatwatch.status"
            private const val EXTRA_TIMES = "threatwatch.times"
            private const val EXTRA_SECTIONS = "threatwatch.sections"

            /** The alert is already out, so a server that does not answer only costs the titles. */
            private val TITLES_TIMEOUT = 4.seconds
            private val SETTLE = 500.milliseconds

            /** ponytail: a fixed number, well under Android's 50 an app; the rest are in the subscriptions' history. */
            const val MAX_ALERTS = 24

            /** One id per window: notification id and PendingIntent request code. */
            internal fun idFor(target: AlertTarget): Int = target.windowId.hashCode()
        }
    }
