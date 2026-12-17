package com.example.queuelens.app.ui.scanner

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.RadioButton
import android.widget.Toast
import com.example.queuelens.app.data.model.request.ConfirmOverrideRequest
import com.example.queuelens.app.data.model.response.CandidateLocationDto
import com.example.queuelens.app.data.model.response.ResolveEstimateData
import com.example.queuelens.app.databinding.BottomSheetConfirmLocationBinding
import com.example.queuelens.app.ui.insights.duration
import com.example.queuelens.app.utils.Constants
import com.example.queuelens.app.utils.FormatUtils
import com.google.android.material.bottomsheet.BottomSheetDialogFragment
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.bottomsheet.BottomSheetBehavior
import com.google.gson.Gson

class ConfirmLocationBottomSheet : BottomSheetDialogFragment() {

    private var _binding: BottomSheetConfirmLocationBinding? = null
    private val binding get() = _binding!!

    private var estimateData: ResolveEstimateData? = null
    private var selectedCandidateId: Int? = null

    override fun onStart() {
        super.onStart()
        (dialog as? BottomSheetDialog)?.behavior?.state = BottomSheetBehavior.STATE_EXPANDED
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val json = arguments?.getString(ARG_ESTIMATE_JSON)
        if (!json.isNullOrBlank()) {
            estimateData = Gson().fromJson(json, ResolveEstimateData::class.java)
        }
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = BottomSheetConfirmLocationBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        val data = estimateData ?: run {
            dismiss()
            return
        }

        bindEstimateSummary(data)
        setupCandidatesSection(data)
        setupActionListeners(data)
    }

    private fun bindEstimateSummary(data: ResolveEstimateData) {
        binding.tvLocationName.text = data.location.name
        binding.explanation.bindDetails(data.explanation())
        val categoryLabel = data.location.categoryName ?: "Điểm giao dịch"
        val avgSec = data.location.avgServiceSec.takeIf { it.isFinite() && it > 0 }?.let(::serviceLabel)
        binding.tvLocationMeta.text = if (data.location.sampleCount > 0 && avgSec != null)
            "$categoryLabel · $avgSec giây/người (${data.location.sampleCount} mẫu)" else categoryLabel

        binding.tvMatchBadge.text = when {
            data.location.isNewLocation && data.matching?.matchMode == "COLD_START_DIRECT" ->
                "Điểm mới tạo tự động"
            data.location.isNewLocation -> "Quầy mới đã tạo"
            data.matching?.matchMode == "GPS_AND_EMBEDDING" -> "Đã khớp quầy qua ảnh và GPS"
            data.matching?.requiresUserConfirmation == true -> "Quầy gợi ý theo GPS"
            else -> "Đã xác nhận quầy"
        }

        binding.tvQueueCountValue.text = "${data.estimation.confirmedCount} người"
        binding.tvEstimatedWaitValue.text = duration(data.estimation.predictedWaitSec)

        val crowdLevel = data.estimation.crowdLevel
        FormatUtils.bindCrowdBadge(binding.tvCrowdLevelBadge, crowdLevel)
    }

    private fun setupCandidatesSection(data: ResolveEstimateData) {
        val otherCandidates = data.matching?.topCandidates.orEmpty()
            .filter { it.id != data.location.id }
        if (otherCandidates.isEmpty()) {
            binding.tvNoCandidatesHint.visibility = View.VISIBLE
            binding.rgCandidates.visibility = View.GONE
            binding.btnSelectCandidate.visibility = View.GONE
            return
        }

        binding.tvNoCandidatesHint.visibility = View.GONE
        binding.rgCandidates.visibility = View.VISIBLE
        binding.btnSelectCandidate.visibility = View.VISIBLE
        binding.rgCandidates.removeAllViews()

        otherCandidates.forEachIndexed { index, candidate: CandidateLocationDto ->
            val rb = RadioButton(requireContext()).apply {
                id = View.generateViewId()
                tag = candidate.id
                val distStr = FormatUtils.formatDistanceMeters(candidate.distanceMeters)
                val catStr = candidate.categoryName ?: "Quầy"
                text = "${candidate.name} ($catStr • cách $distStr)"
                textSize = 14f
                minimumHeight = resources.getDimensionPixelSize(com.example.queuelens.app.R.dimen.touch_target)
            }
            binding.rgCandidates.addView(rb)

            if (index == 0) {
                rb.isChecked = true
                selectedCandidateId = candidate.id
            }
        }

        binding.rgCandidates.setOnCheckedChangeListener { group, checkedId ->
            val checkedRadio = group.findViewById<RadioButton>(checkedId)
            selectedCandidateId = checkedRadio?.tag as? Int
        }
    }

