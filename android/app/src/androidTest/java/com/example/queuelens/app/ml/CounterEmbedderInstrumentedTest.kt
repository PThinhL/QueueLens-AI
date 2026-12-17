package com.example.queuelens.app.ml

import android.graphics.Bitmap
import android.graphics.Color
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.math.sqrt

@RunWith(AndroidJUnit4::class)
class CounterEmbedderInstrumentedTest {
    @Test
    fun packagedModelProducesUnitEmbeddingFromRotatedBitmap() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val width = 320
        val height = 240
        val pixels = IntArray(width * height) { index ->
            val x = index % width
            val y = index / width
            Color.rgb(x * 255 / width, y * 255 / height, (x + y) % 256)
        }
        val bitmap = Bitmap.createBitmap(pixels, width, height, Bitmap.Config.ARGB_8888)
        val embedder = CounterEmbedderHelper(context)
        try {
            val embedding = embedder.extractEmbedding(bitmap, rotationDegrees = 90)
            assertNotNull("Expected an embedding from the packaged MobileNetV3-Small model", embedding)
            assertEquals(1024, embedding!!.size)
            assertTrue(embedding.all { it.isFinite() })
            assertEquals(1.0, sqrt(embedding.sumOf { it.toDouble() * it }), 1e-6)
        } finally {
            embedder.close()
            bitmap.recycle()
        }
    }
}
