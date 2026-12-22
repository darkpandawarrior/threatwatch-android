package io.github.darkpandawarrior.threatwatch.feature.story

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import io.github.darkpandawarrior.threatwatch.core.model.Story
import io.github.darkpandawarrior.threatwatch.core.security.TlpSharing
import io.github.darkpandawarrior.threatwatch.core.security.tlpSharing
import java.text.BreakIterator
import java.util.Locale

/** Why a story cannot be read aloud right now. */
enum class SpeechProblem { NoEngine, NoOfflineVoice, AudioBusy, Failed }

enum class NarrationPhase { Idle, Preparing, Playing, Paused }

/** The speech engine, reduced to what the narrator needs. Every callback arrives on the main thread. */
interface SpeechEngine {
    /** Connects and picks a voice that works offline. [onResult] gets `null` when ready to speak. */
    fun prepare(onResult: (SpeechProblem?) -> Unit)

    /** Speaks [text] now. [onFinished] gets `false` on an engine error. Returns `false` if the engine refuses. */
    fun speak(
        text: String,
        rate: Float,
        onFinished: (Boolean) -> Unit,
    ): Boolean

    fun stop()

    fun shutdown()
}

/** Audio focus, held only while speech is playing. */
interface SpeechFocus {
    /** `false` when refused. [onLost] runs if another app takes the audio later. */
    fun request(onLost: () -> Unit): Boolean

    fun abandon()
}

/**
 * Reads one story aloud, a sentence at a time. Only CLEAR and GREEN reports are ever spoken. The engine has no
 * pause, so [pause] stops it and [play] starts the current sentence again. Call from the main thread.
 */
class StoryNarrator(
    private val engine: SpeechEngine,
    private val focus: SpeechFocus,
) {
    var phase by mutableStateOf(NarrationPhase.Idle)
        private set
    var problem by mutableStateOf<SpeechProblem?>(null)
        private set
    var speed by mutableFloatStateOf(1f)
        private set

    /** Index of the sentence being read, out of [length]. */
    var position by mutableIntStateOf(0)
        private set
    var length by mutableIntStateOf(0)
        private set

    private var sentences = emptyList<String>()
    private var released = false

    // Moves on whenever speech is interrupted, so a late engine callback is ignored.
    private var turn = 0

    fun play(story: Story) {
        if (released || tlpSharing(story.tlp) != TlpSharing.Open) return
        if (phase == NarrationPhase.Preparing || phase == NarrationPhase.Playing) return
        val before = phase
        if (before == NarrationPhase.Idle) {
            sentences = speechSentences(story)
            position = 0
            length = sentences.size
        }
        if (sentences.isEmpty()) return
        problem = null
        phase = NarrationPhase.Preparing
        val mine = ++turn
        engine.prepare { failure ->
            when {
                mine != turn -> Unit
                failure != null -> fail(failure)
                !focus.request(::pause) -> {
                    phase = before // a paused reading keeps its place
                    problem = SpeechProblem.AudioBusy
                }
                else -> {
                    phase = NarrationPhase.Playing
                    speakCurrent()
                }
            }
        }
    }

    fun pause() {
        when (phase) {
            NarrationPhase.Preparing -> stop()
            NarrationPhase.Playing -> {
                silence()
                phase = NarrationPhase.Paused
            }
            NarrationPhase.Idle, NarrationPhase.Paused -> Unit
        }
    }

    /** Ends the reading and forgets the place in it. */
    fun stop() {
        silence()
        phase = NarrationPhase.Idle
        problem = null
        position = 0
    }

    fun changeSpeed(rate: Float) {
        speed = rate
        if (phase == NarrationPhase.Playing) {
            turn++
            engine.stop()
            speakCurrent()
        }
    }

    /** Stops and lets go of the engine. The narrator does nothing after this. */
    fun release() {
        stop()
        released = true
        engine.shutdown()
    }

    private fun speakCurrent() {
        val mine = ++turn
        val accepted =
            engine.speak(sentences[position], speed) { ok ->
                when {
                    mine != turn -> Unit
                    !ok -> fail(SpeechProblem.Failed)
                    position == sentences.lastIndex -> stop()
                    else -> {
                        position++
                        speakCurrent()
                    }
                }
            }
        if (!accepted) fail(SpeechProblem.Failed)
    }

    private fun silence() {
        turn++
        engine.stop()
        focus.abandon()
    }

    private fun fail(reason: SpeechProblem) {
        stop()
        problem = reason
    }
}

/**
 * A narrator for the story with [storyKey]. It stops when the screen stops and is released when the caller
 * leaves the composition, so call it at screen level, not inside a lazy list item that can scroll away.
 */
@Composable
fun rememberStoryNarrator(
    storyKey: String,
    create: (Context) -> StoryNarrator = ::androidStoryNarrator,
): StoryNarrator {
    val context = LocalContext.current.applicationContext
    val narrator = remember(storyKey) { create(context) }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { narrator.stop() }
    DisposableEffect(narrator) { onDispose { narrator.release() } }
    return narrator
}

