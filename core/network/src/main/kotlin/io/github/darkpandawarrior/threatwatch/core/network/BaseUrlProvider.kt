package io.github.darkpandawarrior.threatwatch.core.network

import io.github.darkpandawarrior.threatwatch.core.network.auth.AccessToken
import io.github.darkpandawarrior.threatwatch.core.network.auth.TokenSource
import kotlinx.coroutines.runBlocking
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.Interceptor
import okhttp3.Response
import javax.inject.Inject

/**
 * Where requests go. A suspend function because the fake backend's port is only known after its
 * server has started, and starting it must not happen on the main thread. The URL ends in `/api/v1/`.
 */
interface BaseUrlProvider {
    suspend fun baseUrl(): HttpUrl
}

/**
 * Why a rewriting interceptor instead of building Retrofit lazily: `ThreatWatchApi` is then an ordinary
 * singleton that every repository injects directly, with no async accessor to thread through the app.
 * Retrofit is built once against a placeholder host; this interceptor swaps in the real base URL per
 * request. `runBlocking` is safe because interceptors run on OkHttp's worker threads, never on main,
 * and after the first call [BaseUrlProvider.baseUrl] returns immediately.
 */
class BaseUrlInterceptor @Inject constructor(private val provider: BaseUrlProvider) : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        val base = runBlocking { provider.baseUrl() }
        // Placeholder URLs look like http://api.invalid/cyber-news?...; keep path (after the base's own
        // path) and query, replace scheme, host and port.
        val rewritten =
            base.newBuilder()
                .addEncodedPathSegments(request.url.encodedPath.removePrefix("/"))
                .encodedQuery(request.url.encodedQuery)
                .build()
        return chain.proceed(request.newBuilder().url(rewritten).build())
    }
}

/** Host used when building Retrofit; never contacted, always rewritten by [BaseUrlInterceptor]. */
internal const val PLACEHOLDER_BASE_URL = "http://api.invalid/"

/** The live API: a fixed URL, injected from the build (`-Pthreatwatch.liveBaseUrl`, see `:app`). */
class LiveBaseUrlProvider(url: String) : BaseUrlProvider {
    private val base: HttpUrl = url.toHttpUrl()

    override suspend fun baseUrl(): HttpUrl = base
}

/**
 * Dev token source for the live flavor: the token is supplied at build time (`-Pthreatwatch.liveToken`)
 * and "refreshing" re-reads it. This is the seam where a real identity-provider exchange (refresh token
 * grant, then access token) goes; nothing else in the app changes when it does.
 */
class LiveTokenSource(private val devToken: String?) : TokenSource {
    override suspend fun refresh(): AccessToken {
        val value = devToken?.takeIf { it.isNotBlank() } ?: error("No live token: pass -Pthreatwatch.liveToken=<token>")
        return AccessToken(value)
    }
}
