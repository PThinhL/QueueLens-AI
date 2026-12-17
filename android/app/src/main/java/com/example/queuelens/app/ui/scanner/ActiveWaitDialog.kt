package com.example.queuelens.app.ui.scanner

import android.app.Dialog
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.DialogFragment
import com.example.queuelens.app.databinding.DialogActiveWaitBinding
import com.example.queuelens.app.ui.insights.duration
import com.example.queuelens.app.utils.FormatUtils

class ActiveWaitDialog : DialogFragment() {

    private var _binding: DialogActiveWaitBinding? = null
    private val binding get() = _binding!!

    private var reportId: Int = -1
    private var locationName: String = ""
    private var queueCount: Int = 0
    private var estimatedWaitSec: Int = 0

    private var elapsedSeconds: Int = 0
    private var isRunning: Boolean = true

    private val timerHandler = Handler(Looper.getMainLooper())
    private val tickRunnable = object : Runnable {
        override fun run() {
            if (isRunning) {
                elapsedSeconds++
                updateStopwatchUi()
            }
            timerHandler.postDelayed(this, 1000L)
        }
    }

    var onSubmitFeedback: ((reportId: Int, actualWaitSec: Int) -> Unit)? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        isCancelable = false
        arguments?.let { args ->
            reportId = args.getInt(ARG_REPORT_ID, -1)
            locationName = args.getString(ARG_LOCATION_NAME).orEmpty()
            queueCount = args.getInt(ARG_QUEUE_COUNT, 0)
            estimatedWaitSec = args.getInt(ARG_ESTIMATED_WAIT_SEC, 0)
        }
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = DialogActiveWaitBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onStart() {
        super.onStart()
        dialog?.window?.setBackgroundDrawableResource(android.R.color.transparent)
        dialog?.window?.setLayout(
            (resources.displayMetrics.widthPixels * 0.9f).toInt(),
            ViewGroup.LayoutParams.WRAP_CONTENT
        )
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        binding.tvWaitLocationName.text = locationName
        binding.explanation.bindDetails(requireArguments().getString("explanation") ?: "Chưa đủ dữ liệu")
        binding.tvWaitQueueSummary.text =
            "Hàng chờ lúc quét: $queueCount người • Dự kiến: ${duration(estimatedWaitSec)}"

        updateStopwatchUi()
        timerHandler.postDelayed(tickRunnable, 1000L)

        binding.btnPauseResumeTimer.setOnClickListener {
            isRunning = !isRunning
            binding.btnPauseResumeTimer.text = if (isRunning) "Tạm dừng" else "Tiếp tục"
            binding.tvTimerStatusHint.text = if (isRunning) {
                "Đang đo thời gian thực tế đến lượt bạn..."
            } else {
                "Đồng hồ đang tạm dừng"
            }
        }

        binding.btnFinishAndSubmitWait.setOnClickListener {
            isRunning = false
            timerHandler.removeCallbacks(tickRunnable)
            val finalSeconds = elapsedSeconds.coerceAtLeast(1)
            dismiss()
            if (reportId > 0) {
                onSubmitFeedback?.invoke(reportId, finalSeconds)
            }
        }

        binding.btnCancelWaitTimer.setOnClickListener {
            isRunning = false
            timerHandler.removeCallbacks(tickRunnable)
            dismiss()
        }
    }

    private fun updateStopwatchUi() {
        if (_binding != null) {
            binding.tvStopwatchValue.text = FormatUtils.formatStopwatch(elapsedSeconds)
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        timerHandler.removeCallbacks(tickRunnable)
        _binding = null
    }

    companion object {
        const val TAG = "ActiveWaitDialog"
        private const val ARG_REPORT_ID = "arg_report_id"
        private const val ARG_LOCATION_NAME = "arg_location_name"
        private const val ARG_QUEUE_COUNT = "arg_queue_count"
        private const val ARG_ESTIMATED_WAIT_SEC = "arg_estimated_wait_sec"

        fun newInstance(
            reportId: Int,
            locationName: String,
            queueCount: Int,
            estimatedWaitSec: Int,
            explanation: String? = null
        ): ActiveWaitDialog {
            return ActiveWaitDialog().apply {
                arguments = Bundle().apply {
                    putInt(ARG_REPORT_ID, reportId)
                    putString(ARG_LOCATION_NAME, locationName)
                    putInt(ARG_QUEUE_COUNT, queueCount)
                    putInt(ARG_ESTIMATED_WAIT_SEC, estimatedWaitSec)
                    putString("explanation", explanation)
                }
            }
        }
    }
}
