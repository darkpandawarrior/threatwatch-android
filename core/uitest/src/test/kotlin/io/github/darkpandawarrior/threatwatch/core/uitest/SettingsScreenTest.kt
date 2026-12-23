package io.github.darkpandawarrior.threatwatch.core.uitest

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import io.github.darkpandawarrior.threatwatch.core.designsystem.ThreatWatchTheme
import io.github.darkpandawarrior.threatwatch.core.designsystem.component.LeadStory
import io.github.darkpandawarrior.threatwatch.core.designsystem.motion.LocalReducedMotion
import io.github.darkpandawarrior.threatwatch.core.designsystem.settings.LicencesScreen
import io.github.darkpandawarrior.threatwatch.core.designsystem.settings.LocalCompactCards
import io.github.darkpandawarrior.threatwatch.core.designsystem.settings.LockAfter
import io.github.darkpandawarrior.threatwatch.core.designsystem.settings.LockScreen
import io.github.darkpandawarrior.threatwatch.core.designsystem.settings.PermissionRow
import io.github.darkpandawarrior.threatwatch.core.designsystem.settings.PermissionStatus
import io.github.darkpandawarrior.threatwatch.core.designsystem.settings.PrivacyScreen
import io.github.darkpandawarrior.threatwatch.core.designsystem.settings.SettingsAction
import io.github.darkpandawarrior.threatwatch.core.designsystem.settings.SettingsScreen
import io.github.darkpandawarrior.threatwatch.core.designsystem.settings.SettingsUi
import io.github.darkpandawarrior.threatwatch.core.designsystem.settings.StartScreen
import io.github.darkpandawarrior.threatwatch.core.designsystem.theme.ThemeMode
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

private val defaults =
    SettingsUi(
        themeMode = ThemeMode.Dark,
        wallpaperColors = false,
        compactCards = false,
        reduceMotion = false,
        startScreen = StartScreen.Feed,
        appLock = false,
        lockAfter = LockAfter.OneMinute,
        screenLockSet = true,
        notifications = PermissionStatus.Allowed,
        versionName = "1.0.0",
    )

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w393dp-h852dp-mdpi")
class SettingsScreenTest {
    @get:Rule val rule = createComposeRule()

    private var ui by mutableStateOf(defaults)
    private val actions = mutableListOf<SettingsAction>()

    private fun show() = rule.setScreen { SettingsScreen(ui, onAction = actions::add, onBack = {}) }

    private fun click(text: String) {
        rule.onNodeWithText(text).performScrollTo().performClick()
        rule.waitForIdle()
    }

    @Test
    fun everyAppearanceChoiceIsReportedAndShown() {
        val host = show()
        rule.onNodeWithText("Dark").assertIsSelected()
        click("Light")
        click("Wallpaper colours")
        click("Compact")
        click("Reduced")
        assertEquals(
            listOf(
                SettingsAction.Theme(ThemeMode.Light),
                SettingsAction.WallpaperColors(true),
                SettingsAction.CompactCards(true),
                SettingsAction.ReduceMotion(true),
            ),
            actions,
        )
        rule.onNodeWithText("Wallpaper colours").assertIsOff()
        ui = ui.copy(wallpaperColors = true, compactCards = true)
        rule.onNodeWithText("Wallpaper colours").assertIsOn()
        rule.onNodeWithText("Compact").assertIsSelected()
        ui = defaults
        rule.waitForIdle()
        rule.captureVariants(host, "settings")
    }

    @Test
    fun theTextPromisesNoSeverityAndThePageNeedsNoHelpButton() {
        show()
        rule.onNodeWithText("severity", substring = true, ignoreCase = true).assertDoesNotExist()
        rule.onNodeWithText("Warning, error and TLP colours stay the same.", substring = true).assertExists()
        rule.onNodeWithContentDescription("Help", substring = true).assertDoesNotExist()
    }

