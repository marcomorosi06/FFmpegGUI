@file:OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package com.cuscus.ffmpeggui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.IosShare
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.movableContentOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.graphics.shapes.RoundedPolygon
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.cuscus.ffmpeggui.core.model.OutputFormat
import com.cuscus.ffmpeggui.ui.adaptive.LocalWindowLayout
import com.cuscus.ffmpeggui.ui.expressive.ListBadge
import com.cuscus.ffmpeggui.ui.expressive.ListGroup
import com.cuscus.ffmpeggui.ui.expressive.listMetrics
import com.cuscus.ffmpeggui.ui.expressive.compactLayout
import com.cuscus.ffmpeggui.ui.theme.DisplayFamily
import com.cuscus.ffmpeggui.ui.theme.SheetItemStyle
import com.cuscus.ffmpeggui.ui.theme.SheetSectionStyle
import java.util.Locale

/*
 * The export sheet of every editor, in the app's own look: a header that says
 * what comes out (the format's badge, the title in the display face, and a few
 * facts about the file), then the settings as the app's grouped lists (rows
 * that touch, each with a morphing badge, its title and its value in a pill,
 * the choices under them), the command, and the Convert button, always in reach.
 * With the plain look (Settings > Appearance, "Simple shapes") it is denser: a
 * smaller header and badge, tighter rows and gaps, a lower button (listMetrics).
 *
 * Where two panes fit (a phone on its side, a tablet, a monitor) the header and
 * the button stand on one side and the settings scroll on the other.
 */

/** Something the file will be, shown under the sheet's title: an [icon] and a few words. */
@Immutable
internal class ExportFact(val icon: ImageVector, val text: String)

/**
 * The export sheet: the header (with [facts]), the [settings] (dimmed and
 * frozen while a hand-written command decides, with a line saying so; built of
 * [ExportGroup]s), the [command], and the Convert button pinned under them, or
 * beside them with the header where two panes fit (see WindowLayout).
 */
@Composable
internal fun ExportSheet(
    format: OutputFormat,
    isManualMode: Boolean,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
    command: @Composable () -> Unit,
    facts: List<ExportFact> = emptyList(),
    settings: @Composable ColumnScope.() -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val name = formatShortName(format)
    val window = LocalWindowLayout.current
    val twoPanes = window.twoPanes
    // A phone on its side: every line of height counts.
    val short = window.isShortLandscape
    val scroll = rememberScrollState()
    // Moved, not built again, when the phone is turned with the sheet open: what is open in it stays open.
    val currentManual by rememberUpdatedState(isManualMode)
    val currentSettings by rememberUpdatedState(settings)
    val currentCommand by rememberUpdatedState(command)
    val body = remember {
        movableContentOf { ExportBody(isManualMode = currentManual, settings = currentSettings, command = currentCommand) }
    }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        sheetMaxWidth = if (twoPanes) WIDE_SHEET else BottomSheetDefaults.SheetMaxWidth,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        dragHandle = { if (short) LowDragHandle() else BottomSheetDefaults.DragHandle() },
    ) {
        // As wide as a phone on its side, the sheet reaches under its camera hole.
        val sides = Modifier
            .fillMaxWidth()
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
        if (twoPanes) {
            // What comes out and the button on one side, always in sight; the settings scroll on the other.
            Row(
                horizontalArrangement = Arrangement.spacedBy(24.dp),
                modifier = sides.padding(horizontal = if (short) 16.dp else 24.dp),
            ) {
                Column(modifier = Modifier.width(if (window.isExpanded) SIDE_PANE else NARROW_SIDE_PANE)) {
                    Column(modifier = Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
                        ExportHeader(format = format, facts = facts, small = short)
                    }
                    ExportButton(name = name, onConfirm = onConfirm, modifier = Modifier.padding(top = 16.dp, bottom = 20.dp))
                }
                Column(modifier = Modifier.weight(1f).verticalScroll(scroll).padding(bottom = 20.dp)) { body() }
            }
        } else {
            Column(modifier = sides.padding(horizontal = 16.dp)) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(listMetrics.groupGap),
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .verticalScroll(scroll)
                        .padding(bottom = 12.dp),
                ) {
                    ExportHeader(format = format, facts = facts, small = false)
                    body()
                }
                ExportButton(name = name, onConfirm = onConfirm, modifier = Modifier.padding(top = 4.dp, bottom = 20.dp))
            }
        }
    }
}

