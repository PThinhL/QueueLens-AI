package com.example.queuelens.app.ui.scanner

import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.RectF
import android.net.Uri
import android.view.ContextThemeWrapper
import android.view.LayoutInflater
import android.view.View.MeasureSpec
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.isVisible
import androidx.exifinterface.media.ExifInterface
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.queuelens.app.databinding.FragmentScannerBinding
import com.example.queuelens.app.ml.DetectionResult
import com.example.queuelens.app.ml.FrameDetectionOutput
import com.example.queuelens.app.ml.PeopleDetectorHelper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class GalleryInstrumentedTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext

    @Test fun scannerInsetsDoNotAccumulateOrResizePreview() {
        instrumentation.runOnMainSync {
            for ((width, height) in listOf(320 to 470, 412 to 810, 700 to 260)) {
                val landscape = width > height
                val config = Configuration(context.resources.configuration).apply {
                    orientation = if (landscape) Configuration.ORIENTATION_LANDSCAPE
                        else Configuration.ORIENTATION_PORTRAIT
                }
                val themed = ContextThemeWrapper(context.createConfigurationContext(config),
                    com.google.android.material.R.style.Theme_Material3_DayNight_NoActionBar)
                val ui = FragmentScannerBinding.inflate(LayoutInflater.from(themed))
                val dp = themed.resources.displayMetrics.density
                fun px(value: Int) = (value * dp).toInt()
                ui.applyScannerInsets()
                val insets = WindowInsetsCompat.Builder()
                    .setInsets(WindowInsetsCompat.Type.systemBars(), Insets.of(0, px(24), 0, px(24)))
                    .setInsets(WindowInsetsCompat.Type.displayCutout(),
                        if (landscape) Insets.of(px(48), 0, 0, 0) else Insets.of(0, px(52), 0, 0))
                    .build()
                repeat(2) { ViewCompat.dispatchApplyWindowInsets(ui.safeControls, insets) }
                ui.overlayView.isVisible = false
                ui.bottomControlCard.btnCaptureEstimate.isVisible = false
                ui.bottomControlCard.galleryActions.isVisible = true
                ui.galleryOverlay.showPhoto(Bitmap.createBitmap(320, 240, Bitmap.Config.ARGB_8888))
                ui.root.measure(MeasureSpec.makeMeasureSpec(px(width), MeasureSpec.EXACTLY),
                    MeasureSpec.makeMeasureSpec(px(height), MeasureSpec.EXACTLY))
                ui.root.layout(0, 0, px(width), px(height))
                assertTrue(ui.header.btnCamera.height >= px(48))
                assertTrue(ui.bottomControlCard.btnIncrementCount.height >= px(48))
                assertTrue(ui.bottomControlCard.btnDecrementCount.width >= px(48))
                assertEquals(px(height), ui.previewView.height)
                assertEquals(if (landscape) px(24) else px(52), ui.safeControls.paddingTop)
                assertEquals(0, ui.safeControls.paddingBottom)
                assertTrue(ui.header.sourceBar.top >= px(8))
                assertTrue(ui.header.btnCamera.right < ui.header.btnGallery.left)
                assertTrue(ui.header.topControlsBar.top >= ui.header.sourceBar.bottom)
                assertTrue(ui.header.secondControlsBar.top >= ui.header.topControlsBar.bottom)
                assertTrue(ui.galleryOverlay.height > 0)
                if (landscape) {
                    assertTrue(ui.galleryOverlay.left >= px(48))
                    assertTrue(ui.galleryOverlay.right <= requireNotNull(ui.sidePanel).left)
                    val cameraRoi = ui.overlayView.getNormalizedRoi()
                    assertTrue(cameraRoi.right * ui.root.width <= requireNotNull(ui.sidePanel).left)
                } else {
                    assertTrue(ui.galleryOverlay.top >= ui.header.root.bottom)
                    assertTrue(ui.galleryOverlay.bottom <= ui.bottomControlCard.root.top)
                }
            }
        }
    }

    @Test fun rotatedSampleIsReadableByEfficientDet() {
        val file = File.createTempFile("gallery", ".jpg", context.cacheDir)
        val detector = PeopleDetectorHelper(context)
        try {
            val source = Bitmap.createBitmap(3072, 1024, Bitmap.Config.ARGB_8888)
            file.outputStream().use { source.compress(Bitmap.CompressFormat.JPEG, 90, it) }
            source.recycle()
            ExifInterface(file).apply {
                setAttribute(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_ROTATE_90.toString())
                saveAttributes()
            }
            val photo = decodeGalleryImage(context.contentResolver, Uri.fromFile(file))
            assertEquals(512, photo.width)
            assertEquals(1536, photo.height)
            assertNull(detector.lastInitError)
            assertEquals(0, detector.detectFromBitmap(photo).countedPeople)
            photo.recycle()
        } finally {
            detector.close()
            file.delete()
        }
    }

    @Test fun manualCountSurvivesReanalysisButNotNewRegionOrSource() {
        instrumentation.runOnMainSync {
            val model = ScannerViewModel(context.applicationContext as android.app.Application)
            val full = RectF(0f, 0f, 1f, 1f)
            model.beginSource(true)
            model.setGalleryCount(10, full)
            repeat(5) { model.decrementConfirmedCount() }
            model.resumePhoto()
            model.setGalleryCount(10, RectF(full))
            assertEquals(10, model.stabilizedAiCount.value)
            assertEquals(5, model.confirmedCount.value)
            assertTrue(!model.session.canReport)
            model.setGalleryCount(4, RectF(0f, 0f, .5f, 1f))
            assertEquals(4, model.confirmedCount.value)
            model.incrementConfirmedCount()
            model.resetManualAdjustment()
            assertEquals(4, model.confirmedCount.value)
            model.beginSource(true)
            model.setGalleryCount(2, full)
            assertEquals(2, model.confirmedCount.value)
            model.beginSource(false)
            assertEquals(0, model.confirmedCount.value)
            assertTrue(!model.session.canReport)
        }
    }

    @Test fun decodedDuplicatesCollapseWhileAdjacentPeopleSurvive() {
        val detector = PeopleDetectorHelper(context)
        try {
            // Two different anchors predict the same person after applying unit offsets.
            val anchors = floatArrayOf(.5f, .3f, .5f, .2f, .5f, .4f, .25f, .2f)
            val first = com.example.queuelens.app.ml.decodePersonBox(anchors, 0, 0f, 0f, 0f, 0f)
            val second = com.example.queuelens.app.ml.decodePersonBox(anchors, 4, 0f, -.5f, kotlin.math.ln(2f), 0f)
            assertEquals(.2f, second.left, .0001f)
            assertEquals(.75f, second.bottom, .0001f)
            val kept = detector.applyNms(listOf(
                PeopleDetectorHelper.RawCandidate(first, .55f),
                PeopleDetectorHelper.RawCandidate(second, .92f),
                PeopleDetectorHelper.RawCandidate(RectF(.33f, .25f, .53f, .75f), .70f)
            ), .40f, 30)
            assertEquals(listOf(.92f, .70f), kept.map { it.score })
            val left = PeopleDetectorHelper.RawCandidate(RectF(.1f, .1f, .3f, .9f), .8f)
            val right = PeopleDetectorHelper.RawCandidate(RectF(.35f, .1f, .55f, .9f), .7f)
            val span = PeopleDetectorHelper.RawCandidate(RectF(.18f, .1f, .48f, .9f), .3f)
            val child = PeopleDetectorHelper.RawCandidate(RectF(.23f, .55f, .43f, .95f), .25f)
            assertEquals(listOf(left, right, child),
                detector.applyNms(listOf(span, left, right, child), .40f, 30))
            assertEquals(listOf(left, span), detector.applyNms(listOf(span, left), .40f, 30))
            val partial = span.copy(box = RectF(.17f, .1f, .44f, .9f))
            assertEquals(listOf(left, right), detector.applyNms(listOf(left, right, partial), .40f, 30))
            val separate = span.copy(box = RectF(.24f, .1f, .42f, .9f))
            assertEquals(3, detector.applyNms(listOf(left, right, separate), .40f, 30).size)
        } finally {
            detector.close()
        }
    }

    @Test fun overlappingBoxesAreCountedByCenterWithoutLosingExcludedBoxes() {
        val boxes = listOf(
            DetectionResult(RectF(.1f, .2f, .6f, .8f), .8f, "person", true),
            DetectionResult(RectF(.4f, .2f, .9f, .8f), .7f, "person", true)
        )
        val region = FrameDetectionOutput(boxes, 2, 2, 10).inRegion(RectF(0f, 0f, .5f, 1f))
        assertEquals(1, region.countedPeople)
        assertEquals(listOf(true, false), region.detections.map { it.isInsideRoi })
        assertEquals(2, region.inRegion(RectF(0f, 0f, 1f, 1f)).countedPeople)
    }

    @Test fun photoAndOverlayFitBetweenControlsInBothOrientations() {
        instrumentation.runOnMainSync {
            val themed = ContextThemeWrapper(context, com.google.android.material.R.style.Theme_Material3_DayNight_NoActionBar)
            val ui = FragmentScannerBinding.inflate(LayoutInflater.from(themed))
            for ((w, h) in listOf(640 to 320, 320 to 640)) {
                ui.galleryOverlay.showPhoto(Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888))
                ui.root.measure(MeasureSpec.makeMeasureSpec(1080, MeasureSpec.EXACTLY),
                    MeasureSpec.makeMeasureSpec(2000, MeasureSpec.EXACTLY))
                ui.root.layout(0, 0, 1080, 2000)
                with(ui.galleryOverlay) {
                    assertTrue(width > 0 && height > 0)
                    assertEquals(w.toFloat() / h, width.toFloat() / height, .01f)
                    if (ui.sidePanel == null) {
                        assertTrue(top >= ui.header.root.bottom && bottom <= ui.bottomControlCard.root.top)
                    } else {
                        assertTrue(right <= requireNotNull(ui.sidePanel).left)
                    }
                }
            }
        }
    }
}
