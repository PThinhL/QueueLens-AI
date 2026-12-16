package com.example.queuelens.app.ui.auth

import android.app.Application
import android.util.Patterns
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.viewModelScope
import com.example.queuelens.app.R
import com.example.queuelens.app.data.model.response.AuthData
import com.example.queuelens.app.data.remote.RetrofitClient
import com.example.queuelens.app.data.repository.AuthRepository
import com.example.queuelens.app.data.repository.SocialSignInError
import com.example.queuelens.app.data.repository.SocialSignInProvider
import com.example.queuelens.app.data.repository.logFacebookAuth
import com.example.queuelens.app.utils.SessionManager
import com.google.firebase.auth.AuthCredential
import com.google.firebase.auth.FacebookAuthProvider
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.auth.FirebaseAuthUserCollisionException
import com.google.firebase.auth.GoogleAuthProvider
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

class AuthViewModel(application: Application) : AndroidViewModel(application) {

    private val authRepository = AuthRepository(
        apiService = RetrofitClient.getApiService(application),
        sessionManager = SessionManager(application)
    )

    private val _isLoading = MutableLiveData(false)
    val isLoading: LiveData<Boolean> = _isLoading

    private val _authResult = MutableLiveData<Result<AuthData>>()
    val authResult: LiveData<Result<AuthData>> = _authResult

    fun isUserLoggedIn(): Boolean = authRepository.isLoggedIn()

    fun signInWithGoogle(googleIdToken: String) {
        signInWithSocialCredential(SocialSignInProvider.GOOGLE) {
            GoogleAuthProvider.getCredential(googleIdToken, null)
        }
    }

    fun signInWithFacebook(accessToken: String) {
        signInWithSocialCredential(SocialSignInProvider.FACEBOOK) {
            FacebookAuthProvider.getCredential(accessToken)
        }
    }

    private fun signInWithSocialCredential(
        provider: SocialSignInProvider,
        createCredential: () -> AuthCredential
    ) {
        if (_isLoading.value == true) return
        _isLoading.value = true
        viewModelScope.launch {
            val result = try {
                val firebaseAuth = FirebaseAuth.getInstance()
                val firebaseIdToken = try {
                    val credential = createCredential()
                    logFacebookAuth(provider) { "Firebase signInWithCredential attempted" }
                    val user = firebaseAuth.signInWithCredential(credential).await().user
                    logFacebookAuth(provider) {
                        if (user != null) "Firebase sign-in success" else "Firebase sign-in returned no user"
                    }
                    user?.getIdToken(false)?.await()?.token
                } finally {
                    // Firebase authenticates the exchange. QueueLens owns the app session.
                    firebaseAuth.signOut()
                }
                if (firebaseIdToken.isNullOrBlank()) {
                    logFacebookAuth(provider) { "Firebase ID token unavailable" }
                    Result.failure(SocialSignInError(provider.invalidMessage))
                } else {
                    authRepository.exchangeFirebaseIdToken(firebaseIdToken, provider)
                }
            } catch (error: CancellationException) {
                throw error
            } catch (error: FirebaseAuthUserCollisionException) {
                logFacebookAuth(provider) { "Firebase type=${error.javaClass.simpleName} code=${error.errorCode}" }
                val message = if (provider == SocialSignInProvider.FACEBOOK) {
                    R.string.google_sign_in_email_conflict
                } else {
                    provider.failedMessage
                }
                Result.failure(SocialSignInError(message))
            } catch (error: FirebaseAuthException) {
                logFacebookAuth(provider) { "Firebase type=${error.javaClass.simpleName} code=${error.errorCode}" }
                Result.failure(SocialSignInError(provider.failedMessage))
            } catch (error: Exception) {
                logFacebookAuth(provider) { "Social sign-in failed type=${error.javaClass.simpleName}" }
                Result.failure(SocialSignInError(provider.failedMessage))
            } finally {
                _isLoading.value = false
            }
            _authResult.value = result
        }
    }

    fun login(email: String, password: String) {
        val trimmedEmail = email.trim()
        if (trimmedEmail.isEmpty() || !Patterns.EMAIL_ADDRESS.matcher(trimmedEmail).matches()) {
            _authResult.value = Result.failure(IllegalArgumentException("Vui lòng nhập địa chỉ email hợp lệ"))
            return
        }
        if (password.length < 6) {
            _authResult.value = Result.failure(IllegalArgumentException("Mật khẩu phải có ít nhất 6 ký tự"))
            return
        }

        _isLoading.value = true
        viewModelScope.launch {
            val result = authRepository.login(trimmedEmail, password)
            _isLoading.value = false
            _authResult.value = result
        }
    }

    fun register(fullName: String, email: String, password: String, confirmPassword: String) {
        val trimmedName = fullName.trim()
        val trimmedEmail = email.trim()

        if (trimmedName.length < 2) {
            _authResult.value = Result.failure(IllegalArgumentException("Vui lòng nhập họ và tên (tối thiểu 2 ký tự)"))
            return
        }
        if (trimmedEmail.isEmpty() || !Patterns.EMAIL_ADDRESS.matcher(trimmedEmail).matches()) {
            _authResult.value = Result.failure(IllegalArgumentException("Vui lòng nhập địa chỉ email hợp lệ"))
            return
        }
        if (password.length < 6) {
            _authResult.value = Result.failure(IllegalArgumentException("Mật khẩu phải có ít nhất 6 ký tự"))
            return
        }
        if (password != confirmPassword) {
            _authResult.value = Result.failure(IllegalArgumentException("Mật khẩu xác nhận không khớp"))
            return
        }

        _isLoading.value = true
        viewModelScope.launch {
            val result = authRepository.register(trimmedEmail, password, trimmedName)
            _isLoading.value = false
            _authResult.value = result
        }
    }
}
