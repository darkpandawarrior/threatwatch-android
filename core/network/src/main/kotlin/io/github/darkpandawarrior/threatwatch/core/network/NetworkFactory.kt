package io.github.darkpandawarrior.threatwatch.core.network

import io.github.darkpandawarrior.threatwatch.core.network.auth.AuthInterceptor
import io.github.darkpandawarrior.threatwatch.core.network.auth.TokenAuthenticator
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import java.util.concurrent.TimeUnit

/**
 * The one place the HTTP stack is assembled, shared by the Hilt module and by tests so they exercise the
 * same wiring. Interceptor order matters: rewrite the URL first, then add the token, then log (so the
 * log shows the real URL; `Authorization` is redacted).
 */
object NetworkFactory {
    fun okHttpClient(
        baseUrlInterceptor: BaseUrlInterceptor,
        authInterceptor: AuthInterceptor,
        authenticator: TokenAuthenticator,
        logBodies: Boolean,
    ): OkHttpClient =
        OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(10, TimeUnit.SECONDS)
            .addInterceptor(baseUrlInterceptor)
            .addInterceptor(authInterceptor)
            .authenticator(authenticator)
            .apply {
                if (logBodies) {
                    addInterceptor(
                        HttpLoggingInterceptor().apply {
                            redactHeader("Authorization")
                            level = HttpLoggingInterceptor.Level.BODY
                        },
                    )
                }
            }
            .build()

    fun retrofit(client: OkHttpClient, json: Json = ThreatWatchJson): Retrofit =
        Retrofit.Builder()
            .baseUrl(PLACEHOLDER_BASE_URL)
            .client(client)
            .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
            .build()

    fun api(client: OkHttpClient, json: Json = ThreatWatchJson): ThreatWatchApi =
        retrofit(client, json).create(ThreatWatchApi::class.java)
}
