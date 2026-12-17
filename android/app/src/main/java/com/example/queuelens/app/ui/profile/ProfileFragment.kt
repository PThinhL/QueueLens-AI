package com.example.queuelens.app.ui.profile

import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.exceptions.ClearCredentialException
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.lifecycleScope
import com.example.queuelens.app.databinding.FragmentProfileBinding
import com.example.queuelens.app.ui.auth.LoginActivity
import com.example.queuelens.app.ui.main.MainActivity
import com.example.queuelens.app.utils.Constants
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.snackbar.Snackbar
import java.util.Locale
import kotlin.math.roundToInt
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

class ProfileFragment : Fragment() {

    private var _binding: FragmentProfileBinding? = null
    private val binding get() = _binding!!

    private val viewModel: ProfileViewModel by viewModels()

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentProfileBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        bindInitialData()
        setupListeners()
        observeViewModel()

        viewModel.loadProfile()
    }

    private fun bindInitialData() {
        val cachedName = viewModel.getCachedFullName()
        val cachedEmail = viewModel.getCachedEmail()

        binding.tvProfileFullName.text = cachedName
        binding.tvProfileEmail.text = cachedEmail
        binding.tvAvatarInitials.text = extractInitials(cachedName)

        val confidencePct = (Constants.CONFIDENCE_THRESHOLD * 100).roundToInt()
        binding.tvModelInfo.text =
            "Mô hình AI: ${Constants.MODEL_FILE_NAME} (ngưỡng $confidencePct%)"
        binding.tvServerInfo.text = "Máy chủ API: ${Constants.BASE_URL}"
    }

    private fun setupListeners() {
        binding.swipeRefreshProfile.setColorSchemeResources(com.example.queuelens.app.R.color.primary)
        binding.swipeRefreshProfile.setProgressBackgroundColorSchemeResource(com.example.queuelens.app.R.color.surface)
        binding.btnDeveloper.setOnClickListener {
            val expand = binding.developerInfo.visibility != View.VISIBLE
            binding.developerInfo.visibility = if (expand) View.VISIBLE else View.GONE
            binding.btnDeveloper.text = if (expand) "Ẩn thông tin nhà phát triển" else "Thông tin nhà phát triển"
        }
        binding.swipeRefreshProfile.setOnRefreshListener {
            viewModel.loadProfile()
        }

        binding.btnLogout.setOnClickListener {
            showLogoutConfirmationDialog()
        }
    }

    private fun observeViewModel() {
        viewModel.isLoading.observe(viewLifecycleOwner) { loading ->
            binding.swipeRefreshProfile.isRefreshing = loading
        }

        viewModel.profileData.observe(viewLifecycleOwner) { data ->
            data ?: return@observe

            binding.tvProfileFullName.text = data.user.fullName
            binding.tvProfileEmail.text = data.user.email
            binding.tvAvatarInitials.text = extractInitials(data.user.fullName)

            val createdAt = data.user.createdAt
            if (!createdAt.isNullOrBlank()) {
                binding.tvProfileJoinedDate.visibility = View.VISIBLE
                binding.tvProfileJoinedDate.text = "Tham gia: ${createdAt.take(10)}"
            } else {
                binding.tvProfileJoinedDate.visibility = View.GONE
            }

            val stats = data.stats
            binding.tvTotalReportsCount.text = (stats?.totalReports ?: 0).toString()
            binding.tvTotalFeedbacksCount.text = (stats?.totalFeedbacks ?: 0).toString()
        }

        viewModel.errorMessage.observe(viewLifecycleOwner) { message ->
            message ?: return@observe
            viewModel.clearError()
            Snackbar.make(binding.root, message, Snackbar.LENGTH_LONG).show()
        }
    }

    private fun showLogoutConfirmationDialog() {
        MaterialAlertDialogBuilder(requireContext())
            .setTitle("Đăng xuất")
            .setMessage("Bạn sẽ cần đăng nhập lại để xem các quầy gần đây.")
            .setNegativeButton("Hủy", null)
            .setPositiveButton("Đăng xuất") { _, _ ->
                viewModel.logout()
                viewLifecycleOwner.lifecycleScope.launch {
                    val credentialManager = CredentialManager.create(requireContext())
                    try {
                        withTimeoutOrNull(1_500) {
                            credentialManager.clearCredentialState(ClearCredentialStateRequest())
                        }
                    } catch (_: ClearCredentialException) {
                        // The local QueueLens session is already cleared.
                    }
                    val mainActivity = activity as? MainActivity
                    if (mainActivity != null) {
                        mainActivity.navigateToLogin()
                    } else {
                        val intent = Intent(requireContext(), LoginActivity::class.java).apply {
                            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
                        }
                        startActivity(intent)
                        activity?.finish()
                    }
                }
            }
            .show()
    }

    private fun extractInitials(fullName: String): String {
        val parts = fullName.trim().split("\\s+".toRegex()).filter { it.isNotEmpty() }
        return when {
            parts.isEmpty() -> "QL"
            parts.size == 1 -> parts[0].take(2).uppercase(Locale.getDefault())
            else -> "${parts.first().first()}${parts.last().first()}".uppercase(Locale.getDefault())
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
