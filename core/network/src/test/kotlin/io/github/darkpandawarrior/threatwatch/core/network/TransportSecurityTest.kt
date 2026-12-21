package io.github.darkpandawarrior.threatwatch.core.network

import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.CertificatePinner
import okhttp3.ConnectionSpec
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.tls.HandshakeCertificates
import okhttp3.tls.HeldCertificate
import org.junit.After
import org.junit.Before
import org.junit.Test
import java.io.IOException
import java.net.InetAddress
import javax.net.ssl.SSLPeerUnverifiedException
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Pin parsing, and the pinner / TLS policy exercised against a real TLS handshake (no mocks). */
class TransportSecurityTest {
    private val server = MockWebServer()
    private val serverCert = HeldCertificate.Builder().commonName("localhost").addSubjectAlternativeName("localhost").build()
    private val serverCerts = HandshakeCertificates.Builder().heldCertificate(serverCert).build()
    private val clientCerts = HandshakeCertificates.Builder().addTrustedCertificate(serverCert.certificate).build()

    private val goodPin = CertificatePinner.pin(serverCert.certificate)
    // A well-formed SHA-256 pin that matches nothing (32 zero bytes).
    private val otherPin = "sha256/" + "A".repeat(43) + "="

    @Before
    fun setUp() {
        server.useHttps(serverCerts.sslSocketFactory())
        server.enqueue(MockResponse.Builder().body("ok").build())
        server.start()
    }

    @After
    fun tearDown() = server.close()

    private fun client(pins: CertificatePins, cleartext: Boolean = false): OkHttpClient =
        NetworkFactory.hardenedBuilder(pins, cleartext)
            .sslSocketFactory(clientCerts.sslSocketFactory(), clientCerts.trustManager)
            // Pin the lookup to the one address the server listens on, so a pin failure is not masked by a
            // connect error on a second (IPv6) address.
            .dns { listOf(InetAddress.getByName(server.hostName)) }
            .build()

    private fun get(client: OkHttpClient) = client.newCall(Request.Builder().url(server.url("/")).build()).execute().use { it.body.string() }

    @Test
    fun `matching pin connects`() {
        assertEquals("ok", get(client(CertificatePins.parse("localhost", "$goodPin,$otherPin"))))
    }

    @Test
    fun `a pin set that does not include the served key is refused`() {
        val wrong = CertificatePins.parse("localhost", "$otherPin,sha256/" + "B".repeat(43) + "=")
        assertFailsWith<SSLPeerUnverifiedException> { get(client(wrong)) }
    }

    @Test
    fun `no pins means no pinner`() {
        assertNull(CertificatePins.NONE.toPinner())
        assertEquals("ok", get(client(CertificatePins.NONE)))
    }

    @Test
    fun `client offers TLS 1_2 and 1_3 only, with no cleartext spec`() {
        val builder = NetworkFactory.hardenedBuilder()
        val specs = builder.build().connectionSpecs
        assertEquals(listOf(ConnectionSpec.MODERN_TLS), specs)
        assertEquals(listOf("TLSv1.3", "TLSv1.2"), ConnectionSpec.MODERN_TLS.tlsVersions!!.map { it.javaName })
    }

    @Test
    fun `plain http is refused unless explicitly allowed`() {
        val plain = MockWebServer()
        plain.enqueue(MockResponse.Builder().body("plain").build())
        plain.start()
        try {
            val request = Request.Builder().url(plain.url("/")).build()
            assertFailsWith<IOException> { NetworkFactory.hardenedBuilder().build().newCall(request).execute() }
            assertEquals("plain", NetworkFactory.hardenedBuilder(allowCleartext = true).build().newCall(request).execute().use { it.body.string() })
        } finally {
            plain.close()
        }
    }

    @Test
    fun `pins parse with or without the prefix and reject weak input`() {
        val bare = "A".repeat(43) + "="
        val other = "B".repeat(43) + "="
        val parsed = CertificatePins.parse("h.example", " $bare , sha256/$other ,$bare")
        assertEquals(listOf("sha256/$bare", "sha256/$other"), parsed.pins)
        assertTrue(parsed.isEnabled)
        assertFalse(CertificatePins.parse("h.example", "  ").isEnabled)
        assertFalse(CertificatePins.parse("h.example", null).isEnabled)
        assertFailsWith<IllegalArgumentException> { CertificatePins.parse("h.example", bare) } // no backup pin
        assertFailsWith<IllegalArgumentException> { CertificatePins.parse("h.example", "$bare,$bare") } // duplicates are one pin
        assertFailsWith<IllegalArgumentException> { CertificatePins.parse("h.example", "$bare,not-base64!") }
        assertFailsWith<IllegalArgumentException> { CertificatePins.parse("h.example", "$bare,AAAA") } // wrong length
        assertFailsWith<IllegalArgumentException> { CertificatePins.parse("", "$bare,$other") }
    }
}
