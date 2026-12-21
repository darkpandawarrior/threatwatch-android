package io.github.darkpandawarrior.threatwatch.feature.story

import androidx.lifecycle.SavedStateHandle
import io.github.darkpandawarrior.threatwatch.core.model.DataError
import io.github.darkpandawarrior.threatwatch.core.model.Outcome
import io.github.darkpandawarrior.threatwatch.core.model.Tlp
import io.github.darkpandawarrior.threatwatch.core.security.DefaultSecurityPolicy
import io.github.darkpandawarrior.threatwatch.core.testing.FakeNewsRepository
import io.github.darkpandawarrior.threatwatch.core.testing.FakeSubscriptionMatches
import io.github.darkpandawarrior.threatwatch.core.testing.MainDispatcherRule
import io.github.darkpandawarrior.threatwatch.core.testing.story as fixtureStory
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test
import kotlin.test.assertEquals

/** The window is secure exactly when the story on screen is TLP-restricted (or not known yet). */
class StoryDetailSecureWindowTest {
    @get:Rule val main = MainDispatcherRule()
    private val repo = FakeNewsRepository()
    private val policy = DefaultSecurityPolicy()

    private fun viewModel() = StoryDetailViewModel(repo, FakeSubscriptionMatches(), policy, SavedStateHandle(mapOf("activityKey" to "k1")))

    @Test
    fun `restricted markings are secure and shareable ones are not`() {
        val secure = Tlp.entries.associateWith { tlp -> secureAfterLoad(tlp) }
        assertEquals(
            mapOf(
                Tlp.Clear to false, Tlp.Green to false, Tlp.Amber to true, Tlp.AmberStrict to true,
                Tlp.Red to true, Tlp.Unknown to true,
            ),
            secure,
        )
    }

    private fun secureAfterLoad(tlp: Tlp): Boolean {
        val local = FakeNewsRepository().apply { storyResults.add(Outcome.Success(fixtureStory("k1").copy(tlp = tlp))) }
        var value = true
        runTest {
            val vm = StoryDetailViewModel(local, FakeSubscriptionMatches(), policy, SavedStateHandle(mapOf("activityKey" to "k1")))
            advanceUntilIdle()
            value = vm.secureWindow.value
        }
        return value
    }

    @Test
    fun `turning protection off from the debug switch clears it, and back on restores it`() =
        runTest {
            val vm = StoryDetailViewModel(repo.apply { storyResults.add(Outcome.Success(fixtureStory("k1").copy(tlp = Tlp.Red))) }, FakeSubscriptionMatches(), policy, SavedStateHandle(mapOf("activityKey" to "k1")))
            advanceUntilIdle()
            assertEquals(true, vm.secureWindow.value)
            policy.setScreenProtectionEnabled(false)
            advanceUntilIdle()
            assertEquals(false, vm.secureWindow.value)
            policy.setScreenProtectionEnabled(true)
            advanceUntilIdle()
            assertEquals(true, vm.secureWindow.value)
        }

    @Test
    fun `a failed load shows no report so it is not secure`() =
        runTest {
            repo.storyResults.add(Outcome.Failure(DataError.NotFound))
            val vm = viewModel()
            advanceUntilIdle()
            assertEquals(false, vm.secureWindow.value)
        }
}
