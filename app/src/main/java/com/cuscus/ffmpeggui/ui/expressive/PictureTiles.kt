@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.cuscus.ffmpeggui.ui.expressive

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/*
 * Choices told by a little picture that plays what each one does: the
 * transitions and the effects. One tile and one way of laying them out, so
 * that the panels offering them look and feel the same.
 */

/** A tile's frame, the ring round its picture included. */
private val FRAME_WIDTH = 80.dp
private val FRAME_HEIGHT = 58.dp

/** The whole tile: its name may be a little wider than its frame. */
private val TILE_WIDTH = FRAME_WIDTH + 12.dp

/** The space between two tiles, and how many rows they lie in. */
private val TILE_GAP = 4.dp
private const val TILE_ROWS = 2

/**
 * One choice: [picture], filling a small frame, and its name below. Chosen,
 * the frame rounds off and a ring and a check pop in; it squishes under the
 * finger. The name keeps the room of [labelLines] lines, needed or not, so that
 * the tiles stay level; on a single line a long one gets a little smaller
 * rather than lose its end.
 */
@Composable
fun PictureTile(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    labelLines: Int = 2,
    picture: @Composable BoxScope.() -> Unit,
) {
    val haptic = LocalHapticFeedback.current
    val interaction = remember { MutableInteractionSource() }
    val motion = MaterialTheme.motionScheme
    val scheme = MaterialTheme.colorScheme
    val radius by animateDpAsState(if (selected) 22.dp else 12.dp, motion.defaultSpatialSpec(), label = "tileRadius")
    val ring by animateColorAsState(if (selected) scheme.primary else Color.Transparent, motion.defaultEffectsSpec(), label = "tileRing")
    val checkScale by animateFloatAsState(if (selected) 1f else 0f, motion.fastSpatialSpec(), label = "tileCheck")
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
            .width(TILE_WIDTH)
            .springPress(interaction, pressedScale = 0.9f)
            .clickable(interactionSource = interaction, indication = null, enabled = enabled, role = Role.RadioButton) {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onClick()
            }
            .semantics { this.selected = selected }
            .padding(vertical = 4.dp),
    ) {
        Box {
            Box(
                modifier = Modifier
                    .size(FRAME_WIDTH, FRAME_HEIGHT)
                    .border(3.dp, ring, RoundedCornerShape(radius + 4.dp))
                    .padding(5.dp)
                    .clip(RoundedCornerShape(radius)),
                content = picture,
            )
            // The check pops in and out with a spring.
            if (checkScale > 0f) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .graphicsLayer {
                            scaleX = checkScale
                            scaleY = checkScale
                            alpha = checkScale.coerceIn(0f, 1f)
                        }
                        .size(20.dp)
                        .clip(CircleShape)
                        .background(scheme.primary),
                ) {
                    Icon(Icons.Rounded.Check, contentDescription = null, tint = scheme.onPrimary, modifier = Modifier.size(14.dp))
                }
            }
        }
        Spacer(modifier = Modifier.height(4.dp))
        val style = if (selected) MaterialTheme.typography.labelMediumEmphasized else MaterialTheme.typography.labelMedium
        Text(
            text = label,
            style = style,
            color = if (selected) scheme.onSurface else scheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            minLines = labelLines,
            maxLines = labelLines,
            overflow = TextOverflow.Ellipsis,
            autoSize = if (labelLines == 1) {
                TextAutoSize.StepBased(minFontSize = 9.sp, maxFontSize = style.fontSize, stepSize = 0.5.sp)
            } else {
                null
            },
        )
    }
}

/** The picture of the tile that picks none of the others. */
@Composable
fun BoxScope.NonePicture() {
    val scheme = MaterialTheme.colorScheme
    Box(contentAlignment = Alignment.Center, modifier = Modifier.matchParentSize().background(scheme.surfaceContainerHighest)) {
        Icon(Icons.Rounded.Block, contentDescription = null, tint = scheme.onSurfaceVariant, modifier = Modifier.size(22.dp))
    }
}

/**
 * [items] as [tile]s in two rows that scroll sideways, one after the other
 * down each column. The one at [chosen] (below 0: none) is brought in sight
 * as they open.
 */
@Composable
fun <T> PictureTileRows(items: List<T>, chosen: Int, modifier: Modifier = Modifier, tile: @Composable (T) -> Unit) {
    val scroll = rememberScrollState()
    val density = LocalDensity.current
    val arrive = MaterialTheme.motionScheme.defaultSpatialSpec<Float>()
    LaunchedEffect(Unit) {
        val column = chosen.coerceAtLeast(0) / TILE_ROWS
        scroll.animateScrollTo(with(density) { ((TILE_WIDTH + TILE_GAP) * column).roundToPx() }, arrive)
    }
    Row(
        horizontalArrangement = Arrangement.spacedBy(TILE_GAP),
        modifier = modifier.fillMaxWidth().selectableGroup().horizontalScroll(scroll),
    ) {
        items.chunked(TILE_ROWS).forEach { column ->
            Column(verticalArrangement = Arrangement.spacedBy(TILE_GAP)) { column.forEach { tile(it) } }
        }
    }
}
