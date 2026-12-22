package io.github.darkpandawarrior.threatwatch.core.network.auth

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import kotlin.test.assertTrue

class DamagedSessionFileTest {
    @get:Rule
    val folder = TemporaryFolder()

    @Test
    fun `a damaged session file reads as signed out`() {
        val file = folder.newFile("session.preferences_pb")
        file.writeText("not a preferences file")
        val store = PreferenceDataStoreFactory.create(DataStoreSessionFlagStore.whenDamaged) { file }

        assertTrue(runBlocking { DataStoreSessionFlagStore(store).signedOut.first() })
    }
}
