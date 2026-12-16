@file:OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalFoundationApi::class)

package com.cuscus.ffmpeggui.ui.expressive

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.graphics.shapes.RoundedPolygon
import com.cuscus.ffmpeggui.ToneColors

/*
 * The grouped lists of the app, in the style of Material 3 Expressive: the rows
 * of a group touch, very round at the group's ends and barely round between,
 * each with a badge (or a picture, a format) at its start that morphs under
 * the finger, a spring squish and a haptic tick.
 *
 * The settings and About pages are built of them; with the plain look (issue
 * #44, LocalSimpleShapes) the home and the format picker are too, and every
 * list is denser, as are the export sheets, the export's progress and its
 * result (their cards, main buttons and big pictures). Their sizes live here only (ListMetrics), so that a screen
 * says what a row holds, never how big it is: a change of size is made once.
 */

/**
 * The plain look's compact layout (Settings > Appearance, "Simple shapes"):
 * the home and the format picker are lists of rows instead of cards and
 * tiles, and every list is denser. The same switch as the round shapes.
 */
val compactLayout: Boolean
    @Composable @ReadOnlyComposable
    get() = LocalSimpleShapes.current

/**
 * The sizes of a list: its rows' badge and icon, their padding, the gap
 * between the badge and the words, between the rows of a group and between
 * groups. Two sets: [Roomy] (the app's own look) and [Compact] (the plain look).
 * Rows never go under [minHeight], the size a finger needs.
 */
@Immutable
data class ListMetrics(
    val badge: Dp,
    val icon: Dp,
    val paddingHorizontal: Dp,
    val paddingVertical: Dp,
    val badgeGap: Dp,
    val rowGap: Dp,
    val groupGap: Dp,
    val minHeight: Dp,
    /** How round a group is at its ends, and between its rows. */
    val outerRadius: Dp,
    val innerRadius: Dp,
    /**
     * The height of a screen's main button (Convert, Share, Back to the editor),
     * and how round a card standing alone is (a sheet's header, the file made).
     */
    val actionHeight: Dp,
    val cardRadius: Dp,
) {
    companion object {
        val Roomy = ListMetrics(
            badge = 44.dp,
            icon = 22.dp,
            paddingHorizontal = 16.dp,
            paddingVertical = 14.dp,
            badgeGap = 16.dp,
            rowGap = 3.dp,
            groupGap = 16.dp,
            minHeight = 56.dp,
            outerRadius = 28.dp,
            innerRadius = 6.dp,
            actionHeight = 64.dp,
            cardRadius = 32.dp,
        )
        val Compact = ListMetrics(
            badge = 36.dp,
            icon = 20.dp,
            paddingHorizontal = 14.dp,
            paddingVertical = 8.dp,
            badgeGap = 14.dp,
            rowGap = 2.dp,
            groupGap = 12.dp,
            // Still a finger's size: denser is never harder to touch.
            minHeight = 56.dp,
            outerRadius = 20.dp,
            innerRadius = 4.dp,
            // Still a finger's size, as the rows.
            actionHeight = 56.dp,
            cardRadius = 24.dp,
        )
    }
}

/** The sizes of the lists in the look in use (see [ListMetrics]). */
val listMetrics: ListMetrics
    @Composable @ReadOnlyComposable
    get() = if (LocalSimpleShapes.current) ListMetrics.Compact else ListMetrics.Roomy

/** The shape of row [index] of a group of [count] with [metrics]: round at the group's ends. */
fun listRowShape(index: Int, count: Int, metrics: ListMetrics = ListMetrics.Roomy): Shape {
    val outer = metrics.outerRadius
    val inner = metrics.innerRadius
    return when {
        count <= 1 -> RoundedCornerShape(outer)
        index == 0 -> RoundedCornerShape(topStart = outer, topEnd = outer, bottomEnd = inner, bottomStart = inner)
        index == count - 1 -> RoundedCornerShape(topStart = inner, topEnd = inner, bottomEnd = outer, bottomStart = outer)
        else -> RoundedCornerShape(inner)
    }
}

/**
 * Rows that belong together, with an optional [title] above them (in
 * [titleStyle] and [titleColor]). Each row is given its shape in the group.
 */
