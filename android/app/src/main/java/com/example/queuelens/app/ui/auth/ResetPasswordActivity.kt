package com.example.queuelens.app.ui.auth

import android.content.Intent
import android.os.Bundle
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import com.example.queuelens.app.ui.setFormContent
import androidx.core.view.isVisible
import com.example.queuelens.app.R
import com.example.queuelens.app.databinding.ActivityResetPasswordBinding
import com.google.android.material.snackbar.Snackbar

class ResetPasswordActivity : AppCompatActivity() {
    private lateinit var binding: ActivityResetPasswordBinding
    private val viewModel: PasswordRecoveryViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val email = intent.getStringExtra(RECOVERY_EMAIL)
        if (email.isNullOrBlank()) {
            finish()
            return
        }

        binding = ActivityResetPasswordBinding.inflate(layoutInflater)
        setFormContent(binding.root)
        binding.tvInstructions.text = getString(R.string.recovery_check_email, email)
        viewModel.setResendDeadline(
            savedInstanceState?.getLong(RECOVERY_RESEND_DEADLINE)
                ?: intent.getLongExtra(RECOVERY_RESEND_DEADLINE, 0)
        )

        binding.btnBack.setOnClickListener { finish() }
        binding.btnResend.setOnClickListener { viewModel.requestCode(email) }
        binding.btnReset.setOnClickListener { submit(email) }
        viewModel.loading.observe(this) { loading ->
            binding.progressBar.isVisible = loading
            binding.btnReset.isEnabled = !loading
            binding.etOtp.isEnabled = !loading
            binding.etPassword.isEnabled = !loading
            binding.etConfirmPassword.isEnabled = !loading
            updateResend()
        }
        viewModel.resendSeconds.observe(this) { updateResend() }
        viewModel.outcome.observe(this) { outcome ->
            if (outcome == null) return@observe
            viewModel.consumeOutcome()
            val error = outcome.error
            if (error != null) {
                if (error == R.string.recovery_invalid_code) {
                    binding.otpInput.error = getString(error)
                    binding.etOtp.requestFocus()
                } else {
                    Snackbar.make(binding.root, error, Snackbar.LENGTH_LONG).show()
                }
            } else if (outcome.action == PasswordRecoveryViewModel.Action.REQUEST) {
                binding.otpInput.error = null
                binding.etOtp.text?.clear()
                Snackbar.make(binding.root, R.string.recovery_code_requested, Snackbar.LENGTH_LONG).show()
            } else {
                startActivity(Intent(this, LoginActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
                    putExtra(RECOVERY_EMAIL, email)
                })
                finish()
            }
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putLong(RECOVERY_RESEND_DEADLINE, viewModel.resendDeadline)
        super.onSaveInstanceState(outState)
    }

    private fun updateResend() {
        val seconds = viewModel.resendSeconds.value ?: 0
        binding.btnResend.isEnabled = seconds == 0 && viewModel.loading.value != true
        binding.btnResend.text = if (seconds == 0) {
            getString(R.string.recovery_resend)
        } else {
            getString(R.string.recovery_resend_countdown, seconds)
        }
    }

    private fun submit(email: String) {
        val otp = binding.etOtp.text?.toString().orEmpty()
        val password = binding.etPassword.text?.toString().orEmpty()
        val confirmation = binding.etConfirmPassword.text?.toString().orEmpty()

        binding.otpInput.error = null
        binding.passwordInput.error = null
        binding.confirmPasswordInput.error = null

        when {
            otp.length != 6 || otp.any { it !in '0'..'9' } -> {
                binding.otpInput.error = getString(R.string.recovery_otp_format)
                binding.etOtp.requestFocus()
            }
            password.length < 6 || password.toByteArray(Charsets.UTF_8).size > 72 -> {
                binding.passwordInput.error = getString(R.string.recovery_password_length)
                binding.etPassword.requestFocus()
            }
            confirmation != password -> {
                binding.confirmPasswordInput.error = getString(R.string.recovery_password_mismatch)
                binding.etConfirmPassword.requestFocus()
            }
            else -> viewModel.resetPassword(email, otp, password)
        }
    }
}
