package io.github.darkpandawarrior.threatwatch.feature.story

import android.media.AudioManager
import android.speech.tts.TextToSpeech
import android.speech.tts.Voice
import androidx.test.core.app.ApplicationProvider
import io.github.darkpandawarrior.threatwatch.core.model.Tlp
import io.github.darkpandawarrior.threatwatch.core.testing.story
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowTextToSpeech
import java.util.Locale
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** The platform adapters, on the oldest supported version and on a current one. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [26, 35])
class AndroidSpeechTest {
    private val context = ApplicationProvider.getApplicationContext<android.app.Application>()
    private val audio = shadowOf(context.getSystemService(AudioManager::class.java))
    private val narrator = StoryNarrator(AndroidSpeechEngine(context), AndroidSpeechFocus(context))
    private val clear = story().copy(tlp = Tlp.Clear, title = "A title")

    @Before
    fun setUp() = ShadowTextToSpeech.reset()

    private fun voice(
        locale: Locale = Locale.US,
        network: Boolean = false,
        features: Set<String> = emptySet(),
    ) = Voice("$locale-$network-$features", locale, Voice.QUALITY_NORMAL, Voice.LATENCY_NORMAL, network, features)

    private fun connect(status: Int = TextToSpeech.SUCCESS) {
        narrator.play(clear)
        shadowOf(ShadowTextToSpeech.getLastTextToSpeechInstance()).onInitListener.onInit(status)
        shadowOf(android.os.Looper.getMainLooper()).idle()
    }

    @Test
    fun `speaks with an installed offline English voice`() {
        ShadowTextToSpeech.addVoice(voice())
        connect()
        assertNull(narrator.problem)
        // The engine's own completion callbacks carry the reading to the end.
        assertEquals(speechSentences(clear), shadowOf(ShadowTextToSpeech.getLastTextToSpeechInstance()).spokenTextList)
        assertEquals(NarrationPhase.Idle, narrator.phase)
    }

    @Test
    fun `network, foreign and missing voices are not used`() {
        ShadowTextToSpeech.addVoice(voice(network = true))
        ShadowTextToSpeech.addVoice(voice(locale = Locale.FRANCE))
        ShadowTextToSpeech.addVoice(voice(features = setOf(TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED)))
        connect()
        assertEquals(SpeechProblem.NoOfflineVoice, narrator.problem)
        assertEquals(emptyList(), shadowOf(ShadowTextToSpeech.getLastTextToSpeechInstance()).spokenTextList)
    }

    @Test
    fun `no engine is reported`() {
        connect(TextToSpeech.ERROR)
        assertEquals(SpeechProblem.NoEngine, narrator.problem)
    }

    @Test
    fun `refused focus is silent`() {
        ShadowTextToSpeech.addVoice(voice())
        audio.setNextFocusRequestResponse(AudioManager.AUDIOFOCUS_REQUEST_FAILED)
        connect()
        assertEquals(SpeechProblem.AudioBusy, narrator.problem)
        assertEquals(emptyList(), shadowOf(ShadowTextToSpeech.getLastTextToSpeechInstance()).spokenTextList)
    }

    @Test
    fun `another app taking the audio pauses`() {
        ShadowTextToSpeech.addVoice(voice())
        connect()
        // The looper is not run again, so this second reading is still on its first sentence.
        narrator.play(clear)
        audio.lastAudioFocusRequest.listener.onAudioFocusChange(AudioManager.AUDIOFOCUS_LOSS_TRANSIENT)
        assertEquals(NarrationPhase.Paused, narrator.phase)
    }
}
