package com.example.queuelens.app.data.repository

import android.util.Log
import com.example.queuelens.app.BuildConfig
import com.example.queuelens.app.R
import com.example.queuelens.app.data.model.request.ForgotPasswordRequest
import com.example.queuelens.app.data.model.request.LoginRequest
import com.example.queuelens.app.data.model.request.RegisterRequest
import com.example.queuelens.app.data.model.request.ResetPasswordRequest
import com.example.queuelens.app.data.model.request.SocialExchangeRequest
import com.example.queuelens.app.data.model.response.ApiResponse
import com.example.queuelens.app.data.model.response.AuthData
import com.example.queuelens.app.data.model.response.UserProfileData
import com.example.queuelens.app.data.remote.ApiService
import com.example.queuelens.app.utils.SessionManager
import kotlinx.coroutines.CancellationException
import org.json.JSONObject
import retrofit2.Response
import java.io.IOException

class AuthRepository(
    private val apiService: ApiService,
    private val sessionManager: SessionManager
) {

    suspend fun login(email: String, password: String): Result<AuthData> {
        return safeApiCall {
            apiService.login(LoginRequest(email.trim(), password))
        }.onSuccess(::saveSession)
    }

    internal suspend fun exchangeFirebaseIdToken(idToken: String, provider: SocialSignInProvider): Result<AuthData> {
        return try {
            logFacebookAuth(provider) { "Social exchange attempted" }
            val response = apiService.exchangeFirebaseIdToken(SocialExchangeRequest(idToken))
            logFacebookAuth(provider) {
                // Only report known server codes. Never print arbitrary response fields.
                val code = response.body()?.code ?: runCatching {
                    val source = response.errorBody()?.source()?.peek() ?: return@runCatching null
                    if (source.request(8193)) return@runCatching null
                    JSONObject(source.readUtf8()).optString("code")
                }.getOrNull()
                val safeCode = when (code) {
                    "SOCIAL_AUTH_UNAVAILABLE", "INVALID_SOCIAL_TOKEN", "SOCIAL_EMAIL_REQUIRED",
                    "SOCIAL_EMAIL_CONFLICT", "HTTPS_REQUIRED", "SOCIAL_RATE_LIMIT",
                    "VALIDATION_ERROR", "INVALID_JSON", "DUPLICATE_ENTRY", "ROUTE_NOT_FOUND",
                    "INTERNAL_SERVER_ERROR" -> code
                    else -> "unavailable"
                }
                "Social exchange HTTP=${response.code()} code=$safeCode"
            }
            response.errorBody()?.close()
            val data = response.body()?.takeIf { it.success }?.data
            val error = when (response.code()) {
                401 -> provider.invalidMessage
                403, 426 -> provider.httpsMessage
                409 -> R.string.google_sign_in_email_conflict
                422 -> if (provider == SocialSignInProvider.FACEBOOK) {
                    R.string.facebook_sign_in_email_required
                } else {
                    provider.failedMessage
                }
                429 -> R.string.google_sign_in_rate_limited
                else -> provider.failedMessage
            }
            if (!response.isSuccessful || data?.token?.matches(jwtFormat) != true || data.user.id <= 0) {
                logFacebookAuth(provider) { "Exchange response rejected" }
                Result.failure(SocialSignInError(error))
            } else {
                saveSession(data)
                logFacebookAuth(provider) { "Exchange session saved" }
                Result.success(data)
            }
        } catch (error: CancellationException) {
            throw error
        } catch (error: IOException) {
            logFacebookAuth(provider) { "Exchange failed type=${error.javaClass.simpleName}" }
            Result.failure(SocialSignInError(R.string.google_sign_in_connection_failed))
        } catch (error: Exception) {
            logFacebookAuth(provider) { "Exchange failed type=${error.javaClass.simpleName}" }
            Result.failure(SocialSignInError(provider.failedMessage))
        }
    }

    private fun saveSession(authData: AuthData) {
        sessionManager.saveAuthSession(
            token = authData.token,
            userId = authData.user.id,
            email = authData.user.email,
            fullName = authData.user.fullName
        )
    }

    private companion object {
        val jwtFormat = Regex("[A-Za-z0-9_-]+\\.[A-Za-z0-9_-]+\\.[A-Za-z0-9_-]+")
    }

    suspend fun register(
        email: String,
        password: String,
        fullName: String
    ): Result<AuthData> {
        return safeApiCall {
            apiService.register(
                RegisterRequest(
                    email = email.trim(),
                    password = password,
                    fullName = fullName.trim()
                )
            )
        }
    }


    suspend fun getProfile(): Result<UserProfileData> {
        return safeApiCall {
            apiService.getMe()
        }
    }

    suspend fun requestPasswordReset(email: String): Int? = recoveryError {
        apiService.forgotPassword(ForgotPasswordRequest(email))
    }

    suspend fun resetPassword(email: String, otp: String, password: String): Int? = recoveryError {
        apiService.resetPassword(ResetPasswordRequest(email, otp, password))
    }.also { error ->
        if (error == null) sessionManager.clearSession()
    }

    private suspend fun recoveryError(request: suspend () -> Response<ApiResponse<Unit>>): Int? {
        return try {
            val response = request()
            val errorBody = response.errorBody()?.use { it.string() }
            val code = errorBody?.let {
                runCatching { JSONObject(it).optString("code") }.getOrNull()
            }
            when {
                response.isSuccessful && response.body()?.success == true -> null
                response.code() == 429 -> R.string.recovery_rate_limited
                code == "INVALID_RESET_CODE" -> R.string.recovery_invalid_code
                code == "VALIDATION_ERROR" -> R.string.recovery_invalid_input
                else -> R.string.recovery_unavailable
            }
        } catch (error: CancellationException) {
            throw error
        } catch (_: IOException) {
            R.string.recovery_network_error
        } catch (_: Exception) {
            R.string.recovery_unavailable
        }
    }

    fun isLoggedIn(): Boolean = sessionManager.isLoggedIn()

    fun getCachedUserName(): String? = sessionManager.getUserFullName()

    fun getCachedUserEmail(): String? = sessionManager.getUserEmail()

    fun logout() {
        sessionManager.clearSession()
    }
}

