package com.example.queuelens.app.ui.scanner

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.drawable.BitmapDrawable
import android.net.Uri
import android.os.Bundle
import com.example.queuelens.app.R
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.core.content.ContextCompat
import androidx.constraintlayout.widget.ConstraintLayout
import androidx.core.view.isVisible
import androidx.core.view.updateLayoutParams
import com.example.queuelens.app.ui.applyScreenInsets
import androidx.core.view.doOnLayout
import androidx.core.view.doOnNextLayout
import androidx.lifecycle.lifecycleScope
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import com.example.queuelens.app.data.model.response.ResolveEstimateData
import com.example.queuelens.app.ui.insights.duration
import com.example.queuelens.app.data.model.response.NearbyLocationItem
import com.example.queuelens.app.data.model.request.ConfirmOverrideRequest
import com.example.queuelens.app.databinding.FragmentScannerBinding
import com.example.queuelens.app.databinding.DialogReferenceBinding
import com.example.queuelens.app.ml.CounterEmbedderHelper
import com.example.queuelens.app.ml.FrameDetectionOutput
import com.example.queuelens.app.ml.PeopleDetectorHelper
import com.google.android.material.snackbar.Snackbar
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.gson.Gson
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicReference
import kotlin.math.roundToInt

class ScannerFragment : Fragment() {

    @Volatile
    private var _binding: FragmentScannerBinding? = null
    private val binding get() = _binding!!

    private val viewModel: ScannerViewModel by viewModels()

    private lateinit var peopleDetectorHelper: PeopleDetectorHelper
    private lateinit var counterEmbedderHelper: CounterEmbedderHelper
    private lateinit var cameraExecutor: ExecutorService
    private var pendingFrame = AtomicReference<CompletableDeferred<List<Float>?>?>()

    private var cameraProvider: ProcessCameraProvider? = null
    private val gallery get() = viewModel.session.gallery
    private var galleryJob: Job? = null
    private var galleryOutput: FrameDetectionOutput? = null
    private var galleryFull = true
    private var selectedPhoto: Uri? = null
    internal val hasSelectedPhoto get() = gallery && selectedPhoto != null
    private var referenceJob: Job? = null
    private var photoDialog: AlertDialog? = null
    private var thresholdIndex = 0
    private val thresholds = floatArrayOf(0.15f, 0.25f, 0.35f, 0.45f)

