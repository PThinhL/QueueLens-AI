package com.example.queuelens.app.ui.nearby

import org.junit.Assert.assertEquals
import org.junit.Test

class DemoComparisonTest {
    @Test fun tiedMinimumIncludesEveryMatchingCounter() {
        val result = DemoComparison(listOf(7, 2, 4, 2), 45)
        assertEquals(90, result.minimum)
        assertEquals(listOf(1, 3), result.shortestIndices)
        assertEquals(listOf(0, 1, 2), DemoComparison(listOf(0, 0, 0), 15).shortestIndices)
    }

    @Test fun allCountersUseTheSameSelectedDuration() {
        val queues = listOf(8, 5, 3, 6)
        assertEquals(listOf(120, 75, 45, 90), DemoComparison(queues, 15).waits)
        val slower = DemoComparison(queues, 180)
        assertEquals(540, slower.minimum)
        assertEquals(listOf(2), slower.shortestIndices)
    }
}
