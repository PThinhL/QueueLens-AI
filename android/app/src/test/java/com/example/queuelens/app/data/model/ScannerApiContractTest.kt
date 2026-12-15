package com.example.queuelens.app.data.model

import com.example.queuelens.app.data.model.request.ConfirmOverrideRequest
import com.example.queuelens.app.data.model.request.ResolveEstimateRequest
import com.example.queuelens.app.data.model.response.ApiResponse
import com.example.queuelens.app.data.model.response.FeedbackData
import com.example.queuelens.app.data.model.response.LocationHistoryData
import com.example.queuelens.app.data.model.response.NearbyLocationsData
import com.example.queuelens.app.data.model.response.ResolveEstimateData
import com.example.queuelens.app.utils.Constants
import com.google.gson.Gson
import com.google.gson.JsonParser
import com.google.gson.reflect.TypeToken
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ScannerApiContractTest {
    private val gson = Gson()

    @Test
    fun scannerSendsMobileNetVectorWithItsVersion() {
        val vector = List(1024) { if (it == 0) 1f else 0f }
        val request = ResolveEstimateRequest(
            latitude = 10.25,
            longitude = 106.5,
            aiCount = 4,
            confirmedCount = 5,
            detectorModel = Constants.DETECTOR_MODEL_NAME,
            embeddingVector = vector,
            embedderVersion = Constants.COUNTER_EMBEDDER_VERSION
        )
        val json = gson.toJsonTree(request).asJsonObject
        assertEquals(1024, json.getAsJsonArray("embedding_vector").size())
        assertEquals("mobilenet_v3_small_1024_v1", json.get("embedder_version").asString)
    }

    @Test
    fun confirmingANewCounterUsesTheScanCoordinatesAndVersionedVector() {
        val request = ConfirmOverrideRequest(reportId = 42, newLocationName = "Quầy mới").copy(
            latitude = 10.253,
            longitude = 106.501,
            embeddingVector = List(1024) { if (it == 0) 1f else 0f },
            embedderVersion = Constants.COUNTER_EMBEDDER_VERSION
        )
        val json = gson.toJsonTree(request).asJsonObject
        assertEquals(10.253, json.get("lat").asDouble, 1e-9)
        assertEquals(106.501, json.get("lng").asDouble, 1e-9)
        assertEquals(1024, json.getAsJsonArray("embedding_vector").size())
        assertEquals("mobilenet_v3_small_1024_v1", json.get("embedder_version").asString)
        assertFalse(json.has("selected_location_id"))
    }

    @Test
    fun resolveSerializesGpsAndCountsWithoutAnEmbedding() {
        val request = ResolveEstimateRequest(
            latitude = 10.25,
            longitude = 106.5,
            aiCount = 4,
            confirmedCount = 5,
            detectorModel = Constants.DETECTOR_MODEL_NAME
        )

        assertJsonEquals(
            """
            {"lat":10.25,"lng":106.5,"ai_count":4,"confirmed_count":5,"detector_model":"EffDet-L2-INT8"}
            """,
            request
        )
    }

    @Test
    fun selectingExistingCounterSerializesSelectedLocationId() {
        assertJsonEquals(
            """{"report_id":42,"selected_location_id":9}""",
            ConfirmOverrideRequest(reportId = 42, selectedLocationId = 9)
        )
    }

    @Test
    fun creatingCounterSerializesNameAndStringCategory() {
        assertJsonEquals(
            """{"report_id":42,"new_location_name":"Quầy thử nghiệm","category_id":"CANTEEN_FOOD"}""",
            ConfirmOverrideRequest(
                reportId = 42,
                newLocationName = "Quầy thử nghiệm",
                categoryId = Constants.CATEGORY_CANTEEN_FOOD
            )
        )
    }

    @Test
    fun resolveReadsConfirmedCountWaitAndNestedCandidates() {
        val result = readResponse<ResolveEstimateData>(
            """
            {
              "report_id":42,
              "location":{"id":7,"name":"Quầy A","category_id":"ADMIN_DESK","category_name":"Thủ tục",
                "distance_m":8.5,"avg_service_sec":60,"sample_count":3,"is_new_location":false},
              "estimation":{"ai_count":4,"confirmed_count":5,"predicted_wait_sec":300,"crowd_level":"MEDIUM"},
              "matching":{"match_mode":"GPS_TOP3_SELECTION","requires_user_confirmation":true,
                "top_candidates":[
                  {"id":7,"name":"Quầy A","category_id":"ADMIN_DESK","distance_m":8.5,"similarity":null,
                    "avg_service_sec":60,"sample_count":3},
                  {"id":9,"name":"Quầy B","category_id":"FNB_DRINK","distance_m":25.5,"similarity":0.72,
                    "avg_service_sec":30,"sample_count":5}
                ]}
            }
            """
        )

        assertEquals(42, result.reportId)
        assertEquals("Quầy A", result.location.name)
        assertEquals("ADMIN_DESK", result.location.categoryId)
        assertFalse(result.location.isNewLocation)
        assertEquals(4, result.estimation.aiCount)
        assertEquals(5, result.estimation.confirmedCount)
        assertEquals(300, result.estimation.predictedWaitSec)
        assertEquals("MEDIUM", result.estimation.crowdLevel)
        val matching = requireNotNull(result.matching)
        assertEquals("GPS_TOP3_SELECTION", matching.matchMode)
        assertTrue(matching.requiresUserConfirmation)
        assertNull(matching.topCandidates.first().similarityScore)
        val otherCounter = matching.topCandidates.last()
        assertEquals(9, otherCounter.id)
        assertEquals("FNB_DRINK", otherCounter.categoryId)
        assertEquals(25.5, otherCounter.distanceMeters, 0.0)
        assertEquals(0.72, requireNotNull(otherCounter.similarityScore), 0.0)
    }

    @Test
    fun coldStartReadsNewLocationAndEmptyCandidates() {
        val result = readResponse<ResolveEstimateData>(
            """
            {
              "report_id":42,
              "location":{"id":10,"name":"Quầy mới","category_id":"FNB_DRINK",
                "distance_m":0,"avg_service_sec":30,"sample_count":0,"is_new_location":true},
              "estimation":{"ai_count":0,"confirmed_count":0,"predicted_wait_sec":0,"crowd_level":"LOW"},
              "matching":{"match_mode":"COLD_START_DIRECT","requires_user_confirmation":false,"top_candidates":[]}
            }
            """
        )

        assertTrue(result.location.isNewLocation)
        assertEquals(0, result.estimation.predictedWaitSec)
        val matching = requireNotNull(result.matching)
        assertFalse(matching.requiresUserConfirmation)
        assertTrue(matching.topCandidates.isEmpty())
    }

    @Test
    fun overrideReadsUpdatedCounterAndEstimateWithoutMatchingBlock() {
        val result = readResponse<ResolveEstimateData>(
            """
            {
              "report_id":42,
              "location":{"id":9,"name":"Quầy B","category_id":"FNB_DRINK",
                "avg_service_sec":30,"sample_count":5,"is_new_location":false},
              "estimation":{"ai_count":4,"confirmed_count":5,"predicted_wait_sec":150,"crowd_level":"HIGH"}
            }
            """
        )

        assertEquals(42, result.reportId)
        assertEquals("Quầy B", result.location.name)
        assertEquals(5, result.estimation.confirmedCount)
        assertEquals(150, result.estimation.predictedWaitSec)
        assertNull(result.matching)
        assertNull(result.location.distanceMeters)
    }

    @Test
    fun nearbyAndHistoryReadPredictedWait() {
        val nearby = readResponse<NearbyLocationsData>(
            """{"total":1,"locations":[{"id":7,"latest_status":{"report_id":42,"predicted_wait_sec":300}}]}"""
        )
        val history = readResponse<LocationHistoryData>(
            """{"location":{"id":7,"category_id":"ADMIN_DESK"},"history":[{"id":42,"predicted_wait_sec":300}]}"""
        )

        assertEquals(300, nearby.locations.single().latestReport?.estimatedWaitSec)
        assertEquals("ADMIN_DESK", history.location?.categoryId)
        assertEquals(300, history.history.single().estimatedWaitSec)
    }

    @Test
    fun feedbackReadsUpdatedAverageServiceTime() {
        val result = readResponse<FeedbackData>(
            """
            {"feedback_id":1,"report_id":42,"location_id":7,"actual_wait_sec":240,
              "predicted_wait_sec":300,"previous_avg_service_sec":60,"new_avg_service_sec":57.6}
            """
        )

        assertEquals(300, result.predictedWaitSec)
        assertEquals(57.6, result.updatedAvgServiceSec, 0.0)
    }

    private fun assertJsonEquals(expected: String, value: Any) {
        assertEquals(JsonParser.parseString(expected), gson.toJsonTree(value))
    }

    private inline fun <reified T> readResponse(data: String): T {
        val type = object : TypeToken<ApiResponse<T>>() {}.type
        val response = gson.fromJson<ApiResponse<T>>(
            """{"success":true,"message":"OK","data":$data}""",
            type
        )
        return requireNotNull(response.data)
    }
}