    private val referencePermission = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        if (_binding != null && gallery && galleryOutput != null) {
            if (hasLocationPermission()) loadNearbyCounters()
            else Snackbar.make(binding.root, "Cần vị trí để tìm quầy gần bạn", Snackbar.LENGTH_LONG).show()
        }
    }

    private val picker = registerForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (_binding != null && gallery && uri != null) analyzePhoto(uri)
    }

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        if (_binding == null || gallery) return@registerForActivityResult
        val cameraGranted = permissions[Manifest.permission.CAMERA] == true || hasCameraPermission()
        if (cameraGranted) {
            startCamera()
        } else {
            showPermissionPlaceholder(true)
            Snackbar.make(
                binding.root,
                "Cần cấp quyền Camera để nhận diện và đếm người xếp hàng",
                Snackbar.LENGTH_LONG
            ).show()
        }
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentScannerBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        cameraExecutor = Executors.newSingleThreadExecutor()
        pendingFrame = AtomicReference()
        peopleDetectorHelper = PeopleDetectorHelper(requireContext()).apply {
            onError = { errorMsg ->
                activity?.runOnUiThread {
                    if (_binding != null) {
                        Snackbar.make(binding.root, errorMsg, Snackbar.LENGTH_LONG).show()
                    }
                }
            }
        }
        counterEmbedderHelper = CounterEmbedderHelper(requireContext().applicationContext)

        childFragmentManager.setFragmentResultListener(
            ConfirmLocationBottomSheet.TAG,
            viewLifecycleOwner
        ) { _, result ->
            val requestJson = result.getString(ConfirmLocationBottomSheet.REQUEST_JSON)
                ?: return@setFragmentResultListener
            val request = Gson().fromJson(requestJson, ConfirmOverrideRequest::class.java)
            viewModel.confirmLocationOverride(request, result.getBoolean(ConfirmLocationBottomSheet.START_WAIT_TIMER))
        }

        binding.applyScannerInsets()
        thresholdIndex = savedInstanceState?.getInt("threshold") ?: thresholdIndex
        applyThreshold()
        setupUiListeners()
        observeViewModel()
        val restoreGallery = savedInstanceState?.getBoolean("gallery") ?: gallery
        val photo = savedInstanceState?.getString("photo")?.let(Uri::parse) ?: selectedPhoto
        if (restoreGallery && photo != null) analyzePhoto(photo, restoring = gallery)
        else switchSource(restoreGallery)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putBoolean("gallery", gallery)
        outState.putString("photo", selectedPhoto?.toString())
        outState.putInt("threshold", thresholdIndex)
        super.onSaveInstanceState(outState)
    }

    private fun switchSource(useGallery: Boolean, restoring: Boolean = false) = with(binding) {
        galleryJob?.cancel()
        referenceJob?.cancel()
        photoDialog?.dismiss()
        photoDialog = null
        galleryOutput = null
        galleryOverlay.background = null
        galleryOverlay.updateDetections(emptyList())
        galleryOverlay.isVisible = false
        bottomControlCard.btnAnalyzeCounter.setOnClickListener(null)
        bottomControlCard.galleryActions.isVisible = false
        bottomControlCard.btnReference.isEnabled = true
        pendingFrame.getAndSet(null)?.complete(null)
        if (restoring) viewModel.resumePhoto() else viewModel.beginSource(useGallery)
        selectedPhoto = null
        header.btnCamera.isSelected = !useGallery
        header.btnGallery.isSelected = useGallery
        header.btnCamera.setIconResource(if (useGallery) 0 else R.drawable.ic_check)
        header.btnGallery.setIconResource(if (useGallery) R.drawable.ic_check else 0)
        bottomControlCard.tvAnalysis.isVisible = false
        header.btnPickAnother.isVisible = useGallery
        header.btnPickAnother.text = "Chọn ảnh"
        previewView.isVisible = !useGallery
        overlayView.isVisible = !useGallery
        overlayView.updateDetections(emptyList())
        bottomControlCard.btnCaptureEstimate.isVisible = !useGallery
        bottomControlCard.btnCaptureEstimate.isEnabled = false
        header.btnCycleThreshold.isEnabled = !useGallery
        // In photo mode the threshold is informational. Keep the safety notice readable.
        if (useGallery && resources.configuration.fontScale >= 1.5f && resources.configuration.screenWidthDp < 360) {
            header.btnCycleThreshold.text = String.format(Locale.US, "%.2f", peopleDetectorHelper.getScoreThreshold())
        } else {
            header.btnCycleThreshold.text = String.format(Locale.US, "Ngưỡng %.2f", peopleDetectorHelper.getScoreThreshold())
        }
        setCountControls(!useGallery)
        header.tvInferenceStats.text = if (useGallery) "Ảnh không cập nhật hàng chờ trực tiếp" else "Chờ Camera…"
        if (useGallery) {
            cameraProvider?.unbindAll()
            showPermissionPlaceholder(false)
            galleryFull = true
            galleryOverlay.resetToDefaultRoi()
            galleryOverlay.setFullScreenMode(true)
            viewModel.galleryRegion?.let { region ->
                if (region.width() < 1f || region.height() < 1f) {
                    galleryFull = false
                    galleryOverlay.restoreRegion(region)
                }
            }
        } else {
            overlayView.setFullScreenMode(viewModel.isFullScreenScan.value == true)
            // Gallery can be restored with a shorter panel. Fit the untouched default
            // to the camera controls once they have been measured again.
            bottomControlCard.root.doOnNextLayout { if (!gallery) fitCameraRegion() }
            checkAndRequestPermissions()
        }
        renderRegionMode()
    }

    private fun setCountControls(enabled: Boolean) = with(binding) {
        header.btnToggleScanMode.isEnabled = enabled
        bottomControlCard.btnIncrementCount.isEnabled = enabled
        bottomControlCard.btnDecrementCount.isEnabled = enabled
    }

    private fun renderRegionMode() = with(binding) {
        val full = if (gallery) galleryFull else viewModel.isFullScreenScan.value == true
        header.btnToggleScanMode.text = if (full) "Chọn vùng" else "Toàn khung"
        header.btnResetRoi.isVisible = !full
    }

    private fun analyzePhoto(uri: Uri, restoring: Boolean = false) {
        switchSource(true, restoring)
        selectedPhoto = uri
        binding.header.tvInferenceStats.text = "Đang đọc ảnh…"
        val resolver = requireContext().applicationContext.contentResolver
        val detector = peopleDetectorHelper
        val dispatcher = cameraExecutor.asCoroutineDispatcher()
        galleryJob = viewLifecycleOwner.lifecycleScope.launch {
            var failure = "Không đọc được ảnh. Chọn ảnh khác."
            try {
                val bitmap = withContext(Dispatchers.IO) { decodeGalleryImage(resolver, uri) }
                binding.galleryOverlay.showPhoto(bitmap)
                failure = "Lỗi mô hình đếm người"
                binding.header.tvInferenceStats.text = "Đang đếm người…"
                galleryOutput = withContext(dispatcher) {
                    check(detector.lastInitError == null)
                    detector.detectFromBitmap(bitmap)
                }
                renderPhotoCount()
                setCountControls(true)
                binding.header.btnPickAnother.text = "Đổi ảnh"
                binding.bottomControlCard.galleryActions.isVisible = true
                setupCounterAnalysis(bitmap)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                binding.header.tvInferenceStats.text = failure
            } catch (_: OutOfMemoryError) {
                binding.header.tvInferenceStats.text = "Thiếu bộ nhớ. Chọn ảnh nhỏ hơn."
            }
        }
    }

    private fun renderPhotoCount() {
        val output = galleryOutput ?: return
        val roi = binding.galleryOverlay.getNormalizedRoi()
        val result = output.inRegion(roi)
        binding.galleryOverlay.updateDetections(result.detections)
        viewModel.setGalleryCount(result.countedPeople, roi)
        val summary = when {
            result.detections.isEmpty() -> "Không phát hiện người"
            galleryFull -> "Toàn ảnh · ${result.countedPeople} người"
            else -> "Trong vùng: ${result.countedPeople} / ${result.totalDetectedPeople} người"
        }
        val compact = resources.configuration.fontScale >= 1.5f && resources.configuration.screenWidthDp < 360
        binding.header.tvInferenceStats.text = if (compact) "Không gửi báo cáo"
            else "$summary\nẢnh tĩnh · Không gửi báo cáo"
    }

    private fun setupCounterAnalysis(bitmap: Bitmap) = with(binding.bottomControlCard.btnAnalyzeCounter) {
        isEnabled = true
        text = "Phân tích quầy"
        setOnClickListener {
            isEnabled = false
            binding.bottomControlCard.btnReference.isEnabled = false
            text = "Đang tạo đặc trưng…"
            val embedder = counterEmbedderHelper
            galleryJob = viewLifecycleOwner.lifecycleScope.launch {
                // Never retain the vector or call resolve-and-estimate for historical photos.
                val generated = withContext(cameraExecutor.asCoroutineDispatcher()) {
                    embedder.extractEmbedding(bitmap) != null
                }
                text = "Phân tích quầy"
                isEnabled = true
                binding.bottomControlCard.btnReference.isEnabled = true
                if (!isResumed) return@launch
                with(binding.bottomControlCard.tvAnalysis) {
                    text = if (generated) "Đã trích xuất đặc trưng ảnh. Chưa nhận diện được quầy. Chọn quầy để ước tính."
                        else "Không thể phân tích quầy. Thử ảnh có biển hiệu rõ hơn."
                    isVisible = true
                }
            }
        }
    }

    private fun applyThreshold() {
        peopleDetectorHelper.setScoreThreshold(thresholds[thresholdIndex])
        binding.header.btnCycleThreshold.text =
            String.format(Locale.US, "Ngưỡng %.2f", peopleDetectorHelper.getScoreThreshold())
        binding.overlayView.updateDetections(emptyList())
    }

    private fun requestReferenceEstimate() {
        if (!gallery || galleryOutput == null || referenceJob?.isActive == true) return
        if (hasLocationPermission()) loadNearbyCounters()
        else referencePermission.launch(arrayOf(
            Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION
        ))
    }

    private fun loadNearbyCounters() {
        if (!gallery || galleryOutput == null) return
        val button = binding.bottomControlCard.btnReference
        binding.bottomControlCard.btnAnalyzeCounter.isEnabled = false
        button.isEnabled = false
        button.text = "Đang tìm quầy…"
        val token = viewModel.session.generation
        referenceJob = viewLifecycleOwner.lifecycleScope.launch {
            val result = viewModel.nearbyReferenceCounters()
            if (_binding == null || viewModel.session.generation != token) return@launch
            button.text = "Ước tính tham khảo"
            button.isEnabled = true
            binding.bottomControlCard.btnAnalyzeCounter.isEnabled = true
            if (!isResumed) return@launch
            val counters = result.getOrNull()
            if (counters.isNullOrEmpty()) {
                val message = if (result.isFailure) "Không tìm được quầy. Kiểm tra GPS và kết nối mạng."
                    else "Không có quầy gần bạn đủ dữ liệu để dự đoán."
                Snackbar.make(binding.root, message, Snackbar.LENGTH_LONG).show()
                return@launch
            }
            photoDialog = showPhotoCounterPicker(requireContext(), counters) { counter ->
                if (viewModel.session.generation == token && gallery) showReferenceResult(counter)
            }
        }
    }

    private fun showReferenceResult(counter: NearbyLocationItem) {
        val count = viewModel.confirmedCount.value ?: return
        val time = referenceWaitSeconds(count, counter)?.let(::duration) ?: "Chưa đủ dữ liệu"
        val result = DialogReferenceBinding.inflate(layoutInflater)
        result.explanation.bindDetails(waitExplanation(counter, viewModel.stabilizedAiCount.value, count))
        result.referenceTime.text = time
        result.referenceLocation.text = counter.name
        result.referenceCount.text = "$count người đã xác nhận · ${counter.activeCounters} quầy hoạt động"
        photoDialog = MaterialAlertDialogBuilder(requireContext())
            .setView(result.root)
            .setPositiveButton("Đóng", null).show()
    }

    private fun setupUiListeners() {
        binding.header.btnPickAnother.setOnClickListener {
            picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
        }
        binding.bottomControlCard.btnReference.setOnClickListener { requestReferenceEstimate() }
        binding.header.btnCamera.setOnClickListener { if (gallery) switchSource(false) }
        binding.header.btnGallery.setOnClickListener {
            if (!gallery) switchSource(true)
            picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
        }
        binding.galleryOverlay.onRoiChanged = { renderPhotoCount() }
        // Chuyển đổi giữa chế độ đếm trong vùng chọn (ROI) và đếm toàn khung hình
        binding.header.btnToggleScanMode.setOnClickListener {
            if (gallery) {
                galleryFull = !galleryFull
                binding.galleryOverlay.setFullScreenMode(galleryFull)
                renderRegionMode()
                return@setOnClickListener
            }
            val nextFullScreen = !(viewModel.isFullScreenScan.value ?: false)
            viewModel.setFullScreenScan(nextFullScreen)
            binding.overlayView.setFullScreenMode(nextFullScreen)
        }

        binding.header.btnCycleThreshold.setOnClickListener {
            thresholdIndex = (thresholdIndex + 1) % thresholds.size
            applyThreshold()
        }

        // Đặt lại khung ROI về vị trí trung tâm mặc định
        binding.header.btnResetRoi.setOnClickListener {
            if (gallery) {
                binding.galleryOverlay.resetToDefaultRoi()
                return@setOnClickListener
            }
            viewModel.setFullScreenScan(false)
            binding.overlayView.resetToDefaultRoi()
        }

        // Tăng / giảm thủ công số người xếp hàng
        binding.bottomControlCard.btnDecrementCount.setOnClickListener {
            viewModel.decrementConfirmedCount()
        }

        binding.bottomControlCard.btnIncrementCount.setOnClickListener {
            viewModel.incrementConfirmedCount()
        }

        // Khôi phục lại số đếm tự động từ AI
        binding.bottomControlCard.countSummary.setOnClickListener {
            viewModel.resetManualAdjustment()
        }

        // Nút cấp lại quyền nếu người dùng từ chối trước đó
        binding.btnGrantCameraPermission.setOnClickListener {
            checkAndRequestPermissions()
        }

        // Chốt số lượng người & gửi tọa độ GPS lên Backend để dự đoán thời gian chờ
        binding.bottomControlCard.btnCaptureEstimate.setOnClickListener {
            if (!viewModel.session.canReport || viewModel.isSubmitting.value == true) return@setOnClickListener
            if (!hasLocationPermission()) {
                permissionLauncher.launch(
                    arrayOf(
                        Manifest.permission.ACCESS_FINE_LOCATION,
                        Manifest.permission.ACCESS_COARSE_LOCATION
                    )
                )
                Snackbar.make(
                    binding.root,
                    "Vui lòng cấp quyền Vị trí (GPS) để xác định quầy hàng gần bạn",
                    Snackbar.LENGTH_SHORT
                ).show()
                return@setOnClickListener
            }

            val frameEmbedding = if (hasCameraPermission()) {
                CompletableDeferred<List<Float>?>().also { pendingFrame.getAndSet(it)?.complete(null) }
            } else {
                null
            }
            viewModel.captureAndEstimate(frameEmbedding)
        }
    }

    private fun observeViewModel() {
        viewModel.stabilizedAiCount.observe(viewLifecycleOwner) { aiCount ->
            binding.bottomControlCard.tvAiRawCount.text = aiCount.toString()
        }

        viewModel.confirmedCount.observe(viewLifecycleOwner) { count ->
            binding.bottomControlCard.tvConfirmedCount.text = count.toString()
        }

        viewModel.isManualAdjusted.observe(viewLifecycleOwner) { adjusted ->
            binding.bottomControlCard.countSummary.isClickable = adjusted
            binding.bottomControlCard.countSummary.isFocusable = adjusted
            binding.bottomControlCard.tvResetAiCount.visibility = if (adjusted) View.VISIBLE else View.GONE
        }

        viewModel.isFullScreenScan.observe(viewLifecycleOwner) { renderRegionMode() }

        viewModel.isSubmitting.observe(viewLifecycleOwner) { submitting ->
            confirmationSheet()?.setSubmitting(submitting)
            binding.bottomControlCard.progressSubmitting.visibility = if (submitting) View.VISIBLE else View.GONE
            binding.header.btnGallery.isEnabled = !submitting
            binding.bottomControlCard.btnCaptureEstimate.isEnabled = !submitting && viewModel.session.canReport
            binding.bottomControlCard.btnCaptureEstimate.text = if (submitting) {
                "Đang gửi báo cáo…"
            } else {
                "Gửi báo cáo và xem dự đoán"
            }
        }

        viewModel.estimateResult.observe(viewLifecycleOwner) { result ->
            result ?: return@observe
            viewModel.clearEstimateResult()

            result.onSuccess { action ->
                confirmationSheet()?.dismiss()
                if (action.startWaitTimer) {
                    showActiveWaitDialog(action.data)
                } else {
                    showConfirmLocationSheet(action.data)
                }
            }.onFailure { error ->
                Snackbar.make(
                    confirmationSheet()?.view ?: binding.root,
                    error.message ?: "Không thể dự đoán thời gian chờ",
                    Snackbar.LENGTH_LONG
                ).show()
            }
        }

        viewModel.feedbackResult.observe(viewLifecycleOwner) { result ->
            result ?: return@observe
            viewModel.clearFeedbackResult()

            result.onSuccess { feedbackData ->
                val updatedSec = feedbackData.updatedAvgServiceSec.roundToInt()
                Toast.makeText(
                    requireContext(),
                    "Cảm ơn phản hồi! Tốc độ phục vụ cập nhật: ${updatedSec}s/người",
                    Toast.LENGTH_LONG
                ).show()
            }.onFailure { error ->
                Snackbar.make(
                    binding.root,
                    error.message ?: "Không thể gửi thời gian chờ thực tế",
                    Snackbar.LENGTH_LONG
                ).show()
            }
        }
    }

    private fun showConfirmLocationSheet(estimateData: ResolveEstimateData) {
        if (!isAdded) return
        ConfirmLocationBottomSheet.newInstance(estimateData)
            .show(childFragmentManager, ConfirmLocationBottomSheet.TAG)
    }

    private fun confirmationSheet() =
        childFragmentManager.findFragmentByTag(ConfirmLocationBottomSheet.TAG) as? ConfirmLocationBottomSheet

    private fun showActiveWaitDialog(data: ResolveEstimateData) {
        if (!isAdded) return
        val dialog = ActiveWaitDialog.newInstance(
            reportId = data.reportId,
            locationName = data.location.name,
            queueCount = data.estimation.confirmedCount,
            estimatedWaitSec = data.estimation.predictedWaitSec,
            explanation = data.explanation()
        ).apply {
            onSubmitFeedback = { reportId, actualWaitSec ->
                viewModel.submitActualWaitFeedback(reportId, actualWaitSec)
            }
        }

        dialog.show(childFragmentManager, ActiveWaitDialog.TAG)
    }

    private fun checkAndRequestPermissions() {
        val neededPermissions = mutableListOf<String>()
        if (!hasCameraPermission()) {
            neededPermissions.add(Manifest.permission.CAMERA)
        }
        if (!hasLocationPermission()) {
            neededPermissions.add(Manifest.permission.ACCESS_FINE_LOCATION)
            neededPermissions.add(Manifest.permission.ACCESS_COARSE_LOCATION)
        }

        if (hasCameraPermission()) {
            showPermissionPlaceholder(false)
            startCamera()
        }

        if (neededPermissions.isNotEmpty()) {
            permissionLauncher.launch(neededPermissions.toTypedArray())
        }
    }

    private fun startCamera() {
        val session = viewModel.session
        val token = session.generation
        val context = context ?: return
        val scannerBinding = _binding ?: return
        val cameraProviderFuture = ProcessCameraProvider.getInstance(context)

        cameraProviderFuture.addListener({
            if (_binding !== scannerBinding || token != session.generation) return@addListener

            val provider = cameraProviderFuture.get()
            cameraProvider = provider
            val detector = peopleDetectorHelper
            val embedder = counterEmbedderHelper
            val frameRequests = pendingFrame

            val preview = Preview.Builder()
                .build()
                .also { it.surfaceProvider = scannerBinding.previewView.surfaceProvider }

            val imageAnalyzer = ImageAnalysis.Builder()
                .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                .build()
                .also { analysis ->
                    analysis.setAnalyzer(cameraExecutor) { imageProxy ->
                        try {
                            if (_binding !== scannerBinding || token != session.generation) return@setAnalyzer
                            val embedding = frameRequests.getAndSet(null)
                            val rotation = imageProxy.imageInfo.rotationDegrees
                            val frame = imageProxy.toBitmap()
                            try {
                                val roi = scannerBinding.overlayView.getNormalizedRoi()
                                val output = detector.detectFromBitmap(frame, rotation, roi)
                                if (detector.lastInitError != null) return@setAnalyzer

                                scannerBinding.header.tvInferenceStats.post {
                                    if (_binding !== scannerBinding || token != session.generation) return@post
                                    if (output.detections.any { it.score < detector.getScoreThreshold() }) return@post
                                    scannerBinding.overlayView.updateDetections(output.detections)
                                    viewModel.onRawFrameCount(token, output.countedPeople)
                                    scannerBinding.bottomControlCard.btnCaptureEstimate.isEnabled = viewModel.isSubmitting.value != true
                                    scannerBinding.header.tvInferenceStats.text = String.format(
                                        Locale.US,
                                        "Trong vùng %d · Tổng %d",
                                        output.countedPeople,
                                        output.totalDetectedPeople
                                    )
                                }
                                if (embedding?.isActive == true) {
                                    embedding.complete(embedder.extractEmbedding(frame, rotation))
                                }
                            } finally {
                                frame.recycle()
                            }
                        } catch (_: Exception) {
                            scannerBinding.header.tvInferenceStats.post {
                                if (_binding === scannerBinding && token == session.generation) {
                                    scannerBinding.header.tvInferenceStats.text = "Lỗi phân tích Camera"
                                    scannerBinding.bottomControlCard.btnCaptureEstimate.isEnabled = false
                                }
                            }
                        } finally {
                            imageProxy.close()
                        }
                    }
                }

            try {
                provider.unbindAll()
                provider.bindToLifecycle(
                    viewLifecycleOwner,
                    CameraSelector.DEFAULT_BACK_CAMERA,
                    preview,
                    imageAnalyzer
                )
                showPermissionPlaceholder(false)
            } catch (e: Exception) {
                Snackbar.make(
                    binding.root,
                    "Không thể khởi động Camera: ${e.localizedMessage ?: "Lỗi thiết bị"}",
                    Snackbar.LENGTH_LONG
                ).show()
            }
        }, ContextCompat.getMainExecutor(context))
    }

    private fun showPermissionPlaceholder(show: Boolean) {
        binding.layoutCameraPermission.visibility = if (show) View.VISIBLE else View.GONE
    }

    private fun hasCameraPermission(): Boolean {
        val ctx = context ?: return false
        return ContextCompat.checkSelfPermission(
            ctx,
            Manifest.permission.CAMERA
        ) == PackageManager.PERMISSION_GRANTED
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

    override fun onStop() {
        pendingFrame.getAndSet(null)?.complete(null)
        super.onStop()
    }

    override fun onDestroyView() {
        photoDialog?.dismiss()
        photoDialog = null
        referenceJob?.cancel()
        galleryJob?.cancel()
        galleryOutput = null
        pendingFrame.getAndSet(null)?.complete(null)
        _binding = null
        cameraProvider?.unbindAll()
        cameraProvider = null
        val detector = peopleDetectorHelper
        val embedder = counterEmbedderHelper
        cameraExecutor.execute {
            detector.close()
            embedder.close()
        }
        cameraExecutor.shutdown()
        super.onDestroyView()
    }
}

