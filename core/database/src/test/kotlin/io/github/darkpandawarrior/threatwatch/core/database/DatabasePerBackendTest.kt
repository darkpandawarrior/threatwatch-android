package io.github.darkpandawarrior.threatwatch.core.database

import io.github.darkpandawarrior.threatwatch.core.database.di.DatabaseModule
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** Stories one backend served must never be shown as another's. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class DatabasePerBackendTest {
    private val context = RuntimeEnvironment.getApplication()
    private val fake = "https://fake.local/api/v1/"
    private val live = "https://api.example.com/api/v1/"

    private fun open(backend: String) = DatabaseModule.database(context, BackendId(backend))

    private suspend fun ThreatWatchDatabase.cache() {
        feedDao().append(
            listOf(StoryCardEntity("k1", "Title", "glance", 1_000L, "Ransomware", 3, 0, cachedAt = 5L)),
            RemoteKeysEntity(FEED_KEY, 1, total = 1, lastRefreshedAt = 10L),
        )
        storyDetailDao().upsert(StoryDetailEntity("k1", "{}", cachedAt = 5L))
    }

    @Test
    fun `neither the feed nor an opened story crosses to another backend`() =
        runTest {
            open(fake).apply { cache() }.close()

            val other = open(live)

            assertEquals(0, other.feedDao().count())
            assertNull(other.feedDao().remoteKeys(FEED_KEY))
            assertNull(other.storyDetailDao().get("k1"))
            other.close()
        }

    @Test
    fun `the same backend keeps its cache across starts`() =
        runTest {
            open(fake).apply { cache() }.close()

            val again = open(fake)

            assertEquals(1, again.feedDao().count())
            assertNotNull(again.storyDetailDao().get("k1"))
            again.close()
        }

    @Test
    fun `only the cache of the current backend stays on the phone`() =
        runTest {
            context.openOrCreateDatabase(ThreatWatchDatabase.NAME, 0, null).close()
            open(fake).apply { cache() }.close()

            val other = open(live)
            other.feedDao().count()

            assertEquals(1, context.databaseList().count { it.endsWith(".db") })
            other.close()
        }
}
