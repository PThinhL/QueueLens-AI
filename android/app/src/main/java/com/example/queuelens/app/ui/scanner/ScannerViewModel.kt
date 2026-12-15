package com.example.queuelens.app.ui.scanner

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.viewModelScope
import com.example.queuelens.app.data.model.request.ConfirmOverrideRequest
import com.example.queuelens.app.data.model.response.FeedbackData
import com.example.queuelens.app.data.model.response.ResolveEstimateData
import com.example.queuelens.app.data.remote.RetrofitClient
import com.example.queuelens.app.data.repository.LocationRepository
import com.example.queuelens.app.data.repository.ReportRepository
import com.example.queuelens.app.location.LocationHelper
import com.example.queuelens.app.utils.Constants
import com.example.queuelens.app.utils.FrameStabilizer
import kotlinx.coroutines.launch

class ScannerViewModel(application: Application) : AndroidViewModel(application) {

    private val locationRepository = LocationRepository(
        apiService = RetrofitClient.getApiService(application)
    )
    private val reportRepository = ReportRepository(
        apiService = RetrofitClient.getApiService(application)
    )
    private val locationHelper = LocationHelper(application)
    private val frameStabilizer = FrameStabilizer()

    private val _stabilizedAiCount = MutableLiveData(0)
    val stabilizedAiCount: LiveData<Int> = _stabilizedAiCount

    private val _confirmedCount = MutableLiveData(0)
    val confirmedCount: LiveData<Int> = _confirmedCount

    private val _isManualAdjusted = MutableLiveData(false)
    val isManualAdjusted: LiveData<Boolean> = _isManualAdjusted

    private val _isFullScreenScan = MutableLiveData(false)
    val isFullScreenScan: LiveData<Boolean> = _isFullScreenScan

    private val _isSubmitting = MutableLiveData(false)
    val isSubmitting: LiveData<Boolean> = _isSubmitting

    private val _estimateResult = MutableLiveData<Result<ResolveEstimateData>?>()
    val estimateResult: LiveData<Result<ResolveEstimateData>?> = _estimateResult

    private val _feedbackResult = MutableLiveData<Result<FeedbackData>?>()
    val feedbackResult: LiveData<Result<FeedbackData>?> = _feedbackResult

    //Nhận số lượng người đếm thô từ từng khung hình CameraX và đưa qua bộ lọc trung vị.
    fun onRawFrameCount(rawCount: Int) {
        val stable = frameStabilizer.addAndGetStabilizedCount(rawCount)
        if (_stabilizedAiCount.value != stable) {
            _stabilizedAiCount.postValue(stable)
            if (_isManualAdjusted.value != true) {
                _confirmedCount.postValue(stable)
            }
        }
    }

    fun incrementConfirmedCount() {
        _isManualAdjusted.value = true
        val current = _confirmedCount.value ?: (_stabilizedAiCount.value ?: 0)
        _confirmedCount.value = current + 1
    }

    fun decrementConfirmedCount() {
        _isManualAdjusted.value = true
        val current = _confirmedCount.value ?: (_stabilizedAiCount.value ?: 0)
        _confirmedCount.value = (current - 1).coerceAtLeast(0)
    }

    fun resetManualAdjustment() {
        _isManualAdjusted.value = false
        _confirmedCount.value = _stabilizedAiCount.value ?: 0
    }

    fun setFullScreenScan(fullScreen: Boolean) {
        _isFullScreenScan.value = fullScreen
        frameStabilizer.reset()
    }

    //Chốt số người hiện tại, lấy GPS và gửi lên API /api/locations/resolve-and-estimate
    fun captureAndEstimate(embeddingVector: List<Float>? = null) {
        if (_isSubmitting.value == true) return
        _isSubmitting.value = true

        viewModelScope.launch {
            val gpsResult = locationHelper.getCurrentLocation()
            val coords = gpsResult.getOrElse { error ->
                _isSubmitting.value = false
                _estimateResult.value = Result.failure(error)
                return@launch
            }

            val aiCount = _stabilizedAiCount.value ?: 0
            val finalConfirmed = _confirmedCount.value ?: aiCount

            val apiResult = locationRepository.resolveAndEstimate(
                latitude = coords.latitude,
                longitude = coords.longitude,
                aiCount = aiCount,
                confirmedCount = finalConfirmed,
                detectorModel = Constants.DETECTOR_MODEL_NAME,
                embeddingVector = embeddingVector
            )

            _isSubmitting.value = false
            _estimateResult.value = apiResult
        }
    }

    //Gửi lựa chọn xác nhận quầy (chọn từ danh sách lân cận hoặc tạo điểm quầy mới)
    fun confirmLocationOverride(request: ConfirmOverrideRequest) {
        if (_isSubmitting.value == true) return
        _isSubmitting.value = true

        viewModelScope.launch {
            val result = locationRepository.confirmOverride(request)
            _isSubmitting.value = false
            _estimateResult.value = result
        }
    }

    //Gửi thời gian chờ thực tế đo được để Backend tự học (EMA)
    fun submitActualWaitFeedback(reportId: Int, actualWaitSec: Int) {
        if (_isSubmitting.value == true) return
        _isSubmitting.value = true

        viewModelScope.launch {
            val result = reportRepository.submitFeedback(reportId, actualWaitSec)
            _isSubmitting.value = false
            _feedbackResult.value = result
        }
    }

    fun clearEstimateResult() {
        _estimateResult.value = null
    }

    fun clearFeedbackResult() {
        _feedbackResult.value = null
    }
}