    @Test
    @Config(sdk = [30])
    fun wallpaperColoursAreNotOfferedBeforeAndroid12() {
        show()
        rule.onNodeWithText("Wallpaper colours").assertDoesNotExist()
    }

    @Test
    fun aClosedGroupOpensAndItsChoicesWork() {
        show()
        rule.onNodeWithText("Feed", useUnmergedTree = true).assertExists() // the closed group's summary
        rule.onNodeWithText("Open the app on").assertDoesNotExist()
        click("Start screen")
        click("Subscriptions")
        click("Notifications")
        click("Notification settings")
        click("Alert sound and channel")
        click("Privacy and permissions")
        click("Open privacy and permissions")
        click("About")
        click("Open source licences")
        click("Show intro again")
        assertEquals(
            listOf(
                SettingsAction.Start(StartScreen.Subscriptions),
                SettingsAction.NotificationSettings,
                SettingsAction.ChannelSettings,
                SettingsAction.Privacy,
                SettingsAction.Licences,
                SettingsAction.ShowIntro,
            ),
            actions,
        )
    }

    @Test
    fun appLockCanBeTurnedOnAndItsDelayChosen() {
        val host = show()
        click("Appearance")
        click("Security")
        rule.onNodeWithText("App lock").assertIsOff().assertHeightIsAtLeast(48.dp)
        rule.onNodeWithText("Lock after leaving the app").assertDoesNotExist()
        click("App lock")
        ui = ui.copy(appLock = true)
        rule.onNodeWithText("App lock").assertIsOn()
        rule.onNodeWithText("1 minute").assertIsSelected().assertHeightIsAtLeast(48.dp)
        click("Immediately")
        assertEquals(listOf(SettingsAction.AppLock(true), SettingsAction.LockDelay(LockAfter.Immediately)), actions)
        rule.captureVariants(host, "settings_security")
    }

    @Test
    fun withoutAScreenLockTheSwitchIsDisabledAndSaysWhy() {
        ui = defaults.copy(appLock = true, screenLockSet = false)
        show()
        click("Appearance")
        click("Security")
        rule.onNodeWithText("App lock").assertIsNotEnabled().assertIsOff()
        rule.onNodeWithText("Set a screen lock on this phone to use app lock.").assertExists()
        click("Open security settings")
        assertEquals(listOf<SettingsAction>(SettingsAction.SecuritySettings), actions)
    }

    @Test
    fun thePrivacyPageShowsEachPermissionWithItsStateAndTheProtections() {
        val rows =
            listOf(
                PermissionRow("android.permission.POST_NOTIFICATIONS", "Show notifications", "Posts your alerts.", PermissionStatus.Blocked),
                PermissionRow("android.permission.INTERNET", "Use the internet", "Loads stories.", PermissionStatus.Allowed),
                PermissionRow("android.permission.WAKE_LOCK", "Keep the phone awake briefly", "Handles a push.", PermissionStatus.Off),
            )
        var opened = 0
        val host = rule.setScreen { PrivacyScreen(rows, appLockOn = false, onOpenAppSettings = { opened++ }, onOpenNotificationSettings = {}, onBack = {}) }
        // One node per permission for TalkBack, carrying its state.
        rule.onNodeWithText("Show notifications").assertTextContains("Blocked")
        rule.onNodeWithText("Use the internet").assertTextContains("Allowed")
        rule.onNodeWithText("Keep the phone awake briefly").assertTextContains("Off")
        rule.captureVariants(host, "privacy")
        rule.onNodeWithText("registers for alerts on its own", substring = true).assertExists()
        rule.onNodeWithText("sends this phone's maker and model, and an id made for this install", substring = true).assertExists()
        click("Open app settings")
        assertEquals(1, opened)
        rule.onNodeWithText("App lock off").performScrollTo().assertExists()
    }

