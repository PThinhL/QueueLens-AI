package com.example.queuelens.app.data.remote

import android.content.Context
import com.example.queuelens.app.utils.Constants
import com.example.queuelens.app.utils.SessionManager
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import java.util.concurrent.TimeUnit

object RetrofitClient {

    @Volatile
    private var apiServiceInstance: ApiService? = null

    fun getApiService(context: Context): ApiService {
        return apiServiceInstance ?: synchronized(this) {
            apiServiceInstance ?: buildRetrofit(context.applicationContext)
                .create(ApiService::class.java)
                .also { apiServiceInstance = it }
        }
    }

    private fun buildRetrofit(appContext: Context): Retrofit {
        val sessionManager = SessionManager(appContext)

        val loggingInterceptor = HttpLoggingInterceptor().apply {
            level = HttpLoggingInterceptor.Level.BASIC
        }

        val okHttpClient = OkHttpClient.Builder()
            .followSslRedirects(false)
            .addInterceptor(AuthInterceptor(sessionManager))
            .addInterceptor { chain ->
                // BASIC includes the query string. Keep nearby GPS coordinates out of logs.
                if (chain.request().url.encodedPath.endsWith("/locations/nearby")) {
                    chain.proceed(chain.request())
                } else loggingInterceptor.intercept(chain)
            }
            .addNetworkInterceptor { chain ->
                val request = chain.request()
                // Keep the exchange on its configured origin, including when a proxy redirects.
                val response = chain.proceed(request)
                if (request.url.encodedPath.endsWith("/auth/social/exchange") && response.isRedirect) {
                    response.newBuilder().removeHeader("Location").build()
                } else {
                    response
                }
            }
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .writeTimeout(15, TimeUnit.SECONDS)
            .build()

        return Retrofit.Builder()
            .baseUrl(Constants.BASE_URL)
            .client(okHttpClient)
            .addConverterFactory(GsonConverterFactory.create())
            .build()
    }
}
