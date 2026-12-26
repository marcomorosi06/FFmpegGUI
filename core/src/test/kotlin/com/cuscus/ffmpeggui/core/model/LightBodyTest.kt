package com.cuscus.ffmpeggui.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** What an effect that is not only light hides of the picture behind it. */
class LightBodyTest {

    private val fire = LightBody(1f, 0f, 0f)
    private val paper = LightBody(1.35f, 1.35f, 1.35f)

    /** What shows where a light [e] with [body] lies on [picture] (red, green, blue, 0 to 1): the sum of the export and of the preview. */
    private fun laid(e: FloatArray, picture: FloatArray, body: LightBody?): FloatArray {
        val hidden = body?.opacity(e[0], e[1], e[2]) ?: 0f
        return FloatArray(3) { k -> (picture[k] * (1f - hidden)).let { it + e[k] * (1f - it) } }
    }

    @Test
    fun `flames keep their colour on a white picture, where light alone would leave it white`() {
        val white = floatArrayOf(1f, 1f, 1f)
        val orange = floatArrayOf(1f, 0.48f, 0.06f)
        laid(orange, white, null).forEach { assertEquals(1f, it, 1e-6f) }
        laid(orange, white, fire).forEachIndexed { k, v -> assertEquals(orange[k], v, 0.05f) }
    }

    @Test
    fun `paper is itself on any picture, on its dull side too`() {
        for (picture in listOf(floatArrayOf(1f, 1f, 1f), floatArrayOf(0.99f, 0.77f, 0.32f), floatArrayOf(0f, 0f, 0f))) {
            for (piece in listOf(floatArrayOf(1f, 0.2f, 0.32f), floatArrayOf(0.5f, 0.1f, 0.16f), floatArrayOf(0.12f, 0.62f, 1f), floatArrayOf(0.125f, 0.43f, 0.2f))) {
                laid(piece, picture, paper).forEachIndexed { k, v -> assertEquals(piece[k], v, 0.03f) }
            }
        }
    }

    @Test
    fun `where there is no light, or next to none, nothing is hidden`() {
        assertEquals(0f, fire.opacity(0f, 0f, 0f), 0f)
        // What the compression leaves on the black round a piece of paper: a few levels in 255.
        assertEquals(0f, paper.opacity(3 / 255f, 2 / 255f, 2 / 255f), 0f)
        assertTrue(paper.opacity(0.2f, 0.2f, 0.2f) > 0.7f)
    }

    @Test
    fun `the preview's matrix makes black of that opacity`() {
        for (body in listOf(fire, paper, LightBody(0.42f, 0.42f, 0.42f), LightBody(1.5f, -0.4f, 0f))) {
            for (colour in listOf(0xFF000000L, 0xFFFF7A0FL, 0xFF401004L, 0xFF7F7F7FL, 0xFFFFFFFFL, 0xFF030202L)) {
                val matrix = body.matrix()
                // Black: nothing in the rows of red, green and blue.
                assertTrue(matrix.take(15).all { it == 0f })
                val (r, g, b) = listOf(16, 8, 0).map { ((colour shr it) and 0xFF).toFloat() }
                val made = (matrix[15] * r + matrix[16] * g + matrix[17] * b + matrix[18] * 255f + matrix[19]).coerceIn(0f, 255f)
                assertEquals(body.opacity(r / 255f, g / 255f, b / 255f) * 255f, made, 1e-2f)
            }
        }
    }

    @Test
    fun `a body is told by three shares`() {
        assertEquals(LightBody(1f, 0.5f, 0f), LightBody.of(listOf(1f, 0.5f, 0f)))
        assertNull(LightBody.of(emptyList()))
        assertNull(LightBody.of(listOf(1f, 1f)))
        assertNull(LightBody.of(listOf(1f, Float.NaN, 0f)))
    }
}
