@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.cuscus.ffmpeggui

import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.FaceRetouchingOff
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.cuscus.ffmpeggui.core.faces.FaceMasks
import com.cuscus.ffmpeggui.core.model.CoverArea
import com.cuscus.ffmpeggui.core.model.CoverStyle
import com.cuscus.ffmpeggui.core.model.FaceKey
import com.cuscus.ffmpeggui.core.model.FaceTrack
import com.cuscus.ffmpeggui.core.model.VideoFaces
import com.cuscus.ffmpeggui.preview.FrameGrabber
import com.cuscus.ffmpeggui.ui.expressive.MorphingContainer
import com.cuscus.ffmpeggui.ui.expressive.OptionTileRow
import com.cuscus.ffmpeggui.ui.expressive.TileOption
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/*
 * The faces tool of a clip in the video editor: the clip's faces found as it
 * opens (FaceEngine.findInClip), every face a track, covered in the whole
 * export. Its panel says how many are covered and how, and opens the review:
 * the clip frame by frame with the faces' outlines, each face's span on a
 * strip, a switch for each, and areas drawn by hand that stay all along the
 * clip.
 */

/**
 * The panel: how it stands (looking, how many faces covered, a part of the
 * clip not looked at yet), the three ways as tiles, then Review, Find again
 * and Remove. [searchedWhole]: the clip's whole part was looked at.
 */
@Composable
internal fun VideoFacesPanel(
    faces: VideoFaces?,
    searchedWhole: Boolean,
    searching: Boolean,
    progress: Float,
    failed: Boolean,
    enabled: Boolean,
    onStyle: (CoverStyle) -> Unit,
    onReview: () -> Unit,
    onFindAgain: () -> Unit,
    onRemove: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val motion = MaterialTheme.motionScheme
    val haptic = LocalHapticFeedback.current
    val count = faces?.covered?.size ?: 0
    Column(verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            MorphingContainer(
                from = MaterialShapes.Cookie9Sided,
                to = MaterialShapes.Circle,
                morphed = searching,
                color = if (!searchedWhole && faces != null && !searching) scheme.tertiaryContainer else scheme.primaryContainer,
                modifier = Modifier.size(44.dp),
            ) {
                Icon(Icons.Rounded.FaceRetouchingOff, contentDescription = null, tint = scheme.onPrimaryContainer, modifier = Modifier.size(24.dp))
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = when {
                        searching -> stringResource(R.string.faces_looking)
                        failed -> stringResource(R.string.faces_unreadable)
                        faces == null -> stringResource(R.string.faces_none)
                        count == 0 -> stringResource(R.string.faces_none)
                        else -> pluralStringResource(R.plurals.faces_covered_count, count, count)
                    },
                    style = MaterialTheme.typography.titleMediumEmphasized,
                    color = scheme.onSurface,
                )
                if (!searching && faces != null && !searchedWhole) {
                    Text(stringResource(R.string.faces_part_not_searched), style = MaterialTheme.typography.bodySmall, color = scheme.tertiary)
                }
            }
        }
        if (searching) {
            val shown by androidx.compose.animation.core.animateFloatAsState(progress.coerceIn(0f, 1f), motion.defaultEffectsSpec(), label = "videoFacesProgress")
            LinearWavyProgressIndicator(progress = { shown }, modifier = Modifier.fillMaxWidth())
        }
        OptionTileRow(
            options = CoverStyle.entries.map { style ->
                TileOption(
                    value = style,
                    label = stringResource(
                        when (style) {
                            CoverStyle.BLUR -> R.string.faces_style_blur
                            CoverStyle.PIXELS -> R.string.faces_style_pixels
                            CoverStyle.FILL -> R.string.faces_style_fill
                        },
                    ),
                    preview = { color -> CoverSample(style = style, color = color) },
                )
            },
            selected = faces?.style ?: CoverStyle.BLUR,
            onSelect = { style ->
                haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                onStyle(style)
            },
            enabled = enabled && !searching,
        )
        FilledTonalButton(
            onClick = onReview,
            enabled = enabled && !searching && faces != null,
            shapes = ButtonDefaults.shapes(),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Icon(Icons.Rounded.Visibility, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text(stringResource(R.string.faces_review))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
            OutlinedButton(onClick = onFindAgain, enabled = enabled && !searching, shapes = ButtonDefaults.shapes(), modifier = Modifier.weight(1f)) {
                Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(stringResource(R.string.faces_find_again))
            }
            OutlinedButton(
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.ToggleOff)
                    onRemove()
                },
                enabled = enabled && !searching && faces != null,
                shapes = ButtonDefaults.shapes(),
                modifier = Modifier.weight(1f),
            ) {
                Icon(Icons.Rounded.DeleteOutline, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(stringResource(R.string.faces_remove))
            }
        }
    }
}

