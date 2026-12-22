package io.github.darkpandawarrior.threatwatch.core.data.device

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import io.github.darkpandawarrior.threatwatch.core.security.AesGcmSecretBox
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.rules.TemporaryFolder
import javax.crypto.KeyGenerator
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse

/** The on-disk DataStore file must not hold the token or the device id in the clear. */
class PushTokenStoreSealedTest {
    @get:Rule val tmp = TemporaryFolder()

    private val key = KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()

    private fun TestScope.store(name: String = "sealed.preferences_pb") =
        DataStorePushTokenStore(
            PreferenceDataStoreFactory.create(scope = backgroundScope) { tmp.root.resolve(name) },
            AesGcmSecretBox { key },
            "A",
        )

    @Test
    fun `values read back but never touch disk as plaintext`() =
        runTest {
            val s = store()
            s.setLatestToken("TOKEN-abc-123")
            s.markRegistered("TOKEN-abc-123", "DEVICE-xyz-9")
            assertEquals(PushTokenState("TOKEN-abc-123", "TOKEN-abc-123", "DEVICE-xyz-9"), s.snapshot())
            val bytes = tmp.root.resolve("sealed.preferences_pb").readBytes().toString(Charsets.ISO_8859_1)
            assertFalse("TOKEN-abc-123" in bytes)
            assertFalse("DEVICE-xyz-9" in bytes)
        }

    @Test
    fun `a value sealed by another key reads as empty instead of crashing`() =
        runTest {
            val ds = PreferenceDataStoreFactory.create(scope = backgroundScope) { tmp.root.resolve("a.preferences_pb") }
            DataStorePushTokenStore(ds, AesGcmSecretBox { key }, "A").setLatestToken("t")
            val other = KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()
            assertEquals(PushTokenState(), DataStorePushTokenStore(ds, AesGcmSecretBox { other }, "A").snapshot())
        }
}
