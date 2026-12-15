package com.cuscus.ffmpeggui.core.tools

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The "add" buttons above the tool row (issue #46). */
class AddButtonsTest {

    @Test
    fun `never set shows the defaults, set to none shows none`() {
        assertEquals(AddButtons.DEFAULT, AddButtons.decode(null))
        assertEquals(emptyList<String>(), AddButtons.decode(""))
        assertEquals("", AddButtons.encode(emptyList()))
        assertEquals(emptyList<String>(), AddButtons.decode(AddButtons.encode(emptyList())))
    }

    @Test
    fun `stored buttons are cleaned up and come back in order`() {
        assertEquals(listOf("SOUND", "MEDIA"), AddButtons.decode("SOUND, MEDIA"))
        assertEquals(listOf("TEXT"), AddButtons.decode("TEXT,TEXT,evil;rm,,PIC TURE"))
        assertEquals(AddButtons.MAX, AddButtons.decode(AddButtons.ALL.joinToString(",")).size)
        val chosen = listOf("EFFECT", "TEXT", "SHAPE")
        assertEquals(chosen, AddButtons.decode(AddButtons.encode(chosen)))
    }

    @Test
    fun `toggling adds at the end, takes out, stops when full, ignores unknown keys`() {
        assertEquals(listOf("TEXT", "SHAPE"), AddButtons.toggled(listOf("TEXT"), "SHAPE"))
        assertEquals(listOf("TEXT"), AddButtons.toggled(listOf("TEXT", "SHAPE"), "SHAPE"))
        assertEquals(AddButtons.DEFAULT, AddButtons.toggled(AddButtons.DEFAULT, "SHAPE"))
        assertFalse(AddButtons.canAdd(AddButtons.DEFAULT))
        assertTrue(AddButtons.canAdd(emptyList()))
        assertEquals(listOf("TEXT"), AddButtons.toggled(listOf("TEXT"), "COLOR"))
    }

    @Test
    fun `moving stays inside the list`() {
        val chosen = listOf("MEDIA", "TEXT", "SOUND")
        assertEquals(listOf("TEXT", "MEDIA", "SOUND"), AddButtons.moved(chosen, "TEXT", -1))
        assertEquals(listOf("MEDIA", "SOUND", "TEXT"), AddButtons.moved(chosen, "TEXT", 5))
        assertEquals(chosen, AddButtons.moved(chosen, "MEDIA", -1))
        assertEquals(chosen, AddButtons.moved(chosen, "SHAPE", 1))
    }

    @Test
    fun `an editor shows what it offers, and the row leaves out what is shown`() {
        assertEquals(listOf("MEDIA", "SOUND"), AddButtons.shown(AddButtons.DEFAULT, listOf("MEDIA", "SOUND")))
        assertEquals("ADD_TEXT", AddButtons.toolKey("TEXT"))
        assertEquals("ADD_IMAGE", AddButtons.toolKey("PICTURE"))
        assertNull(AddButtons.toolKey("MEDIA"))
        // Every button but MEDIA stands for one item of the tool row.
        assertEquals(AddButtons.ALL.size - 1, AddButtons.ALL.mapNotNull(AddButtons::toolKey).distinct().size)
    }
}
