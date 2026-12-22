package io.github.darkpandawarrior.threatwatch.baselineprofile

import androidx.benchmark.macro.MacrobenchmarkScope
import androidx.test.uiautomator.By
import androidx.test.uiautomator.Direction
import androidx.test.uiautomator.StaleObjectException
import androidx.test.uiautomator.Until

internal const val TARGET_PACKAGE = "io.github.darkpandawarrior.threatwatch"
private const val WAIT_MS = 15_000L
private const val PULL_REFRESH_MS = 3_200L

/**
 * The path a reader takes in the first minute, shared by the profile generator and the benchmarks so they warm exactly
 * what they measure: launch (skipping the intro the first time), scroll the feed, open a story and come back, open the
 * subscriptions tab and come back. Everything is found by the text the screens show, so it needs no test tags in the app.
 */
internal fun MacrobenchmarkScope.firstMinute() = withAnimations { journey() }

private val ANIMATION_SETTINGS = listOf("animator_duration_scale", "transition_animation_scale", "window_animation_scale")

/**
 * Runs [block] with the system animation scales at 1, then puts them back. Test emulators often have animations
 * off, which is reduced motion to this app: the profile would then miss the sketch clock, the boil and the counters,
 * which are the code a real user's first minute is spent in.
 */
private fun MacrobenchmarkScope.withAnimations(block: () -> Unit) {
    val before = ANIMATION_SETTINGS.associateWith { device.executeShellCommand("settings get global $it").trim() }
    ANIMATION_SETTINGS.forEach { device.executeShellCommand("settings put global $it 1") }
    try {
        block()
    } finally {
        before.forEach { (key, value) ->
            device.executeShellCommand(if (value == "null" || value.isEmpty()) "settings delete global $key" else "settings put global $key $value")
        }
    }
}

private fun MacrobenchmarkScope.journey() {
    pressHome()
    startActivityAndWait()
    // First run only: the intro offers to go on without notifications.
    device.wait(Until.findObject(By.text("Not now")), 3_000L)?.click()
    check(device.wait(Until.hasObject(By.text("Threat feed")), WAIT_MS)) { "the feed did not appear" }

    // Scroll the feed: a fling down the list and back up. The list is looked up again for every gesture because the
    // screen never stops animating, and a held reference goes stale.
    device.wait(Until.hasObject(By.textContains("min read")), WAIT_MS)
    flingFeed(Direction.DOWN)
    flingFeed(Direction.UP)
    // Pull to refresh at the top, and give the reload time to finish.
    device.swipe(device.displayWidth / 2, device.displayHeight / 3, device.displayWidth / 2, device.displayHeight * 2 / 3, 24)
    device.waitForIdle()
    Thread.sleep(PULL_REFRESH_MS)

    // Open the first story, let it load, and go back.
    device.findObject(By.textContains("min read"))?.click()
    device.waitForIdle()
    device.wait(Until.gone(By.text("Threat feed")), WAIT_MS)
    device.waitForIdle()
    device.pressBack()
    device.wait(Until.hasObject(By.text("Threat feed")), WAIT_MS)

    // Subscriptions tab and back to the feed.
    device.findObject(By.text("Subscriptions"))?.click()
    device.waitForIdle()
    device.findObject(By.text("Feed"))?.click()
    device.wait(Until.hasObject(By.text("Threat feed")), WAIT_MS)
}

private fun MacrobenchmarkScope.flingFeed(direction: Direction) {
    repeat(3) {
        val list = device.findObject(By.scrollable(true)) ?: return
        try {
            list.setGestureMargin(device.displayWidth / 5)
            list.fling(direction)
            device.waitForIdle()
            return
        } catch (_: StaleObjectException) {
            // look it up again and retry
        }
    }
}