/** What scrolls in the sheet: the line about a hand-written command, the settings and the command. */
@Composable
private fun ExportBody(isManualMode: Boolean, settings: @Composable ColumnScope.() -> Unit, command: @Composable () -> Unit) {
    val motion = MaterialTheme.motionScheme
    val metrics = listMetrics
    Column(verticalArrangement = Arrangement.spacedBy(metrics.groupGap), modifier = Modifier.fillMaxWidth()) {
        AnimatedVisibility(
            visible = isManualMode,
            enter = expandVertically(motion.defaultSpatialSpec()) + fadeIn(),
            exit = shrinkVertically(motion.fastSpatialSpec()) + fadeOut(),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(if (compactLayout) metrics.outerRadius else 24.dp))
                    .background(MaterialTheme.colorScheme.tertiaryContainer)
                    .padding(horizontal = metrics.paddingHorizontal, vertical = if (compactLayout) 12.dp else 16.dp),
            ) {
                Icon(Icons.Rounded.Terminal, contentDescription = null, tint = MaterialTheme.colorScheme.onTertiaryContainer, modifier = Modifier.size(22.dp))
                Spacer(modifier = Modifier.width(12.dp))
                Text(
                    text = stringResource(R.string.export_manual_banner),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onTertiaryContainer,
                )
            }
        }
        // A hand-written command freezes the settings: it decides.
        Column(
            verticalArrangement = Arrangement.spacedBy(metrics.groupGap),
            modifier = Modifier
                .fillMaxWidth()
                .graphicsLayer { alpha = if (isManualMode) 0.38f else 1f },
            content = settings,
        )
        command()
    }
}

/** Makes the file, in the format called [name]. */
@Composable
private fun ExportButton(name: String, onConfirm: () -> Unit, modifier: Modifier = Modifier) {
    val haptic = LocalHapticFeedback.current
    Button(
        onClick = {
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            onConfirm()
        },
        shapes = ButtonDefaults.shapes(),
        modifier = modifier
            .fillMaxWidth()
            .height(listMetrics.actionHeight),
    ) {
        Icon(Icons.Rounded.IosShare, contentDescription = null, modifier = Modifier.size(24.dp))
        Spacer(modifier = Modifier.width(12.dp))
        Text(
            text = stringResource(R.string.export_convert_to, name),
            style = MaterialTheme.typography.titleMediumEmphasized.copy(fontFamily = DisplayFamily, fontWeight = FontWeight(640)),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** The sheet's grip with less room round it, for a window that is not high. */
@Composable
private fun LowDragHandle() {
    Box(
        modifier = Modifier
            .padding(vertical = 10.dp)
            .size(width = 32.dp, height = 4.dp)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.onSurfaceVariant),
    )
}

/**
 * What comes out: the format's badge, the title, and the [facts] of the file in
 * pills under it, plainly on the sheet. [small] (and with the plain look) with
 * a smaller badge and title.
 */
@Composable
private fun ExportHeader(format: OutputFormat, facts: List<ExportFact>, small: Boolean) {
    val low = small || compactLayout
    val title = if (low) MaterialTheme.typography.headlineSmallEmphasized else MaterialTheme.typography.headlineLargeEmphasized
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp, vertical = if (low) 0.dp else 4.dp)
            .animateContentSize(MaterialTheme.motionScheme.defaultSpatialSpec()),
    ) {
        FormatBadge(format = format, size = if (low) COMPACT_BADGE else HEADER_BADGE)
        Spacer(modifier = Modifier.width(if (low) 14.dp else 18.dp))
        Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.weight(1f)) {
            Text(
                text = stringResource(R.string.export_title),
                style = title.copy(fontFamily = DisplayFamily, fontWeight = FontWeight(760)),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                modifier = Modifier.semantics { heading() },
            )
            if (facts.isNotEmpty()) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                ) {
                    facts.forEach { fact -> FactPill(fact) }
                }
            }
        }
    }
}

/** One fact of the file: its icon and its words, in a pill. */
@Composable
private fun FactPill(fact: ExportFact) {
    val scheme = MaterialTheme.colorScheme
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .clip(CircleShape)
            .background(scheme.surfaceContainerHighest)
            .padding(start = 10.dp, end = 14.dp, top = 6.dp, bottom = 6.dp),
    ) {
        Icon(fact.icon, contentDescription = null, tint = scheme.primary, modifier = Modifier.size(18.dp))
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = fact.text,
            style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
            color = scheme.onSurface,
            maxLines = 1,
        )
    }
}

/**
 * Settings that belong together, as one of the app's grouped lists: a [title]
 * (or none) over [rows] that touch, round at the group's ends. Nothing is
 * shown when there are no rows.
 */
@Composable
internal fun ExportGroup(title: String?, rows: List<@Composable (Shape) -> Unit>) {
    if (rows.isEmpty()) return
    ListGroup(title = title, rows = rows, titleStyle = SheetSectionStyle)
}

