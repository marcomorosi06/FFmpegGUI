package com.cuscus.ffmpeggui.core.subtitles

import com.cuscus.ffmpeggui.core.model.Effects
import com.cuscus.ffmpeggui.core.model.TextOverlay
import com.cuscus.ffmpeggui.core.preview.OutputClock
import com.cuscus.ffmpeggui.core.preview.PreviewTimeline
import com.cuscus.ffmpeggui.core.preview.SubtitleCue
import com.cuscus.ffmpeggui.core.timeline.Clip
import kotlin.math.max
import kotlin.math.min

/**
 * Subtitles made from what is said, turned into texts on the video ("Make
 * them texts"), and those texts back into subtitles for a SubRip file
 * (issue #37: the .srt of subtitles already on the timeline).
 *
 * Each line of a block becomes a text of its own, marked [TextOverlay.fromSpeech],
 * shown while its block is, on the exported video's clock. Read back, the
 * texts shown over the same time are the lines of one subtitle again, the
 * highest first: a file written from them says what the subtitles said before,
 * with whatever was corrected in the texts since.
 */
object SubtitleTexts {

    /**
     * [blocks] (on the timeline's clock, before the whole video's [speed]) as
     * texts in [style]'s place, size, colour and font: one per line, the lines
     * of a block stacked up from [SubtitleStyle.y] as the subtitles draw them.
     */
    fun fromBlocks(blocks: List<SubtitleBlock>, style: SubtitleStyle, speed: Float, newId: () -> String): List<TextOverlay> {
        val factor = if (speed > 0f && speed.isFinite()) speed else 1f
        return blocks.flatMap { block ->
            val lineHeight = (style.size * block.scale).coerceAtMost(0.9f)
            val count = block.lines.size
            block.lines.mapIndexed { index, line ->
                // drawtext places the top of the text in the free space: y = (h - th) * Y.
                val bottom = style.y - (count - 1 - index) * lineHeight
                TextOverlay(
                    id = newId(),
                    text = line.joinToString(" ") { it.text },
                    x = style.x,
                    y = ((bottom - lineHeight) / (1f - lineHeight)).coerceIn(0f, 1f),
                    size = lineHeight * SubtitleLayout.EM_PER_SIZE,
                    color = style.textColor,
                    isBold = style.bold,
                    startMs = (block.startMs / factor).toLong(),
                    endMs = (block.endMs / factor).toLong(),
                    font = style.font,
                    fromSpeech = true,
                )
            }
        }
    }

    /**
     * Whether [text] goes into a subtitle file: a line of the subtitles always,
     * any other text only with [allTexts]; never a hidden or an empty one.
     */
    fun wanted(text: TextOverlay, allTexts: Boolean): Boolean =
        !text.hidden && text.text.isNotBlank() && (text.fromSpeech || allTexts)

    /**
     * The [texts] a subtitle file shows ([wanted] ones), on the exported video's
     * clock, in the order they start. [clips] are the clips that play, from
     * [trimStartMs] of the timeline, under the whole video's [whole] effects:
     * they place the texts of one clip (shown for the whole clip) and give the
     * video's length (where a text with no end stops).
     *
     * Texts of the same kind shown over the same time are one cue, their lines
     * from the top of the picture down; a text past the end of the video, or
     * of a clip that does not play, is left out.
     */
    fun cues(texts: List<TextOverlay>, allTexts: Boolean, clips: List<Clip>, whole: Effects, trimStartMs: Long): List<SubtitleCue> {
        val wanted = texts.filter { wanted(it, allTexts) }
        if (wanted.isEmpty()) return emptyList()
        val clock = OutputClock(
            segments = clips.map {
                PreviewTimeline.SegmentTiming(it.lengthMs, it.effects.effectiveSpeed, it.effects.reversed, it.effects.curve, transition = it.effects.transition)
            },
            speed = whole.effectiveSpeed,
            reversed = whole.reversed,
            windowStartMs = trimStartMs,
        )
        return cues(wanted, clipSpans(clips, clock, trimStartMs), clock.outputDurationMs)
    }

    /**
     * [texts] (already [wanted]) as cues: [clipSpans] says where each playing
     * clip shows on the exported video's clock (start inclusive, end
     * exclusive), [outputDurationMs] how long that video is (0 when unknown).
     */
    internal fun cues(texts: List<TextOverlay>, clipSpans: Map<String, Pair<Long, Long>>, outputDurationMs: Long): List<SubtitleCue> {
        class Placed(val startMs: Long, val endMs: Long, val text: TextOverlay)
        data class Key(val startMs: Long, val endMs: Long, val fromSpeech: Boolean)
        val placed = texts.mapNotNull { text ->
            val clipId = text.clipId
            val (from, to) = if (clipId != null) {
                clipSpans[clipId] ?: return@mapNotNull null
            } else {
                text.startMs to (text.endMs ?: outputDurationMs)
            }
            val start = from.coerceAtLeast(0L)
            val end = if (outputDurationMs > 0L) min(to, outputDurationMs) else to
            if (end > start) Placed(start, end, text) else null
        }
        // groupBy keeps the order in which each subtitle first shows up.
        return placed
            .groupBy { Key(it.startMs, it.endMs, it.text.fromSpeech) }
            .map { (key, lines) ->
                SubtitleCue(key.startMs, key.endMs, lines.sortedBy { it.text.y }.joinToString("\n") { it.text.text.trim() })
            }
            .sortedBy { it.startMs }
    }

    /**
     * The name a .srt file of [sourceName] (the opened file) is offered under:
     * its name without the extension, kept to letters, digits, spaces and
     * `. _ -` (no path, nothing a file system or a share may change), then
     * ".srt"; "subtitles.srt" when nothing is left.
     */
    fun fileName(sourceName: String): String {
        val stem = sourceName.substringAfterLast('/').substringAfterLast('\\').let { name ->
            val dot = name.lastIndexOf('.')
            if (dot > 0) name.substring(0, dot) else name
        }
        val kept = stem
            .map { if (it.isLetterOrDigit() || it == ' ' || it == '.' || it == '_' || it == '-') it else ' ' }
            .joinToString("")
            .replace(Regex(" +"), " ")
            .trim(' ', '.')
            .take(MAX_NAME)
            .trimEnd(' ', '.')
        return (kept.ifEmpty { "subtitles" }) + ".srt"
    }

    /** The longest name kept before ".srt" (file systems take 255 bytes, letters may take several). */
    private const val MAX_NAME = 80

    /** Where each of [clips] (laid from [trimStartMs] of the timeline) shows on [clock]. */
    private fun clipSpans(clips: List<Clip>, clock: OutputClock, trimStartMs: Long): Map<String, Pair<Long, Long>> {
        var at = trimStartMs
        return clips.associate { clip ->
            val start = at
            at += clip.lengthMs
            // A clip played backwards (or a reversed video) runs the clock the other way.
            val a = clock.outputMs(start.toDouble())
            val b = clock.outputMs(at.toDouble())
            clip.id to (min(a, b) to max(a, b))
        }
    }
}
