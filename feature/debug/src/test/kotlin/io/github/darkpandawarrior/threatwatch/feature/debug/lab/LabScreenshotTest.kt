package io.github.darkpandawarrior.threatwatch.feature.debug.lab

import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.performScrollToNode
import io.github.darkpandawarrior.threatwatch.core.data.device.PushTokenState
import io.github.darkpandawarrior.threatwatch.core.data.push.AlertPoster
import io.github.darkpandawarrior.threatwatch.core.network.BackendConfig
import io.github.darkpandawarrior.threatwatch.core.network.NetworkFactory
import io.github.darkpandawarrior.threatwatch.core.network.RequestLog
import io.github.darkpandawarrior.threatwatch.core.security.SecretBox
import io.github.darkpandawarrior.threatwatch.core.testing.FakeNewsRepository
import io.github.darkpandawarrior.threatwatch.core.testing.FakeSubscriptionControls
import io.github.darkpandawarrior.threatwatch.core.testing.FakeSubscriptionRepository
import io.github.darkpandawarrior.threatwatch.core.uitest.captureVariants
import io.github.darkpandawarrior.threatwatch.core.uitest.setScreen
import io.github.darkpandawarrior.threatwatch.feature.debug.DebugActions
import io.github.darkpandawarrior.threatwatch.feature.debug.DebugScreen
import io.github.darkpandawarrior.threatwatch.feature.debug.DebugUiState
import okhttp3.OkHttpClient
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The lab at rest, mid run, with every attack held and with one that got through; upright and sideways. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w393dp-h852dp-mdpi")
class LabScreenshotTest {
    @get:Rule val rule = createComposeRule()

    private val backend = SettingsBackend()
    private val api = NetworkFactory.api(OkHttpClient())

    /** The real attacks, for their words. None is run here. */
    private val cards =
        AttackLab(
            setOf(
                TokenStormAttack(api, backend),
                ForgedAlertAttack(),
                LeakStoryAttack(api, emptySet()),
                TapWarAttack(api, FakeSubscriptionControls(), FakeSubscriptionRepository(), backend),
                ServerFireAttack(FakeNewsRepository(), backend),
                AlertFloodAttack(AlertPoster { false }, backend),
                TamperedSecretAttack(SecretBox.Plain),
                PoisonedStoryAttack(api, backend),
            ),
            backend,
        ).attacks.map { CardState(it.info) }

    private fun held(card: CardState): CardState {
        val (shots, facts) =
            when (card.info.id) {
                "token-storm" -> 100 to listOf(Fact("5", "401 answers"), Fact("1", "refresh"), Fact("100 of 100", "calls answered"))
                "forged-alert" -> 200 to listOf(Fact("200", "forged inputs"), Fact("0", "opened something"), Fact("0", "crashed a parser"))
                "leak-story" -> 8 to listOf(Fact("8", "tries"), Fact("8", "refused"), Fact("0", "let it out"))
                "tap-war" -> 61 to listOf(Fact("61", "taps"), Fact("paused", "on the server"), Fact("paused", "on the switch"))
                "server-fire" -> 30 to listOf(Fact("60 of 60", "stories still listed"), Fact("0", "exceptions thrown"), Fact("34 ms", "until it answered again"))
                "alert-flood" -> 60 to listOf(Fact("60", "pushes"), Fact("24", "showing"), Fact("yes", "newest is there"))
                "tampered-secret" -> 47 to listOf(Fact("47", "changed copies"), Fact("0", "opened"), Fact("yes", "untouched one opens"))
                else -> 9 to listOf(Fact("6 of 6", "links refused"), Fact("9", "poisoned stories"), Fact("0", "titles that reorder"))
            }
        return card.copy(bounced = shots, verdict = Verdict(AttackOutcome.Held, facts))
    }

    private val gotThrough: CardState.() -> CardState = {
        if (info.id != "leak-story") {
            held(this)
        } else {
            copy(
                bounced = 7,
                landed = 1,
                verdict =
                    Verdict(
                        AttackOutcome.GotThrough,
                        listOf(Fact("8", "tries"), Fact("7", "refused"), Fact("1", "let it out")),
                        "TLP:AMBER+STRICT through Share: asks first, then the marking, title and source link leave.",
                    ),
            )
        }
    }

    private fun show(state: LabState) =
        rule.setScreen {
            DebugScreen(
                DebugUiState(true, BackendConfig(), true, PushTokenState(), "install-1", true, true),
                DebugActions({}, {}, {}, {}, {}, {}, {}, {}, {}, {}, {}, {}, {}, {}, { 200 }),
                notice = null,
                onNoticeShown = {},
                requestLog = RequestLog(),
                onClearLog = {},
                notificationPermissionRequested = false,
                lab = { padding -> LabSection(state, {}, {}, {}, {}, padding) },
            )
        }

    private fun capture(
        name: String,
        state: LabState,
        scrollTo: String? = null,
    ) {
        val host = show(state)
        scrollTo?.let { rule.onNode(hasScrollToNodeAction()).performScrollToNode(hasText(it, substring = true)) }
        rule.waitForIdle()
        rule.captureVariants(host, name)
    }

    @Test
    fun `at rest`() = capture("lab_idle", LabState(cards))

    @Test
    fun `mid run`() =
        capture(
            "lab_running",
            LabState(
                cards.map {
                    when (it.info.id) {
                        "token-storm" -> held(it)
                        "forged-alert" -> it.copy(running = true, bounced = 130)
                        "leak-story" -> it
                        "tap-war" -> it.copy(waiting = 14)
                        else -> it
                    }
                },
            ),
        )

    @Test
    fun `all held`() = capture("lab_held", LabState(cards.map(::held)))

    @Test
    fun `one got through`() = capture("lab_through", LabState(cards.map { it.gotThrough() }))

    @Test
    fun `the attack that got through, and what always does`() {
        capture("lab_through_card", LabState(cards.map { it.gotThrough() }), scrollTo = "Get a restricted report")
    }

    @Test
    fun `the foot of the page`() = capture("lab_foot", LabState(cards.map { it.gotThrough() }), scrollTo = "Attack everything")

    @Test
    @Config(qualifiers = "w852dp-h393dp-mdpi")
    fun sideways() = capture("lab_sideways", LabState(cards.map { it.gotThrough() }))
}