/**
 * The review of a clip's faces, full screen: the frame at the slider's time
 * with every face there outlined (a tap uncovers it or covers it again, all
 * along its track; a drag draws an area covered all along the clip), the
 * faces' spans on a strip under it, and a row for each face with its switch
 * (a tap on the row goes to its first moment).
 */
@Composable
internal fun FaceReviewDialog(
    uri: Uri,
    faces: VideoFaces,
    fromMs: Long,
    toMs: Long,
    onChange: (VideoFaces) -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val scheme = MaterialTheme.colorScheme
    var atMs by remember { mutableFloatStateOf(fromMs.toFloat()) }
    val grabber = remember(uri) { FrameGrabber(context, uri) }
    DisposableEffect(grabber) { onDispose { runCatching { grabber.close() } } }
    val frame by produceState<Bitmap?>(initialValue = null, atMs.toLong() / FRAME_STEP_MS) {
        delay(FRAME_SETTLE_MS)
        value = withContext(Dispatchers.IO) { grabber.frameAt(atMs.toLong(), REVIEW_FRAME_PX) } ?: value
    }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(modifier = Modifier.fillMaxSize().background(scheme.surface).systemBarsPadding()) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 4.dp)) {
                IconButton(onClick = onDismiss) { Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.action_close)) }
                Text(stringResource(R.string.faces_review_title), style = MaterialTheme.typography.titleLargeEmphasized, modifier = Modifier.weight(1f))
            }
            // The frame, as large as it fits, with the faces there.
            Box(contentAlignment = Alignment.Center, modifier = Modifier.weight(1f).fillMaxWidth().padding(horizontal = 12.dp)) {
                val picture = frame
                if (picture != null) {
                    val image = remember(picture) { picture.asImageBitmap() }
                    val at = atMs.toLong()
                    // The faces there at this moment, each with its track.
                    val here = faces.tracks.withIndex().mapNotNull { (i, track) ->
                        FaceMasks.at(track, at)?.let { key -> i to CoverArea(key.cx, key.cy, key.rx, key.ry, on = track.on, added = track.added) }
                    }
                    Box(modifier = Modifier.aspectRatio(picture.width.toFloat() / picture.height.coerceAtLeast(1)).clip(RoundedCornerShape(16.dp))) {
                        Image(bitmap = image, contentDescription = null, contentScale = ContentScale.FillBounds, modifier = Modifier.fillMaxSize())
                        FaceAreasLayer(
                            layer = FaceLayer(
                                areas = here.map { it.second },
                                searching = false,
                                onToggle = { index -> here.getOrNull(index)?.first?.let { onChange(toggledTrack(faces, it)) } },
                                onAdd = { area -> onChange(withStaticTrack(faces, area, fromMs, toMs)) },
                            ),
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                }
            }
            // Where each face is covered along the clip, and the moment shown.
            TrackStrip(faces = faces, fromMs = fromMs, toMs = toMs, atMs = atMs.toLong(), modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp))
            Slider(
                value = atMs,
                onValueChange = { atMs = it },
                valueRange = fromMs.toFloat()..toMs.coerceAtLeast(fromMs + 1).toFloat(),
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            )
            Text(
                text = stringResource(R.string.faces_review_hint),
                style = MaterialTheme.typography.bodySmall,
                color = scheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 20.dp),
            )
            LazyColumn(modifier = Modifier.fillMaxWidth().height(REVIEW_LIST_HEIGHT).padding(horizontal = 12.dp, vertical = 8.dp)) {
                itemsIndexed(faces.tracks) { i, track ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .clickable { atMs = track.keys.firstOrNull()?.ms?.coerceIn(fromMs, toMs)?.toFloat() ?: atMs }
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                    ) {
                        Text(
                            text = stringResource(
                                if (track.added) R.string.faces_track_added else R.string.faces_track,
                                i + 1,
                                timeText(track.keys.firstOrNull()?.ms ?: fromMs),
                                timeText(track.keys.lastOrNull()?.ms ?: toMs),
                            ),
                            style = MaterialTheme.typography.bodyLarge,
                            modifier = Modifier.weight(1f),
                        )
                        Switch(checked = track.on, onCheckedChange = { onChange(toggledTrack(faces, i)) })
                    }
                }
            }
        }
    }
}

