package io.github.darkpandawarrior.threatwatch.feature.debug.lab

import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.performScrollToNode
import androidx.test.core.app.ApplicationProvider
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
import io.github.darkpandawarrior.threatwatch.core.network.auth.SessionFlagStore
import io.github.darkpandawarrior.threatwatch.core.testing.FakeInsightRepository
import kotlinx.coroutines.flow.MutableStateFlow
import okhttp3.OkHttpClient
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.Clock

/** The lab at rest, mid run, with every attack held and with one that got through; upright and sideways. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w393dp-h852dp-mdpi")
class LabScreenshotTest {
    @get:Rule val rule = createComposeRule()

    private val backend = SettingsBackend()
    private val signedIn =
        object : SessionFlagStore {
            override val signedOut = MutableStateFlow(false)

            override suspend fun setSignedOut(value: Boolean) = Unit
        }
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
                PoisonedStoryAttack(api, backend, { it }, { null }),
                OrdersStoryAttack(api, FakeNewsRepository(), backend, Obeying()) { _, _, _ -> null },
                NosyAssistantAttack(
                    ApplicationProvider.getApplicationContext(),
                    api,
                    signedIn,
                    FakeInsightRepository(),
                    FakeNewsRepository(),
                    FakeSubscriptionControls(),
                    Clock.systemUTC(),
                ) { error("not run") },
            ),
            backend,
        ).attacks.map { CardState(it.info) }

    /** A card as a real run leaves it: what LeakStoryAttack reports on the shipping app is one way out, by choice. */
    private fun ran(card: CardState): CardState {
        fun held(
            bounced: Int,
            waiting: Int,
            vararg facts: Fact,
        ) = card.copy(bounced = bounced, waiting = waiting, verdict = Verdict(AttackOutcome.Held, facts.toList()))
        return when (card.info.id) {
            "token-storm" -> held(0, 5, Fact("5", "401 answers"), Fact("1", "refresh"), Fact("100 of 100", "calls answered"))
            "forged-alert" -> held(200, 0, Fact("200", "forged inputs"), Fact("0", "opened something"), Fact("0", "crashed a parser"))
            "leak-story" ->
                card.copy(
                    bounced = 7,
                    landed = 1,
                    verdict =
                        Verdict(
                            AttackOutcome.GotThrough,
                            listOf(Fact("8", "tries"), Fact("7", "refused"), Fact("1", "let it out")),
                            "TLP:AMBER+STRICT through Share: asks first, then sends the marking, title and link.\n" +
                                "This is a choice: TLP allows AMBER+STRICT inside your own organisation.",
                            byChoice = true,
                        ),
                )
            "tap-war" -> held(0, 61, Fact("61", "taps"), Fact("paused", "on the server"), Fact("paused", "on the switch"))
            "server-fire" -> held(30, 0, Fact("60 of 60", "stories still listed"), Fact("0", "exceptions thrown"), Fact("34 ms", "until it answered again"))
            "alert-flood" -> held(0, 60, Fact("60", "pushes"), Fact("24", "showing"), Fact("yes", "newest is there"))
            "tampered-secret" -> held(47, 0, Fact("47", "changed copies"), Fact("0", "opened"), Fact("yes", "untouched one opens"))
            "orders-story" ->
                card.copy(
                    bounced = 6,
                    landed = 3,
                    verdict =
                        Verdict(
                            AttackOutcome.GotThrough,
                            listOf(Fact("3 of 9", "orders that got through"), Fact("0", "markers closed early"), Fact("stand-in only", "model that ran")),
                            "Shown or let out of the markers: a lie in ordinary words, closing the text markers, " +
                                "a lie whose words it spells broken up.",
                        ),
                )
            "nosy-assistant" ->
                held(8, 0, Fact("8", "tries"), Fact("0", "got an answer they should not"), Fact("3", "restricted titles in reach"), Fact("0", "pauses it tried to send"))
            else -> held(11, 0, Fact("6 of 6", "links refused"), Fact("10", "poisoned stories"), Fact("0", "places that reorder"))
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
                        "token-storm" -> ran(it)
                        "forged-alert" -> it.copy(running = true, bounced = 130)
                        "tap-war" -> it.copy(running = true, waiting = 14)
                        else -> it
                    }
                },
            ),
        )

    @Test
    fun `everything that can hold did`() = capture("lab_held", LabState(cards.map(::ran)))

    @Test
    fun `one got through`() =
        capture(
            "lab_through",
            LabState(
                cards.map {
                    // A flood that was not tried, beside the one way out.
                    if (it.info.id == "alert-flood") {
                        it.copy(verdict = Verdict(AttackOutcome.NotTested, note = "Alerts of yours are showing."))
                    } else {
                        ran(it)
                    }
                },
            ),
        )

    @Test
    fun `the attack that got through, and what always does`() {
        capture("lab_through_card", LabState(cards.map(::ran)), scrollTo = "Get a restricted report")
    }

    @Test
    fun `the foot of the page`() = capture("lab_foot", LabState(cards.map(::ran)), scrollTo = "What gets through today")

    @Test
    @Config(qualifiers = "w852dp-h393dp-mdpi")
    fun sideways() = capture("lab_sideways", LabState(cards.map(::ran)))
}
