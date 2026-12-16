package com.example.queuelens.app.ui.nearby

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.core.view.isVisible
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.example.queuelens.app.data.model.response.LatestReportDto
import com.example.queuelens.app.data.model.response.NearbyLocationItem
import com.example.queuelens.app.databinding.ItemNearbyLocationBinding
import com.example.queuelens.app.utils.FormatUtils
import kotlin.math.roundToInt

// Freshness belongs to the API. Missing metadata must not imply a live zero wait.
internal fun LatestReportDto?.unavailableReason(): String? {
    if (this == null) return "Chưa có dữ liệu quét tại quầy này"
    if (isStale == true) {
        val age = minutesAgo?.takeIf { it > 0 }?.let { " · Lần cuối $it phút trước" }.orEmpty()
        return "Dữ liệu đã cũ$age"
    }
    if (isStale == null || minutesAgo == null || minutesAgo < 0) return "Chưa có dữ liệu mới"
    return null
}

class NearbyLocationAdapter(
    private val onItemClick: (NearbyLocationItem) -> Unit
) : ListAdapter<NearbyLocationItem, NearbyLocationAdapter.LocationViewHolder>(DiffCallback) {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): LocationViewHolder {
        val binding = ItemNearbyLocationBinding.inflate(
            LayoutInflater.from(parent.context),
            parent,
            false
        )
        return LocationViewHolder(binding)
    }

    override fun onBindViewHolder(holder: LocationViewHolder, position: Int) {
        holder.bind(getItem(position))
    }

    inner class LocationViewHolder(
        private val binding: ItemNearbyLocationBinding
    ) : RecyclerView.ViewHolder(binding.root) {

        fun bind(item: NearbyLocationItem) {
            binding.tvLocationName.text = item.name

            val categoryName = item.categoryName ?: "Điểm dịch vụ"
            val distanceText = FormatUtils.formatDistanceKm(item.distanceKm)
            binding.tvCategoryAndDistance.text = "$categoryName • Cách $distanceText"

            binding.tvServiceSpeed.isVisible = item.sampleCount > 0
            if (item.sampleCount > 0) {
                val avgSec = item.avgServiceSec.roundToInt()
                binding.tvServiceSpeed.text = "Tốc độ TB: ${avgSec}s/người (${item.sampleCount} mẫu)"
            }

            val latest = item.latestReport
            val reason = latest.unavailableReason()
            binding.layoutLatestReport.isVisible = reason == null
            binding.tvCrowdBadge.isVisible = reason == null
            binding.tvNoReportHint.isVisible = reason != null
            binding.tvNoReportHint.text = reason
            if (latest != null && reason == null) {
                binding.tvQueueCount.text = "${latest.confirmedCount} người"
                binding.tvEstimatedWait.text = FormatUtils.formatWaitDuration(latest.estimatedWaitSec)

                binding.tvCrowdBadge.text = FormatUtils.getCrowdLevelLabel(latest.crowdLevel)
                binding.tvCrowdBadge.setTextColor(FormatUtils.getCrowdLevelColor(latest.crowdLevel))

                val minutesAgo = latest.minutesAgo
                binding.tvReportTime.text = if (minutesAgo == 0) "Vừa cập nhật"
                    else "Cập nhật $minutesAgo phút trước"
            }

            binding.root.setOnClickListener {
                onItemClick(item)
            }
        }
    }

    companion object {
        private val DiffCallback = object : DiffUtil.ItemCallback<NearbyLocationItem>() {
            override fun areItemsTheSame(
                oldItem: NearbyLocationItem,
                newItem: NearbyLocationItem
            ): Boolean = oldItem.id == newItem.id

            override fun areContentsTheSame(
                oldItem: NearbyLocationItem,
                newItem: NearbyLocationItem
            ): Boolean = oldItem == newItem
        }
    }
}
