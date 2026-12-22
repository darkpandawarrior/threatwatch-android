package io.github.darkpandawarrior.threatwatch.core.data.device

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.test.TestScope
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
        DataStorePushTokenStore(PreferenceDataStoreFactory.create(scope = backgroundScope) { tmp.root.resolve(name) }, SecretBox.Plain, "A")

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
            DataStorePushTokenStore(PreferenceDataStoreFactory.create(scope = first) { file }, SecretBox.Plain, "A").apply {
                setLatestToken("t1")
                markRegistered("t1", "dev-1")
            }
            first.cancel() // the old process is gone; its DataStore must not be reused

            val second = CoroutineScope(Dispatchers.IO + Job())
            val reborn = DataStorePushTokenStore(PreferenceDataStoreFactory.create(scope = second) { file }, SecretBox.Plain, "A")
            assertEquals(PushTokenState("t1", "t1", "dev-1"), reborn.snapshot())
            second.cancel()
        }

    private val fake = "https://fake.local/api/v1/"
    private val live = "https://api.example.com/api/v1/"

    private fun TestScope.file(name: String) = PreferenceDataStoreFactory.create(scope = backgroundScope) { tmp.root.resolve(name) }

    private class Enqueued : DeviceWorkScheduler {
        var count = 0

        override fun enqueueRegister(replace: Boolean) {
            count++
        }
    }

    private suspend fun enqueuedOnSignIn(store: PushTokenStore): Int =
        Enqueued().also { DeviceRegistrar(store, it).onSignedIn() }.count

    private suspend fun registered(ds: DataStore<Preferences>, backend: String) =
        DataStorePushTokenStore(ds, SecretBox.Plain, backend).apply {
            setLatestToken("t1")
            markRegistered("t1", "dev-1")
        }

    @Test
    fun `a registration made against the fake is not one made against the live backend`() =
        runTest {
            val ds = file("to-live.preferences_pb")
            registered(ds, fake)
            val onLive = DataStorePushTokenStore(ds, SecretBox.Plain, live)
            assertEquals(PushTokenState("t1", null, null), onLive.snapshot())
            assertEquals(1, enqueuedOnSignIn(onLive))
        }

    @Test
    fun `a changed live base URL registers again, once`() =
        runTest {
            val ds = file("moved.preferences_pb")
            registered(ds, live)
            val moved = DataStorePushTokenStore(ds, SecretBox.Plain, "https://eu.example.com/api/v1/")
            assertEquals(1, enqueuedOnSignIn(moved))
            moved.markRegistered("t1", "dev-2")
            assertEquals(PushTokenState("t1", "t1", "dev-2"), moved.snapshot())
            assertEquals(0, enqueuedOnSignIn(moved))
        }

    @Test
    fun `the next start against the same backend does not register again`() =
        runTest {
            val ds = file("same.preferences_pb")
            registered(ds, fake)
            val next = DataStorePushTokenStore(ds, SecretBox.Plain, fake)
            assertEquals(PushTokenState("t1", "t1", "dev-1"), next.snapshot())
            assertEquals(0, enqueuedOnSignIn(next))
        }

    @Test
    fun `an install from before keeps its registration, and a later change of backend is noticed`() =
        runTest {
            val ds = file("before.preferences_pb")
            // What the earlier store wrote: the three values and nothing about the backend.
            ds.edit {
                it[stringPreferencesKey("latest_token")] = "t1"
                it[stringPreferencesKey("registered_token")] = "t1"
                it[stringPreferencesKey("device_id")] = "dev-1"
            }
            val updated = DataStorePushTokenStore(ds, SecretBox.Plain, fake)
            assertEquals(PushTokenState("t1", "t1", "dev-1"), updated.snapshot())
            assertEquals(0, enqueuedOnSignIn(updated))
            assertEquals(1, enqueuedOnSignIn(DataStorePushTokenStore(ds, SecretBox.Plain, live)))
        }
}
