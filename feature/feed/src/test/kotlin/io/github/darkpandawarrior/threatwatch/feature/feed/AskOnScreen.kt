package io.github.darkpandawarrior.threatwatch.feature.feed

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import io.github.darkpandawarrior.threatwatch.core.designsystem.component.AskRegistry
import io.github.darkpandawarrior.threatwatch.core.designsystem.component.LocalAskRegistry
import kotlin.test.assertEquals

/** What a screen offers the Ask sheet, run as a tap on its row would run it. */
internal class AskOnScreen {
    private val registry = AskRegistry()

    @Composable
    fun Host(content: @Composable () -> Unit) = CompositionLocalProvider(LocalAskRegistry provides registry, content = content)

    fun titles(rule: ComposeContentTestRule): List<String> = rule.runOnIdle { registry.commands.map { it.title } }

    fun run(
        rule: ComposeContentTestRule,
        title: String,
    ) {
        rule.runOnIdle {
            val found = registry.commands.filter { it.title == title }
            assertEquals(1, found.size, "rows named $title among ${registry.commands.map { it.title }}")
            found.single().run()
        }
        rule.waitForIdle()
    }
}