    private fun setupActionListeners(data: ResolveEstimateData) {
        // Bắt đầu bấm giờ chờ thực tế tại quầy vừa nhận diện
        binding.btnStartWaitTimer.setOnClickListener {
            submit(
                ConfirmOverrideRequest(reportId = data.reportId, selectedLocationId = data.location.id),
                startWaitTimer = true
            )
        }

        // Mở/đóng khu vực đổi quầy hoặc tạo quầy mới
        binding.btnToggleOverrideSection.setOnClickListener {
            val isVisible = binding.layoutOverrideSection.visibility == View.VISIBLE
            binding.layoutOverrideSection.visibility = if (isVisible) View.GONE else View.VISIBLE
            binding.btnToggleOverrideSection.text = if (isVisible) {
                "Đổi hoặc tạo quầy"
            } else {
                "Ẩn tùy chọn đổi quầy"
            }
        }

        // Chọn một quầy lân cận khác trong danh sách ứng viên
        binding.btnSelectCandidate.setOnClickListener {
            val targetId = selectedCandidateId
            if (targetId == null) {
                Toast.makeText(requireContext(), "Vui lòng chọn một quầy trong danh sách", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }

            submit(
                ConfirmOverrideRequest(
                    reportId = data.reportId,
                    selectedLocationId = targetId
                )
            )
        }

        // Tạo quầy mới theo vị trí mà máy chủ đang lưu cho lượt quét.
        binding.btnCreateNewLocation.setOnClickListener {
            val newName = binding.etNewLocationName.text?.toString()?.trim().orEmpty()
            if (newName.length !in 2..150) {
                Toast.makeText(requireContext(), "Tên quầy cần từ 2 đến 150 ký tự", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }

            val categoryId = when (binding.rgNewCategory.checkedRadioButtonId) {
                binding.rbCatCanteen.id -> Constants.CATEGORY_CANTEEN_FOOD
                binding.rbCatDrink.id -> Constants.CATEGORY_FNB_DRINK
                else -> Constants.CATEGORY_ADMIN_DESK
            }

            submit(
                ConfirmOverrideRequest(
                    reportId = data.reportId,
                    newLocationName = newName,
                    categoryId = categoryId
                )
            )
        }

        binding.btnCloseSheet.setOnClickListener {
            dismiss()
        }
    }

    fun setSubmitting(submitting: Boolean) {
        val currentBinding = _binding ?: return
        currentBinding.btnStartWaitTimer.isEnabled = !submitting
        currentBinding.btnSelectCandidate.isEnabled = !submitting
        currentBinding.btnCreateNewLocation.isEnabled = !submitting
        currentBinding.btnCloseSheet.isEnabled = !submitting
        isCancelable = !submitting
    }

    private fun submit(request: ConfirmOverrideRequest, startWaitTimer: Boolean = false) {
        parentFragmentManager.setFragmentResult(TAG, Bundle().apply {
            putString(REQUEST_JSON, Gson().toJson(request))
            putBoolean(START_WAIT_TIMER, startWaitTimer)
        })
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    companion object {
        const val TAG = "ConfirmLocationBottomSheet"
        const val REQUEST_JSON = "request_json"
        const val START_WAIT_TIMER = "start_wait_timer"
        private const val ARG_ESTIMATE_JSON = "arg_estimate_json"
        fun newInstance(data: ResolveEstimateData): ConfirmLocationBottomSheet {
            return ConfirmLocationBottomSheet().apply {
                arguments = Bundle().apply {
                    putString(ARG_ESTIMATE_JSON, Gson().toJson(data))
                }
            }
        }
    }
}
