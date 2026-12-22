package io.github.darkpandawarrior.threatwatch.feature.story

import io.github.darkpandawarrior.threatwatch.core.model.Tlp
import io.github.darkpandawarrior.threatwatch.core.testing.story
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class StoryNarratorTest {
    private val engine = FakeSpeechEngine()
    private val focus = FakeSpeechFocus()
    private val narrator = StoryNarrator(engine, focus)
    private val clear =
        story().copy(
            tlp = Tlp.Clear,
            title = "A title",
            atAGlance = "First point. Second point.",
            summary = "A summary.",
            howTheAttackWorks = null,
            analystObservation = " ",
        )

    private val heard get() = engine.spoken.map { it.first }

    @Test
    fun `a restricted or unreadable marking is never spoken`() {
        listOf(Tlp.Amber, Tlp.AmberStrict, Tlp.Red, Tlp.Unknown).forEach { narrator.play(clear.copy(tlp = it)) }
        assertEquals(0, engine.prepareCalls)
        assertEquals(emptyList(), heard)
        assertEquals(NarrationPhase.Idle, narrator.phase)
    }

    @Test
    fun `reads the report one sentence at a time and then lets go of the audio`() {
        narrator.play(clear.copy(tlp = Tlp.Green))
        assertEquals(4, narrator.length)
        repeat(4) { engine.finish() }
        assertEquals(listOf("A title", "First point.", "Second point.", "A summary."), heard)
        assertEquals(NarrationPhase.Idle, narrator.phase)
        assertFalse(focus.held)
    }

    @Test
    fun `resume starts the sentence that was paused, and its late callback changes nothing`() {
        narrator.play(clear)
        engine.finish()
        val late = engine.callbacks.last()
        narrator.pause()
        assertEquals(NarrationPhase.Paused, narrator.phase)
        assertFalse(focus.held)
        late(true)
        assertEquals(NarrationPhase.Paused, narrator.phase)

        narrator.play(clear)
        assertEquals(listOf("A title", "First point.", "First point."), heard)
        assertTrue(focus.held)
    }

    @Test
    fun `a new speed applies to the current sentence at once`() {
        narrator.play(clear)
        val late = engine.callbacks.last()
        narrator.changeSpeed(1.5f)
        late(true)
        assertEquals(listOf("A title" to 1f, "A title" to 1.5f), engine.spoken)
        assertEquals(0, narrator.position)
    }

    @Test
    fun `refused audio focus is silent and can be tried again`() {
        focus.grants = false
        narrator.play(clear)
        assertEquals(emptyList(), heard)
        assertEquals(SpeechProblem.AudioBusy, narrator.problem)
        assertEquals(NarrationPhase.Idle, narrator.phase)

        focus.grants = true
        narrator.play(clear)
        assertEquals(listOf("A title"), heard)
        assertNull(narrator.problem)
    }

    @Test
    fun `refused focus on resume keeps the place`() {
        narrator.play(clear)
        engine.finish()
        narrator.pause()
        focus.grants = false
        narrator.play(clear)
        assertEquals(NarrationPhase.Paused, narrator.phase)
        assertEquals(1, narrator.position)
        assertEquals(2, heard.size)
    }

    @Test
    fun `losing audio focus pauses`() {
        narrator.play(clear)
        focus.lose()
        assertEquals(NarrationPhase.Paused, narrator.phase)
        assertEquals(1, engine.stops)
    }

    @Test
    fun `stop silences the engine, gives the audio back and starts over next time`() {
        narrator.play(clear)
        engine.finish()
        val late = engine.callbacks.last()
        narrator.stop()
        late(true)
        assertEquals(1, engine.stops)
        assertFalse(focus.held)
        assertEquals(2, heard.size)

        narrator.play(clear)
        assertEquals("A title", heard.last())
    }

    @Test
    fun `stopping while the engine connects means nothing is said`() {
        engine.answerAtOnce = false
        narrator.play(clear)
        assertEquals(NarrationPhase.Preparing, narrator.phase)
        narrator.stop()
        engine.ready()
        assertEquals(emptyList(), heard)
        assertFalse(focus.held)
    }

    @Test
    fun `an engine without an offline voice says why`() {
        engine.problem = SpeechProblem.NoOfflineVoice
        narrator.play(clear)
        assertEquals(SpeechProblem.NoOfflineVoice, narrator.problem)
        assertEquals(NarrationPhase.Idle, narrator.phase)
        assertEquals(emptyList(), heard)
    }

    @Test
    fun `an engine error or refusal ends the reading`() {
        narrator.play(clear)
        engine.finish(ok = false)
        assertEquals(SpeechProblem.Failed, narrator.problem)
        assertFalse(focus.held)

        engine.accepts = false
        narrator.play(clear)
        assertEquals(SpeechProblem.Failed, narrator.problem)
        assertEquals(NarrationPhase.Idle, narrator.phase)
    }

    @Test
    fun `a released narrator stays silent`() {
        narrator.release()
        narrator.play(clear)
        assertEquals(1, engine.shutdowns)
        assertEquals(emptyList(), heard)
    }
}
