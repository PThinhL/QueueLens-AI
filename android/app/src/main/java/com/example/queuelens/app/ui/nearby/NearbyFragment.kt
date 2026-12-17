package com.example.queuelens.app.ui.nearby

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.recyclerview.widget.LinearLayoutManager
import com.example.queuelens.app.databinding.FragmentNearbyBinding
import androidx.core.view.isVisible
import androidx.core.view.children
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.widget.doAfterTextChanged
import com.example.queuelens.app.BuildConfig
import com.example.queuelens.app.R
import com.example.queuelens.app.ui.insights.InsightsActivity

class NearbyFragment : Fragment() {

    private var _binding: FragmentNearbyBinding? = null
    private val binding get() = _binding!!

    private val viewModel: NearbyViewModel by viewModels()
    private lateinit var adapter: NearbyLocationAdapter

    private val locationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        val granted = permissions[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
                permissions[Manifest.permission.ACCESS_COARSE_LOCATION] == true ||
                hasLocationPermission()

        if (granted) {
            binding.layoutPermissionRequired.visibility = View.GONE
            viewModel.loadNearbyLocations()
        } else {
            binding.layoutPermissionRequired.visibility = View.VISIBLE
        }
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentNearbyBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        setupRecyclerView()
        setupListeners()
        if (savedInstanceState?.getBoolean("search") == true) binding.btnSearch.performClick()
        observeViewModel()
        checkPermissionAndLoad()
    }

    private fun setupRecyclerView() {
        adapter = NearbyLocationAdapter { selectedItem ->
            val sheet = LocationHistoryBottomSheet.newInstance(
                locationId = selectedItem.id,
                locationName = selectedItem.name,
                freshness = selectedItem.latestReport.freshnessLabel()
            )
            sheet.show(childFragmentManager, LocationHistoryBottomSheet.TAG)
        }

        binding.rvNearbyLocations.apply {
            layoutManager = LinearLayoutManager(requireContext())
            adapter = this@NearbyFragment.adapter
        }
    }

    override fun onStart() {
        super.onStart()
        // Recheck server freshness when returning from the background.
        if (hasLocationPermission() && !viewModel.nearbyLocations.value.isNullOrEmpty()) {
            viewModel.loadNearbyLocations()
        }
    }

    private fun setupListeners() {
        // The activity and its scenarios exist only in the debug source set.
        if (BuildConfig.DEBUG) {
            binding.btnDemo.isVisible = true
            binding.btnDemo.setOnClickListener {
                val demoClass = "${BuildConfig.APPLICATION_ID}.ui.nearby.NearbyDemoActivity"
                startActivity(Intent().setClassName(requireContext(), demoClass))
            }
        }
        binding.btnInsights.setOnClickListener {
            startActivity(Intent(requireContext(), InsightsActivity::class.java))
        }
        binding.btnSearch.setOnClickListener {
            val opening = !binding.searchBox.isVisible
            binding.searchBox.isVisible = opening
            binding.nearbyHeading.isVisible = !opening
            binding.btnSearch.setImageResource(if (opening) R.drawable.ic_close else R.drawable.ic_search)
            binding.btnSearch.contentDescription = if (opening) "Đóng tìm kiếm" else "Tìm quầy"
            val keyboard = WindowCompat.getInsetsController(requireActivity().window, binding.etSearch)
            if (opening) {
                binding.etSearch.requestFocus()
                keyboard.show(WindowInsetsCompat.Type.ime())
            } else {
                binding.etSearch.text?.clear()
                keyboard.hide(WindowInsetsCompat.Type.ime())
            }
        }
        binding.etSearch.doAfterTextChanged { renderNearby() }
        binding.swipeRefreshNearby.setColorSchemeResources(R.color.primary)
        binding.swipeRefreshNearby.setProgressBackgroundColorSchemeResource(R.color.surface)
        binding.btnRetryNearby.setOnClickListener { checkPermissionAndLoad() }
        binding.swipeRefreshNearby.setOnChildScrollUpCallback { _, _ ->
            binding.rvNearbyLocations.canScrollVertically(-1)
        }
        binding.swipeRefreshNearby.setOnRefreshListener {
            checkPermissionAndLoad()
        }

        binding.btnGrantLocationNearby.setOnClickListener {
            requestLocationPermission()
        }

        binding.chipGroupRadius.setOnCheckedStateChangeListener { _, checkedIds ->
            val checkedId = checkedIds.firstOrNull() ?: return@setOnCheckedStateChangeListener
            val radiusKm = when (checkedId) {
                binding.chipRadius1Km.id -> 1.0
                binding.chipRadius3Km.id -> 3.0
                binding.chipRadius10Km.id -> 10.0
                else -> 5.0
            }
            if (hasLocationPermission()) {
                viewModel.setRadiusAndRefresh(radiusKm)
            }
        }
    }

    private fun observeViewModel() {
        viewModel.isLoading.observe(viewLifecycleOwner) { renderNearby() }
        viewModel.nearbyLocations.observe(viewLifecycleOwner) { renderNearby() }
        viewModel.errorMessage.observe(viewLifecycleOwner) { renderNearby() }
    }

    private fun renderNearby() = with(binding) {
        val permitted = hasLocationPermission()
        val loading = viewModel.isLoading.value == true
        val failed = viewModel.errorMessage.value != null
        val query = etSearch.text.toString().trim()
        val matches = viewModel.nearbyLocations.value.orEmpty().filter {
            it.name.contains(query, ignoreCase = true) || it.categoryName.orEmpty().contains(query, ignoreCase = true)
        }
        adapter.submitList(matches)
        val count = matches.size
        chipGroupRadius.children.forEach { it.isEnabled = permitted && !loading }
        layoutPermissionRequired.isVisible = !permitted
        swipeRefreshNearby.isVisible = permitted
        swipeRefreshNearby.isRefreshing = permitted && loading
        rvNearbyLocations.isVisible = !loading && !failed && count > 0
        nearbyState.isVisible = !loading && (failed || count == 0)
        btnRetryNearby.isVisible = failed
        tvEmptyNearby.isVisible = true
        tvEmptyNearby.text = if (failed) "Kiểm tra kết nối mạng và vị trí rồi thử lại."
            else if (query.isNotEmpty()) "Không tìm thấy quầy phù hợp."
            else "Chưa có quầy trong khu vực này. Hãy thử bán kính lớn hơn."
        tvLocationCountHeader.text = when {
            !permitted -> "Chưa có quyền truy cập vị trí"
            loading -> "Đang tìm quầy…"
            failed -> "Không thể cập nhật danh sách"
            else -> "$count quầy"
        }
    }

    private fun checkPermissionAndLoad() {
        if (hasLocationPermission()) {
            binding.layoutPermissionRequired.visibility = View.GONE
            viewModel.loadNearbyLocations()
        } else {
            binding.swipeRefreshNearby.isRefreshing = false
            binding.layoutPermissionRequired.visibility = View.VISIBLE
            requestLocationPermission()
        }
    }

    private fun requestLocationPermission() {
        locationPermissionLauncher.launch(
            arrayOf(
                Manifest.permission.ACCESS_FINE_LOCATION,
                Manifest.permission.ACCESS_COARSE_LOCATION
            )
        )
    }

    private fun hasLocationPermission(): Boolean {
        val ctx = context ?: return false
        val fine = ContextCompat.checkSelfPermission(
            ctx,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        val coarse = ContextCompat.checkSelfPermission(
            ctx,
            Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        return fine || coarse
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putBoolean("search", _binding?.searchBox?.isVisible == true)
        super.onSaveInstanceState(outState)
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
