@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.cuscus.ffmpeggui

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBackIosNew
import androidx.compose.material.icons.rounded.AspectRatio
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.VideoFile
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.cuscus.ffmpeggui.core.model.FormatCategory
import com.cuscus.ffmpeggui.core.model.MediaInfo
import com.cuscus.ffmpeggui.core.model.OutputFormat
import com.cuscus.ffmpeggui.onboarding.rememberReducedMotion
import com.cuscus.ffmpeggui.settings.SettingsRowTitle
import com.cuscus.ffmpeggui.ui.adaptive.LocalWindowLayout
import com.cuscus.ffmpeggui.ui.adaptive.WindowLayout
import com.cuscus.ffmpeggui.ui.expressive.ListGroup
import com.cuscus.ffmpeggui.ui.expressive.ListRow
import com.cuscus.ffmpeggui.ui.expressive.MorphingContainer
import com.cuscus.ffmpeggui.ui.expressive.compactLayout
import com.cuscus.ffmpeggui.ui.expressive.listMetrics
import com.cuscus.ffmpeggui.ui.expressive.springPress
import kotlinx.coroutines.delay
import com.cuscus.ffmpeggui.ui.theme.DisplayFamily
import com.cuscus.ffmpeggui.ui.theme.PanelTitleStyle
import androidx.compose.ui.text.font.FontWeight
import com.cuscus.ffmpeggui.settings.SettingsGroupTitle

/*
 * Where the output format is chosen. The file comes first (its name and what
 * is known of it), then the formats chosen last (issue #52), then the format
 * that fits it best as a large card, then every format by category: each category as a banner with its own film
 * (FormatShowcase), shape and colours (FormatVisuals), each format as its
 * extension in that shape with what it is good for. Every piece pops in once,
 * one after the other.
 */

/** The fewest and most formats in a row, and the width a tile likes to have. */
private const val MIN_COLUMNS = 3
private const val MAX_COLUMNS = 8
private val TILE_WIDTH = 124.dp

/** The widest the picker gets (a monitor): centred beyond it. */
private val PICKER_MAX_WIDTH = 1120.dp

/** How tall a category's film is. */
private val BANNER_FILM_HEIGHT = 120.dp

/** How long a category's badge rests before breathing into a circle, or back. */
private const val BADGE_BREATH_MS = 2_600L

/** The steps between the pieces popping in, and the most steps any piece waits. */
private const val ENTER_STAGGER_MS = 60L
private const val MAX_ENTER_STEPS = 10

/** The recent formats shown in the plain look, one under the other. */
private const val COMPACT_RECENT = 3

