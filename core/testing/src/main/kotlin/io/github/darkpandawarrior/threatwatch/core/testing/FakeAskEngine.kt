package io.github.darkpandawarrior.threatwatch.core.testing

import io.github.darkpandawarrior.threatwatch.core.domain.AssistantAccess
import io.github.darkpandawarrior.threatwatch.core.domain.FeedQuery
import io.github.darkpandawarrior.threatwatch.core.domain.ask.AskEngine
import io.github.darkpandawarrior.threatwatch.core.domain.ask.AskSource
import io.github.darkpandawarrior.threatwatch.core.domain.ask.Brief
import io.github.darkpandawarrior.threatwatch.core.domain.ask.BriefLine
import io.github.darkpandawarrior.threatwatch.core.domain.ask.ModelState
import io.github.darkpandawarrior.threatwatch.core.domain.ask.Understood
import io.github.darkpandawarrior.threatwatch.core.domain.ask.VisitLog
import java.time.Instant
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow

/** An [AskEngine] that answers what the test sets, and keeps what it was asked. */
class FakeAskEngine : AskEngine {
    override val model = MutableStateFlow<ModelState>(ModelState.Unsupported)

    val understoodWords = mutableListOf<String>()
    val briefedKeys = mutableListOf<List<String>>()
    var downloads = 0
        private set

    /** How long [understand] takes for these words, to let a later question overtake an earlier one. */
    var understandDelayMs: (String) -> Long = { 0 }
    var answer: (String) -> Understood = { Understood(FeedQuery(text = it), emptyList(), AskSource.Rules) }
    var briefOf: (List<String>) -> Brief = { keys ->
        Brief(listOf(BriefLine("${keys.size} new stories.", keys)), removed = 0, source = AskSource.Rules)
    }

    override suspend fun refreshModel() = Unit

    override suspend fun downloadModel() {
        downloads++
    }

    override suspend fun understand(words: String): Understood {
        understoodWords += words
        delay(understandDelayMs(words))
        return answer(words)
    }

    override suspend fun brief(storyKeys: List<String>): Brief {
        briefedKeys += storyKeys
        return briefOf(storyKeys)
    }
}

/** A [VisitLog] held in memory. */
class FakeVisitLog(
    var last: Instant? = null,
) : VisitLog {
    override suspend fun lastVisit(): Instant? = last

    override suspend fun visited(at: Instant) {
        last = at
    }

    override suspend fun forget() {
        last = null
    }
}

/** An [AssistantAccess] held in memory. */
class FakeAssistantAccess(
    on: Boolean = false,
) : AssistantAccess {
    override val supported = true
    override val enabled = MutableStateFlow(on)

    override suspend fun setEnabled(on: Boolean) {
        enabled.value = on
    }
}
