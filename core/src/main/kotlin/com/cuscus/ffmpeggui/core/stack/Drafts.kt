package com.cuscus.ffmpeggui.core.stack

/*
 * Drafts: editors of the stack left without being applied. Going from one
 * editor of the map to another no longer throws away what was done in those
 * left on the way: each is put aside as it is, a draft of the part it was
 * opened on, and opens again from there, edits and all, until it is applied
 * (its part takes what it makes, as always) or thrown away on purpose.
 *
 * A draft is found by its path, the hops from the project to its editor (see
 * StackHop), and nothing else: the path stays good as long as every part on
 * the way is still there, as it was. So a part with a draft on it, or under
 * it further up the map, is held: the editor it lies in may change anything
 * else, but not that part (see PartGuard), or the drafts above it could no
 * longer be reached, nor applied where they belong.
 *
 * One part holds one draft at most, of one kind: a clip edited as a video and,
 * at the same time, its sound in the audio editor would each be made from a
 * clip the other one is about to replace.
 *
 * Saved, drafts are listed flat, each with its whole path (not nested in one
 * another as the editors were): a project file stays as deep as it was, however
 * far up the map they lie.
 */

/** A part of an editor's project as the stack names it: [partId] of what [part] says. */
data class HeldPart(val partId: String, val part: NestedPart)

/** The part this hop opens. */
val StackHop.held: HeldPart get() = HeldPart(partId, kind.part)

/**
 * The drafts of a project, each a [T] (what an editor needs to open again as it
 * was left) at its path. Paths are never empty: the project itself is no draft.
 * Immutable: every change gives a new tree. Kept in the order they were put
 * aside, so that what is saved and listed stays the same from one time to the
 * next.
 */
class DraftTree<T> private constructor(private val entries: LinkedHashMap<List<StackHop>, T>) {

    /** How many drafts there are. */
    val size: Int get() = entries.size

    fun isEmpty(): Boolean = entries.isEmpty()

    /** Every draft's path, in order. */
    val paths: List<List<StackHop>> get() = entries.keys.toList()

    /** Every draft with its path, in order. */
    val all: List<Pair<List<StackHop>, T>> get() = entries.map { (path, value) -> path to value }

    /** The draft at [path], if there is one. */
    operator fun get(path: List<StackHop>): T? = entries[path]

    operator fun contains(path: List<StackHop>): Boolean = path in entries

    /**
     * What keeps a draft from lying at [path]: on some step of its way, the
     * part that step opens is held already as another kind (a draft on it, or
     * further up its way). The hop that holds it, or null when [path] may
     * hold a draft. Its own kinds are no conflict.
     */
    fun conflict(path: List<StackHop>): StackHop? {
        path.forEachIndexed { i, hop ->
            holder(path.subList(0, i), hop.held)?.takeIf { it != hop }?.let { return it }
        }
        return null
    }

    /**
     * The tree with [value] as the draft at [path], in place of one there
     * already. A path that would hold a part another draft holds as another
     * kind (see [conflict]) is refused, as is the project's own (empty) path,
     * or one deeper than [MAX_DEPTH].
     */
    fun with(path: List<StackHop>, value: T): DraftTree<T> {
        require(path.isNotEmpty()) { "The project itself is no draft" }
        require(path.size <= MAX_DEPTH) { "Deeper than the stack goes" }
        require(conflict(path) == null) { "The part already holds a draft of another kind" }
        val next = LinkedHashMap(entries)
        next[path] = value
        return DraftTree(next)
    }

    /** The tree without the draft at [path] (those further up its way stay). */
    fun without(path: List<StackHop>): DraftTree<T> {
        if (path !in entries) return this
        val next = LinkedHashMap(entries)
        next.remove(path)
        return DraftTree(next)
    }

    /** The paths of the drafts further up the way of [path] (not [path] itself), in order. */
    fun above(path: List<StackHop>): List<List<StackHop>> = entries.keys.filter { it.size > path.size && it.startsWith(path) }

    /** True when a draft lies further up the way of [path]. */
    fun hasAbove(path: List<StackHop>): Boolean = entries.keys.any { it.size > path.size && it.startsWith(path) }

    /**
     * The tree without the draft at [path] and every draft further up its way
     * (they were made from it, or reached through it); also what was taken
     * out, to let go of the files only they used.
     */
    fun withoutBranch(path: List<StackHop>): Pair<DraftTree<T>, List<Pair<List<StackHop>, T>>> {
        val gone = entries.filterKeys { it.startsWith(path) }
        if (gone.isEmpty()) return this to emptyList()
        val next = LinkedHashMap(entries)
        gone.keys.forEach { next.remove(it) }
        return DraftTree(next) to gone.map { (p, v) -> p to v }
    }

    /**
     * The parts of the editor at [path] that are held: those a draft lies on,
     * or further up the way of (see the top of this file).
     */
    fun held(path: List<StackHop>): Set<HeldPart> =
        entries.keys.asSequence()
            .filter { it.size > path.size && it.startsWith(path) }
            .map { it[path.size].held }
            .toSet()

