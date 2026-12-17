package com.example.queuelens.app.data.model.response

import com.google.gson.annotations.SerializedName

data class ResolveEstimateData(
    @SerializedName("report_id")
    val reportId: Int,

    @SerializedName("location")
    val location: LocationSummaryDto,

    @SerializedName("estimation")
    val estimation: EstimationDto,

    @SerializedName("matching")
    val matching: MatchingDto? = null
)

data class LocationSummaryDto(
    @SerializedName("id")
    val id: Int,

    @SerializedName("name")
    val name: String,

    @SerializedName("category_id")
    val categoryId: String,

    @SerializedName("category_name")
    val categoryName: String? = null,

    @SerializedName("distance_m")
    val distanceMeters: Double? = null,

    @SerializedName("avg_service_sec")
    val avgServiceSec: Double,

    @SerializedName("sample_count")
    val sampleCount: Int = 0,

    @SerializedName("is_new_location")
    val isNewLocation: Boolean = false,

    @SerializedName("active_counters") val activeCounters: Int? = null,
    @SerializedName("inheritance_source") val inheritanceSource: ServiceOrigin? = null
)

data class ServiceOrigin(
    @SerializedName("type") val type: String?,
    @SerializedName("source_location_name") val peer: String?
)

data class EstimationDto(
    @SerializedName("ai_count")
    val aiCount: Int,

    @SerializedName("confirmed_count")
    val confirmedCount: Int,

    @SerializedName("predicted_wait_sec")
    val predictedWaitSec: Int,

    @SerializedName("crowd_level")
    val crowdLevel: String
)

data class MatchingDto(
    @SerializedName("match_mode")
    val matchMode: String,

    @SerializedName("requires_user_confirmation")
    val requiresUserConfirmation: Boolean,

    @SerializedName("top_candidates")
    val topCandidates: List<CandidateLocationDto>
)

data class CandidateLocationDto(
    @SerializedName("id")
    val id: Int,

    @SerializedName("name")
    val name: String,

    @SerializedName("category_id")
    val categoryId: String,

    @SerializedName("category_name")
    val categoryName: String? = null,

    @SerializedName("distance_m")
    val distanceMeters: Double,

    @SerializedName("similarity")
    val similarityScore: Double? = null,

    @SerializedName("avg_service_sec")
    val avgServiceSec: Double,

    @SerializedName("sample_count")
    val sampleCount: Int = 0
)
