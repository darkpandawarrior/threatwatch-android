package io.github.darkpandawarrior.threatwatch.core.security

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.security.GeneralSecurityException
import java.security.KeyStore
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Seals a short string (a push token, a device id) before it is written to disk.
 *
 * What it protects against: another app or a file-level extraction (adb backup on an old device, a
 * rooted file copy, a forensic image of /data without the Keystore) reading the value from DataStore.
 * The AES key never leaves the Android Keystore (hardware-backed where the device has it), so the stored
 * blob is useless off the phone. What it does not protect against: code running as this app, which can
 * ask the Keystore to decrypt. That is the correct and honest ceiling for on-device secrets.
 *
 * [purpose] is bound in as GCM associated data, so a blob sealed for one field cannot be pasted into
 * another and still open.
 */
interface SecretBox {
    fun seal(
        plain: String,
        purpose: String,
    ): String

    /** The original value, or `null` if [sealed] is not ours, was tampered with, or its key is gone. */
    fun open(
        sealed: String,
        purpose: String,
    ): String?

    /** Pass-through, for JVM tests and any caller that deliberately stores nothing secret. */
    object Plain : SecretBox {
        override fun seal(plain: String, purpose: String): String = plain

        override fun open(sealed: String, purpose: String): String? = sealed
    }
}

/**
 * AES-256-GCM over a key from [keyProvider]. Output is `v1:` + Base64(iv || ciphertext+tag). A fresh
 * random 96-bit IV is made per call by the cipher (never reuse an IV under one GCM key).
 *
 * Kept as a small hand-rolled helper rather than Tink: one algorithm, one call site, no extra
 * dependency. (The Jetpack `security-crypto` library is deprecated, so it is deliberately not used.)
 */
class AesGcmSecretBox(
    private val keyProvider: () -> SecretKey,
) : SecretBox {
    override fun seal(
        plain: String,
        purpose: String,
    ): String {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, keyProvider())
        cipher.updateAAD(purpose.toByteArray(Charsets.UTF_8))
        val iv = cipher.iv
        val body = cipher.doFinal(plain.toByteArray(Charsets.UTF_8))
        return VERSION + Base64.getEncoder().encodeToString(iv + body)
    }

    override fun open(
        sealed: String,
        purpose: String,
    ): String? {
        if (!sealed.startsWith(VERSION)) return null
        return try {
            val raw = Base64.getDecoder().decode(sealed.removePrefix(VERSION))
            if (raw.size <= IV_BYTES) return null
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, keyProvider(), GCMParameterSpec(TAG_BITS, raw, 0, IV_BYTES))
            cipher.updateAAD(purpose.toByteArray(Charsets.UTF_8))
            String(cipher.doFinal(raw, IV_BYTES, raw.size - IV_BYTES), Charsets.UTF_8)
        } catch (_: GeneralSecurityException) {
            null // wrong key (restored to another device, key invalidated), wrong purpose or tampered
        } catch (_: IllegalArgumentException) {
            null // not valid Base64
        }
    }

    private companion object {
        const val VERSION = "v1:"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val IV_BYTES = 12
        const val TAG_BITS = 128
    }
}

/** The Keystore-backed key for [AesGcmSecretBox]: created on first use, never exportable. */
object AndroidKeystoreKey {
    private const val PROVIDER = "AndroidKeyStore"

    fun secretBox(alias: String = "threatwatch.secretbox.v1"): SecretBox = AesGcmSecretBox { getOrCreate(alias) }

    @Synchronized
    private fun getOrCreate(alias: String): SecretKey {
        val store = KeyStore.getInstance(PROVIDER).apply { load(null) }
        (store.getKey(alias, null) as? SecretKey)?.let { return it }
        val spec =
            KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                // Randomized encryption is the default and is what forbids a caller-chosen (reusable) IV.
                .setRandomizedEncryptionRequired(true)
                .build()
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, PROVIDER).apply { init(spec) }.generateKey()
    }
}
