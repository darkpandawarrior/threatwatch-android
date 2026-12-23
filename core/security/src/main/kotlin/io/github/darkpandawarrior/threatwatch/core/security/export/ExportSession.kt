package io.github.darkpandawarrior.threatwatch.core.security.export

import io.github.darkpandawarrior.threatwatch.core.domain.NewsRepository
import io.github.darkpandawarrior.threatwatch.core.domain.SubscriptionRepository
import io.github.darkpandawarrior.threatwatch.core.model.DataError
import io.github.darkpandawarrior.threatwatch.core.model.ExportFailure
import io.github.darkpandawarrior.threatwatch.core.model.ExportFormat
import io.github.darkpandawarrior.threatwatch.core.model.ExportSink
import io.github.darkpandawarrior.threatwatch.core.model.ExportState
import io.github.darkpandawarrior.threatwatch.core.model.Story
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.io.IOException

/** The full story of a subscription's list, read as the story screen reads it. Null when it cannot be read. */
suspend fun readForExport(
    subscriptions: SubscriptionRepository,
    news: NewsRepository,
    subscriptionId: String,
    key: String,
): Story? {
    val match = subscriptions.match(subscriptionId, key)
    return (if (match.errorOrNull() == DataError.NotFound) news.story(key) else match).getOrNull()
}

/**
 * One export at a time, for a screen's ViewModel to hold. [open] reads each listed story in full, because a list
 * row has no TLP marking; [save] writes what the marking allows into the file the reader chose.
 */
class ExportSession(private val io: CoroutineDispatcher = Dispatchers.IO) {
    private val current = MutableStateFlow<ExportState?>(null)

    /** Null while nothing is being exported. */
    val state: StateFlow<ExportState?> = current.asStateFlow()

    private var selection: ExportSelection? = null
    private var job: Job? = null

    /** [total] is how many stories the server says the list has. [read] gives null for a story it cannot read. */
    fun open(
        scope: CoroutineScope,
        keys: List<String>,
        total: Int,
        read: suspend (String) -> Story?,
    ) {
        job?.cancel()
        selection = null
        current.value = ExportState.Reading(0, keys.size)
        job =
            scope.launch {
                val gate = Semaphore(PARALLEL_READS)
                val stories =
                    coroutineScope {
                        keys
                            .map { key ->
                                async {
                                    gate.withPermit { read(key) }.also {
                                        current.update { now -> if (now is ExportState.Reading) now.copy(done = now.done + 1) else now }
                                    }
                                }
                            }.awaitAll()
                    }
                val chosen = selectForExport(stories, total)
                selection = chosen
                current.value = ExportState.Ready(chosen.summary)
            }
    }

    fun save(
        scope: CoroutineScope,
        format: ExportFormat,
        sink: ExportSink,
    ) {
        val chosen = selection
        if (chosen == null || chosen.stories.isEmpty()) {
            // The process was restarted behind the file picker: the empty file it made is not an export.
            scope.launch { current.value = ExportState.Lost(withContext(io) { discard(sink, begun = false) }) }
            return
        }
        current.value = ExportState.Saving(chosen.summary)
        scope.launch {
            current.value =
                withContext(io) {
                    var begun = false
                    try {
                        val bytes =
                            when (format) {
                                ExportFormat.Csv -> csvOf(chosen.stories)
                                ExportFormat.Stix -> stixBundleOf(chosen.stories)
                            }.toByteArray()
                        (sink.open() ?: throw IOException("no stream")).use {
                            begun = true
                            it.write(bytes)
                            it.flush()
                        }
                        ExportState.Saved(chosen.stories.size)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        // A document provider is another app's code and can throw anything.
                        ExportState.Ready(chosen.summary, discard(sink, begun))
                    }
                }
        }
    }

    /**
     * Closes the sheet. A write that has started is left to finish, and its result opens the sheet again, so a
     * failure is never silent; the stories are kept for that retry.
     */
    fun dismiss() {
        job?.cancel()
        if (current.value !is ExportState.Saving) selection = null
        current.value = null
    }

    /**
     * Deletes only what is this export's to delete: a file it had [begun] to write, or one that holds nothing.
     * The picker also gives back a file the reader already had, if they chose to overwrite it.
     */
    private fun discard(
        sink: ExportSink,
        begun: Boolean,
    ): ExportFailure {
        // A document provider is another app's code: a question it cannot answer keeps the file.
        if (!begun && !runCatching { sink.isEmpty() }.getOrDefault(false)) return ExportFailure.FileKept
        return if (runCatching { sink.delete() }.getOrDefault(false)) ExportFailure.FileRemoved else ExportFailure.FileLeft
    }

    private companion object {
        const val PARALLEL_READS = 4
    }
}
