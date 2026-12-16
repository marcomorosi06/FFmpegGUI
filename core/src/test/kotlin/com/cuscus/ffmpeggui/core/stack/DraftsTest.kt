package com.cuscus.ffmpeggui.core.stack

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/** Editors left without being applied, kept as drafts (see Drafts.kt). */
class DraftsTest {

    // Project > clip c1 as a video > its overlay o1 in the photo editor; and c1's sound, c2's sound, a sound s1.
    private val c1Video = StackHop("c1", NestedKind.CLIP_VIDEO)
    private val c1Sound = StackHop("c1", NestedKind.CLIP_SOUND)
    private val c2Sound = StackHop("c2", NestedKind.CLIP_SOUND)
    private val o1Photo = StackHop("o1", NestedKind.OVERLAY_PICTURE)
    private val s1 = StackHop("s1", NestedKind.SOUND)
    private val x1Video = StackHop("x1", NestedKind.CLIP_VIDEO)

    private fun tree(vararg paths: List<StackHop>): DraftTree<String> =
        paths.fold(DraftTree.empty()) { t, p -> t.with(p, p.joinToString("/") { it.partId }) }

    @Test
    fun `a draft is kept at its path and nowhere else`() {
        val t = tree(listOf(c1Video))
        assertEquals("c1", t[listOf(c1Video)])
        assertTrue(listOf(c1Video) in t)
        assertNull(t[listOf(c1Sound)])
        assertNull(t[emptyList()])
        assertEquals(1, t.size)
        assertFalse(t.isEmpty())
        assertTrue(DraftTree.empty<String>().isEmpty())
    }

    @Test
    fun `the project is no draft, and no path goes deeper than the stack`() {
        try {
            DraftTree.empty<String>().with(emptyList(), "p")
            fail("the project's own path was taken")
        } catch (_: IllegalArgumentException) {
        }
        val deep = List(DraftTree.MAX_DEPTH + 1) { StackHop("c$it", NestedKind.CLIP_VIDEO) }
        try {
            DraftTree.empty<String>().with(deep, "too deep")
            fail("a path deeper than the stack was taken")
        } catch (_: IllegalArgumentException) {
        }
        // As deep as the stack goes is fine.
        assertEquals(1, DraftTree.empty<String>().with(deep.take(DraftTree.MAX_DEPTH), "deep").size)
    }

    @Test
    fun `a draft put aside again takes the place of the one there, in its order`() {
        val t = tree(listOf(c1Video), listOf(s1)).with(listOf(c1Video), "again")
        assertEquals("again", t[listOf(c1Video)])
        assertEquals(listOf(listOf(c1Video), listOf(s1)), t.paths)
    }

    @Test
    fun `one part holds one kind of draft, at any depth`() {
        val t = tree(listOf(c1Video))
        assertEquals(c1Video, t.conflict(listOf(c1Sound)))
        assertNull(t.conflict(listOf(c1Video)))
        assertNull(t.conflict(listOf(c2Sound)))
        try {
            t.with(listOf(c1Sound), "the sound too")
            fail("a part held two kinds of draft")
        } catch (_: IllegalArgumentException) {
        }
        // Held only through a draft further up: still held as a video.
        val above = tree(listOf(c1Video, o1Photo))
        assertEquals(c1Video, above.conflict(listOf(c1Sound)))
        // The same part id, but another kind of part (a sound, not a clip), is another part.
        val sameId = StackHop("c1", NestedKind.SOUND)
        assertNull(t.conflict(listOf(sameId)))
        assertEquals(2, t.with(listOf(sameId), "sound c1").size)
        // A way further up through a part held as another kind: refused at its first step.
        assertEquals(c1Video, t.conflict(listOf(c1Sound, StackHop("z1", NestedKind.SOUND))))
        assertEquals(c1Sound, tree(listOf(c1Sound)).conflict(listOf(c1Video, o1Photo)))
        // In another editor, the same part id is someone else's.
        assertNull(tree(listOf(c2Sound, c1Video)).conflict(listOf(c1Sound)))
    }

    @Test
    fun `the parts an editor holds are those a draft lies on, or further up the way of`() {
        val t = tree(listOf(c1Video, o1Photo), listOf(s1), listOf(c2Sound, x1Video))
        assertEquals(
            setOf(HeldPart("c1", NestedPart.CLIP), HeldPart("s1", NestedPart.SOUND), HeldPart("c2", NestedPart.CLIP)),
            t.held(emptyList()),
        )
        assertEquals(setOf(HeldPart("o1", NestedPart.OVERLAY)), t.held(listOf(c1Video)))
        assertEquals(emptySet<HeldPart>(), t.held(listOf(c1Video, o1Photo)))
        // An editor no draft lies above holds nothing.
        assertEquals(emptySet<HeldPart>(), t.held(listOf(c1Sound)))
        assertEquals(c1Video, t.holder(emptyList(), HeldPart("c1", NestedPart.CLIP)))
        assertNull(t.holder(emptyList(), HeldPart("c9", NestedPart.CLIP)))
        assertNull(t.holder(emptyList(), HeldPart("o1", NestedPart.OVERLAY)))
    }