internal inline fun logFacebookAuth(
    provider: SocialSignInProvider = SocialSignInProvider.FACEBOOK,
    message: () -> String
) {
    if (BuildConfig.DEBUG && provider == SocialSignInProvider.FACEBOOK) {
        Log.d("QueueLensAuth", message())
    }
}

internal enum class SocialSignInProvider(
    val invalidMessage: Int,
    val httpsMessage: Int,
    val failedMessage: Int
) {
    GOOGLE(R.string.google_sign_in_invalid, R.string.google_sign_in_https_required, R.string.google_sign_in_failed),
    FACEBOOK(
        R.string.facebook_sign_in_invalid,
        R.string.facebook_sign_in_https_required,
        R.string.facebook_sign_in_failed
    )
}

internal class SocialSignInError(val messageRes: Int) : Exception()

internal suspend fun <T> safeApiCall(
    apiCall: suspend () -> Response<ApiResponse<T>>
): Result<T> {
    return try {
        val response = apiCall()
        if (response.isSuccessful) {
            val body = response.body()
            if (body != null && body.success && body.data != null) {
                Result.success(body.data)
            } else {
                Result.failure(
                    Exception(body?.message ?: "Phản hồi thành công nhưng dữ liệu trống")
                )
            }
        } else {
            val rawError = response.errorBody()?.string().orEmpty()
            val serverMessage = runCatching {
                JSONObject(rawError).optString("message")
            }.getOrNull().takeUnless { it.isNullOrBlank() }

            val fallbackMsg = if (response.code() == 401) {
                "Phiên đăng nhập hết hạn hoặc thiếu token. Vui lòng đăng nhập lại."
            } else {
                "Lỗi máy chủ (${response.code()})"
            }
            Result.failure(Exception(serverMessage ?: fallbackMsg))
        }
    } catch (e: IOException) {
        Log.e("QueueLensApi", "Lỗi kết nối mạng")
        Result.failure(
            Exception("Không thể kết nối tới Server. Hãy kiểm tra adb reverse hoặc mạng (${e.localizedMessage ?: "Lỗi mạng"})")
        )
    } catch (e: Exception) {
        Log.e("QueueLensApi", "Lỗi xử lý phản hồi API")
        Result.failure(
            Exception("Lỗi xử lý dữ liệu: ${e.javaClass.simpleName} - ${e.message}")
        )
    }
}
