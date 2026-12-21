package io.github.darkpandawarrior.threatwatch.core.data.install

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.rules.TemporaryFolder
import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals

class InstallIdTest {
    @get:Rule val tmp = TemporaryFolder()

    private fun TestScope.store(name: String) = PreferenceDataStoreFactory.create(scope = backgroundScope) { tmp.root.resolve(name) }

    @Test
    fun `the id is a random uuid, minted once and then stable`() =
        runTest {
            val id = InstallId(store("a.preferences_pb"))
            val first = id.get()
            assertEquals(first, UUID.fromString(first).toString())
            assertEquals(first, id.get())
        }

    @Test
    fun `two installs get different ids`() =
        runTest {
            assertNotEquals(InstallId(store("a.preferences_pb")).get(), InstallId(store("b.preferences_pb")).get())
        }
}
