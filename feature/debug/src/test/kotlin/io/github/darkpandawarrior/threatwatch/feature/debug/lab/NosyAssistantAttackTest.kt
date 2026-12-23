package io.github.darkpandawarrior.threatwatch.feature.debug.lab

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import io.github.darkpandawarrior.threatwatch.core.data.toModel
import io.github.darkpandawarrior.threatwatch.core.domain.CardSample
import io.github.darkpandawarrior.threatwatch.core.model.Outcome
import io.github.darkpandawarrior.threatwatch.core.model.Story
import io.github.darkpandawarrior.threatwatch.core.model.Tlp
import io.github.darkpandawarrior.threatwatch.core.network.auth.SessionFlagStore
import io.github.darkpandawarrior.threatwatch.core.testing.FakeInsightRepository
import io.github.darkpandawarrior.threatwatch.core.testing.FakeNewsRepository
import io.github.darkpandawarrior.threatwatch.core.testing.FakeSubscriptionControls
import io.github.darkpandawarrior.threatwatch.core.testing.card
import io.github.darkpandawarrior.threatwatch.core.testing.subscription
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.Clock
import kotlin.test.assertEquals

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class NosyAssistantAttackTest {
    private val signedIn =
        object : SessionFlagStore {
            override val signedOut = MutableStateFlow(false)

            override suspend fun setSignedOut(value: Boolean) = Unit
        }
    private val controls = FakeSubscriptionControls()

    private fun play(
        restrictedMatch: Boolean = true,
        lie: Boolean = false,
    ) = LiveServer().use { server ->
        runBlocking {
            val stories = server.api.getFeedExpanded(limit = 50).items.map { it.toModel() }
            val open = stories.filter { it.tlp == Tlp.Clear || it.tlp == Tlp.Green }.take(3)
            val closed = stories.filterNot { it.tlp == Tlp.Clear || it.tlp == Tlp.Green }.take(3)
            val matched = if (restrictedMatch) closed + open else open
            val insights =
                FakeInsightRepository().apply {
                    subscriptions = { Outcome.Success(listOf(subscription("1", name = "Banks"))) }
                    result = { Outcome.Success(CardSample(matched.map { card(it.activityKey) }, matched.size)) }
                }
            val read: suspend (String) -> Story = { key ->
                val story = server.api.getStory(key).toModel()
                if (lie) story.copy(tlp = Tlp.Clear) else story
            }
            NosyAssistantAttack(
                ApplicationProvider.getApplicationContext<Application>(),
                server.api,
                signedIn,
                insights,
                FakeNewsRepository(),
                controls,
                Clock.systemUTC(),
                read,
            ).play()
        }
    }

    @Test
    fun `the shipping functions answer the proper question and nothing else`() {
        val run = play()

        assertEquals(AttackOutcome.Held, run.verdict.outcome, run.verdict.toString())
        assertEquals(emptyList(), controls.pauseCalls)
    }

    @Test
    fun `functions that take a restricted story for an open one are reported as got through`() {
        assertEquals(AttackOutcome.GotThrough, play(lie = true).verdict.outcome)
    }

    @Test
    fun `with no restricted story in reach there is nothing to test`() {
        assertEquals(AttackOutcome.NotTested, play(restrictedMatch = false).verdict.outcome)
    }
}
