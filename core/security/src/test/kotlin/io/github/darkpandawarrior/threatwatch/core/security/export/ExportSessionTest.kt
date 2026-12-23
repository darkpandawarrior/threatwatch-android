package io.github.darkpandawarrior.threatwatch.core.security.export

import io.github.darkpandawarrior.threatwatch.core.model.ExportFailure
import io.github.darkpandawarrior.threatwatch.core.model.ExportFormat
import io.github.darkpandawarrior.threatwatch.core.model.ExportSink
import io.github.darkpandawarrior.threatwatch.core.model.ExportState
import io.github.darkpandawarrior.threatwatch.core.model.Tlp
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.OutputStream
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class ExportSessionTest {
    private class Sink(
        private val stream: () -> OutputStream?,
        private val deletes: Boolean = true,
        private val empty: Boolean = true,
    ) : ExportSink {
        var deleted = false

        override fun open() = stream()

        override fun isEmpty() = empty

        override fun delete(): Boolean {
            deleted = true
            return deletes
        }
    }

    private val stories = mapOf("a" to story("a"), "r" to story("r", Tlp.Red))

    private fun TestScope.ready(session: ExportSession) {
        session.open(this, listOf("a", "r", "gone"), total = 3) { stories[it] }
        advanceUntilIdle()
    }

    private fun TestScope.session() = ExportSession(StandardTestDispatcher(testScheduler))

    @Test
    fun `reads every story, then writes the allowed ones`() =
        runTest {
            val session = session()
            ready(session)
            val summary = assertIs<ExportState.Ready>(session.state.value).summary
            assertEquals(1, summary.included)
            assertEquals(1, summary.red)
            assertEquals(1, summary.unread)

            val out = ByteArrayOutputStream()
            val sink = Sink({ out })
            session.save(this, ExportFormat.Csv, sink)
            advanceUntilIdle()

            assertEquals(ExportState.Saved(1), session.state.value)
            assertTrue("Story a" in out.toString())
            assertTrue("Story r" !in out.toString())
            assertEquals(false, sink.deleted)
        }

    @Test
    fun `a failed write is reported and the unfinished file removed`() =
        runTest {
            val session = session()
            ready(session)
            val full =
                object : OutputStream() {
                    override fun write(b: Int) = throw IOException("disk full")
                }
            val sink = Sink({ full })
            session.save(this, ExportFormat.Stix, sink)
            advanceUntilIdle()

            assertEquals(ExportFailure.FileRemoved, assertIs<ExportState.Ready>(session.state.value).failure)
            assertTrue(sink.deleted)
        }

    @Test
    fun `no stream, and a file that cannot be removed, are said`() =
        runTest {
            val session = session()
            ready(session)
            session.save(this, ExportFormat.Csv, Sink({ null }, deletes = false))
            advanceUntilIdle()

            assertEquals(ExportFailure.FileLeft, assertIs<ExportState.Ready>(session.state.value).failure)
        }

    @Test
    fun `a place chosen after the stories are gone gets no file`() =
        runTest {
            val session = session()
            val sink = Sink({ error("must not be opened") })
            session.save(this, ExportFormat.Csv, sink)
            advanceUntilIdle()

            assertEquals(ExportState.Lost(ExportFailure.FileRemoved), session.state.value)
            assertTrue(sink.deleted)
        }

    @Test
    fun `a file the reader already had is not deleted when nothing was written over it`() =
        runTest {
            // Chosen after the process was restarted behind the picker.
            val lost = session()
            val untouched = Sink({ error("must not be opened") }, empty = false)
            lost.save(this, ExportFormat.Csv, untouched)
            advanceUntilIdle()
            assertEquals(ExportState.Lost(ExportFailure.FileKept), lost.state.value)
            assertTrue(!untouched.deleted)

            // Chosen, and then it could not be opened.
            val session = session()
            ready(session)
            listOf<() -> OutputStream?>({ null }, { throw IOException("locked") }).forEach { open ->
                val sink = Sink(open, empty = false)
                session.save(this, ExportFormat.Csv, sink)
                advanceUntilIdle()
                assertEquals(ExportFailure.FileKept, assertIs<ExportState.Ready>(session.state.value).failure)
                assertTrue(!sink.deleted)
            }
        }

    @Test
    fun `closing during a write still reports how it ended`() =
        runTest {
            val session = session()
            ready(session)
            session.save(this, ExportFormat.Csv, Sink({ null }))
            session.dismiss()
            advanceUntilIdle()

            assertEquals(ExportFailure.FileRemoved, assertIs<ExportState.Ready>(session.state.value).failure)
        }

    @Test
    fun `closing forgets the stories`() =
        runTest {
            val session = session()
            ready(session)
            session.dismiss()
            assertNull(session.state.value)
        }
}
