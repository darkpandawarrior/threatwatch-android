package io.github.darkpandawarrior.threatwatch.core.network

import io.github.darkpandawarrior.threatwatch.core.network.auth.AuthInterceptor
import io.github.darkpandawarrior.threatwatch.core.network.auth.TokenAuthenticator
import kotlinx.serialization.json.Json
import okhttp3.ConnectionSpec
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import java.util.concurrent.TimeUnit

/**
 * The one place the HTTP stack is assembled, shared by the Hilt module and by tests so they exercise the
 * same wiring. Interceptor order matters: rewrite the URL first, then add the token, then log (so the
 * log shows the real URL), then record the finished request in the [RequestLog].
 *
 * The console log stops at headers, with `Authorization` redacted: bodies carry the push token, which must not
 * reach logcat in any build. The debug console shows bodies with secrets blanked.
 */
object NetworkFactory {
    fun okHttpClient(
        baseUrlInterceptor: BaseUrlInterceptor,
        authInterceptor: AuthInterceptor,
        authenticator: TokenAuthenticator,
        logToConsole: Boolean,
        pins: CertificatePins = CertificatePins.NONE,
        allowCleartext: Boolean = true,
        requestLog: RequestLog? = null,
        logger: HttpLoggingInterceptor.Logger = HttpLoggingInterceptor.Logger.DEFAULT,
    ): OkHttpClient =
        hardenedBuilder(pins, allowCleartext)
            .addInterceptor(baseUrlInterceptor)
            .addInterceptor(authInterceptor)
            .authenticator(authenticator)
            .apply {
                if (logToConsole) {
                    addInterceptor(
                        HttpLoggingInterceptor(logger).apply {
                            redactHeader("Authorization")
                            level = HttpLoggingInterceptor.Level.HEADERS
                        },
                    )
                }
                // Last, so it records the request as it really leaves (rewritten URL, bearer attached).
                requestLog?.let { addInterceptor(RequestLogInterceptor(it)) }
            }
            .build()

    /**
     * The transport settings, apart from interceptors, so tests can exercise exactly what ships.
     *
     * - TLS: only [ConnectionSpec.MODERN_TLS], which allows TLS 1.3 and 1.2 and no 1.0/1.1. For 1.2 OkHttp's
     *   list still includes some CBC and non forward secret suites.
     * - [allowCleartext] adds the plain-HTTP spec. Production (`NetworkModule`) passes what the platform's
     *   network security config says about loopback, so only the fake flavor, which serves over
     *   127.0.0.1, ever gets it. It defaults to `false` here; [okHttpClient] defaults it to `true` to keep
     *   in-process test harnesses short.
     * - [pins] adds a [okhttp3.CertificatePinner]; it is checked against the REAL host after
     *   [BaseUrlInterceptor] rewrote the URL, because pinning happens per connection.
     */
    fun hardenedBuilder(
        pins: CertificatePins = CertificatePins.NONE,
        allowCleartext: Boolean = false,
    ): OkHttpClient.Builder =
        OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(10, TimeUnit.SECONDS)
            .connectionSpecs(
                if (allowCleartext) listOf(ConnectionSpec.MODERN_TLS, ConnectionSpec.CLEARTEXT) else listOf(ConnectionSpec.MODERN_TLS),
            )
            .apply { pins.toPinner()?.let { certificatePinner(it) } }

    fun retrofit(client: OkHttpClient, json: Json = ThreatWatchJson): Retrofit =
        Retrofit.Builder()
            .baseUrl(PLACEHOLDER_BASE_URL)
            .client(client)
            .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
            .build()

    fun api(client: OkHttpClient, json: Json = ThreatWatchJson): ThreatWatchApi =
        retrofit(client, json).create(ThreatWatchApi::class.java)
}
