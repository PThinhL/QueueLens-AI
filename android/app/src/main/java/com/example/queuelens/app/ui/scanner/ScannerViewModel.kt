package com.example.queuelens.app.ui.scanner

import android.app.Application
import android.graphics.RectF
import android.os.SystemClock
import android.util.Log
import com.example.queuelens.app.BuildConfig
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.viewModelScope
import com.example.queuelens.app.data.model.request.ConfirmOverrideRequest
import com.example.queuelens.app.data.model.response.FeedbackData
import com.example.queuelens.app.data.model.response.NearbyLocationItem
import com.example.queuelens.app.data.model.response.ResolveEstimateData
import com.example.queuelens.app.data.remote.RetrofitClient
import com.example.queuelens.app.data.repository.LocationRepository
import com.example.queuelens.app.data.repository.ReportRepository
import com.example.queuelens.app.location.LocationHelper
import com.example.queuelens.app.location.LocationCoordinates
import com.example.queuelens.app.utils.Constants
import com.example.queuelens.app.utils.FrameStabilizer
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

class ScannerViewModel(application: Application) : AndroidViewModel(application) {

    private val locationRepository = LocationRepository(
        apiService = RetrofitClient.getApiService(application)
    )
    private val reportRepository = ReportRepository(
        apiService = RetrofitClient.getApiService(application)
    )
    private val locationHelper = LocationHelper(application)
    private val frameStabilizer = FrameStabilizer()
    private var pendingScan: PendingScan? = null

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

    private val _estimateResult = MutableLiveData<Result<EstimateAction>?>()
    val estimateResult: LiveData<Result<EstimateAction>?> = _estimateResult

    private val _feedbackResult = MutableLiveData<Result<FeedbackData>?>()
    val feedbackResult: LiveData<Result<FeedbackData>?> = _feedbackResult

    internal val session = ScanSession()
    var galleryRegion: RectF? = null
        private set

    fun beginSource(gallery: Boolean) {
        session.begin(gallery)
        galleryRegion = null
        frameStabilizer.reset()
        _stabilizedAiCount.value = 0
        resetManualAdjustment()
        if (gallery) pendingScan = null
    }

    fun setGalleryCount(count: Int, region: RectF) {
        if (!session.gallery) return
        val changed = galleryRegion != region
        galleryRegion = RectF(region)
        _stabilizedAiCount.value = count
        if (changed || _isManualAdjusted.value != true) resetManualAdjustment()
    }

    // Rotation re-decodes the same photo. Keep its region and any manual correction.
    fun resumePhoto() {
        check(session.gallery)
        session.begin(gallery = true)
    }

    suspend fun nearbyReferenceCounters(): Result<List<NearbyLocationItem>> {
        if (!session.gallery) return Result.failure(IllegalStateException())
        val token = session.generation
        val coords = locationHelper.getCurrentLocation().getOrElse { return Result.failure(it) }
        if (token != session.generation) return Result.failure(IllegalStateException())
        return locationRepository.getNearbyLocations(coords.latitude, coords.longitude).map { data ->
            data.locations.filter { referenceWaitSeconds(1, it) != null }
        }
    }

    fun onRawFrameCount(token: Long, rawCount: Int) {
        if (!session.acceptCameraFrame(token)) return
        val stable = frameStabilizer.addAndGetStabilizedCount(rawCount)
        if (_stabilizedAiCount.value != stable) {
            _stabilizedAiCount.value = stable
            if (_isManualAdjusted.value != true) {
                _confirmedCount.value = stable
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
    fun captureAndEstimate(frameEmbedding: CompletableDeferred<List<Float>?>?) {
        if (!session.canReport || _isSubmitting.value == true) return
        _isSubmitting.value = true
        pendingScan = null
        val aiCount = _stabilizedAiCount.value ?: 0
        val finalConfirmed = _confirmedCount.value ?: aiCount
        val startedAt = SystemClock.elapsedRealtime()

        viewModelScope.launch {
            val embedding = async {
                try {
                    withTimeoutOrNull(EMBEDDING_TIMEOUT_MS) { frameEmbedding?.await() }
                } finally {
                    frameEmbedding?.complete(null)
                }
            }
            val result = try {
                locationHelper.getCurrentLocation().fold(
                    onSuccess = { coords ->
                        val vector = embedding.await()
                        locationRepository.resolveAndEstimate(
                            latitude = coords.latitude,
                            longitude = coords.longitude,
                            aiCount = aiCount,
                            confirmedCount = finalConfirmed,
                            embeddingVector = vector
                        ).map { estimate ->
                            pendingScan = PendingScan(estimate.reportId, coords, vector)
                            val elapsedMs = SystemClock.elapsedRealtime() - startedAt
                            if (BuildConfig.DEBUG) Log.d("QueueLensScan", "Estimate elapsedMs=$elapsedMs, " +
                                "embedding=${vector != null}, match=${estimate.matching?.matchMode}")
                            EstimateAction(estimate)
                        }
                    },
                    onFailure = { Result.failure(it) }
                )
            } finally {
                frameEmbedding?.complete(null)
                _isSubmitting.value = false
            }
            _estimateResult.value = result
        }
    }

    //Gửi lựa chọn xác nhận quầy (chọn từ danh sách lân cận hoặc tạo điểm quầy mới)
    fun confirmLocationOverride(request: ConfirmOverrideRequest, startWaitTimer: Boolean) {
        if (session.gallery || _isSubmitting.value == true) return
        _isSubmitting.value = true

        viewModelScope.launch {
            val scan = pendingScan?.takeIf { it.reportId == request.reportId }
            val coords = scan?.coords?.takeIf { request.newLocationName != null }
            val result = try {
                locationRepository.confirmOverride(request.copy(
                    embeddingVector = scan?.embedding,
                    embedderVersion = scan?.embedding?.let { Constants.COUNTER_EMBEDDER_VERSION },
                    latitude = coords?.latitude,
                    longitude = coords?.longitude
                )).map { EstimateAction(it, startWaitTimer) }
            } finally {
                _isSubmitting.value = false
            }
            _estimateResult.value = result
        }
    }

    //Gửi thời gian chờ thực tế đo được để Backend tự học (EMA)
    fun submitActualWaitFeedback(reportId: Int, actualWaitSec: Int) {
        if (session.gallery || _isSubmitting.value == true) return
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

    data class EstimateAction(val data: ResolveEstimateData, val startWaitTimer: Boolean = false)

    private data class PendingScan(
        val reportId: Int,
        val coords: LocationCoordinates,
        val embedding: List<Float>?
    )

    private companion object {
        const val EMBEDDING_TIMEOUT_MS = 2_000L
    }
}
