package com.cuscus.ffmpeggui.core.audio

import org.junit.Assert.assertEquals
import org.junit.Test

class SoundQueueTest {

    private val a = LiveClip("a")
    private val b = LiveClip("b")
    private val c = LiveClip("c")

    private fun queue(vararg clips: LiveClip?) = SoundQueue().apply { this.clips = clips.toList() }

    @Test
    fun `clips follow each other, pictures without sound are passed over`() {
        val queue = queue(null, a, b, null, null, c)
        assertEquals(a, queue.current())
        assertEquals(a, queue.current())
        queue.next()
        assertEquals(b, queue.current())
        queue.next()
        queue.next()
        assertEquals("said twice, one clip on", c, queue.current())
        queue.next()
        assertEquals("past the last", LiveClip.NONE, queue.current())
    }

    @Test
    fun `after a seek it is the clip sought, or the next with a sound`() {
        val queue = queue(a, b, null, c)
        queue.current()
        queue.target = 2
        queue.emptied()
        // The new clip's beginning is told as well: it does not count twice.
        queue.next()
        queue.emptied()
        queue.next()
        assertEquals(c, queue.current())
        queue.target = 0
        assertEquals("what was made before the seek is still the old clip's", c, queue.current())
        queue.emptied()
        assertEquals(a, queue.current())
        queue.next()
        assertEquals(b, queue.current())
        queue.target = 1
        assertEquals("heard, the clip is not gone on from", b, queue.current())
    }

    @Test
    fun `told nothing, it still never stays behind what is heard`() {
        val queue = queue(a, null, b, c)
        queue.current()
        queue.target = 1
        assertEquals(b, queue.current())
        queue.target = 2
        assertEquals(b, queue.current())
        queue.target = 3
        assertEquals(c, queue.current())
    }

    @Test
    fun `a clip set anew is played so at once`() {
        val queue = queue(a, b)
        queue.next()
        queue.current()
        queue.next()
        queue.clips = listOf(a, b.copy(gain = 0.5f))
        assertEquals(0.5f, queue.current().gain, 0f)
    }
}
