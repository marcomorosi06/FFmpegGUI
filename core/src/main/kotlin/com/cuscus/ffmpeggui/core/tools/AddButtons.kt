package com.cuscus.ffmpeggui.core.tools

/**
 * The "add" buttons above the video editor's tool row (issue #46): which ones
 * show, by key, in their order. The user picks them (up to [MAX], or none);
 * an editor shows those it has (a GIF has no sound, an audio file only
 * sounds: its clips are sounds, added by the "+" after them). A tool row
 * leaves out the tools these buttons already show ([toolKey]), so that
 * nothing is there twice.
 */
object AddButtons {

    /** Videos or pictures as clips at the end of the timeline. */
    const val MEDIA = "MEDIA"

    /** A text over the video. */
    const val TEXT = "TEXT"

    /** A picture or video laid over the video. */
    const val PICTURE = "PICTURE"

    /** A sound on its own row. */
    const val SOUND = "SOUND"

    /** One of the app's effects (sparks, flames...). */
    const val EFFECT = "EFFECT"

    /** A shape over the video. */
    const val SHAPE = "SHAPE"

    /** Every button there is, in the order offered. */
    val ALL = listOf(MEDIA, TEXT, PICTURE, SOUND, EFFECT, SHAPE)

    /** What shows before the user picks: the four of the issue, with a way to add video. */
    val DEFAULT = listOf(MEDIA, TEXT, PICTURE, SOUND, EFFECT)

    /** The most buttons shown: what fits across a phone with their names under them. */
    const val MAX = 5

    /** The key of the tool row's item that does what [button] does, or null when the row has none. */
    fun toolKey(button: String): String? = when (button) {
        TEXT -> "ADD_TEXT"
        PICTURE -> "ADD_IMAGE"
        SOUND -> "ADD_SOUND"
        EFFECT -> "ADD_EFFECT"
        SHAPE -> "ADD_SHAPE"
        else -> null
    }

    /** The buttons of [chosen] that an editor offering [available] shows, in [chosen]'s order. */
    fun shown(chosen: List<String>, available: Collection<String>): List<String> = chosen.filter { it in available }

    /** Whether one more button can be shown. */
    fun canAdd(chosen: List<String>): Boolean = chosen.size < MAX

    /** [chosen] with [button] added at the end, or taken out; unchanged when full or [button] is unknown. */
    fun toggled(chosen: List<String>, button: String): List<String> = when {
        button !in ALL -> chosen
        button in chosen -> chosen - button
        !canAdd(chosen) -> chosen
        else -> chosen + button
    }

    /** [chosen] with [button] moved [by] places (negative: earlier), kept inside the list. */
    fun moved(chosen: List<String>, button: String, by: Int): List<String> {
        val from = chosen.indexOf(button)
        if (from < 0) return chosen
        val to = (from + by).coerceIn(0, chosen.lastIndex)
        if (to == from) return chosen
        return chosen.toMutableList().apply { add(to, removeAt(from)) }
    }

    /** [chosen] as the settings store it: one line, comma separated; empty for none. */
    fun encode(chosen: List<String>): String = sane(chosen).joinToString(",")

    /** The buttons stored as [text]: unknown keys, repeats and those past [MAX] left out; null (never set): [DEFAULT]. */
    fun decode(text: String?): List<String> = if (text == null) DEFAULT else sane(text.split(','))

    private fun sane(keys: List<String>): List<String> = keys.map { it.trim() }.filter { it in ALL }.distinct().take(MAX)
}
