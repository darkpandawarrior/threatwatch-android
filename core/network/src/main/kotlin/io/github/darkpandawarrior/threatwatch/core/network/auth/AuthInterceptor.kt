package io.github.darkpandawarrior.threatwatch.core.network.auth

import okhttp3.Interceptor
import okhttp3.Response
import javax.inject.Inject

/** Adds `Authorization: Bearer <token>` when the session holds a token. */
class AuthInterceptor @Inject constructor(private val session: SessionManager) : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val token = session.currentToken() ?: return chain.proceed(chain.request())
        return chain.proceed(chain.request().withBearer(token))
    }
}

internal fun okhttp3.Request.withBearer(token: String): okhttp3.Request =
    newBuilder().header("Authorization", "Bearer $token").build()