/** Every face's span on the clip as a bar, covered in the theme's colour, left bare in grey; the moment shown as a line. */
@Composable
private fun TrackStrip(faces: VideoFaces, fromMs: Long, toMs: Long, atMs: Long, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    val rows = faces.tracks.size.coerceIn(1, STRIP_ROWS)
    Canvas(modifier = modifier.height((rows * 8 + 4).dp)) {
        val span = (toMs - fromMs).coerceAtLeast(1L).toFloat()
        fun x(ms: Long) = ((ms - fromMs) / span).coerceIn(0f, 1f) * size.width
        val row = size.height / rows
        faces.tracks.forEachIndexed { i, track ->
            val first = track.keys.firstOrNull()?.ms ?: return@forEachIndexed
            val last = track.keys.last().ms
            val y = (i % rows) * row
            drawRoundRect(
                color = if (track.on) scheme.primary else scheme.outlineVariant,
                topLeft = Offset(x(first - FaceMasks.LEAD_MS), y + row * 0.2f),
                size = Size((x(last + FaceMasks.LEAD_MS) - x(first - FaceMasks.LEAD_MS)).coerceAtLeast(3f), row * 0.6f),
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(row * 0.3f),
            )
        }
        drawLine(scheme.onSurface, Offset(x(atMs), 0f), Offset(x(atMs), size.height), strokeWidth = 2.dp.toPx())
    }
}

/** [faces] with the track at [index] uncovered or covered again, or gone when it was drawn by hand. */
internal fun toggledTrack(faces: VideoFaces, index: Int): VideoFaces {
    val track = faces.tracks.getOrNull(index) ?: return faces
    val tracks = if (track.added) faces.tracks.filterIndexed { i, _ -> i != index } else faces.tracks.mapIndexed { i, t -> if (i == index) t.copy(on = !t.on) else t }
    return faces.copy(tracks = tracks)
}

/** [faces] with [area] covered from [fromMs] to [toMs] of the file, where it was drawn: a track that stays put. */
internal fun withStaticTrack(faces: VideoFaces, area: CoverArea, fromMs: Long, toMs: Long): VideoFaces {
    val keys = listOf(FaceKey(fromMs, area.cx, area.cy, area.rx, area.ry), FaceKey(toMs, area.cx, area.cy, area.rx, area.ry))
    return faces.copy(tracks = faces.tracks + FaceTrack(keys, added = true))
}

/**
 * [old]'s settings over a new search's [found]: the style kept, the areas
 * drawn by hand kept, and a face uncovered by hand left bare when the new
 * track's first place falls in an old bare one at the same time.
 */
internal fun researched(old: VideoFaces?, found: VideoFaces): VideoFaces {
    val bare = old?.tracks.orEmpty().filter { !it.on && !it.added }
    val tracks = found.tracks.map { track ->
        val first = track.keys.first()
        val wasBare = bare.any { b ->
            FaceMasks.at(b, first.ms)?.let { k -> kotlin.math.hypot((first.cx - k.cx) / k.rx, (first.cy - k.cy) / k.ry) <= 1f } == true
        }
        track.copy(on = !wasBare)
    }
    return found.copy(tracks = tracks + old?.tracks.orEmpty().filter { it.added }, style = old?.style ?: CoverStyle.BLUR)
}

/** A time of the file as minutes, seconds and tenths. */
private fun timeText(ms: Long): String {
    val tenths = (ms / 100).coerceAtLeast(0)
    return String.format(java.util.Locale.ROOT, "%d:%02d.%d", tenths / 600, (tenths / 10) % 60, tenths % 10)
}

/** How finely the slider asks for frames, and how long it waits for the finger to rest. */
private const val FRAME_STEP_MS = 40L
private const val FRAME_SETTLE_MS = 60L

/** How large the review's frame is read. */
private const val REVIEW_FRAME_PX = 1080

/** Rows of the strip before faces share them. */
private const val STRIP_ROWS = 6

/** The height of the review's list of faces. */
private val REVIEW_LIST_HEIGHT = 168.dp