    @Test
    fun `what lies further up a way is told apart from the way itself`() {
        val t = tree(listOf(c1Video), listOf(c1Video, o1Photo), listOf(c2Sound))
        assertEquals(listOf(listOf(c1Video, o1Photo)), t.above(listOf(c1Video)))
        assertTrue(t.hasAbove(listOf(c1Video)))
        assertFalse(t.hasAbove(listOf(c1Video, o1Photo)))
        assertFalse(t.hasAbove(listOf(c2Sound)))
        assertTrue(t.hasAbove(emptyList()))
        // A path is no prefix of another that only shares its first hop's id.
        assertFalse(tree(listOf(StackHop("c1", NestedKind.SOUND), o1Photo)).hasAbove(listOf(c1Video)))
    }

    @Test
    fun `taking a draft out leaves those further up, taking a branch out takes them too`() {
        val t = tree(listOf(c1Video), listOf(c1Video, o1Photo), listOf(c2Sound))
        val one = t.without(listOf(c1Video))
        assertEquals(listOf(listOf(c1Video, o1Photo), listOf(c2Sound)), one.paths)
        // Still held through the draft further up.
        assertTrue(HeldPart("c1", NestedPart.CLIP) in one.held(emptyList()))
        assertSame(t, t.without(listOf(s1)))

        val (rest, gone) = t.withoutBranch(listOf(c1Video))
        assertEquals(listOf(listOf(c2Sound)), rest.paths)
        assertEquals(listOf(listOf(c1Video) to "c1", listOf(c1Video, o1Photo) to "c1/o1"), gone)
        // A branch with nothing on it: as it was, nothing gone.
        val (same, none) = t.withoutBranch(listOf(s1))
        assertSame(t, same)
        assertTrue(none.isEmpty())
        // A branch of drafts that lie only further up (none on the way's own editor).
        val (upper, upperGone) = tree(listOf(c1Video, o1Photo)).withoutBranch(listOf(c1Video))
        assertTrue(upper.isEmpty())
        assertEquals(1, upperGone.size)
    }

    @Test
    fun `a branch moves whole to a new way, unless it would clash`() {
        val t = tree(listOf(s1), listOf(c1Video), listOf(c1Video, o1Photo), listOf(c2Sound))
        val to = listOf(StackHop("c9", NestedKind.CLIP_VIDEO))
        val moved = t.moved(listOf(c1Video), to)
        assertEquals(listOf(listOf(s1), to, to + o1Photo, listOf(c2Sound)), moved.paths)
        assertEquals("c1/o1", moved[to + o1Photo])
        assertNull(moved[listOf(c1Video)])
        // Nothing there, the same way, or an empty one: unchanged.
        assertSame(t, t.moved(listOf(x1Video), to))
        assertSame(t, t.moved(listOf(c1Video), listOf(c1Video)))
        assertSame(t, t.moved(emptyList(), to))
        assertSame(t, t.moved(listOf(c1Video), emptyList()))
        // Onto drafts already there, or onto a part held as another kind: unchanged.
        assertSame(t, t.moved(listOf(c1Video), listOf(c2Sound)))
        assertSame(t, t.moved(listOf(c1Video), listOf(StackHop("c2", NestedKind.CLIP_VIDEO))))
        // Only drafts further up the way (none on it): they move too.
        val upper = tree(listOf(c1Video, o1Photo)).moved(listOf(c1Video), to)
        assertEquals(listOf(to + o1Photo), upper.paths)
        // Moved deeper than the stack goes: unchanged.
        val deepTo = List(DraftTree.MAX_DEPTH) { StackHop("d$it", NestedKind.CLIP_VIDEO) }
        assertSame(t, t.moved(listOf(c1Video), deepTo))
    }

