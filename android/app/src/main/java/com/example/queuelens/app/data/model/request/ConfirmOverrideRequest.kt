package com.example.queuelens.app.data.model.request

import com.google.gson.annotations.SerializedName

data class ConfirmOverrideRequest(
    @SerializedName("report_id")
    val reportId: Int,

    @SerializedName("selected_location_id")
    val selectedLocationId: Int? = null,

    @SerializedName("new_location_name")
    val newLocationName: String? = null,

    @SerializedName("category_id")
    val categoryId: String? = null
)
