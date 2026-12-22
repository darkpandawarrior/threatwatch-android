package io.github.darkpandawarrior.threatwatch.feature.story

internal class FakeSpeechEngine : SpeechEngine {
    /** Answer at once, or leave it to [ready]. */
    var answerAtOnce = true
    var problem: SpeechProblem? = null
    var accepts = true
    var prepareCalls = 0
    var stops = 0
    var shutdowns = 0
    val spoken = mutableListOf<Pair<String, Float>>()

    /** One callback per utterance, in order, so a test can deliver a late one. */
    val callbacks = mutableListOf<(Boolean) -> Unit>()
    private var waiting: ((SpeechProblem?) -> Unit)? = null

    override fun prepare(onResult: (SpeechProblem?) -> Unit) {
        prepareCalls++
        waiting = onResult
        if (answerAtOnce) ready()
    }

    fun ready() {
        waiting?.invoke(problem)
    }

    fun finish(ok: Boolean = true) = callbacks.last().invoke(ok)

    override fun speak(
        text: String,
        rate: Float,
        onFinished: (Boolean) -> Unit,
    ): Boolean {
        if (!accepts) return false
        spoken += text to rate
        callbacks += onFinished
        return true
    }

    override fun stop() {
        stops++
    }

    override fun shutdown() {
        shutdowns++
    }
}

internal class FakeSpeechFocus : SpeechFocus {
    var grants = true
    var held = false
    var lose: () -> Unit = {}

    override fun request(onLost: () -> Unit): Boolean {
        lose = onLost
        held = grants
        return grants
    }

    override fun abandon() {
        held = false
    }
}
