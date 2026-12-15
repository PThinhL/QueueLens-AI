package com.example.queuelens.app.data.model.response

import com.google.gson.annotations.SerializedName

data class ApiResponse<T>(
    @SerializedName("success")
    val success: Boolean,

    @SerializedName("message")
    val message: String,

    @SerializedName("data")
    val data: T? = null,

    @SerializedName("code")
    val code: String? = null,

    @SerializedName("details")
    val details: Any? = null
)

data class HealthData(
    @SerializedName("status")
    val status: String,

    @SerializedName("database")
    val database: String,

    @SerializedName("timestamp")
    val timestamp: String
)