    /** The hop through which [part] of the editor at [path] is held, or null when it is not. */
    fun holder(path: List<StackHop>, part: HeldPart): StackHop? =
        entries.keys.firstOrNull { it.size > path.size && it.startsWith(path) && it[path.size].held == part }?.get(path.size)

    /**
     * The tree with the drafts on the way of [from] moved to [to] (its own
     * and those further up, the rest of each path kept): when a part comes
     * back under another id or kind. Unchanged when nothing lies there, when
     * the two are the same, or when [to] would clash with drafts already there.
     */
    fun moved(from: List<StackHop>, to: List<StackHop>): DraftTree<T> {
        if (from.isEmpty() || to.isEmpty() || from == to) return this
        val moving = entries.keys.filter { it.startsWith(from) }
        if (moving.isEmpty()) return this
        val rest = DraftTree(LinkedHashMap(entries.filterKeys { !it.startsWith(from) }))
        if (rest.entries.keys.any { it.startsWith(to) } || rest.conflict(to) != null) return this
        if (moving.any { to.size + it.size - from.size > MAX_DEPTH }) return this
        val next = LinkedHashMap<List<StackHop>, T>()
        // Each moved draft takes the place the first of them had, in its order.
        var placed = false
        for ((path, value) in entries) {
            if (path.startsWith(from)) {
                if (!placed) {
                    moving.forEach { old -> next[to + old.drop(from.size)] = entries.getValue(old) }
                    placed = true
                }
            } else {
                next[path] = value
            }
        }
        return DraftTree(next)
    }

    /**
     * The paths of the drafts that can no longer be reached: on the way to
     * one, a part a hop opens is not in the editor it opens from. [exists]
     * says, for the editor at a path, whether it holds a hop's part: true,
     * false, or null when that editor cannot be looked at now (a draft is
     * then kept, unless a step it can be checked on is gone). Every step of
     * each way is checked, the drafts on it or not, each step once. In order.
     */
    fun unreachable(exists: (parent: List<StackHop>, hop: StackHop) -> Boolean?): List<List<StackHop>> {
        val known = HashMap<List<StackHop>, Boolean?>()
        fun there(step: List<StackHop>): Boolean? = known.getOrPut(step) { exists(step.dropLast(1), step.last()) }
        return entries.keys.filter { path -> (1..path.size).any { there(path.take(it)) == false } }
    }

    override fun equals(other: Any?): Boolean = other is DraftTree<*> && other.entries == entries && other.entries.keys.toList() == entries.keys.toList()

    override fun hashCode(): Int = entries.hashCode()

    override fun toString(): String = "DraftTree(${entries.keys.joinToString { path -> path.joinToString("/") { "${it.partId}:${it.kind.name}" } }})"

    companion object {
        /** No path is longer: as deep as the stack goes. */
        const val MAX_DEPTH = 150

        /** The most drafts a project keeps; past them, a project read back keeps the first ones (the nearest the project). */
        const val MAX_DRAFTS = 500

        fun <T> empty(): DraftTree<T> = DraftTree(LinkedHashMap())

        /**
         * A tree from drafts read back, in their order: those whose path is
         * empty or deeper than [MAX_DEPTH], a second one at the same path,
         * and one holding a part another already holds as another kind are
         * left out, as are those past [MAX_DRAFTS] (the nearest the project
         * kept first). Nothing is taken on trust from a file.
         */
        fun <T> of(drafts: List<Pair<List<StackHop>, T>>): DraftTree<T> {
            var tree = empty<T>()
            drafts.asSequence()
                .filter { (path, _) -> path.isNotEmpty() && path.size <= MAX_DEPTH }
                .withIndex()
                .sortedWith(compareBy({ it.value.first.size }, { it.index }))
                .forEach { (_, draft) ->
                    val (path, value) = draft
                    if (tree.size < MAX_DRAFTS && path !in tree && tree.conflict(path) == null) tree = tree.with(path, value)
                }
            // Back in the order they were listed.
            val order = drafts.map { it.first }
            return DraftTree(LinkedHashMap(tree.entries.toList().sortedBy { (path, _) -> order.indexOf(path) }.toMap()))
        }
    }
}

/** True when this path begins with [prefix] (every path begins with the empty one). */
fun List<StackHop>.startsWith(prefix: List<StackHop>): Boolean = size >= prefix.size && subList(0, prefix.size) == prefix

/**
 * Keeps the held parts of an editor as the drafts on them need them: a change
 * to the editor's project that would take one away, or change what it is (its
 * file, the part of the file it plays), is not made. How a part is told apart
 * is the editor's to say (a fingerprint: equal when nothing a draft depends on
 * changed, null when the part is not there); anything else may change.
 */
object PartGuard {

    /**
     * The parts of [held] that a change would break: there [before] (a
     * fingerprint, not null), changed or gone [after]. A part that was not
     * there before cannot be broken (no draft can be reached through it).
     */
    fun broken(held: Collection<HeldPart>, before: (HeldPart) -> String?, after: (HeldPart) -> String?): List<HeldPart> =
        held.filter { part ->
            val was = before(part)
            was != null && after(part) != was
        }
}
