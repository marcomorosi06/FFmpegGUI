package com.cuscus.ffmpeggui.core.tools

/**
 * How much of the window the video editor's preview may take, a phone held
 * upright (issue #46): a share of the window's height, set by pulling the
 * grip under the preview. The preview never takes more than its picture
 * needs across the width, so this mostly sizes vertical videos; a smaller
 * share leaves the timeline more room.
 */
object PreviewSize {

    /**
     * What the preview may take before the user sets it: little enough that an
     * open tool's panel (which takes the tools' place under it) has room on a
     * phone without the preview moving.
     */
    const val DEFAULT = 0.36f

    /** The least share that can be set (the editor keeps a smallest height of its own too). */
    const val MIN = 0.2f

    /** The most share that can be set: the tools keep the rest. */
    const val MAX = 0.7f

    /** One step of the grip's accessibility actions ("larger", "smaller"). */
    const val STEP = 0.05f

    /** [share] kept within [MIN]..[MAX]; anything that is not a number: [DEFAULT]. */
    fun clamp(share: Float): Float = if (share.isFinite()) share.coerceIn(MIN, MAX) else DEFAULT

    /** [share] [steps] steps larger (negative: smaller), within bounds. */
    fun stepped(share: Float, steps: Int): Float = clamp(clamp(share) + steps * STEP)
}
