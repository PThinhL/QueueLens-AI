package com.example.queuelens.app.ml

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class CounterEmbeddingTest {
    @Test
    fun pixelsArePackedAsFloatRgbInTheModelInputRange() {
        val input = counterRgbInput(intArrayOf(0x7FFF8000, 0x000000FF))

        assertEquals(1f, input.getFloat(), 0f)
        assertEquals(128f / 255f, input.getFloat(), 0f)
        assertEquals(0f, input.getFloat(), 0f)
        assertEquals(0f, input.getFloat(), 0f)
        assertEquals(0f, input.getFloat(), 0f)
        assertEquals(1f, input.getFloat(), 0f)
        assertEquals(0, input.remaining())
    }

    @Test
    fun modelOutputIsL2Normalized() {
        val output = FloatArray(1024).apply {
            this[0] = 3f
            this[1] = -4f
        }

        val embedding = normalizeCounterEmbedding(output)

        assertNotNull(embedding)
        assertEquals(1024, embedding!!.size)
        assertEquals(0.6f, embedding[0], 1e-6f)
        assertEquals(-0.8f, embedding[1], 1e-6f)
        assertEquals(1.0, embedding.sumOf { it.toDouble() * it }, 1e-6)
    }

    @Test
    fun malformedModelOutputIsRejected() {
        assertNull(normalizeCounterEmbedding(FloatArray(1280) { 1f }))
        assertNull(normalizeCounterEmbedding(FloatArray(1024)))
        assertNull(normalizeCounterEmbedding(FloatArray(1024) { Float.NaN }))
        assertNull(normalizeCounterEmbedding(FloatArray(1024) { Float.POSITIVE_INFINITY }))
    }
}
