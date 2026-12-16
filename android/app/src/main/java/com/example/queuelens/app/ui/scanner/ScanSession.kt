package com.example.queuelens.app.ui.scanner

/** Only a fresh CameraX frame can unlock live reporting after a source change. */
internal class ScanSession {
    @Volatile var generation = 0L
        private set
    var gallery = false
        private set
    var canReport = false
        private set

    fun begin(gallery: Boolean) {
        this.gallery = gallery
        canReport = false
        generation++
    }

    fun acceptCameraFrame(token: Long): Boolean {
        if (gallery || generation != token) return false
        canReport = true
        return true
    }
}
