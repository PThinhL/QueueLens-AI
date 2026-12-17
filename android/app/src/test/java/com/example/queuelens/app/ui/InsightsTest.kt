package com.example.queuelens.app.ui

import com.example.queuelens.app.data.model.response.*
import com.example.queuelens.app.ui.insights.QueueTwin
import com.example.queuelens.app.ui.nearby.freshnessLabel
import com.example.queuelens.app.ui.scanner.explanation
import com.example.queuelens.app.ui.scanner.waitExplanation
import com.google.gson.Gson
import org.junit.Assert.*
import org.junit.Test

class InsightsTest {
    @Test fun signedPercentageUsesBaselineAndRejectsZeroDenominator() {
        val original = QueueTwin.baseline
        val empty = original.copy(people = 0)
        assertNull(original.percentageChangeFrom(empty))
        assertNull(empty.percentageChangeFrom(empty))
        assertEquals(-100.0, empty.percentageChangeFrom(original)!!, 0.0)
        assertEquals(0.0, original.percentageChangeFrom(original)!!, 0.0)
        assertEquals(1025.0, QueueTwin(30, 180, 1).percentageChangeFrom(original)!!, 0.0)
        assertEquals(-43.75, QueueTwin(11, 45, 2).percentageChangeFrom(original)!!, 0.0)
    }

    @Test fun fullAndPartialWaves() {
        assertEquals(0, QueueTwin(0, 15, 3).completionSeconds)
        assertEquals(15, QueueTwin(1, 15, 3).completionSeconds)
        assertEquals(90, QueueTwin(6, 45, 3).completionSeconds)
        assertEquals(135, QueueTwin(7, 45, 3).completionSeconds)
        assertEquals(5400, QueueTwin(30, 180, 1).completionSeconds)
    }

    @Test fun invalidInputsRejected() {
        for ((n, s, c) in listOf(Triple(-1,15,1), Triple(31,15,1), Triple(1,14,1),
            Triple(1,181,1), Triple(1,15,0), Triple(1,15,4))) {
            assertTrue(runCatching { QueueTwin(n, s, c) }.exceptionOrNull() is IllegalArgumentException)
        }
    }

    private val counter = NearbyLocationItem(id = 5, name = "A", activeCounters = 2,
        avgServiceSec = 45.0, sampleCount = 4, latestReport = LatestReportDto(confirmedCount = 20))

    @Test fun photoUsesConfirmedCountAndRoundsSecondsInsteadOfWaves() {
        val text = waitExplanation(counter, 8, 3)
        assertTrue(text.contains("AI phát hiện · 8"))
        assertTrue(text.contains("3 × 45 ÷ 2 ≈ 1 phút 8 giây"))
        assertTrue(text.contains("4 mẫu"))
        assertTrue(text.contains("tham khảo"))
        assertTrue(waitExplanation(counter, 2, 0).contains("≈ 0 giây"))
    }

    @Test fun missingInputsNeverInventServiceData() {
        assertTrue(waitExplanation(counter.copy(avgServiceSec = Double.NaN), null, 2).endsWith("Chưa đủ dữ liệu"))
        assertTrue(waitExplanation(counter.copy(activeCounters = 0), 9, 3).endsWith("Chưa đủ dữ liệu"))
    }

    @Test fun liveUsesReportedResultAndOriginEvenWhenRecalculationDiffers() {
        val data = Gson().fromJson("""{"report_id":1,"location":{"id":1,"name":"A","category_id":"TEST","avg_service_sec":45,
            "active_counters":2,"inheritance_source":{"type":"CATEGORY_DEFAULT"}},
            "estimation":{"ai_count":8,"confirmed_count":3,"predicted_wait_sec":70}}""", ResolveEstimateData::class.java)
        val text = data.explanation()
        assertTrue(text.contains("trực tiếp"))
        assertTrue(text.contains("mặc định"))
        assertTrue(text.contains("chưa khớp"))
        assertTrue(text.endsWith("1 phút 10 giây"))
        assertTrue(data.copy(location = data.location.copy(activeCounters = null)).explanation().contains("Chưa đủ"))
    }

    @Test fun freshnessUsesServerDecision() {
        assertEquals("Chưa đủ dữ liệu", null.freshnessLabel())
        assertEquals("Chưa đủ dữ liệu", LatestReportDto(isStale = false).freshnessLabel())
        assertTrue(LatestReportDto(isStale = true, minutesAgo = 1).freshnessLabel().startsWith("Dữ liệu đã cũ"))
        assertTrue(LatestReportDto(isStale = false, minutesAgo = 20).freshnessLabel().startsWith("Dữ liệu mới"))
    }
}
