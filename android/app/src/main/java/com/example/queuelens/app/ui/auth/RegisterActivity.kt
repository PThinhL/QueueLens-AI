package com.example.queuelens.app.ui.auth

import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.Toast
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import com.example.queuelens.app.ui.setFormContent
import com.example.queuelens.app.databinding.ActivityRegisterBinding
import com.example.queuelens.app.ui.main.MainActivity
import com.google.android.material.snackbar.Snackbar

class RegisterActivity : AppCompatActivity() {

    private lateinit var binding: ActivityRegisterBinding
    private val viewModel: AuthViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityRegisterBinding.inflate(layoutInflater)
        setFormContent(binding.root)

        setupListeners()
        observeViewModel()
    }

    private fun setupListeners() {
        binding.btnRegister.setOnClickListener {
            val fullName = binding.etFullName.text?.toString().orEmpty()
            val email = binding.etEmail.text?.toString().orEmpty()
            val password = binding.etPassword.text?.toString().orEmpty()
            val confirmPassword = binding.etConfirmPassword.text?.toString().orEmpty()

            viewModel.register(fullName, email, password, confirmPassword)
        }

        binding.tvBackToLogin.setOnClickListener {
            finish()
        }
    }

    private fun observeViewModel() {
        viewModel.isLoading.observe(this) { loading ->
            binding.progressBar.visibility = if (loading) View.VISIBLE else View.GONE
            binding.btnRegister.isEnabled = !loading
            binding.btnRegister.text = if (loading) "Đang tạo tài khoản..." else "Đăng ký"
        }

        viewModel.authResult.observe(this) { result ->

            result.onSuccess {
                Toast.makeText(
                    this,
                    "Đăng ký thành công! Vui lòng đăng nhập.",
                    Toast.LENGTH_LONG
                ).show()

                // Quay về LoginActivity đang nằm phía trước
                finish()
            }.onFailure { error ->
                Snackbar.make(
                    binding.root,
                    error.message ?: "Đăng ký thất bại",
                    Snackbar.LENGTH_LONG
                ).show()

        }
        }
    }
}
