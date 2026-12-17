package com.example.queuelens.app.ui.insights

/** All lanes start idle. A partial last wave still needs a full service interval. */
internal data class QueueTwin(val people: Int, val seconds: Int, val counters: Int) {
    init {
        require(people in 0..30 && seconds in 15..180 && counters in 1..3)
    }

    val waves get() = (people + counters - 1) / counters
    val completionSeconds get() = waves * seconds

    fun percentageChangeFrom(baseline: QueueTwin): Double? {
        val original = baseline.completionSeconds
        return if (original == 0) null else (completionSeconds - original) * 100.0 / original
    }

    companion object {
        val baseline = QueueTwin(8, 60, 1)
    }
}

internal fun duration(seconds: Int) = when {
    seconds < 0 -> "Chưa đủ dữ liệu"
    seconds < 60 -> "$seconds giây"
    seconds % 60 == 0 -> "${seconds / 60} phút"
    else -> "${seconds / 60} phút ${seconds % 60} giây"
}
