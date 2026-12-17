package com.example.queuelens.app.ui.auth

import android.content.Intent
import android.content.MutableContextWrapper
import android.os.Bundle
import android.view.View
import android.widget.Toast
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import com.example.queuelens.app.ui.setFormContent
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.NoCredentialException
import androidx.lifecycle.lifecycleScope
import com.example.queuelens.app.BuildConfig
import com.example.queuelens.app.R
import com.example.queuelens.app.data.repository.SocialSignInError
import com.example.queuelens.app.data.repository.logFacebookAuth
import com.example.queuelens.app.databinding.ActivityLoginBinding
import com.example.queuelens.app.ui.main.MainActivity
import com.example.queuelens.app.utils.Constants
import com.facebook.CallbackManager
import com.facebook.FacebookCallback
import com.facebook.FacebookException
import com.facebook.FacebookSdk
import com.facebook.login.LoginManager
import com.facebook.login.LoginResult
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.material.snackbar.Snackbar
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

class LoginActivity : AppCompatActivity() {

    private lateinit var binding: ActivityLoginBinding
    private val viewModel: AuthViewModel by viewModels()
    private var choosingGoogleAccount = false
    private var choosingFacebookAccount = false
    private var facebookLauncher: ActivityResultLauncher<Collection<String>>? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Tự động chuyển thẳng vào màn hình chính nếu phiên đăng nhập còn hiệu lực
        if (viewModel.isUserLoggedIn()) {
            navigateToMain()
            return
        }

        binding = ActivityLoginBinding.inflate(layoutInflater)
        setFormContent(binding.root)
        if (savedInstanceState == null && intent.hasExtra(RECOVERY_EMAIL)) {
            binding.etEmail.setText(intent.getStringExtra(RECOVERY_EMAIL))
            Snackbar.make(binding.root, R.string.recovery_reset_success, Snackbar.LENGTH_LONG).show()
        }

        setupFacebookLogin(savedInstanceState)
        setupListeners()
        observeViewModel()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putBoolean(FACEBOOK_CHOOSER_ACTIVE, choosingFacebookAccount)
    }

    private fun setupListeners() {
        binding.btnGoogleSignIn.setOnClickListener { chooseGoogleAccount() }
        binding.btnFacebookSignIn.setOnClickListener { chooseFacebookAccount() }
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

    private fun setupFacebookLogin(savedInstanceState: Bundle?) {
        if (!BuildConfig.FACEBOOK_LOGIN_CONFIGURED) return
        binding.btnFacebookSignIn.visibility = View.VISIBLE
        if (!FacebookSdk.isInitialized()) return

        choosingFacebookAccount = savedInstanceState?.getBoolean(FACEBOOK_CHOOSER_ACTIVE) == true
        val loginManager = LoginManager.getInstance()
        val callbackManager = CallbackManager.Factory.create()
        loginManager.registerCallback(callbackManager, object : FacebookCallback<LoginResult> {
            override fun onSuccess(result: LoginResult) {
                logFacebookAuth { "Facebook callback success expired=${result.accessToken.isExpired}" }
                // The SDK is only used to obtain a credential. The app session uses QueueLens JWT.
                val accessToken = result.accessToken.token
                loginManager.logOut()
                viewModel.signInWithFacebook(accessToken)
                finishFacebookChooser()
            }

            override fun onCancel() {
                logFacebookAuth { "Facebook callback cancelled" }
                finishFacebookChooser()
            }

            override fun onError(error: FacebookException) {
                logFacebookAuth { "Facebook callback failed type=${error.javaClass.simpleName}" }
                finishFacebookChooser()
                showAuthError(R.string.facebook_sign_in_failed)
            }
        })
        facebookLauncher = registerForActivityResult(
            loginManager.createLogInActivityResultContract(callbackManager)
        ) { }
    }

    private fun chooseFacebookAccount() {
        if (choosingGoogleAccount || choosingFacebookAccount || viewModel.isLoading.value == true) return
        if (!Constants.BASE_URL.startsWith("https://")) {
            showAuthError(R.string.facebook_sign_in_https_required)
            return
        }
        val launcher = facebookLauncher
        if (launcher == null) {
            showAuthError(R.string.facebook_sign_in_failed)
            return
        }
        choosingFacebookAccount = true
        updateAuthControls(false)
        try {
            launcher.launch(listOf("public_profile", "email"))
        } catch (error: FacebookException) {
            logFacebookAuth { "Facebook launch failed type=${error.javaClass.simpleName}" }
            finishFacebookChooser()
            showAuthError(R.string.facebook_sign_in_failed)
        }
    }

    private fun finishFacebookChooser() {
        choosingFacebookAccount = false
        updateAuthControls(viewModel.isLoading.value == true)
    }

    private fun chooseGoogleAccount() {
        if (choosingGoogleAccount || choosingFacebookAccount || viewModel.isLoading.value == true) return
        if (!Constants.BASE_URL.startsWith("https://")) {
            showAuthError(R.string.google_sign_in_https_required)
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
                    showAuthError(R.string.google_sign_in_invalid)
                }
            } catch (_: GetCredentialCancellationException) {
                // Dismissing the chooser keeps the user on the login screen.
            } catch (_: NoCredentialException) {
                showAuthError(R.string.google_sign_in_no_account)
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                showAuthError(R.string.google_sign_in_failed)
            } finally {
                choosingGoogleAccount = false
                updateAuthControls(viewModel.isLoading.value == true)
            }
        }
    }

    private fun showAuthError(message: Int) {
        Snackbar.make(binding.root, message, Snackbar.LENGTH_LONG).show()
    }

    private fun updateAuthControls(loading: Boolean) {
        val busy = loading || choosingGoogleAccount || choosingFacebookAccount
        binding.progressBar.visibility = if (busy) View.VISIBLE else View.GONE
        binding.btnLogin.isEnabled = !busy
        binding.btnLogin.text = if (loading) "Đang đăng nhập..." else "Đăng nhập"
        binding.btnGoogleSignIn.isEnabled = !busy
        binding.btnFacebookSignIn.isEnabled = !busy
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
                    if (error is SocialSignInError) getString(error.messageRes)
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
private const val FACEBOOK_CHOOSER_ACTIVE = "facebook_chooser_active"