@Composable
fun FormatPickerScreen(
    fileName: String,
    mediaInfo: MediaInfo?,
    onFormatSelected: (OutputFormat) -> Unit,
    onBack: () -> Unit,
    /** The speech model is on the phone: a transcript (.txt) can be made. */
    transcriptReady: Boolean = false,
    /** Where the speech model is set up (Smart features). */
    onOpenSmartFeatures: () -> Unit = {},
    /**
     * Whether the file's sound can be heard: false for a recording made muted
     * (a track of silence), null while it is being listened to or not known.
     */
    audible: Boolean? = null,
    /**
     * A file shared from another app: the projects it can be added to, above
     * the formats (see IntakeProjectsSection); null for none.
     */
    addToProject: (@Composable (Modifier) -> Unit)? = null,
    /** The formats chosen last, the last one first: those this file can become come above the others (issue #52). */
    recentFormats: List<OutputFormat> = emptyList(),
    /** The bitrate each sound format was last given, shown with the recent ones. */
    soundBitrates: Map<OutputFormat, Int> = emptyMap(),
    onClearRecent: () -> Unit = {},
) {
    val groupedFormats = OutputFormat.entries.groupBy { shownCategory(it) }
    val suggestion = suggestedFormat(mediaInfo)
    // More formats in a row as the window widens (a phone on its side, a tablet), kept
    // together in the middle of a monitor.
    val window = LocalWindowLayout.current
    // The plain look: one column of rows, a readable width (see compactLayout).
    val compact = compactLayout
    val side = window.sidePadding(if (compact) WindowLayout.READABLE_WIDTH else PICKER_MAX_WIDTH)
    val columns = if (compact) 1 else ((window.width - side * 2 + 12.dp) / (TILE_WIDTH + 12.dp)).toInt().coerceIn(MIN_COLUMNS, MAX_COLUMNS)
    // What has already popped in: scrolled back into view, it is simply there.
    val entrance = remember { Entrance(android.os.SystemClock.uptimeMillis()) }
    // As they were when a format is chosen: it does not jump to the front as the screen leaves.
    var held by remember { mutableStateOf<List<OutputFormat>?>(null) }
    val choose: (OutputFormat) -> Unit = { format ->
        held = recentFormats
        onFormatSelected(format)
    }
    // One row of them; not the one suggested just below.
    val recent = (held ?: recentFormats)
        .filter { it != suggestion && offeredFor(it, mediaInfo, audible) && (!it.isTranscript || transcriptReady) }
        .take(if (compact) COMPACT_RECENT else columns)

    LazyVerticalGrid(
        columns = GridCells.Fixed(columns),
        contentPadding = PaddingValues(start = side, end = side, top = 8.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(if (compact) listMetrics.groupGap else 12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        // Where each piece stands in the order of popping in.
        var order = 0
        item(span = { GridItemSpan(columns) }, key = "header") {
            Header(fileName = fileName, mediaInfo = mediaInfo, onBack = onBack)
        }
        if (addToProject != null) {
            val at = order++
            item(span = { GridItemSpan(columns) }, key = "intake") {
                addToProject(Modifier.enterOnce("intake", at, entrance))
            }
            val newAt = order++
            item(span = { GridItemSpan(columns) }, key = "intake_new") {
                Text(
                    text = stringResource(R.string.intake_new),
                    style = SettingsGroupTitle,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .enterOnce("intake_new", newAt, entrance)
                        .padding(start = 8.dp, top = 12.dp)
                        .semantics { heading() },
                )
            }
        }
        if (recent.isNotEmpty()) {
            val headAt = order++
            item(span = { GridItemSpan(columns) }, key = "recent") {
                RecentHeader(onClear = onClearRecent, modifier = Modifier.enterOnce("recent", headAt, entrance))
            }
            val at = order++
            if (compact) {
                item(key = "recent_rows") {
                    FormatGroup(
                        title = null,
                        formats = recent,
                        modifier = Modifier.enterOnce("recent_rows", at, entrance),
                        note = { format -> soundBitrates[format]?.let { stringResource(R.string.value_kbps, it) } },
                    ) { format -> choose(format) }
                }
            } else {
                recent.forEachIndexed { index, format ->
                    // The last of a short row ends it: the suggestion under it starts its own.
                    val span = if (index == recent.lastIndex) columns - index else 1
                    item(span = { GridItemSpan(span) }, key = "recent_" + format.name) {
                        RecentTile(
                            format = format,
                            bitrateKbps = soundBitrates[format],
                            cells = span,
                            onClick = { choose(format) },
                            modifier = Modifier.enterOnce("recent_" + format.name, at + index, entrance),
                        )
                    }
                }
            }
        }
        if (suggestion != null) {
            val at = order++
            item(span = { GridItemSpan(columns) }, key = "suggested") {
                if (compact) {
                    FormatGroup(
                        title = stringResource(R.string.format_picker_suggested),
                        formats = listOf(suggestion),
                        modifier = Modifier.enterOnce("suggested", at, entrance),
                    ) { choose(suggestion) }
                } else {
                    SuggestedCard(
                        format = suggestion,
                        onClick = { choose(suggestion) },
                        modifier = Modifier.enterOnce("suggested", at, entrance),
                    )
                }
            }
        }
        FormatCategory.entries.forEach { category ->
            // A picture needs a picture and a sound file needs sound: a file with only
            // sound cannot become a picture, a photo (or a silent video) cannot become sound.
            if (category == FormatCategory.IMAGE && mediaInfo != null && !mediaInfo.isVideo) return@forEach
            if (category == FormatCategory.AUDIO && mediaInfo != null && !mediaInfo.hasAudio) return@forEach
            // Text holds two kinds: with sound it is what is said (transcripts and
            // subtitles); without, a picture or a silent video (no track, or a track
            // of silence: a recording made muted), it is the picture written in
            // characters (ASCII and ANSI art).
            val formats = (groupedFormats[category] ?: return@forEach).filter { offeredFor(it, mediaInfo, audible) }
            if (formats.isEmpty()) return@forEach
            if (compact) {
                // The plain look: the category's name over its formats, as one group of rows.
                val groupAt = order++
                item(key = category) {
                    FormatGroup(
                        title = stringResource(category.labelRes),
                        formats = formats,
                        modifier = Modifier.enterOnce(category, groupAt, entrance),
                        enabled = { format -> !format.isTranscript || transcriptReady },
                        note = { format -> if (format.isTranscript && !transcriptReady) stringResource(R.string.format_txt_needs_model) else null },
                    ) { format ->
                        if (format.isTranscript && !transcriptReady) onOpenSmartFeatures() else choose(format)
                    }
                }
                return@forEach
            }
            val bannerAt = order++
            item(span = { GridItemSpan(columns) }, key = category) {
                CategoryBanner(
                    category = category,
                    count = formats.size,
                    // Without sound Text holds only ASCII and ANSI art: its film and words say so.
                    pictures = category == FormatCategory.TEXT && formats.all { it.isTextArt },
                    modifier = Modifier.enterOnce(category, bannerAt, entrance),
                )
            }
            // The tiles follow their banner, one step apart within the row.
            val tilesAt = order++
            formats.forEachIndexed { index, format ->
                item(key = format) {
                    val enter = Modifier.enterOnce(format, tilesAt + index % columns, entrance)
                    if (format.isTranscript) {
                        // Greyed out until the speech model is set up; then it is a tap away.
                        FormatTile(
                            format = format,
                            enabled = transcriptReady,
                            note = if (transcriptReady) null else stringResource(R.string.format_txt_needs_model),
                            onClick = { if (transcriptReady) choose(format) else onOpenSmartFeatures() },
                            modifier = enter,
                        )
                    } else {
                        FormatTile(format = format, onClick = { choose(format) }, modifier = enter)
                    }
                }
            }
        }
    }
}

/**
 * The plain look's formats (see compactLayout): [title] over one group of rows,
 * each with the format's badge, name and what it is good for (or [note]); a
 * row not [enabled] is faint, and a tap still goes to [onClick] (a transcript
 * then opens where the speech model is set up).
 */
@Composable
private fun FormatGroup(
    title: String?,
    formats: List<OutputFormat>,
    modifier: Modifier = Modifier,
    enabled: (OutputFormat) -> Boolean = { true },
    note: @Composable (OutputFormat) -> String? = { null },
    onClick: (OutputFormat) -> Unit,
) {
    val metrics = listMetrics
    ListGroup(
        title = title,
        titleStyle = SettingsGroupTitle,
        titleColor = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier,
        rows = formats.map { format ->
            val row: @Composable (Shape) -> Unit = { shape ->
                val faint = !enabled(format)
                ListRow(
                    shape = shape,
                    title = stringResource(format.labelRes),
                    summary = note(format) ?: stringResource(formatDescriptionRes(format)),
                    titleStyle = SettingsRowTitle,
                    summaryMaxLines = 2,
                    leading = { pressed -> FormatBadge(format = format, size = metrics.badge, morphed = pressed) },
                    modifier = if (faint) Modifier.graphicsLayer { alpha = 0.45f } else Modifier,
                    onClick = { onClick(format) },
                )
            }
            row
        },
    )
}

/** Whether a file like [info] can become a [format]; [audible]: whether its sound can be heard (null: not known). */
private fun offeredFor(format: OutputFormat, info: MediaInfo?, audible: Boolean?): Boolean = info == null || when {
    format.isTranscript -> info.hasAudio && audible != false
    format.isTextArt -> info.isVideo && (!info.hasAudio || audible == false)
    format.isImage -> info.isVideo
    format.isAudioOnly -> info.hasAudio
    // A GIF is only a picture (it holds no sound): nothing of a file with only sound.
    format == OutputFormat.GIF -> info.isVideo
    else -> true
}

/** Over the formats chosen last: what they are, and a button that forgets them. */
@Composable
private fun RecentHeader(onClear: () -> Unit, modifier: Modifier = Modifier) {
    val haptic = LocalHapticFeedback.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier.fillMaxWidth().padding(start = 8.dp),
    ) {
        Text(
            text = stringResource(R.string.format_picker_recent),
            style = SettingsGroupTitle,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f).semantics { heading() },
        )
        TextButton(
            onClick = {
                haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
                onClear()
            },
        ) {
            Text(stringResource(R.string.format_picker_recent_clear))
        }
    }
}