    @Test
    fun `drafts whose part is gone cannot be reached, nor can those on their way`() {
        val t = tree(listOf(c1Video), listOf(c1Video, o1Photo), listOf(s1), listOf(s1, c2Sound), listOf(x1Video))
        // c1 is gone from the project; o1 from s1's editor (unknown there: kept); x1 cannot be looked at.
        val lost = t.unreachable { parent, hop ->
            when {
                parent.isEmpty() && hop == c1Video -> false
                parent.isEmpty() && hop == x1Video -> null
                else -> true
            }
        }
        assertEquals(listOf(listOf(c1Video), listOf(c1Video, o1Photo)), lost)
        // Gone only further up: the way below stays.
        val upper = t.unreachable { parent, hop -> !(parent == listOf(s1) && hop == c2Sound) }
        assertEquals(listOf(listOf(s1, c2Sound)), upper)
        // Nothing gone.
        assertTrue(t.unreachable { _, _ -> true }.isEmpty())
        // A draft further up, with no draft on its way: every step is checked, not only its own.
        val onlyUpper = tree(listOf(c1Video, o1Photo))
        assertEquals(listOf(listOf(c1Video, o1Photo)), onlyUpper.unreachable { parent, hop -> !(parent.isEmpty() && hop == c1Video) })
        // The editor below cannot be looked at (null), the step itself is there: kept.
        assertTrue(onlyUpper.unreachable { parent, _ -> if (parent.isEmpty()) null else true }.isEmpty())
        // Each step is asked once, however many drafts lie on it.
        var asked = 0
        tree(listOf(c1Video, o1Photo), listOf(c1Video, StackHop("o2", NestedKind.OVERLAY_PICTURE))).unreachable { _, _ ->
            asked++
            true
        }
        assertEquals(3, asked)
    }

    @Test
    fun `drafts read back are checked, kept in their order`() {
        val deep = List(DraftTree.MAX_DEPTH + 1) { StackHop("d$it", NestedKind.CLIP_VIDEO) }
        val read = DraftTree.of(
            listOf(
                listOf(s1) to "s1",
                emptyList<StackHop>() to "project",
                listOf(c1Video, o1Photo) to "c1/o1",
                listOf(s1) to "s1 again",
                deep to "too deep",
                listOf(c1Video) to "c1",
                // c1 already held as a video, further up: its sound is left out.
                listOf(c1Sound) to "c1 sound",
            ),
        )
        assertEquals(listOf(listOf(s1), listOf(c1Video, o1Photo), listOf(c1Video)), read.paths)
        assertEquals("s1", read[listOf(s1)])
        assertTrue(DraftTree.of(emptyList<Pair<List<StackHop>, String>>()).isEmpty())
    }

    @Test
    fun `a conflict read back keeps the one nearer the project`() {
        // Listed first further up, as a video; nearer the project, as a sound: the sound wins.
        val read = DraftTree.of(listOf(listOf(c1Video, o1Photo) to "c1/o1", listOf(c1Sound) to "c1 sound"))
        assertEquals(listOf(listOf(c1Sound)), read.paths)
    }

    @Test
    fun `no more drafts are read back than a project keeps, the nearest the project first`() {
        val far = List(DraftTree.MAX_DRAFTS) { i -> listOf(StackHop("p$i", NestedKind.CLIP_VIDEO), o1Photo) to "far $i" }
        val near = listOf(listOf(s1) to "near")
        val read = DraftTree.of(far + near)
        assertEquals(DraftTree.MAX_DRAFTS, read.size)
        assertEquals("near", read[listOf(s1)])
        // In the order they were listed: the near one, listed last, last.
        assertEquals(listOf(s1), read.paths.last())
    }

    @Test
    fun `trees are equal when their drafts and order are`() {
        assertEquals(tree(listOf(c1Video), listOf(s1)), tree(listOf(c1Video), listOf(s1)))
        assertFalse(tree(listOf(c1Video), listOf(s1)) == tree(listOf(s1), listOf(c1Video)))
    }

    @Test
    fun `a held part may not be taken away nor changed, anything else may`() {
        val c1 = HeldPart("c1", NestedPart.CLIP)
        val s = HeldPart("s1", NestedPart.SOUND)
        val gone = HeldPart("c9", NestedPart.CLIP)
        val before = mapOf(c1 to "file:a 0-4000", s to "file:m 0-")
        // c1 cut shorter, s1 untouched.
        val after = mapOf(c1 to "file:a 0-3000", s to "file:m 0-")
        assertEquals(listOf(c1), PartGuard.broken(listOf(c1, s), before::get, after::get))
        // c1 deleted.
        assertEquals(listOf(c1), PartGuard.broken(listOf(c1, s), before::get, mapOf(s to "file:m 0-")::get))
        // Nothing a draft depends on changed.
        assertTrue(PartGuard.broken(listOf(c1, s), before::get, before::get).isEmpty())
        // A part not there before breaks nothing, even if it comes back.
        assertTrue(PartGuard.broken(listOf(gone), before::get, mapOf(gone to "x")::get).isEmpty())
        // Nothing held: nothing broken, whatever changes.
        assertTrue(PartGuard.broken(emptyList(), before::get) { null }.isEmpty())
    }

    @Test
    fun `a path begins with itself, the empty path and its own beginnings`() {
        val path = listOf(c1Video, o1Photo)
        assertTrue(path.startsWith(emptyList()))
        assertTrue(path.startsWith(listOf(c1Video)))
        assertTrue(path.startsWith(path))
        assertFalse(path.startsWith(listOf(o1Photo)))
        assertFalse(listOf(c1Video).startsWith(path))
    }
}
