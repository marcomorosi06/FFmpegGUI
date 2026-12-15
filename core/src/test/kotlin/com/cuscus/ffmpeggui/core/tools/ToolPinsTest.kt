package com.cuscus.ffmpeggui.core.tools

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The tools pinned to the start of the tool row (issue #46). */
class ToolPinsTest {

    private val row = listOf("SPLIT", "TRIM_ALL", "COLOR", "SPEED", "", "COMMAND")

    @Test
    fun `pinned tools come first, in the order pinned, the others keep theirs`() {
        assertEquals(listOf("SPEED", "SPLIT", "TRIM_ALL", "COLOR", "", "COMMAND") to 1, ToolPins.ordered(row, listOf("SPEED"), { it }))
        assertEquals(
            listOf("COMMAND", "COLOR", "SPLIT", "TRIM_ALL", "SPEED", "") to 2,
            ToolPins.ordered(row, listOf("COMMAND", "COLOR"), { it }),
        )
    }

    @Test
    fun `a pin the row does not have is skipped, nothing pinned leaves the row as it is`() {
        assertEquals(listOf("COLOR", "SPLIT", "TRIM_ALL", "SPEED", "", "COMMAND") to 1, ToolPins.ordered(row, listOf("SOUND_EQ", "COLOR"), { it }))
        assertEquals(row to 0, ToolPins.ordered(row, emptyList(), { it }))
        // An item with no key is never taken for a pin.
        assertEquals(row to 0, ToolPins.ordered(row, listOf(""), { it }))
    }

    @Test
    fun `pinning adds at the end, again unpins, a full list takes no more`() {
        val one = ToolPins.toggled(emptyList(), "COLOR")
        assertEquals(listOf("COLOR"), one)
        assertEquals(listOf("COLOR", "SPEED"), ToolPins.toggled(one, "SPEED"))
        assertEquals(emptyList<String>(), ToolPins.toggled(one, "COLOR"))
        val full = (1..ToolPins.MAX).map { "T$it" }
        assertFalse(ToolPins.canPin(full))
        assertEquals(full, ToolPins.toggled(full, "MORE"))
        assertEquals(full - "T3", ToolPins.toggled(full, "T3"))
        // No key: nothing changes.
        assertEquals(one, ToolPins.toggled(one, ""))
        assertEquals(one, ToolPins.toggled(one, "a,b"))
    }

    @Test
    fun `moving stays inside the list`() {
        val pins = listOf("A", "B", "C")
        assertEquals(listOf("B", "A", "C"), ToolPins.moved(pins, "B", -1))
        assertEquals(listOf("A", "C", "B"), ToolPins.moved(pins, "B", 1))
        assertEquals(pins, ToolPins.moved(pins, "A", -1))
        assertEquals(pins, ToolPins.moved(pins, "C", 5))
        assertEquals(listOf("C", "A", "B"), ToolPins.moved(pins, "C", -9))
        assertEquals(pins, ToolPins.moved(pins, "Z", 1))
    }

    @Test
    fun `stored as one line and read back safely`() {
        val pins = listOf("COLOR", "SOUND_EQ", "ADD_TEXT")
        assertEquals("COLOR,SOUND_EQ,ADD_TEXT", ToolPins.encode(pins))
        assertEquals(pins, ToolPins.decode(ToolPins.encode(pins)))
        assertEquals(emptyList<String>(), ToolPins.decode(null))
        assertEquals(emptyList<String>(), ToolPins.decode(""))
        // Whatever is not a key goes, and repeats, and what is past the limit.
        assertEquals(listOf("COLOR", "SPEED"), ToolPins.decode(" COLOR ,,bad key,COLOR,SPEED,<script>"))
        assertEquals(ToolPins.MAX, ToolPins.decode((1..20).joinToString(",") { "T$it" }).size)
        assertTrue(ToolPins.isPinned(pins, "COLOR"))
        assertFalse(ToolPins.isPinned(pins, ""))
    }
}
