package com.example.queuelens.app.ui.scanner

import com.example.queuelens.app.data.model.response.NearbyLocationItem
import com.example.queuelens.app.ml.acceptPersonScore
import com.example.queuelens.app.utils.Constants

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GalleryAnalysisTest {
    @Test fun confidenceUsesOneInclusiveProbabilityThreshold() {
        val threshold = Constants.CONFIDENCE_THRESHOLD
        assertEquals(.15f, threshold, 0f)
        for (score in listOf(.09f, .14999f, Float.NaN, Float.POSITIVE_INFINITY, 1.01f)) {
            assertFalse(acceptPersonScore(score, threshold))
        }
        assertTrue(acceptPersonScore(.15f, threshold))
        assertTrue(acceptPersonScore(.9f, threshold))
        assertFalse(acceptPersonScore(.24f, .25f))
    }

    @Test fun referenceUsesSelectedCounterAndCorrectedCountOnly() {
        val counter = NearbyLocationItem(id = 1, name = "A", activeCounters = 2, avgServiceSec = 45.0)
        assertEquals(225, referenceWaitSeconds(10, counter))
        assertEquals(113, referenceWaitSeconds(5, counter))
        assertEquals(0, referenceWaitSeconds(0, counter))
        assertEquals(null, referenceWaitSeconds(5, counter.copy(id = 0)))
        assertEquals(null, referenceWaitSeconds(5, counter.copy(activeCounters = 0)))
        assertEquals(null, referenceWaitSeconds(5, counter.copy(avgServiceSec = Double.NaN)))
    }

    @Test fun samplingBoundsBothOrientationsAndAvoidsOverflow() {
        assertEquals(1, gallerySampleSize(2048, 1024))
        assertEquals(2, gallerySampleSize(1024, 2049))
        assertEquals(4, gallerySampleSize(7680, 4320))
        assertEquals(1048576, gallerySampleSize(1, Int.MAX_VALUE))
    }

    @Test(expected = IllegalArgumentException::class)
    fun corruptBoundsAreRejected() {
        gallerySampleSize(-1, 0)
    }

    @Test fun galleryNeverAcceptsCameraResultsOrAllowsReports() {
        val session = ScanSession()
        session.begin(gallery = false)
        val camera = session.generation
        assertTrue(session.acceptCameraFrame(camera))
        assertTrue(session.canReport)
        session.begin(gallery = true)
        assertFalse(session.acceptCameraFrame(camera))
        assertFalse(session.acceptCameraFrame(session.generation))
        assertFalse(session.canReport)
    }

    @Test fun returningToCameraRequiresAFreshFrame() {
        val session = ScanSession()
        session.begin(gallery = false)
        val stale = session.generation
        session.begin(gallery = true)
        session.begin(gallery = false)
        assertFalse(session.acceptCameraFrame(stale))
        assertFalse(session.canReport)
        assertTrue(session.acceptCameraFrame(session.generation))
        assertTrue(session.canReport)
    }
}
