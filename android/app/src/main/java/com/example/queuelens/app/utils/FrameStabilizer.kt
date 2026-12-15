package com.example.queuelens.app.utils

//Bộ lọc trung vị (Median Filter) trên cửa sổ trượt N khung hình liên tiếp giúp ổn định số người đếm được khi đối tượng đứng sát ngưỡng tin cậy.
class FrameStabilizer(
    private val windowSize: Int = Constants.FRAME_STABILIZER_WINDOW
) {
    private val history = ArrayDeque<Int>()

    @Synchronized
    fun addAndGetStabilizedCount(rawCount: Int): Int {
        if (history.size >= windowSize) {
            history.removeFirst()
        }
        history.addLast(rawCount.coerceAtLeast(0))

        val sorted = history.sorted()
        return sorted[sorted.size / 2]
    }

    @Synchronized
    fun reset() {
        history.clear()
    }
}