/**
 * A format chosen before, on a tile like the others' but coloured, with the bitrate it was
 * last given in place of what it is good for. It keeps to one of its [cells], however many
 * the grid gives it to end the row.
 */
@Composable
private fun RecentTile(format: OutputFormat, bitrateKbps: Int?, cells: Int, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
        FormatTile(
            format = format,
            note = bitrateKbps?.let { stringResource(R.string.value_kbps, it) },
            onClick = onClick,
            container = MaterialTheme.colorScheme.secondaryContainer,
            content = MaterialTheme.colorScheme.onSecondaryContainer,
            modifier = modifier.weight(1f),
        )
        repeat(cells - 1) { Spacer(modifier = Modifier.weight(1f)) }
    }
}

/** The format most files of this kind want: MP4 for a video, MP3 for sound alone. */
private fun suggestedFormat(info: MediaInfo?): OutputFormat? = when {
    info == null -> null
    info.isVideo && info.durationMs > 0 -> OutputFormat.MP4
    info.hasAudio && !info.isVideo -> OutputFormat.MP3
    else -> null
}

/** Back, the title set large, the file and what is known of it. */
@Composable
private fun Header(fileName: String, mediaInfo: MediaInfo?, onBack: () -> Unit) {
    Column(modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp)) {
        FilledTonalIconButton(onClick = onBack) {
            Icon(Icons.Rounded.ArrowBackIosNew, contentDescription = stringResource(R.string.action_back), modifier = Modifier.size(20.dp))
        }
        val compact = compactLayout
        Spacer(modifier = Modifier.height(if (compact) 8.dp else 20.dp))
        Text(
            text = stringResource(R.string.format_picker_title),
            style = (if (compact) MaterialTheme.typography.headlineMediumEmphasized else MaterialTheme.typography.displaySmallEmphasized)
                .copy(fontFamily = DisplayFamily, fontWeight = FontWeight(760)),
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.padding(horizontal = 4.dp),
        )
        Spacer(modifier = Modifier.height(if (compact) 10.dp else 16.dp))
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        ) {
            FactPill(icon = Icons.Rounded.VideoFile, text = fileName, emphasized = true)
            if (mediaInfo != null) {
                if (mediaInfo.durationMs > 0) {
                    FactPill(Icons.Rounded.Schedule, mediaInfo.durationFormatted, label = stringResource(R.string.media_info_duration))
                }
                if (mediaInfo.isVideo && mediaInfo.width > 0) {
                    FactPill(
                        Icons.Rounded.AspectRatio,
                        stringResource(R.string.media_info_resolution_value, mediaInfo.width, mediaInfo.height),
                        label = stringResource(R.string.media_info_resolution),
                    )
                }
                if (mediaInfo.fileSizeBytes > 0) {
                    FactPill(Icons.Rounded.Description, mediaInfo.fileSizeFormatted, label = stringResource(R.string.media_info_size))
                }
            }
        }
    }
}

