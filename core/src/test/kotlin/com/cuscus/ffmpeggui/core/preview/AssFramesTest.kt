package com.cuscus.ffmpeggui.core.preview

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AssFramesTest {

    private val script = """
        [Script Info]
        [Events]
        Format: Layer, Start, End, Style, Name, MarginL, MarginR, MarginV, Effect, Text
        Dialogue: 0,0:00:01.00,0:00:03.00,A,,0,0,0,,Hello, {\c&H00FF00&}you
        Dialogue: 0,0:00:02.00,0:00:04.00,A,,0,0,0,,{\fad(500,0)}below
        Dialogue: 0,0:00:09.00,0:00:10.00,A,,0,0,0,,again
    """.trimIndent()
    private val states = AssFrames.states(script)

    @Test
    fun `a script is cut where its lines come and go`() {
        assertEquals(
            listOf(AssState(1000, 2000, false), AssState(2000, 3000, true), AssState(3000, 4000, true), AssState(9000, 10_000, false)),
            states,
        )
    }

    @Test
    fun `a line that stays the same is one picture, however long`() {
        assertNull(AssFrames.keyAt(states, 500, playing = true))
        assertEquals(AssFrames.keyAt(states, 1000, playing = true), AssFrames.keyAt(states, 1999, playing = false))
        assertNull(AssFrames.keyAt(states, 4000, playing = false))
    }

    @Test
    fun `what shows is made first, then what comes`() {
        val now = AssFrames.wants(states, 1200, playing = false, made = emptySet())
        assertEquals(listOf(1500L), now.map { it.timeMs })
        // Stopped, a line that moves is drawn at that very moment and at full size.
        assertEquals(listOf(AssWant(AssFrames.keyAt(states, 2345, false)!!, 2345)), AssFrames.wants(states, 2345, false, emptySet()))
        // Playing, a run of steps; then the next run.
        val run = AssFrames.wants(states, 2100, playing = true, made = emptySet())
        assertEquals(AssFrames.RUN, run.size)
        assertEquals(2080L, run.first().timeMs)
        assertEquals(AssFrames.keyAt(states, 2100, true), run.first().key)
        assertEquals(run.last().timeMs + AssFrames.STEP_MS, AssFrames.wants(states, 2100, true, run.map { it.key }.toSet()).first().timeMs)
        // The far line is made ahead, once the near ones are.
        val near = setOf(AssFrames.keyAt(states, 1500, false)!!)
        assertEquals(listOf(9500L), AssFrames.wants(states, 1200, playing = false, made = near).map { it.timeMs })
        assertTrue(AssFrames.wants(states, 20_000, playing = true, made = emptySet()).isEmpty())
    }

    @Test
    fun `the command draws the script on black and on white`() {
        val c = AssFrames.command("/a/s.ass", AssFrames.wants(states, 1200, false, emptySet()), 1920, 1080, "bt709", "/a/p%d.png").arguments
        fun drawn(y: Int) = "color=c=black:s=1920x1080:r=1:d=1,format=yuv444p,lutyuv=y=$y:u=128:v=128," +
            "setparams=color_primaries=bt709:color_trc=bt709:colorspace=bt709:range=tv,settb=1/1000,setpts=1500+N*80,subtitles='/a/s.ass'"
        assertEquals(
            drawn(16) + "[k];" + drawn(235) + "[w];[k][w]vstack,scale=in_color_matrix=bt709:in_range=tv:out_range=pc,format=rgb24,setpts=N/TB[o]",
            c[c.indexOf("-filter_complex") + 1],
        )
    }

    @Test
    fun `what differs between the two papers is what shows through`() {
        val white = 0xFFFFFFFF.toInt()
        val black = 0xFF000000.toInt()
        // 3 x 2: a red letter in the middle of the top, half of a green one under it.
        val both = intArrayOf(
            black, 0xFFFF0000.toInt(), black, black, 0xFF008000.toInt(), black,
            white, 0xFFFF0000.toInt(), white, white, 0xFF7FFF7F.toInt(), white,
        )
        val cut = AssFrames.cutOut(both, 3)!!
        assertEquals(listOf(1, 0, 1, 2), listOf(cut.left, cut.top, cut.width, cut.height))
        assertArrayEquals(intArrayOf(0xFFFF0000.toInt(), 0x80008000.toInt()), cut.pixels)
        assertNull(AssFrames.cutOut(intArrayOf(black, white), 1))
    }
}
