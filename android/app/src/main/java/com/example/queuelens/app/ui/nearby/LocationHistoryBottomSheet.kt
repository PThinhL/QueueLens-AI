package com.example.queuelens.app.ui.nearby

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.viewModels
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.example.queuelens.app.data.model.response.QueueReportHistoryItem
import com.example.queuelens.app.databinding.BottomSheetLocationHistoryBinding
import com.example.queuelens.app.databinding.ItemLocationHistoryBinding
import com.example.queuelens.app.utils.FormatUtils
import com.google.android.material.bottomsheet.BottomSheetDialogFragment
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.bottomsheet.BottomSheetBehavior
import kotlin.math.roundToInt

class LocationHistoryBottomSheet : BottomSheetDialogFragment() {

    private var _binding: BottomSheetLocationHistoryBinding? = null
    private val binding get() = _binding!!

    private val viewModel: NearbyViewModel by viewModels({ requireParentFragment() })

    private var locationId: Int = -1
    private var locationName: String = ""

    override fun onStart() {
        super.onStart()
        (dialog as? BottomSheetDialog)?.behavior?.state = BottomSheetBehavior.STATE_EXPANDED
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        arguments?.let { args ->
            locationId = args.getInt(ARG_LOCATION_ID, -1)
            locationName = args.getString(ARG_LOCATION_NAME).orEmpty()
        }
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = BottomSheetLocationHistoryBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        if (locationId <= 0) {
            dismiss()
            return
        }

        binding.tvHistoryLocationName.text = locationName
        binding.historyFreshness.text = "Báo cáo gần nhất\n" +
            requireArguments().getString("freshness", "Chưa đủ dữ liệu")
        binding.rvLocationHistory.layoutManager = LinearLayoutManager(requireContext())

        binding.btnCloseHistorySheet.setOnClickListener {
            dismiss()
        }

        observeHistory()
        viewModel.loadLocationHistory(locationId)
    }

    private fun observeHistory() {
        viewModel.isHistoryLoading.observe(viewLifecycleOwner) { loading ->
            binding.progressHistory.visibility = if (loading) View.VISIBLE else View.GONE
        }

        viewModel.historyResult.observe(viewLifecycleOwner) { result ->
            result ?: return@observe
            viewModel.clearHistoryResult()

            result.onSuccess { historyData ->
                historyData.location?.let { loc ->
                    val avgSec = loc.avgServiceSec.roundToInt()
                    binding.tvHistoryLocationMeta.text =
                        if (loc.sampleCount > 0) "$avgSec giây/người (${loc.sampleCount} mẫu)"
                        else loc.categoryName ?: "Điểm dịch vụ"
                }

                val items = historyData.history
                if (items.isEmpty()) {
                    binding.tvEmptyHistory.visibility = View.VISIBLE
                    binding.rvLocationHistory.visibility = View.GONE
                } else {
                    binding.tvEmptyHistory.visibility = View.GONE
                    binding.rvLocationHistory.visibility = View.VISIBLE
                    binding.rvLocationHistory.adapter = HistoryAdapter(items)
                }
            }.onFailure { error ->
                binding.tvEmptyHistory.visibility = View.VISIBLE
                binding.tvEmptyHistory.text = error.message ?: "Không thể tải lịch sử lượt quét"
            }
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    private class HistoryAdapter(
        private val items: List<QueueReportHistoryItem>
    ) : RecyclerView.Adapter<HistoryAdapter.HistoryViewHolder>() {

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): HistoryViewHolder {
            val binding = ItemLocationHistoryBinding.inflate(
                LayoutInflater.from(parent.context),
                parent,
                false
            )
            return HistoryViewHolder(binding)
        }

        override fun onBindViewHolder(holder: HistoryViewHolder, position: Int) {
            holder.bind(items[position])
        }

        override fun getItemCount(): Int = items.size

        class HistoryViewHolder(
            private val binding: ItemLocationHistoryBinding
        ) : RecyclerView.ViewHolder(binding.root) {

            fun bind(item: QueueReportHistoryItem) {
                binding.tvHistoryQueueCount.text = "${item.confirmedCount} người (AI: ${item.aiCount})"
                binding.tvHistoryEstimated.text =
                    "Ước tính lúc báo cáo · ${FormatUtils.formatWaitDuration(item.estimatedWaitSec)}"

                if (item.actualWaitSec != null && item.actualWaitSec > 0) {
                    binding.tvHistoryActual.visibility = View.VISIBLE
                    binding.tvHistoryActual.text =
                        "Đã chờ thực tế · ${FormatUtils.formatWaitDuration(item.actualWaitSec)}"
                } else {
                    binding.tvHistoryActual.visibility = View.GONE
                }

                FormatUtils.bindCrowdBadge(binding.tvHistoryCrowdBadge, item.crowdLevel)
                binding.tvHistoryCrowdBadge.text = "Lúc đó · ${binding.tvHistoryCrowdBadge.text}"

                val reporter = item.reporterName ?: "Người dùng"
                val timestamp = runCatching {
                    val utc = java.text.SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSSX", java.util.Locale.US)
                    val date = requireNotNull(utc.parse(item.createdAt))
                    java.text.SimpleDateFormat("HH:mm · dd/MM/yyyy", java.util.Locale.getDefault()).format(date)
                }.getOrDefault(item.createdAt)
                binding.tvHistoryTimestamp.text = if (timestamp.isBlank()) "Tại thời điểm báo cáo"
                    else "Ghi nhận lúc $timestamp"
                binding.tvHistoryFooter.text = "Người báo cáo · $reporter"
            }
        }
    }

    companion object {
        const val TAG = "LocationHistoryBottomSheet"
        private const val ARG_LOCATION_ID = "arg_location_id"
        private const val ARG_LOCATION_NAME = "arg_location_name"

        fun newInstance(locationId: Int, locationName: String, freshness: String = "Chưa đủ dữ liệu"): LocationHistoryBottomSheet {
            return LocationHistoryBottomSheet().apply {
                arguments = Bundle().apply {
                    putInt(ARG_LOCATION_ID, locationId)
                    putString(ARG_LOCATION_NAME, locationName)
                    putString("freshness", freshness)
                }
            }
        }
    }
}
