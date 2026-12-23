package com.cuscus.ffmpeggui.core.audio

/**
 * Which clip the sound now going to the speaker belongs to, in a player that plays a list of them
 * one after the other. The sound is made up to two seconds before it is heard, so the
 * place on screen does not tell: what was set for a clip would reach the one before it.
 *
 * The player's sound path says when it is emptied (a seek: [emptied]), when one clip's
 * sound is over and the next one's begins ([next]), and when sound comes ([current]). The
 * clips and the one last sought come from the editor. Safe across the two threads.
 */
class SoundQueue {

    /** The clips in order; null for one with no sound (a picture), which the sound path never sees. */
    @Volatile
    var clips: List<LiveClip?> = emptyList()

    /** The clip the player is on or was last sent to. */
    @Volatile
    var target: Int = 0

    private var index = -1
    private var sought = true
    private var over = false

    /** The sound path was emptied: what comes next is from [target]. */
    fun emptied() {
        sought = true
        over = false
    }

    /** What comes next is another clip's. Said twice between two sounds it is still one clip on. */
    fun next() {
        over = true
    }

    /** The clip of the sound that comes now. */
    fun current(): LiveClip {
        val clips = clips
        val target = target
        // The sound is made ahead of what is heard, never behind it: were it told nothing, it follows.
        val behind = index < target
        if (sought || over || behind) {
            var at = if (sought || behind) maxOf(target, if (over && !sought) index + 1 else 0) else index + 1
            while (at < clips.size && clips[at] == null) at++
            index = at
            sought = false
            over = false
        }
        return clips.getOrNull(index) ?: LiveClip.NONE
    }
}
