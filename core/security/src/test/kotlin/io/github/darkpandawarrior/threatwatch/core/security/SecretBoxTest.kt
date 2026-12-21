package io.github.darkpandawarrior.threatwatch.core.security

import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SecretBoxTest {
    private fun newKey(): SecretKey = KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()

    private val key = newKey()
    private val box = AesGcmSecretBox { key }

    @Test
    fun `round trips and does not contain the plaintext`() {
        val sealed = box.seal("fcm-token-123", "latest")
        assertTrue(sealed.startsWith("v1:"))
        assertTrue("fcm-token-123" !in sealed)
        assertEquals("fcm-token-123", box.open(sealed, "latest"))
    }

    @Test
    fun `every seal uses a fresh iv`() {
        assertNotEquals(box.seal("same", "p"), box.seal("same", "p"))
    }

    @Test
    fun `a blob sealed for one field does not open as another`() {
        assertNull(box.open(box.seal("secret", "latest_token"), "device_id"))
    }

    @Test
    fun `a flipped byte, a different key and junk all read as absent`() {
        val sealed = box.seal("secret", "p")
        val flipped = sealed.dropLast(3) + (if (sealed.takeLast(3).startsWith("A")) "BBB" else "AAA")
        assertNull(box.open(flipped, "p"))
        assertNull(AesGcmSecretBox { newKey() }.open(sealed, "p"))
        assertNull(box.open("plaintext-from-before-sealing", "p"))
        assertNull(box.open("v1:!!not base64!!", "p"))
        assertNull(box.open("v1:", "p"))
        assertNull(box.open("v1:AAAA", "p"))
    }
}
