package com.example.queuelens.app.ui.scanner

import android.content.Context
import android.widget.ArrayAdapter
import com.example.queuelens.app.R
import androidx.appcompat.app.AlertDialog
import com.example.queuelens.app.data.model.response.NearbyLocationItem
import com.example.queuelens.app.utils.FormatUtils
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import kotlin.math.roundToInt

// Mirrors waitEstimator.calculateWaitEstimate, with no invented defaults for missing data.
// Never use the latest live report count or a camera estimate to approximate the photo.
internal fun referenceWaitSeconds(confirmedCount: Int, selected: NearbyLocationItem): Int? {
    if (confirmedCount < 0 || selected.id <= 0 || selected.name.isBlank() ||
        selected.activeCounters < 1 || !selected.avgServiceSec.isFinite() || selected.avgServiceSec <= 0
    ) return null
    val seconds = confirmedCount * selected.avgServiceSec.coerceAtLeast(1.0) / selected.activeCounters
    return if (seconds <= Int.MAX_VALUE) seconds.roundToInt() else null
}

internal fun showPhotoCounterPicker(
    context: Context,
    counters: List<NearbyLocationItem>,
    onConfirmed: (NearbyLocationItem) -> Unit
): AlertDialog {
    val labels = counters.map { "${it.name}\nCách bạn ${FormatUtils.formatDistanceKm(it.distanceKm)}" }
    val choices = ArrayAdapter(context, R.layout.item_counter_choice, labels)
    val picker = MaterialAlertDialogBuilder(context)
        .setTitle("Chọn quầy trong ảnh")
        .setSingleChoiceItems(choices, -1) { dialog, _ ->
            (dialog as AlertDialog).getButton(AlertDialog.BUTTON_POSITIVE).isEnabled = true
        }
        .setNegativeButton("Hủy", null)
        .setPositiveButton("Xác nhận quầy") { dialog, _ ->
            val index = (dialog as AlertDialog).listView.checkedItemPosition
            counters.getOrNull(index)?.let(onConfirmed)
        }
        .show()
    picker.getButton(AlertDialog.BUTTON_POSITIVE).isEnabled = false
    return picker
}
