package com.example.queuelens.app.ui.nearby

import com.example.queuelens.app.data.model.response.LatestReportDto
import com.example.queuelens.app.data.model.response.NearbyLocationItem
import com.google.gson.Gson
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ReportFreshnessTest {
    @Test fun staleZeroIsNotALiveObservation() {
        val latest = Gson().fromJson(
            """{"latest_status":{"confirmed_count":0,"predicted_wait_sec":0,"crowd_level":"LOW","minutes_ago":141,"is_stale":true}}""",
            NearbyLocationItem::class.java
        ).latestReport
        assertTrue(latest.unavailableReason()!!.contains("141 phút"))
    }

    @Test fun serverDeterminesFreshnessIncludingBoundary() {
        assertNull(LatestReportDto(minutesAgo = 15, isStale = false).unavailableReason())
        assertNull(LatestReportDto(minutesAgo = 0, isStale = false).unavailableReason())
        assertTrue(LatestReportDto(minutesAgo = 16, isStale = true).unavailableReason()!!.contains("đã cũ"))
        assertTrue(LatestReportDto(isStale = true).unavailableReason()!!.contains("đã cũ"))
    }

    @Test fun absentOrIncompleteMetadataNeverClaimsCurrentWait() {
        assertEquals("Chưa có dữ liệu mới", LatestReportDto(minutesAgo = 1).unavailableReason())
        assertEquals("Chưa có dữ liệu mới", LatestReportDto(isStale = false).unavailableReason())
        assertTrue(null.unavailableReason()!!.contains("Chưa có dữ liệu"))
    }
}
