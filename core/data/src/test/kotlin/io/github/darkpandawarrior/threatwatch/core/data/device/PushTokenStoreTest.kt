package io.github.darkpandawarrior.threatwatch.core.data.device

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import io.github.darkpandawarrior.threatwatch.core.security.SecretBox
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.rules.TemporaryFolder
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class PushTokenStoreTest {
    @get:Rule val tmp = TemporaryFolder()

    private fun kotlinx.coroutines.test.TestScope.newStore(name: String = "push.preferences_pb") =
        DataStorePushTokenStore(PreferenceDataStoreFactory.create(scope = backgroundScope) { tmp.root.resolve(name) }, SecretBox.Plain)

    @Test
    fun `empty store has nothing pending`() =
        runTest {
            assertEquals(PushTokenState(), newStore().snapshot())
            assertFalse(PushTokenState().isPending)
        }

    @Test
    fun `a new token is pending until it is registered`() =
        runTest {
            val store = newStore()
            store.setLatestToken("t1")
            assertTrue(store.snapshot().isPending)
            store.markRegistered("t1", "dev-1")
            assertEquals(PushTokenState("t1", "t1", "dev-1"), store.snapshot())
            assertFalse(store.snapshot().isPending)
        }

    @Test
    fun `a rotated token is pending again and keeps the old device id until replaced`() =
        runTest {
            val store = newStore()
            store.setLatestToken("t1")
            store.markRegistered("t1", "dev-1")
            store.setLatestToken("t2")
            assertEquals(PushTokenState("t2", "t1", "dev-1"), store.snapshot())
            assertTrue(store.snapshot().isPending)
        }

    @Test
    fun `clearing the registration keeps the token pending for the next sign-in`() =
        runTest {
            val store = newStore()
            store.setLatestToken("t1")
            store.markRegistered("t1", "dev-1")
            store.clearRegistration()
            assertEquals(PushTokenState("t1", null, null), store.snapshot())
            assertTrue(store.snapshot().isPending)
        }

    @Test
    fun `state survives the store being rebuilt over the same file (process death)`() =
        runTest {
            val file = tmp.root.resolve("persist.preferences_pb")
            val first = CoroutineScope(Dispatchers.IO + Job())
            DataStorePushTokenStore(PreferenceDataStoreFactory.create(scope = first) { file }, SecretBox.Plain).apply {
                setLatestToken("t1")
                markRegistered("t1", "dev-1")
            }
            first.cancel() // the old process is gone; its DataStore must not be reused

            val second = CoroutineScope(Dispatchers.IO + Job())
            val reborn = DataStorePushTokenStore(PreferenceDataStoreFactory.create(scope = second) { file }, SecretBox.Plain)
            assertEquals(PushTokenState("t1", "t1", "dev-1"), reborn.snapshot())
            second.cancel()
        }
}
