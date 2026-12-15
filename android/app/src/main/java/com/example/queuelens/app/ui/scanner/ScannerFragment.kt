package com.example.queuelens.app.ui.scanner

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import com.example.queuelens.app.data.model.response.ResolveEstimateData
import com.example.queuelens.app.data.model.request.ConfirmOverrideRequest
import com.example.queuelens.app.databinding.FragmentScannerBinding
import com.example.queuelens.app.ml.CounterEmbedderHelper
import com.example.queuelens.app.ml.PeopleDetectorHelper
import com.google.android.material.snackbar.Snackbar
import com.google.gson.Gson
import kotlinx.coroutines.CompletableDeferred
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

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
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

        setupUiListeners()
        observeViewModel()
        checkAndRequestPermissions()
    }

    private fun setupUiListeners() {
        // Chuyển đổi giữa chế độ đếm trong vùng chọn (ROI) và đếm toàn khung hình
        binding.btnToggleScanMode.setOnClickListener {
            val nextFullScreen = !(viewModel.isFullScreenScan.value ?: false)
            viewModel.setFullScreenScan(nextFullScreen)
            binding.overlayView.setFullScreenMode(nextFullScreen)
        }

        val thresholdPresets = floatArrayOf(0.15f, 0.25f, 0.35f, 0.45f)
        var thresholdIndex = 0
        binding.btnCycleThreshold.setOnClickListener {
            thresholdIndex = (thresholdIndex + 1) % thresholdPresets.size
            val nextThreshold = thresholdPresets[thresholdIndex]
            peopleDetectorHelper.setScoreThreshold(nextThreshold)
            binding.btnCycleThreshold.text = String.format(Locale.US, "Ngưỡng: %.2f", nextThreshold)
        }

        // Đặt lại khung ROI về vị trí trung tâm mặc định
        binding.btnResetRoi.setOnClickListener {
            viewModel.setFullScreenScan(false)
            binding.overlayView.resetToDefaultRoi()
        }

        // Tăng / giảm thủ công số người xếp hàng
        binding.btnDecrementCount.setOnClickListener {
            viewModel.decrementConfirmedCount()
        }

        binding.btnIncrementCount.setOnClickListener {
            viewModel.incrementConfirmedCount()
        }

        // Khôi phục lại số đếm tự động từ AI
        binding.tvResetAiCount.setOnClickListener {
            viewModel.resetManualAdjustment()
        }

        // Nút cấp lại quyền nếu người dùng từ chối trước đó
        binding.btnGrantCameraPermission.setOnClickListener {
            checkAndRequestPermissions()
        }

        // Chốt số lượng người & gửi tọa độ GPS lên Backend để dự đoán thời gian chờ
        binding.btnCaptureEstimate.setOnClickListener {
            if (viewModel.isSubmitting.value == true) return@setOnClickListener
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
            binding.tvAiRawCount.text = "AI nhận diện: $aiCount người"
        }

        viewModel.confirmedCount.observe(viewLifecycleOwner) { count ->
            binding.tvConfirmedCount.text = count.toString()
        }

        viewModel.isManualAdjusted.observe(viewLifecycleOwner) { adjusted ->
            binding.tvResetAiCount.visibility = if (adjusted) View.VISIBLE else View.GONE
        }

        viewModel.isFullScreenScan.observe(viewLifecycleOwner) { isFull ->
            if (isFull) {
                binding.btnToggleScanMode.text = "Chế độ: Toàn khung"
                binding.btnResetRoi.visibility = View.GONE
            } else {
                binding.btnToggleScanMode.text = "Chế độ: Vùng quét"
                binding.btnResetRoi.visibility = View.VISIBLE
            }
        }

        viewModel.isSubmitting.observe(viewLifecycleOwner) { submitting ->
            confirmationSheet()?.setSubmitting(submitting)
            binding.progressSubmitting.visibility = if (submitting) View.VISIBLE else View.GONE
            binding.btnCaptureEstimate.isEnabled = !submitting
            binding.btnCaptureEstimate.text = if (submitting) {
                "Đang định vị & tính toán..."
            } else {
                "Chốt & Dự đoán thời gian chờ"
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
            estimatedWaitSec = data.estimation.predictedWaitSec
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
        val context = context ?: return
        val scannerBinding = _binding ?: return
        val cameraProviderFuture = ProcessCameraProvider.getInstance(context)

        cameraProviderFuture.addListener({
            if (_binding !== scannerBinding) return@addListener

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
                            if (_binding !== scannerBinding) return@setAnalyzer
                            val embedding = frameRequests.getAndSet(null)
                            val rotation = imageProxy.imageInfo.rotationDegrees
                            val frame = imageProxy.toBitmap()
                            try {
                                val roi = scannerBinding.overlayView.getNormalizedRoi()
                                val output = detector.detectFromBitmap(frame, rotation, roi)
                                scannerBinding.overlayView.updateDetections(output.detections)
                                viewModel.onRawFrameCount(output.countedPeople)

                                scannerBinding.tvInferenceStats.post {
                                    if (_binding !== scannerBinding) return@post
                                    scannerBinding.tvInferenceStats.text = String.format(
                                        Locale.US,
                                        "Trong vùng: %d / Tổng: %d (%d ms)",
                                        output.countedPeople,
                                        output.totalDetectedPeople,
                                        output.inferenceTimeMs
                                    )
                                }
                                if (embedding?.isActive == true) {
                                    embedding.complete(embedder.extractEmbedding(frame, rotation))
                                }
                            } finally {
                                frame.recycle()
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
