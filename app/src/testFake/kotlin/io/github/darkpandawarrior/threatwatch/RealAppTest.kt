package io.github.darkpandawarrior.threatwatch

import android.app.Application
import android.os.Bundle
import android.os.Looper
import android.os.Parcel
import android.provider.Settings
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ComposeTimeoutException
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import dagger.hilt.android.EntryPointAccessors
import io.github.darkpandawarrior.threatwatch.core.data.settings.AppSettings
import io.github.darkpandawarrior.threatwatch.core.network.LoggedRequest
import io.github.darkpandawarrior.threatwatch.scale.ScaleEntryPoint
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.android.controller.ActivityController
import org.robolectric.annotation.Config
import java.time.Duration

/** The real activity, view models and in-process backend, started on [startScreen]. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w393dp-h1600dp-mdpi")
abstract class RealAppTest(private val startScreen: String) {
    @get:Rule(order = -2) val drain = DrainFrames()

    @get:Rule val rule = createEmptyComposeRule()

    protected val app: Application = RuntimeEnvironment.getApplication()
    protected lateinit var activity: ActivityController<MainActivity>
    protected val entry get() = EntryPointAccessors.fromApplication(app, ScaleEntryPoint::class.java)

    @Before
    fun startApp() {
        // Still sketches, so the test clock can go idle.
        Settings.Global.putFloat(app.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 0f)
        runBlocking {
            AppSettings(app).run {
                setOnboardingSeen(true)
                setAppLock(false)
                setStartScreen(startScreen)
            }
        }
        activity = Robolectric.buildActivity(MainActivity::class.java).setup()
        await(hasText("Subscriptions"))
        // The cold start sketch covers the app and takes the first tap.
        rule.mainClock.advanceTimeBy(SPLASH_OVER_MS)
    }

    @After
    fun closeApp() {
        shadowOf(Looper.getMainLooper()).idle()
        activity.close()
    }

    /**
     * What a process death leaves: the saved bundle, written out and read back as bytes. The new activity gets new
     * view models and saved state handles, built from that bundle alone.
     */
    protected fun dieAndComeBack() {
        val saved = Bundle()
        activity.pause().stop().saveInstanceState(saved)
        val parcel = Parcel.obtain()
        saved.writeToParcel(parcel, 0)
        parcel.setDataPosition(0)
        val read = checkNotNull(parcel.readBundle(app.classLoader))
        parcel.recycle()
        activity.destroy()
        activity = Robolectric.buildActivity(MainActivity::class.java).create(read).start().restoreInstanceState(read).postCreate(read).resume().visible()
        shadowOf(Looper.getMainLooper()).idle()
        rule.mainClock.advanceTimeBy(SPLASH_OVER_MS)
    }

    /** Waits on the wall clock: the backend answers on its own threads, after its latency. */
    protected fun await(matcher: SemanticsMatcher) =
        waitFor("${matcher.description} on screen") { rule.onAllNodes(matcher).fetchSemanticsNodes().isNotEmpty() }

    protected fun awaitGone(matcher: SemanticsMatcher) =
        waitFor("${matcher.description} gone") { rule.onAllNodes(matcher).fetchSemanticsNodes().isEmpty() }

    /** A wait that fails says what was on screen instead: a list that is there and one that never came differ. */
    protected fun waitFor(
        what: String,
        done: () -> Boolean,
    ) {
        try {
            rule.waitUntil(what, TIMEOUT) {
                step()
                done()
            }
        } catch (e: ComposeTimeoutException) {
            val words =
                rule
                    .onAllNodes(SemanticsMatcher("any node") { true })
                    .fetchSemanticsNodes()
                    .flatMap { node -> node.config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text } }
            throw AssertionError("${e.message}; on screen: $words", e)
        }
    }

    /** Robolectric's clock stands still on its own, and work posted for later would never run. */
    private fun step() = shadowOf(Looper.getMainLooper()).idleFor(FRAME)

    protected fun tap(matcher: SemanticsMatcher) {
        await(matcher)
        val node = rule.onAllNodes(matcher).onFirst()
        // Fails for a node outside any scrolling parent, which is then already on screen.
        runCatching { node.performScrollTo() }
        node.performClick()
        rule.waitForIdle()
    }

    /** The id of the newest request so far; [requestsSince] then gives the ones made after it. */
    protected fun lastRequest(): Long = entry.requestLog().entries.value.maxOfOrNull { it.id } ?: 0

    protected fun requestsSince(mark: Long): List<LoggedRequest> = entry.requestLog().entries.value.filter { it.id > mark }

    protected companion object {
        const val TIMEOUT = 20_000L
        const val SPLASH_OVER_MS = 4_000L
        val FRAME: Duration = Duration.ofMillis(16)
    }
}
