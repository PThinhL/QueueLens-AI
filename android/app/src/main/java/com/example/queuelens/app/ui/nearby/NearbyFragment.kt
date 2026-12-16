package com.example.queuelens.app.ui.nearby

import android.Manifest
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
import com.google.android.material.snackbar.Snackbar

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
        observeViewModel()
        checkPermissionAndLoad()
    }

    private fun setupRecyclerView() {
        adapter = NearbyLocationAdapter { selectedItem ->
            val sheet = LocationHistoryBottomSheet.newInstance(
                locationId = selectedItem.id,
                locationName = selectedItem.name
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
        viewModel.isLoading.observe(viewLifecycleOwner) { loading ->
            binding.swipeRefreshNearby.isRefreshing = loading
        }

        viewModel.nearbyLocations.observe(viewLifecycleOwner) { locations ->
            adapter.submitList(locations)
            val isEmpty = locations.isEmpty() && viewModel.isLoading.value != true
            binding.tvEmptyNearby.visibility =
                if (isEmpty && hasLocationPermission()) View.VISIBLE else View.GONE
            binding.tvLocationCountHeader.text = "Tìm thấy ${locations.size} điểm hàng chờ"
        }

        viewModel.errorMessage.observe(viewLifecycleOwner) { message ->
            message ?: return@observe
            viewModel.clearError()
            Snackbar.make(binding.root, message, Snackbar.LENGTH_LONG).show()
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

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