internal fun FragmentScannerBinding.applyScannerInsets() {
    // MainActivity already ends the fragment above Material's inset-aware bottom navigation.
    safeControls.applyScreenInsets(aboveBottomBar = true) { top ->
        if (statusScrim.layoutParams.height != top) {
            statusScrim.updateLayoutParams { height = top }
        }
    }
    if (sidePanel == null) {
        // Leave room for the photo when large text makes either panel taller.
        safeControls.addOnLayoutChangeListener { view, _, _, _, _, _, _, _, _ ->
            val available = view.height - view.paddingTop - view.paddingBottom
            val limit = (available * 0.38f).toInt()
            listOf(header.root, bottomControlCard.root).forEach { panel ->
                val params = panel.layoutParams as ConstraintLayout.LayoutParams
                if (limit > 0 && params.matchConstraintMaxHeight != limit) {
                    params.constrainedHeight = true
                    params.matchConstraintMaxHeight = limit
                    panel.requestLayout()
                }
            }
        }
    }
    safeControls.doOnLayout { fitCameraRegion() }
}

private fun FragmentScannerBinding.fitCameraRegion() {
    val side = sidePanel
    val top = side?.top ?: header.root.bottom
    val bottom = if (side == null) bottomControlCard.root.top else safeControls.height
    val right = side?.left ?: (safeControls.width - safeControls.paddingRight)
    overlayView.fitDefaultRegion(safeControls.width, safeControls.height, safeControls.paddingLeft, top, right, bottom)
}

// The bitmap fills exactly the same aspect-constrained rectangle used by ROI touches and boxes.
internal fun OverlayView.showPhoto(bitmap: Bitmap) {
    layoutParams = (layoutParams as ConstraintLayout.LayoutParams).apply {
        dimensionRatio = "${bitmap.width}:${bitmap.height}"
    }
    background = BitmapDrawable(resources, bitmap)
    isVisible = true
}
