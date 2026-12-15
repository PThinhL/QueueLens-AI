package com.example.queuelens.app.data.model.response

import com.google.gson.annotations.SerializedName

data class FeedbackData(
    @SerializedName("feedback_id")
    val feedbackId: Int? = null,

    @SerializedName("report_id")
    val reportId: Int,

    @SerializedName("location_id")
    val locationId: Int,

    @SerializedName("actual_wait_sec")
    val actualWaitSec: Int,

    @SerializedName("predicted_wait_sec")
    val predictedWaitSec: Int,

    @SerializedName("previous_avg_service_sec")
    val previousAvgServiceSec: Double? = null,

    @SerializedName("new_avg_service_sec")
    val updatedAvgServiceSec: Double
)
