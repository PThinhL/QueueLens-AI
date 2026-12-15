package com.example.queuelens.app.ui.auth

import android.content.Intent
import android.content.MutableContextWrapper
import android.os.Bundle
import android.view.View
import android.widget.Toast
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.NoCredentialException
import androidx.lifecycle.lifecycleScope
import com.example.queuelens.app.R
import com.example.queuelens.app.data.repository.GoogleSignInError
import com.example.queuelens.app.databinding.ActivityLoginBinding
import com.example.queuelens.app.ui.main.MainActivity
import com.example.queuelens.app.utils.Constants
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.material.snackbar.Snackbar
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

class LoginActivity : AppCompatActivity() {

    private lateinit var binding: ActivityLoginBinding
    private val viewModel: AuthViewModel by viewModels()
    private var choosingGoogleAccount = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Tự động chuyển thẳng vào màn hình chính nếu phiên đăng nhập còn hiệu lực
        if (viewModel.isUserLoggedIn()) {
            navigateToMain()
            return
        }

        binding = ActivityLoginBinding.inflate(layoutInflater)
        setContentView(binding.root)
        if (savedInstanceState == null && intent.hasExtra(RECOVERY_EMAIL)) {
            binding.etEmail.setText(intent.getStringExtra(RECOVERY_EMAIL))
            Snackbar.make(binding.root, R.string.recovery_reset_success, Snackbar.LENGTH_LONG).show()
        }

        setupListeners()
        observeViewModel()
    }

    private fun setupListeners() {
        binding.btnGoogleSignIn.setOnClickListener { chooseGoogleAccount() }
        binding.btnLogin.setOnClickListener {
            val email = binding.etEmail.text?.toString().orEmpty()
            val password = binding.etPassword.text?.toString().orEmpty()
            viewModel.login(email, password)
        }

        binding.tvGoToRegister.setOnClickListener {
            startActivity(Intent(this, RegisterActivity::class.java))
        }
        binding.btnForgotPassword.setOnClickListener {
            startActivity(Intent(this, ForgotPasswordActivity::class.java).apply {
                putExtra(RECOVERY_EMAIL, binding.etEmail.text?.toString().orEmpty())
            })
        }
    }

    private fun chooseGoogleAccount() {
        if (choosingGoogleAccount || viewModel.isLoading.value == true) return
        if (!Constants.BASE_URL.startsWith("https://")) {
            showGoogleError(R.string.google_sign_in_https_required)
            return
        }
        choosingGoogleAccount = true
        updateAuthControls(viewModel.isLoading.value == true)
        lifecycleScope.launch {
            try {
                val option = GetSignInWithGoogleOption.Builder(
                    getString(R.string.default_web_client_id)
                ).build()
                val request = GetCredentialRequest.Builder().addCredentialOption(option).build()
                val credential = CredentialManager.create(this@LoginActivity)
                    .getCredential(MutableContextWrapper(this@LoginActivity), request).credential
                if (credential is CustomCredential &&
                    credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
                ) {
                    val token = GoogleIdTokenCredential.createFrom(credential.data).idToken
                    viewModel.signInWithGoogle(token)
                } else {
                    showGoogleError(R.string.google_sign_in_invalid)
                }
            } catch (_: GetCredentialCancellationException) {
                // Dismissing the chooser keeps the user on the login screen.
            } catch (_: NoCredentialException) {
                showGoogleError(R.string.google_sign_in_no_account)
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                showGoogleError(R.string.google_sign_in_failed)
            } finally {
                choosingGoogleAccount = false
                updateAuthControls(viewModel.isLoading.value == true)
            }
        }
    }

    private fun showGoogleError(message: Int) {
        Snackbar.make(binding.root, message, Snackbar.LENGTH_LONG).show()
    }

    private fun updateAuthControls(loading: Boolean) {
        val busy = loading || choosingGoogleAccount
        binding.progressBar.visibility = if (busy) View.VISIBLE else View.GONE
        binding.btnLogin.isEnabled = !busy
        binding.btnLogin.text = if (loading) "Đang đăng nhập..." else "Đăng nhập"
        binding.btnGoogleSignIn.isEnabled = !busy
        binding.btnForgotPassword.isEnabled = !busy
        binding.tvGoToRegister.isEnabled = !busy
    }

    private fun observeViewModel() {
        viewModel.isLoading.observe(this, ::updateAuthControls)

        viewModel.authResult.observe(this) { result ->
            result.onSuccess { authData ->
                Toast.makeText(
                    this,
                    "Xin chào, ${authData.user.fullName}!",
                    Toast.LENGTH_SHORT
                ).show()
                navigateToMain()
            }.onFailure { error ->
                Snackbar.make(
                    binding.root,
                    if (error is GoogleSignInError) getString(error.messageRes)
                    else error.message ?: "Đăng nhập thất bại",
                    Snackbar.LENGTH_LONG
                ).show()
            }
        }
    }

    private fun navigateToMain() {
        val intent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
        }
        startActivity(intent)
        finish()
    }
}

internal const val RECOVERY_EMAIL = "recovery_email"
