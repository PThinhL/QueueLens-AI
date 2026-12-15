package com.example.queuelens.app.data.model.request

import com.google.gson.annotations.SerializedName

data class FeedbackRequest(
    @SerializedName("actual_wait_sec")
    val actualWaitSec: Int
)