/** Nothing connects to the speech engine until the first [StoryNarrator.play]. */
private fun androidStoryNarrator(context: Context) = StoryNarrator(AndroidSpeechEngine(context), AndroidSpeechFocus(context))

/** The title and the prose of the report, one entry per sentence, none longer than the engine accepts. */
internal fun speechSentences(story: Story): List<String> =
    listOfNotNull(story.title, story.atAGlance, story.summary, story.howTheAttackWorks, story.analystObservation)
        .flatMap(::sentences)
        .flatMap { it.chunked(TextToSpeech.getMaxSpeechInputLength()) }

private fun sentences(text: String): List<String> {
    val breaks = BreakIterator.getSentenceInstance(Locale.ENGLISH).apply { setText(text) }
    return generateSequence(breaks.first()) { breaks.next().takeIf { it != BreakIterator.DONE } }
        .zipWithNext { start, end -> text.substring(start, end).trim() }
        .filter { it.isNotEmpty() }
        .toList()
}

private val SpeechAudio: AudioAttributes
    get() =
        AudioAttributes
            .Builder()
            .setUsage(AudioAttributes.USAGE_MEDIA)
            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
            .build()

/** [TextToSpeech] with an installed English voice that needs no network, so report text is not sent away. */
internal class AndroidSpeechEngine(
    private val context: Context,
) : SpeechEngine {
    private val main = Handler(Looper.getMainLooper())
    private var tts: TextToSpeech? = null
    private var ready = false
    private var waiting: ((SpeechProblem?) -> Unit)? = null
    private var utterance = 0
    private var finished: (Boolean) -> Unit = {}

    override fun prepare(onResult: (SpeechProblem?) -> Unit) {
        if (ready) return onResult(null)
        waiting = onResult
        if (tts != null) return
        // With no engine installed the callback runs inside the constructor, before tts is set, so post it.
        tts = TextToSpeech(context) { status -> main.post { onInit(status) } }
    }

    private fun onInit(status: Int) {
        val engine = tts ?: return
        val result = waiting
        waiting = null
        val problem =
            when {
                status != TextToSpeech.SUCCESS -> SpeechProblem.NoEngine
                !engine.useOfflineVoice() -> SpeechProblem.NoOfflineVoice
                else -> null
            }
        if (problem == null) {
            ready = true
            engine.setAudioAttributes(SpeechAudio)
            engine.setOnUtteranceProgressListener(progress)
        } else {
            shutdown() // the next try connects again, so a voice installed meanwhile is found
        }
        result?.invoke(problem)
    }

    private fun TextToSpeech.useOfflineVoice(): Boolean {
        // A broken engine can throw or return null here.
        val offline = runCatching { voices.orEmpty().filter { it.isOfflineEnglish() } }.getOrDefault(emptyList())
        val preferred = runCatching { defaultVoice }.getOrNull()?.takeIf { it in offline }
        val voice = preferred ?: offline.maxByOrNull { it.quality } ?: return false
        return setVoice(voice) == TextToSpeech.SUCCESS
    }

    private fun Voice.isOfflineEnglish(): Boolean =
        locale.language == Locale.ENGLISH.language &&
            !isNetworkConnectionRequired &&
            TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED !in features.orEmpty()

    override fun speak(
        text: String,
        rate: Float,
        onFinished: (Boolean) -> Unit,
    ): Boolean {
        val engine = tts?.takeIf { ready } ?: return false
        finished = onFinished
        engine.setSpeechRate(rate)
        val accepted = engine.speak(text, TextToSpeech.QUEUE_FLUSH, null, (++utterance).toString()) == TextToSpeech.SUCCESS
        if (!accepted) shutdown() // the engine service is gone: reconnect next time
        return accepted
    }

    override fun stop() {
        utterance++
        tts?.stop()
    }

    override fun shutdown() {
        ready = false
        waiting = null
        tts?.shutdown()
        tts = null
    }

    // The engine calls this on its own threads.
    private val progress =
        object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) = Unit

            override fun onDone(utteranceId: String?) = report(utteranceId, true)

            @Deprecated("Deprecated in Java")
            override fun onError(utteranceId: String?) = report(utteranceId, false)

            private fun report(
                id: String?,
                ok: Boolean,
            ) {
                main.post { if (id == utterance.toString()) finished(ok) }
            }
        }
}

internal class AndroidSpeechFocus(
    context: Context,
) : SpeechFocus {
    private val audio = context.getSystemService(AudioManager::class.java)
    private var held: AudioFocusRequest? = null

    override fun request(onLost: () -> Unit): Boolean {
        abandon()
        val request =
            AudioFocusRequest
                .Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
                .setAudioAttributes(SpeechAudio)
                // Speech talked over is speech lost, so ask to be told instead of being turned down.
                .setWillPauseWhenDucked(true)
                .setOnAudioFocusChangeListener({ change -> if (change < 0) onLost() }, Handler(Looper.getMainLooper()))
                .build()
        if (audio.requestAudioFocus(request) != AudioManager.AUDIOFOCUS_REQUEST_GRANTED) return false
        held = request
        return true
    }

    override fun abandon() {
        held?.let(audio::abandonAudioFocusRequest)
        held = null
    }
}
