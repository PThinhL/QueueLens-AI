package com.example.queuelens.app.ui.profile

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.viewModelScope
import com.example.queuelens.app.data.model.response.UserProfileData
import com.example.queuelens.app.data.remote.RetrofitClient
import com.example.queuelens.app.data.repository.AuthRepository
import com.example.queuelens.app.utils.SessionManager
import kotlinx.coroutines.launch

class ProfileViewModel(application: Application) : AndroidViewModel(application) {

    private val authRepository = AuthRepository(
        apiService = RetrofitClient.getApiService(application),
        sessionManager = SessionManager(application)
    )

    private val _isLoading = MutableLiveData(false)
    val isLoading: LiveData<Boolean> = _isLoading

    private val _profileData = MutableLiveData<UserProfileData?>()
    val profileData: LiveData<UserProfileData?> = _profileData

    private val _errorMessage = MutableLiveData<String?>()
    val errorMessage: LiveData<String?> = _errorMessage

    fun getCachedFullName(): String =
        authRepository.getCachedUserName()?.takeIf { it.isNotBlank() } ?: "Người dùng QueueLens"

    fun getCachedEmail(): String =
        authRepository.getCachedUserEmail().orEmpty()

    fun loadProfile() {
        if (_isLoading.value == true) return
        _isLoading.value = true

        viewModelScope.launch {
            val result = authRepository.getProfile()
            _isLoading.value = false

            result.onSuccess { data ->
                _profileData.value = data
            }.onFailure { error ->
                _errorMessage.value = error.message ?: "Không thể tải thông tin tài khoản"
            }
        }
    }

    fun logout() {
        authRepository.logout()
    }

    fun clearError() {
        _errorMessage.value = null
    }
}