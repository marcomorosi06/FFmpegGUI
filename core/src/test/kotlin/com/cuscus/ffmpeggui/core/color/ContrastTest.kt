package com.cuscus.ffmpeggui.core.color

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Colours that can be read on each other (issue #48). */
class ContrastTest {

    private val black = 0xFF000000.toInt()
    private val white = 0xFFFFFFFF.toInt()

    @Test
    fun `the ends of the scale, in either order`() {
        assertEquals(21.0, Contrast.ratio(black, white), 1e-6)
        assertEquals(21.0, Contrast.ratio(white, black), 1e-6)
        assertEquals(1.0, Contrast.ratio(0xFF336699.toInt(), 0xFF336699.toInt()), 1e-9)
    }

    @Test
    fun `a known pair`() {
        // The lightest grey that passes WCAG AA on white.
        assertEquals(4.54, Contrast.ratio(0xFF767676.toInt(), white), 0.01)
    }

    @Test
    fun `dark text on a dark green row is told`() {
        val text = 0xFF161D1B.toInt()
        assertFalse(Contrast.allReadable(listOf(text to white, text to 0xFF1F4D2B.toInt())))
        assertTrue(Contrast.allReadable(listOf(text to white, text to 0xFFCCE8E2.toInt())))
    }
}
