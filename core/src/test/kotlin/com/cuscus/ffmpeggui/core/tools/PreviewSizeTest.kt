package com.cuscus.ffmpeggui.core.tools

import org.junit.Assert.assertEquals
import org.junit.Test

/** How much of the window the preview may take (issue #46). */
class PreviewSizeTest {

    @Test
    fun `a share is kept within bounds, nonsense gives the default`() {
        assertEquals(PreviewSize.MIN, PreviewSize.clamp(0f), 0f)
        assertEquals(PreviewSize.MAX, PreviewSize.clamp(2f), 0f)
        assertEquals(0.5f, PreviewSize.clamp(0.5f), 0f)
        assertEquals(PreviewSize.DEFAULT, PreviewSize.clamp(Float.NaN), 0f)
        assertEquals(PreviewSize.DEFAULT, PreviewSize.clamp(Float.POSITIVE_INFINITY), 0f)
    }

    @Test
    fun `steps move by a twentieth and stop at the bounds`() {
        assertEquals(0.5f, PreviewSize.stepped(0.45f, 1), 1e-5f)
        assertEquals(0.4f, PreviewSize.stepped(0.45f, -1), 1e-5f)
        assertEquals(PreviewSize.MAX, PreviewSize.stepped(PreviewSize.MAX, 1), 0f)
        assertEquals(PreviewSize.MIN, PreviewSize.stepped(PreviewSize.MIN, -3), 0f)
    }
}
