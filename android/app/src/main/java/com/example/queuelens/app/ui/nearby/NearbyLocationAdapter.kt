package com.example.queuelens.app.ui.nearby

import android.graphics.Color
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.example.queuelens.app.data.model.response.NearbyLocationItem
import com.example.queuelens.app.databinding.ItemNearbyLocationBinding
import com.example.queuelens.app.utils.FormatUtils
import kotlin.math.roundToInt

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

            val avgSec = item.avgServiceSec.roundToInt()
            binding.tvServiceSpeed.text = "Tốc độ TB: ${avgSec}s/người (${item.sampleCount} mẫu)"

            val latest = item.latestReport
            if (latest != null) {
                binding.layoutLatestReport.visibility = View.VISIBLE
                binding.tvNoReportHint.visibility = View.GONE

                binding.tvQueueCount.text = "${latest.confirmedCount} người"
                binding.tvEstimatedWait.text = FormatUtils.formatWaitDuration(latest.estimatedWaitSec)

                binding.tvCrowdBadge.text = FormatUtils.getCrowdLevelLabel(latest.crowdLevel)
                binding.tvCrowdBadge.setTextColor(FormatUtils.getCrowdLevelColor(latest.crowdLevel))

                val minutesAgo = latest.minutesAgo
                binding.tvReportTime.text = when {
                    minutesAgo == null -> "Cập nhật gần đây"
                    minutesAgo < 1 -> "Vừa cập nhật"
                    latest.isStale -> "Cập nhật $minutesAgo phút trước (dữ liệu cũ)"
                    else -> "Cập nhật $minutesAgo phút trước"
                }
                binding.tvReportTime.setTextColor(
                    if (latest.isStale) Color.parseColor("#D97706") else Color.parseColor("#64748B")
                )
            } else {
                binding.layoutLatestReport.visibility = View.GONE
                binding.tvNoReportHint.visibility = View.VISIBLE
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