/**
 * One setting of the export sheet, a row of an [ExportGroup] drawn with
 * [shape]: a badge ([icon] in [badge], in [colors]), the [title] and the
 * chosen [value] in a pill, the choices ([content]) under them and a [note]
 * saying what the choice means. With no [title] the badge sits beside the
 * [content] instead (a slider that has its own label).
 */
@Composable
internal fun ExportSetting(
    shape: Shape,
    icon: ImageVector,
    badge: RoundedPolygon,
    colors: ToneColors,
    title: String?,
    value: String?,
    modifier: Modifier = Modifier,
    note: String? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val metrics = listMetrics
    val scheme = MaterialTheme.colorScheme
    val motion = MaterialTheme.motionScheme
    // Between the title, the choices and the note; tighter with the plain look.
    val compact = compactLayout
    val gap = if (compact) 10.dp else 14.dp
    Column(
        verticalArrangement = Arrangement.spacedBy(gap),
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = metrics.minHeight)
            .clip(shape)
            .background(scheme.surfaceContainerHigh)
            .padding(horizontal = metrics.paddingHorizontal, vertical = if (compact) 12.dp else 16.dp),
    ) {
        if (title != null) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                ListBadge(icon, badge, colors, pressed = false)
                Spacer(modifier = Modifier.width(metrics.badgeGap))
                Text(
                    text = title,
                    style = SheetItemStyle,
                    color = scheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (value != null) {
                    Spacer(modifier = Modifier.width(12.dp))
                    ValuePill(value)
                }
            }
            content()
        } else {
            Row(verticalAlignment = Alignment.Top) {
                Box(modifier = Modifier.padding(top = 2.dp)) { ListBadge(icon, badge, colors, pressed = false) }
                Spacer(modifier = Modifier.width(metrics.badgeGap))
                Column(verticalArrangement = Arrangement.spacedBy(gap), modifier = Modifier.weight(1f), content = content)
            }
        }
        if (note != null) {
            AnimatedContent(
                targetState = note,
                transitionSpec = { fadeIn(motion.defaultEffectsSpec()) togetherWith fadeOut(motion.fastEffectsSpec()) },
                label = "exportNote",
            ) { text ->
                Text(
                    text = text,
                    style = MaterialTheme.typography.bodyMedium,
                    color = scheme.onSurfaceVariant,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

/** The chosen value of a setting, in the display face, in a pill; it fades into a new value. */
@Composable
private fun ValuePill(text: String) {
    val scheme = MaterialTheme.colorScheme
    val motion = MaterialTheme.motionScheme
    AnimatedContent(
        targetState = text,
        transitionSpec = { fadeIn(motion.defaultEffectsSpec()) togetherWith fadeOut(motion.fastEffectsSpec()) },
        contentAlignment = Alignment.CenterEnd,
        label = "exportValue",
    ) { shown ->
        Box(
            modifier = Modifier
                .clip(CircleShape)
                .background(scheme.primaryContainer)
                .padding(horizontal = 14.dp, vertical = 6.dp),
        ) {
            Text(
                text = shown,
                style = MaterialTheme.typography.titleSmallEmphasized.copy(fontFamily = DisplayFamily, fontWeight = FontWeight(700), fontFeatureSettings = "tnum"),
                color = scheme.onPrimaryContainer,
                maxLines = 1,
            )
        }
    }
}

/** The colours of the badges of the sheet's groups: the picture, the sound, the file. */
@Immutable
internal class ExportTones(val picture: ToneColors, val sound: ToneColors, val file: ToneColors)

/** [ExportTones] from the theme's roles. */
@Composable
internal fun exportTones(): ExportTones {
    val scheme = MaterialTheme.colorScheme
    return ExportTones(
        picture = ToneColors(scheme.primaryContainer, scheme.onPrimaryContainer),
        sound = ToneColors(scheme.secondaryContainer, scheme.onSecondaryContainer),
        file = ToneColors(scheme.tertiaryContainer, scheme.onTertiaryContainer),
    )
}

/** [ms] as a length: "0:42", "12:05", "1:02:09". */
internal fun exportLength(ms: Long): String {
    val seconds = (ms.coerceAtLeast(0L) + 500L) / 1000L
    val hours = seconds / 3600L
    return if (hours > 0L) {
        String.format(Locale.ROOT, "%d:%02d:%02d", hours, (seconds / 60L) % 60L, seconds % 60L)
    } else {
        String.format(Locale.ROOT, "%d:%02d", seconds / 60L, seconds % 60L)
    }
}

/** The format's badge in the header, and with the plain look. */
private val HEADER_BADGE = 76.dp
private val COMPACT_BADGE = 56.dp

/** The widest the sheet gets with its two sides. */
private val WIDE_SHEET = 1040.dp

/** How wide the side with the header and the button is, and on a phone on its side. */
private val SIDE_PANE = 320.dp
private val NARROW_SIDE_PANE = 248.dp
