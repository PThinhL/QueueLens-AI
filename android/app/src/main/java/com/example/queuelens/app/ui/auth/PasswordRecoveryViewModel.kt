package com.example.queuelens.app.ui.auth

import android.app.Application
import android.os.SystemClock
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.viewModelScope
import com.example.queuelens.app.data.remote.RetrofitClient
import com.example.queuelens.app.data.repository.AuthRepository
import com.example.queuelens.app.utils.SessionManager
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class PasswordRecoveryViewModel(application: Application) : AndroidViewModel(application) {
    private val repository = AuthRepository(
        RetrofitClient.getApiService(application),
        SessionManager(application)
    )

    enum class Action { REQUEST, RESET }
    data class Outcome(val action: Action, val email: String, val error: Int?)

    private val _loading = MutableLiveData(false)
    val loading: LiveData<Boolean> = _loading
    private val _outcome = MutableLiveData<Outcome?>()
    val outcome: LiveData<Outcome?> = _outcome
    private val _resendSeconds = MutableLiveData(0)
    val resendSeconds: LiveData<Int> = _resendSeconds

    var resendDeadline = 0L
        private set
    private var countdown: Job? = null

    fun requestCode(email: String) = submit(Action.REQUEST, email) {
        repository.requestPasswordReset(email).also {
            if (it == null) setResendDeadline(SystemClock.elapsedRealtime() + 60_000)
        }
    }

    fun resetPassword(email: String, otp: String, password: String) =
        submit(Action.RESET, email) { repository.resetPassword(email, otp, password) }

    fun setResendDeadline(deadline: Long) {
        if (deadline <= resendDeadline) return
        resendDeadline = deadline
        countdown?.cancel()
        countdown = viewModelScope.launch {
            while (true) {
                val remaining = (resendDeadline - SystemClock.elapsedRealtime()).coerceAtLeast(0)
                _resendSeconds.value = ((remaining + 999) / 1000).toInt()
                if (remaining == 0L) break
                delay(remaining % 1000L + 1L)
            }
        }
    }

    fun consumeOutcome() {
        _outcome.value = null
    }

    private fun submit(action: Action, email: String, request: suspend () -> Int?) {
        if (_loading.value == true) return
        _loading.value = true
        viewModelScope.launch {
            val error = request()
            _loading.value = false
            _outcome.value = Outcome(action, email, error)
        }
    }
}

internal const val RECOVERY_RESEND_DEADLINE = "recovery_resend_deadline"
