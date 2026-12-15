package com.example.queuelens.app.data.remote

import com.example.queuelens.app.utils.SessionManager
import okhttp3.Interceptor
import okhttp3.Response
import java.io.IOException

//Tự động gắn header "Authorization: Bearer <token>" vào mọi HTTP request nếu người dùng đã đăng nhập.
class AuthInterceptor(private val sessionManager: SessionManager) : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val original = chain.request()
        val path = original.url.encodedPath

        if (path.endsWith("/auth/social/exchange")) {
            if (!original.url.isHttps) throw IOException("HTTPS is required for social sign-in")
            return chain.proceed(original)
        }

        if (path.endsWith("/auth/login") || path.endsWith("/auth/register") ||
            path.endsWith("/auth/forgot-password") || path.endsWith("/auth/reset-password")
        ) {
            return chain.proceed(original)
        }

        val token = sessionManager.getToken()
        val requestBuilder = original.newBuilder()
            .header("Accept", "application/json")

        if (!token.isNullOrBlank()) {
            requestBuilder.header("Authorization", "Bearer $token")
        }

        return chain.proceed(requestBuilder.build())
    }
}