/** One fact about the file in a capsule (its icon read out as [label]); the file's name stands out. */
@Composable
private fun FactPill(icon: ImageVector, text: String, emphasized: Boolean = false, label: String? = null) {
    val container = if (emphasized) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh
    val content = if (emphasized) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurfaceVariant
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .height(40.dp)
            .clip(CircleShape)
            .background(container)
            .padding(start = 12.dp, end = 16.dp),
    ) {
        Icon(icon, contentDescription = label, tint = content, modifier = Modifier.size(18.dp))
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = text,
            style = if (emphasized) MaterialTheme.typography.labelLargeEmphasized else MaterialTheme.typography.labelLarge,
            color = content,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = if (emphasized) Modifier.widthIn(max = 220.dp) else Modifier,
        )
    }
}

/** The best fit for the file, large: its badge, its name and what it is good for. */
@Composable
private fun SuggestedCard(format: OutputFormat, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .springPress(interaction, pressedScale = 0.97f)
            .fillMaxWidth()
            .clip(RoundedCornerShape(36.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .clickable(interactionSource = interaction, indication = LocalIndication.current, role = Role.Button, onClick = onClick)
            .padding(20.dp),
    ) {
        FormatBadge(format = format, size = 88.dp, morphed = pressed)
        Spacer(modifier = Modifier.width(20.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = stringResource(R.string.format_picker_suggested),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
            )
            Text(
                text = stringResource(format.labelRes),
                style = MaterialTheme.typography.headlineMediumEmphasized.copy(fontFamily = DisplayFamily, fontWeight = FontWeight(760)),
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = stringResource(formatDescriptionRes(format)),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/**
 * A category as a banner: its film playing (FormatShowcase), its badge in its
 * own shape breathing into a circle and back, its name, what it holds and how
 * many formats it has. The tiles of its formats follow under it.
 */
@Composable
private fun CategoryBanner(category: FormatCategory, count: Int, modifier: Modifier = Modifier, pictures: Boolean = false) {
    val scheme = MaterialTheme.colorScheme
    val colors = categoryColors(category)
    val reduced = rememberReducedMotion()
    var breathe by remember { mutableStateOf(false) }
    if (!reduced) {
        LaunchedEffect(Unit) {
            while (true) {
                delay(BADGE_BREATH_MS)
                breathe = !breathe
            }
        }
    }
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = 16.dp, bottom = 2.dp)
            .clip(RoundedCornerShape(32.dp))
            .background(scheme.surfaceContainerHigh)
            .padding(8.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(BANNER_FILM_HEIGHT)
                .clip(RoundedCornerShape(24.dp)),
        ) {
            CategoryShowcase(category, modifier = Modifier.fillMaxSize(), pictures = pictures)
            MorphingContainer(
                from = categoryShape(category),
                to = MaterialShapes.Circle,
                morphed = breathe,
                color = colors.container,
                modifier = Modifier.align(Alignment.TopStart).padding(10.dp).size(44.dp),
            ) {
                Icon(categoryIcon(category), contentDescription = null, tint = colors.content, modifier = Modifier.size(22.dp))
            }
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth().padding(start = 8.dp, end = 4.dp, top = 12.dp, bottom = 6.dp),
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(category.labelRes),
                    style = PanelTitleStyle,
                    color = scheme.onSurface,
                    modifier = Modifier.semantics { heading() },
                )
                Text(
                    text = stringResource(if (pictures) R.string.format_category_text_art_hint else categoryHintRes(category)),
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant,
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = pluralStringResource(R.plurals.format_category_count, count, count),
                style = MaterialTheme.typography.labelLargeEmphasized,
                color = colors.content,
                modifier = Modifier
                    .clip(CircleShape)
                    .background(colors.container)
                    .padding(horizontal = 12.dp, vertical = 6.dp),
            )
        }
    }
}

/** When the screen opened, and the keys of what has popped in since. */
private class Entrance(val startMs: Long) {
    val shown = mutableSetOf<Any>()
}

/**
 * Pops in (fades, grows from a little smaller and rises, on the theme's slow
 * spatial spring) the first time the item with [key] is shown, [order] steps
 * after the top of the screen. Shown again after a scroll, it is simply there;
 * with the system's animations off, always.
 */
@Composable
private fun Modifier.enterOnce(key: Any, order: Int, entrance: Entrance): Modifier {
    val reduced = rememberReducedMotion()
    val first = remember { !reduced && entrance.shown.add(key) }
    val progress = remember { Animatable(if (first) 0f else 1f) }
    val spec = MaterialTheme.motionScheme.slowSpatialSpec<Float>()
    if (first) {
        LaunchedEffect(Unit) {
            // Its turn counts from the screen's opening: what a scroll brings in later comes at once.
            val elapsed = android.os.SystemClock.uptimeMillis() - entrance.startMs
            delay((order.coerceAtMost(MAX_ENTER_STEPS) * ENTER_STAGGER_MS - elapsed).coerceAtLeast(0L))
            progress.animateTo(1f, spec)
        }
    }
    return graphicsLayer {
        val p = progress.value
        alpha = p.coerceIn(0f, 1f)
        val scale = 0.86f + 0.14f * p
        scaleX = scale
        scaleY = scale
        translationY = (1f - p) * 36.dp.toPx()
    }
}

/**
 * One output format: its badge (the extension in its category's shape, which
 * morphs into a circle under the finger) and what it is good for, on a very
 * round tile that squishes.
 */
@Composable
private fun FormatTile(
    format: OutputFormat,
    onClick: () -> Unit,
    enabled: Boolean = true,
    note: String? = null,
    modifier: Modifier = Modifier,
    container: Color = MaterialTheme.colorScheme.surfaceContainer,
    content: Color = MaterialTheme.colorScheme.onSurfaceVariant,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
        modifier = modifier
            .springPress(interaction, pressedScale = 0.92f)
            .fillMaxWidth()
            // One height for every tile, so that a row of them lines up.
            .height(148.dp)
            .clip(RoundedCornerShape(28.dp))
            .background(container)
            .clickable(interactionSource = interaction, indication = LocalIndication.current, role = Role.Button, onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 14.dp)
            .graphicsLayer { alpha = if (enabled) 1f else 0.45f },
    ) {
        FormatBadge(format = format, size = 60.dp, morphed = pressed)
        Spacer(modifier = Modifier.height(10.dp))
        Text(
            text = note ?: stringResource(formatDescriptionRes(format)),
            style = MaterialTheme.typography.labelMedium,
            color = content,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
