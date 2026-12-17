package com.example.queuelens.app.data.model.request

import com.google.gson.annotations.SerializedName

data class ResolveEstimateRequest(
    @SerializedName("lat")
    val latitude: Double,

    @SerializedName("lng")
    val longitude: Double,

    @SerializedName("ai_count")
    val aiCount: Int,

    @SerializedName("confirmed_count")
    val confirmedCount: Int,

    @SerializedName("detector_model")
    val detectorModel: String,

    @SerializedName("embedding_vector")
    val embeddingVector: List<Float>? = null,

    @SerializedName("embedder_version")
    val embedderVersion: String? = null
)
