package com.example.queuelens.app.ui.nearby

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.viewModelScope
import com.example.queuelens.app.data.model.response.LocationHistoryData
import com.example.queuelens.app.data.model.response.NearbyLocationItem
import com.example.queuelens.app.data.remote.RetrofitClient
import com.example.queuelens.app.data.repository.LocationRepository
import com.example.queuelens.app.location.LocationHelper
import com.example.queuelens.app.utils.Constants
import kotlinx.coroutines.launch

class NearbyViewModel(application: Application) : AndroidViewModel(application) {

    private val locationRepository = LocationRepository(
        apiService = RetrofitClient.getApiService(application)
    )
    private val locationHelper = LocationHelper(application)

    private val _isLoading = MutableLiveData(false)
    val isLoading: LiveData<Boolean> = _isLoading

    private val _nearbyLocations = MutableLiveData<List<NearbyLocationItem>>(emptyList())
    val nearbyLocations: LiveData<List<NearbyLocationItem>> = _nearbyLocations

    private val _selectedRadiusKm = MutableLiveData(Constants.DEFAULT_NEARBY_RADIUS_KM)
    val selectedRadiusKm: LiveData<Double> = _selectedRadiusKm

    private val _errorMessage = MutableLiveData<String?>()
    val errorMessage: LiveData<String?> = _errorMessage

    private val _isHistoryLoading = MutableLiveData(false)
    val isHistoryLoading: LiveData<Boolean> = _isHistoryLoading

    private val _historyResult = MutableLiveData<Result<LocationHistoryData>?>()
    val historyResult: LiveData<Result<LocationHistoryData>?> = _historyResult

    fun setRadiusAndRefresh(radiusKm: Double) {
        _selectedRadiusKm.value = radiusKm
        loadNearbyLocations(radiusKm)
    }

    fun loadNearbyLocations(
        radiusKm: Double = _selectedRadiusKm.value ?: Constants.DEFAULT_NEARBY_RADIUS_KM
    ) {
        if (_isLoading.value == true) return
        _isLoading.value = true
        _errorMessage.value = null

        viewModelScope.launch {
            val gpsResult = locationHelper.getCurrentLocation()
            val coords = gpsResult.getOrElse { error ->
                _errorMessage.value = error.message ?: "Không thể lấy tọa độ GPS hiện tại"
                _isLoading.value = false
                return@launch
            }

            val apiResult = locationRepository.getNearbyLocations(
                latitude = coords.latitude,
                longitude = coords.longitude,
                radiusKm = radiusKm
            )

            apiResult.onSuccess { data ->
                _nearbyLocations.value = data.locations
            }.onFailure { error ->
                _errorMessage.value = error.message ?: "Không thể tải danh sách quầy lân cận"
            }
            _isLoading.value = false
        }
    }

    fun loadLocationHistory(locationId: Int, limit: Int = 20) {
        _isHistoryLoading.value = true
        viewModelScope.launch {
            val result = locationRepository.getLocationHistory(locationId, limit)
            _isHistoryLoading.value = false
            _historyResult.value = result
        }
    }

    fun clearError() {
        _errorMessage.value = null
    }

    fun clearHistoryResult() {
        _historyResult.value = null
    }
}