@Composable
fun ListGroup(
    title: String?,
    rows: List<@Composable (Shape) -> Unit>,
    titleStyle: TextStyle,
    modifier: Modifier = Modifier,
    titleColor: Color = MaterialTheme.colorScheme.primary,
) {
    val metrics = listMetrics
    Column(modifier = modifier.fillMaxWidth()) {
        if (title != null) {
            Text(
                text = title,
                style = titleStyle,
                color = titleColor,
                modifier = Modifier.padding(start = 20.dp, bottom = if (compactLayout) 6.dp else 10.dp, top = 8.dp),
            )
        }
        Column(verticalArrangement = Arrangement.spacedBy(metrics.rowGap)) {
            rows.forEachIndexed { index, row -> row(listRowShape(index, rows.size, metrics)) }
        }
    }
}

/**
 * One row of a group: what it starts with ([leading], told whether the row is
 * pressed), a [title] in [titleStyle] and a [summary], something under them
 * ([below]) and at the end ([trailing]). Pressed it squishes and the phone
 * ticks ([haptic]); [onLongClick] adds a long press (said as
 * [onLongClickLabel]); [onClick] null makes it a plain row. A row that is not
 * [enabled] is faint and does nothing.
 */
@Composable
fun ListRow(
    shape: Shape,
    title: String,
    summary: String?,
    titleStyle: TextStyle,
    leading: @Composable (pressed: Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    role: Role = Role.Button,
    haptic: HapticFeedbackType = HapticFeedbackType.ContextClick,
    onClick: (() -> Unit)? = null,
    onLongClick: (() -> Unit)? = null,
    onLongClickLabel: String? = null,
    container: Color = MaterialTheme.colorScheme.surfaceContainerHigh,
    titleColor: Color = MaterialTheme.colorScheme.onSurface,
    summaryColor: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    /** At most this many lines of summary; a summary is never cut otherwise. */
    summaryMaxLines: Int = Int.MAX_VALUE,
    below: (@Composable () -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    val metrics = listMetrics
    val haptics = LocalHapticFeedback.current
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val alpha = if (enabled) 1f else 0.45f
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .springPress(interaction, pressedScale = 0.97f)
            .fillMaxWidth()
            .heightIn(min = metrics.minHeight)
            .clip(shape)
            .background(container)
            .then(
                if (onClick != null) {
                    Modifier.combinedClickable(
                        interactionSource = interaction,
                        indication = LocalIndication.current,
                        enabled = enabled,
                        role = role,
                        onLongClickLabel = onLongClickLabel,
                        onLongClick = onLongClick?.let { long ->
                            {
                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                long()
                            }
                        },
                        onClick = {
                            haptics.performHapticFeedback(haptic)
                            onClick()
                        },
                    )
                } else {
                    Modifier
                },
            )
            .padding(horizontal = metrics.paddingHorizontal, vertical = metrics.paddingVertical)
            .graphicsLayer { this.alpha = alpha },
    ) {
        leading(pressed)
        Spacer(modifier = Modifier.width(metrics.badgeGap))
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, style = titleStyle, color = titleColor)
            if (summary != null) {
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = summary,
                    style = MaterialTheme.typography.bodyMedium,
                    color = summaryColor,
                    maxLines = summaryMaxLines,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (below != null) {
                Spacer(modifier = Modifier.height(4.dp))
                below()
            }
        }
        if (trailing != null) {
            Spacer(modifier = Modifier.width(12.dp))
            trailing()
        }
    }
}

/**
 * A row's badge: [icon] in [badge] (a circle with the plain look), in
 * [colors], the size of the list's badges; it morphs into a circle while
 * [pressed].
 */
@Composable
internal fun ListBadge(icon: ImageVector, badge: RoundedPolygon, colors: ToneColors, pressed: Boolean) {
    val metrics = listMetrics
    MorphingContainer(
        from = badge,
        to = MaterialShapes.Circle,
        morphed = pressed,
        color = colors.container,
        modifier = Modifier.size(metrics.badge),
    ) {
        Icon(icon, contentDescription = null, tint = colors.content, modifier = Modifier.size(metrics.icon))
    }
}
