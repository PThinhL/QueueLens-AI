package com.example.queuelens.app.ui.auth

import android.content.Intent
import android.os.Bundle
import android.util.Patterns
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import com.example.queuelens.app.ui.setFormContent
import androidx.core.view.isVisible
import com.example.queuelens.app.R
import com.example.queuelens.app.databinding.ActivityForgotPasswordBinding
import com.google.android.material.snackbar.Snackbar

class ForgotPasswordActivity : AppCompatActivity() {
    private val viewModel: PasswordRecoveryViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val binding = ActivityForgotPasswordBinding.inflate(layoutInflater)
        setFormContent(binding.root)

        if (savedInstanceState == null) {
            binding.etEmail.setText(intent.getStringExtra(RECOVERY_EMAIL))
        }
        binding.btnBack.setOnClickListener { finish() }
        binding.btnSendCode.setOnClickListener {
            val email = binding.etEmail.text?.toString().orEmpty().trim()
            if (email.length > 150 || !Patterns.EMAIL_ADDRESS.matcher(email).matches()) {
                binding.emailInput.error = getString(R.string.recovery_invalid_email)
                binding.etEmail.requestFocus()
            } else {
                binding.emailInput.error = null
                viewModel.requestCode(email)
            }
        }

        viewModel.loading.observe(this) { loading ->
            binding.progressBar.isVisible = loading
            binding.btnSendCode.isEnabled = !loading
            binding.etEmail.isEnabled = !loading
        }
        viewModel.outcome.observe(this) { outcome ->
            if (outcome == null) return@observe
            viewModel.consumeOutcome()
            val error = outcome.error
            if (error != null) {
                Snackbar.make(binding.root, error, Snackbar.LENGTH_LONG).show()
                return@observe
            }
            startActivity(Intent(this, ResetPasswordActivity::class.java).apply {
                putExtra(RECOVERY_EMAIL, outcome.email)
                putExtra(RECOVERY_RESEND_DEADLINE, viewModel.resendDeadline)
            })
            finish()
        }
    }
}
