package com.example.queuelens.app.data.repository

import com.example.queuelens.app.data.model.request.ConfirmOverrideRequest
import com.example.queuelens.app.data.model.request.ResolveEstimateRequest
import com.example.queuelens.app.data.model.response.LocationHistoryData
import com.example.queuelens.app.data.model.response.NearbyLocationsData
import com.example.queuelens.app.data.model.response.ResolveEstimateData
import com.example.queuelens.app.data.remote.ApiService
import com.example.queuelens.app.utils.Constants

class LocationRepository(
    private val apiService: ApiService
) {

    suspend fun resolveAndEstimate(
        latitude: Double,
        longitude: Double,
        aiCount: Int,
        confirmedCount: Int,
        detectorModel: String = Constants.DETECTOR_MODEL_NAME,
        embeddingVector: List<Float>? = null
    ): Result<ResolveEstimateData> {
        val request = ResolveEstimateRequest(
            latitude = latitude,
            longitude = longitude,
            aiCount = aiCount,
            confirmedCount = confirmedCount,
            detectorModel = detectorModel,
            embeddingVector = embeddingVector,
            embedderVersion = embeddingVector?.let { Constants.COUNTER_EMBEDDER_VERSION }
        )
        return safeApiCall {
            apiService.resolveAndEstimate(request)
        }
    }

    suspend fun confirmOverride(request: ConfirmOverrideRequest): Result<ResolveEstimateData> {
        return safeApiCall {
            apiService.confirmOverride(request)
        }
    }

    suspend fun getNearbyLocations(
        latitude: Double,
        longitude: Double,
        radiusKm: Double? = Constants.DEFAULT_NEARBY_RADIUS_KM
    ): Result<NearbyLocationsData> {
        return safeApiCall {
            apiService.getNearbyLocations(
                latitude = latitude,
                longitude = longitude,
                radiusKm = radiusKm
            )
        }
    }

    suspend fun getLocationHistory(
        locationId: Int,
        limit: Int? = 20
    ): Result<LocationHistoryData> {
        return safeApiCall {
            apiService.getLocationHistory(
                locationId = locationId,
                limit = limit
            )
        }
    }
}
