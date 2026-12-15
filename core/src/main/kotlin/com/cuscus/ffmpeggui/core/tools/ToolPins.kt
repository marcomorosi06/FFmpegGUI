package com.cuscus.ffmpeggui.core.tools

/**
 * The tools a user pinned to the start of an editor's tool row (issue #46),
 * by key, in the order they are shown. The same key pins a tool wherever it
 * appears (the whole video's row, a clip's, a sound's): a row shows the pinned
 * tools it has, first, then its others in their own order.
 *
 * Keys are kept to letters, digits and `_` (the settings store them as one
 * line, comma separated); at most [MAX] are pinned.
 */
object ToolPins {

    /** The most tools pinned at once: about what a phone's row shows without scrolling. */
    const val MAX = 8

    /**
     * [items] with the pinned ones first, in [pinned]'s order, then the others
     * in theirs; and how many came first. An item whose [key] is empty cannot
     * be pinned.
     */
    fun <T> ordered(items: List<T>, pinned: List<String>, key: (T) -> String): Pair<List<T>, Int> {
        if (pinned.isEmpty()) return items to 0
        val first = pinned.mapNotNull { pin -> items.firstOrNull { key(it).isNotEmpty() && key(it) == pin } }
        val rest = items.filter { it !in first }
        return (first + rest) to first.size
    }

    /** Whether [key] is pinned. */
    fun isPinned(pinned: List<String>, key: String): Boolean = key.isNotEmpty() && key in pinned

    /** Whether one more tool can be pinned. */
    fun canPin(pinned: List<String>): Boolean = pinned.size < MAX

    /** [pinned] with [key] added at the end, or taken out if it was there; unchanged when full or [key] is no key. */
    fun toggled(pinned: List<String>, key: String): List<String> = when {
        !isKey(key) -> pinned
        key in pinned -> pinned - key
        !canPin(pinned) -> pinned
        else -> pinned + key
    }

    /** [pinned] with [key] moved [by] places (negative: earlier), kept inside the list. */
    fun moved(pinned: List<String>, key: String, by: Int): List<String> {
        val from = pinned.indexOf(key)
        if (from < 0) return pinned
        val to = (from + by).coerceIn(0, pinned.lastIndex)
        if (to == from) return pinned
        return pinned.toMutableList().apply { add(to, removeAt(from)) }
    }

    /** [pinned] as the settings store it: one line, comma separated. */
    fun encode(pinned: List<String>): String = sane(pinned).joinToString(",")

    /** The pins stored as [text]: anything that is not a key is left out, and repeats, and past [MAX]. */
    fun decode(text: String?): List<String> = sane(text.orEmpty().split(','))

    private fun sane(keys: List<String>): List<String> = keys.map { it.trim() }.filter(::isKey).distinct().take(MAX)

    private fun isKey(key: String): Boolean =
        key.isNotEmpty() && key.length <= MAX_KEY && key.all { it in 'A'..'Z' || it in 'a'..'z' || it in '0'..'9' || it == '_' }

    private const val MAX_KEY = 40
}
