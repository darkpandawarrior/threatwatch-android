package io.github.darkpandawarrior.threatwatch.core.data.push

import io.github.darkpandawarrior.threatwatch.core.data.subscription.RecordingSink
import io.github.darkpandawarrior.threatwatch.core.domain.AlertTarget
import kotlinx.coroutines.runBlocking
import org.junit.Test
import kotlin.test.assertEquals

class AlertTitlesOrderTest {
    @Test
    fun `a title in an alert window cannot read in another order`() {
        val api = WindowApi { windowPage(listOf("Invoice \u202Egpj.exe", "a\u200F\u061Cb")) }

        val titles = runBlocking { AlertTitles(api, RecordingSink()).of(AlertTarget("s", W1)) }

        assertEquals(listOf("Invoice gpj.exe", "ab"), titles?.lines)
    }
}
