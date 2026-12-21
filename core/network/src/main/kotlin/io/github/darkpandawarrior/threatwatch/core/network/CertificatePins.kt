package io.github.darkpandawarrior.threatwatch.core.network

import okhttp3.CertificatePinner
import okio.ByteString.Companion.decodeBase64

/**
 * SPKI SHA-256 pins for one host, built from `-Pthreatwatch.livePins` (comma separated, see SECURITY.md).
 *
 * Pinning is OFF until the real host is known, so an empty list is a valid, explicit "no pins" value
 * ([NONE]). Once any pin is given, at least two are required: a single pin means the first certificate
 * rotation (or a CA change) bricks every installed copy of the app, because pins live in the APK and
 * can only be changed by shipping a new one. The second pin is the backup, ideally a key that is
 * generated, stored offline and never yet deployed.
 */
class CertificatePins private constructor(
    val host: String,
    val pins: List<String>,
) {
    val isEnabled: Boolean get() = pins.isNotEmpty()

    fun toPinner(): CertificatePinner? =
        if (!isEnabled) null else CertificatePinner.Builder().add(host, *pins.toTypedArray()).build()

    companion object {
        /** Pinning disabled. */
        val NONE = CertificatePins("", emptyList())

        private const val PREFIX = "sha256/"
        private const val SHA256_BYTES = 32

        /**
         * Blank [csv] gives [NONE]. Entries may be written `sha256/<base64>` or bare `<base64>`.
         * @throws IllegalArgumentException for fewer than two pins, a malformed pin, or a blank [host]
         */
        fun parse(
            host: String,
            csv: String?,
        ): CertificatePins {
            val raw = csv.orEmpty().split(',').map { it.trim() }.filter { it.isNotEmpty() }
            if (raw.isEmpty()) return NONE
            require(host.isNotBlank()) { "Pins given without a host" }
            val pins =
                raw.map { entry ->
                    val b64 = entry.removePrefix(PREFIX)
                    val bytes = b64.decodeBase64()
                    require(bytes != null && bytes.size == SHA256_BYTES) { "Not a base64 SHA-256 pin: $entry" }
                    PREFIX + b64
                }.distinct()
            require(pins.size >= 2) { "Need a primary and a backup pin (got ${pins.size}); see SECURITY.md" }
            return CertificatePins(host, pins)
        }
    }
}
