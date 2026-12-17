package com.example.queuelens.app.data.model.response

import com.google.gson.annotations.SerializedName

data class NearbyLocationsData(
    @SerializedName(value = "total", alternate = ["count"])
    val total: Int = 0,

    @SerializedName("radius_km")
    val radiusKm: Double? = null,

    @SerializedName("locations")
    val locations: List<NearbyLocationItem> = emptyList()
) {
    val count: Int
        get() = if (total > 0) total else locations.size
}

data class NearbyLocationItem(
    @SerializedName("id")
    val id: Int = 0,

    @SerializedName("name")
    val name: String = "",

    @SerializedName("category_id")
    val categoryId: String = "",

    @SerializedName("category_name")
    val categoryName: String? = null,

    @SerializedName(value = "lat", alternate = ["latitude"])
    val latitude: Double = 0.0,

    @SerializedName(value = "lng", alternate = ["longitude"])
    val longitude: Double = 0.0,

    @SerializedName("distance_km")
    val distanceKm: Double = 0.0,

    @SerializedName("distance_meters")
    val distanceMeters: Double? = null,

    @SerializedName("active_counters")
    val activeCounters: Int = 0,

    @SerializedName("avg_service_sec")
    val avgServiceSec: Double = 0.0,

    @SerializedName("sample_count")
    val sampleCount: Int = 0,

    @SerializedName(value = "latest_status", alternate = ["latest_report"])
    val latestReport: LatestReportDto? = null
)

data class LatestReportDto(
    @SerializedName("report_id")
    val reportId: Int? = null,

    @SerializedName("confirmed_count")
    val confirmedCount: Int = 0,

    @SerializedName(value = "predicted_wait_sec", alternate = ["estimated_wait_sec"])
    val estimatedWaitSec: Int = 0,

    @SerializedName("crowd_level")
    val crowdLevel: String = "LOW",

    @SerializedName("reported_at")
    val reportedAt: String = "",

    @SerializedName("minutes_ago")
    val minutesAgo: Int? = null,

    @SerializedName("is_stale")
    val isStale: Boolean? = null
)

data class LocationHistoryData(
    @SerializedName("location")
    val location: LocationSummaryDto? = null,

    @SerializedName("history")
    val history: List<QueueReportHistoryItem> = emptyList()
)

data class QueueReportHistoryItem(
    @SerializedName("id")
    val id: Int = 0,

    @SerializedName("ai_count")
    val aiCount: Int = 0,

    @SerializedName("confirmed_count")
    val confirmedCount: Int = 0,

    @SerializedName(value = "predicted_wait_sec", alternate = ["estimated_wait_sec"])
    val estimatedWaitSec: Int = 0,

    @SerializedName("crowd_level")
    val crowdLevel: String = "LOW",

    @SerializedName("detector_model")
    val detectorModel: String? = null,

    @SerializedName("created_at")
    val createdAt: String = "",

    @SerializedName("actual_wait_sec")
    val actualWaitSec: Int? = null,

    @SerializedName("reporter_name")
    val reporterName: String? = null
)