    @Test
    fun theLockScreenOffersToUnlockAndSaysWhyTheLastTryFailed() {
        var unlocks = 0
        var error by mutableStateOf<String?>(null)
        val host = rule.setScreen { LockScreen(onUnlock = { unlocks++ }, error = error) }
        rule.captureVariants(host, "lock")
        error = "Too many attempts."
        rule.onNodeWithText("Too many attempts.").assertExists()
        click("Unlock")
        assertEquals(1, unlocks)
    }

    @Test
    fun theLicencesPageCarriesEveryNoticeAndTheNoticesFileAgrees() {
        rule.setScreen { LicencesScreen(onBack = {}) }
        val page =
            rule
                .onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.Text))
                .fetchSemanticsNodes()
                .flatMap { it.config[SemanticsProperties.Text] }
                .joinToString(" ") { it.text }
                .oneLine()
        val notices = File("../../THIRD_PARTY_NOTICES.md").readText()
        // The MIT and BSD texts, in full, from "Permission is" or "Redistribution and use" to the end of each block.
        val fullTexts =
            notices.split("```").filterIndexed { i, _ -> i % 2 == 1 }.map { block ->
                block.substring(block.indexOfAny(listOf("Permission is", "Redistribution and use"))).oneLine()
            }
        assertEquals(2, fullTexts.size)
        fullTexts.forEach { assertTrue(it in page, "The page lacks a licence text: ${it.take(60)}") }
        listOf(
            "Apache License 2.0",
            "Android Software Development Kit License",
            "Guava",
            "JSpecify",
            "JetBrains annotations",
            "Error Prone annotations",
            "J2ObjC annotations",
            "JSR-305",
            "Jakarta Dependency Injection",
            "DataTransport",
            "MockWebServer",
            "rough.js",
            "Copyright (c) 2019 Preet Shihn",
            "hachure-fill",
            "Copyright (c) 2023 Preet Shihn",
            "checker-qual",
            "Copyright 2004-present by the Checker Framework developers",
            "protobuf-lite",
            "Copyright 2008 Google Inc.",
            "Public Suffix List",
            "Mozilla Public License 2.0",
        ).forEach {
            assertTrue(it in page, "The page does not name $it")
            assertTrue(it in notices, "THIRD_PARTY_NOTICES.md does not name $it")
        }
    }

    private fun String.oneLine() = trim().replace(Regex("\\s+"), " ")

    @Test
    fun aCompactLeadStoryDropsTheTeaserAndIsShorter() {
        var compact by mutableStateOf(false)
        rule.setScreen {
            CompositionLocalProvider(LocalCompactCards provides compact) {
                LeadStory("k", "Qilin affiliates pivot to ESXi", "Hits healthcare in India.", "Ransomware Activity", "2h ago", 3, {})
            }
        }
        val card = rule.onNodeWithText("Qilin affiliates pivot to ESXi")
        val comfortable = card.fetchSemanticsNode().size.height
        rule.onNodeWithText("Hits healthcare in India.", useUnmergedTree = true).assertExists()

        compact = true
        rule.onNodeWithText("Hits healthcare in India.", useUnmergedTree = true).assertDoesNotExist()
        assertTrue(card.fetchSemanticsNode().size.height < comfortable)
    }

    @Test
    fun theThemeReducesMotionWhenAskedAndTakesWallpaperColours() {
        var reduce by mutableStateOf(false)
        var dynamic by mutableStateOf(false)
        var reduced = false
        var primary = Color.Unspecified
        rule.setContent {
            ThreatWatchTheme(darkTheme = true, dynamicColor = dynamic, reduceMotion = reduce) {
                reduced = LocalReducedMotion.current
                primary = MaterialTheme.colorScheme.primary
            }
        }
        rule.waitForIdle()
        assertEquals(false, reduced)
        val brand = primary

        reduce = true
        dynamic = true
        rule.waitForIdle()

        assertEquals(true, reduced)
        assertNotEquals(brand, primary)
    }
}
