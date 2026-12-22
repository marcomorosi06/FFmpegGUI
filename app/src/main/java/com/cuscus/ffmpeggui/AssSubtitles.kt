package com.cuscus.ffmpeggui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import com.cuscus.ffmpeggui.core.preview.AssFrames
import com.cuscus.ffmpeggui.media.AssPicture
import com.cuscus.ffmpeggui.media.FfmpegAssPictures
import com.cuscus.ffmpeggui.preview.PreviewSnapshot
import kotlinx.coroutines.flow.first
import kotlin.math.abs
import kotlin.math.roundToInt

/** Draws SubStation Alpha scripts with FFmpeg, for the preview. */
val LocalAssPictures = staticCompositionLocalOf<FfmpegAssPictures?> { null }

/**
 * The SubStation Alpha [script] (on the output's timeline, before the whole video's speed) as the
 * export draws it on a frame of [frameWidth] x [frameHeight] pixels: pictures made by FFmpeg, those
 * of the next lines ahead of time (see AssFrames). [fallback] is shown when it cannot draw them.
 */
@Composable
internal fun AssSubtitleLayer(
    script: String,
    frameWidth: Int,
    frameHeight: Int,
    /** The colours the exported video is stored in (see assumedMatrix). */
    matrix: String,
    snapshot: State<PreviewSnapshot>,
    playing: () -> Boolean,
    fallback: @Composable () -> Unit,
) {
    val artist = LocalAssPictures.current
    val states = remember(script) { AssFrames.states(script) }
    val made = remember(script, frameWidth, frameHeight, matrix) { mutableStateMapOf<Long, AssPicture>() }
    var failed by remember(script, frameWidth, frameHeight) { mutableStateOf(false) }
    val currentPlaying by rememberUpdatedState(playing)
    if (artist == null || failed) {
        fallback()
        return
    }
    LaunchedEffect(script, frameWidth, frameHeight, matrix, artist) {
        while (true) {
            val now = snapshot.value.timelineMs
            val plays = currentPlaying()
            val wants = AssFrames.wants(states, now, plays, made.keys)
            if (wants.isEmpty()) {
                // Nothing to make until the clock moves on, or stops where a line moves.
                snapshotFlow { snapshot.value.timelineMs to currentPlaying() }.first { it.first != now || it.second != plays }
                continue
            }
            val pictures = artist.draw(script, wants, frameWidth, frameHeight, matrix)
            if (pictures == null) {
                failed = true
                break
            }
            wants.zip(pictures) { want, picture -> made[want.key] = picture }
            // The farthest from the playhead make room for the others.
            if (made.size > KEPT) {
                val here = snapshot.value.timelineMs
                made.keys.toList().sortedByDescending { abs((it and TIME_BITS) - here) }.take(made.size - KEPT).forEach { made.remove(it) }
            }
        }
    }
    Canvas(modifier = Modifier.fillMaxSize()) {
        val key = AssFrames.keyAt(states, snapshot.value.timelineMs, currentPlaying()) ?: return@Canvas
        val picture = made[key] ?: return@Canvas
        val bitmap = picture.bitmap ?: return@Canvas
        val left = (picture.left * size.width).roundToInt()
        val top = (picture.top * size.height).roundToInt()
        drawImage(
            image = bitmap.asImageBitmap(),
            srcOffset = IntOffset.Zero,
            srcSize = IntSize(bitmap.width, bitmap.height),
            dstOffset = IntOffset(left, top),
            dstSize = IntSize(
                ((picture.left + picture.width) * size.width).roundToInt() - left,
                ((picture.top + picture.height) * size.height).roundToInt() - top,
            ),
            filterQuality = FilterQuality.Medium,
        )
    }
}

/** How many pictures are kept, each as small as its words. */
private const val KEPT = 60

/** The bits of a picture's key that hold its time (see AssFrames). */
private const val TIME_BITS = (1L shl 40) - 1
