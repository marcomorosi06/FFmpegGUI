@file:OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)

package com.cuscus.ffmpeggui

import android.widget.Toast
import androidx.annotation.StringRes
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.TextButton
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.graphics.shapes.RoundedPolygon
import com.cuscus.ffmpeggui.core.tools.ToolPins
import com.cuscus.ffmpeggui.ui.expressive.MorphingContainer
import com.cuscus.ffmpeggui.ui.expressive.springPress
import com.cuscus.ffmpeggui.ui.theme.SheetSectionStyle
import com.cuscus.ffmpeggui.ui.theme.SheetTitleStyle

/*
 * "All tools" (issue #46): every tool of the row on one sheet, by what it
 * works on (the picture, texts and layers, the sound, the file), the pinned
 * ones first; a tap opens a tool, a long press pins it to the start of the
 * row, unpins it or moves it among the pinned (see core.tools.ToolPins). The
 * row is short on a phone: here nothing has to be scrolled sideways to be found.
 * At its end, "Add buttons" picks the buttons above the row (see AddBar).
 */

/** The groups of "All tools", in their order, with their names. */
private val SHELF_FAMILIES = listOf(
    ToolFamily.PICTURE to R.string.tool_family_picture,
    ToolFamily.OVERLAY to R.string.tool_family_overlay,
    ToolFamily.SOUND to R.string.tool_family_sound,
    ToolFamily.OUTPUT to R.string.tool_family_output,
)

/** The badge of each group's tools: a shape of their own (a circle with the plain look). */
private fun familyShape(family: ToolFamily): RoundedPolygon = when (family) {
    ToolFamily.PICTURE -> MaterialShapes.Cookie9Sided
    ToolFamily.OVERLAY -> MaterialShapes.Clover4Leaf
    ToolFamily.SOUND -> MaterialShapes.SoftBurst
    ToolFamily.OUTPUT -> MaterialShapes.Cookie6Sided
}

/** The narrowest a tile of "All tools" gets: its label on two lines fits. */
private val SHELF_TILE_MIN_WIDTH = 84.dp

/**
 * Every tool of [items] on a sheet: [pinned] ones first, the others by group.
 * A tap runs the tool (the sheet closes first); with [onPinnedChange] a long
 * press pins, unpins or moves it. [onDismiss] closes the sheet; [onCustomizeAdd],
 * when given, opens the sheet of the "add" buttons (see AddButtonsSheet).
 */
@Composable
internal fun AllToolsSheet(
    items: List<ToolbarItem>,
    pinned: List<String>,
    onPinnedChange: ((List<String>) -> Unit)?,
    onDismiss: () -> Unit,
    onCustomizeAdd: (() -> Unit)? = null,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val pins = pinned.mapNotNull { key -> items.firstOrNull { it.key.isNotEmpty() && it.key == key } }
    val others = items.filter { it !in pins }
    val open: (ToolbarItem) -> Unit = { item ->
        onDismiss()
        item.onClick()
    }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(16.dp),
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(start = 16.dp, end = 16.dp, bottom = 24.dp),
        ) {
            Column(modifier = Modifier.padding(horizontal = 8.dp)) {
                Text(
                    stringResource(R.string.tool_all),
                    style = SheetTitleStyle,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.semantics { heading() },
                )
                if (onPinnedChange != null) {
                    Text(
                        stringResource(R.string.tools_pin_hint),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            if (pins.isNotEmpty()) {
                ShelfGroup(R.string.tools_pinned, pins, pinned, onPinnedChange, open)
            }
            SHELF_FAMILIES.forEach { (family, name) ->
                val tools = others.filter { it.family == family }
                if (tools.isNotEmpty()) ShelfGroup(name, tools, pinned, onPinnedChange, open)
            }
            // The buttons above the row: here too, so that they can come back once all are taken out.
            if (onCustomizeAdd != null) {
                TextButton(
                    onClick = {
                        onDismiss()
                        onCustomizeAdd()
                    },
                    modifier = Modifier.align(Alignment.End),
                ) {
                    Icon(Icons.Rounded.Tune, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(stringResource(R.string.add_buttons_title))
                }
            }
        }
    }
}

/** A group of "All tools": its [name] over its [tools], as many in a row as fit. */
@Composable
private fun ShelfGroup(
    @StringRes name: Int,
    tools: List<ToolbarItem>,
    pinned: List<String>,
    onPinnedChange: ((List<String>) -> Unit)?,
    onOpen: (ToolbarItem) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            stringResource(name),
            style = SheetSectionStyle,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(horizontal = 8.dp).semantics { heading() },
        )
        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            val columns = (maxWidth / SHELF_TILE_MIN_WIDTH).toInt().coerceAtLeast(3)
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                tools.chunked(columns).forEach { row ->
                    Row(modifier = Modifier.fillMaxWidth()) {
                        row.forEach { item ->
                            Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.TopCenter) {
                                ShelfTile(item, pinned, onPinnedChange, onOpen)
                            }
                        }
                        // The last row keeps the others' columns.
                        repeat(columns - row.size) { Spacer(modifier = Modifier.weight(1f)) }
                    }
                }
            }
        }
    }
}

/**
 * One tool of "All tools": its icon in its group's badge, morphing round under
 * the finger, its whole name under it; a pin when it is pinned. A long press
 * opens its pin menu (see [ToolPinMenu]).
 */
@Composable
private fun ShelfTile(
    item: ToolbarItem,
    pinned: List<String>,
    onPinnedChange: ((List<String>) -> Unit)?,
    onOpen: (ToolbarItem) -> Unit,
) {
    val haptic = LocalHapticFeedback.current
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    var menu by remember { mutableStateOf(false) }
    val pinnable = onPinnedChange != null && item.key.isNotEmpty()
    val isPinned = ToolPins.isPinned(pinned, item.key)
    val menuLabel = stringResource(R.string.tools_pin_actions)
    Box {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .fillMaxWidth()
                .springPress(interaction, pressedScale = 0.92f)
                .combinedClickable(
                    interactionSource = interaction,
                    indication = null,
                    enabled = item.enabled,
                    role = Role.Button,
                    onLongClickLabel = if (pinnable) menuLabel else null,
                    onLongClick = if (pinnable) {
                        {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            menu = true
                        }
                    } else {
                        null
                    },
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
                        onOpen(item)
                    },
                )
                .padding(vertical = 8.dp, horizontal = 2.dp)
                .alpha(if (item.enabled) 1f else 0.38f),
        ) {
            ToolFamilyTheme(item.family) {
                Box {
                    MorphingContainer(
                        from = familyShape(item.family),
                        to = MaterialShapes.Circle,
                        morphed = pressed,
                        color = MaterialTheme.colorScheme.primaryContainer,
                        modifier = Modifier.size(52.dp),
                    ) {
                        Icon(item.icon, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimaryContainer, modifier = Modifier.size(24.dp))
                    }
                    if (isPinned) {
                        Icon(
                            Icons.Rounded.PushPin,
                            contentDescription = stringResource(R.string.tools_pinned),
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.align(Alignment.TopEnd).size(16.dp),
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                stringResource(item.labelRes),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (onPinnedChange != null) {
            ToolPinMenu(expanded = menu, key = item.key, pinned = pinned, onPinnedChange = onPinnedChange, onDismiss = { menu = false })
        }
    }
}

/**
 * The pin menu of the tool [key]: pin it to the start of the row (or unpin it)
 * and, pinned, move it earlier or later among the pinned. Said with a toast
 * when no more can be pinned. Shown under its tool, in the row or on the sheet.
 */
@Composable
internal fun ToolPinMenu(
    expanded: Boolean,
    key: String,
    pinned: List<String>,
    onPinnedChange: (List<String>) -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val full = stringResource(R.string.tools_pins_full, ToolPins.MAX)
    val isPinned = ToolPins.isPinned(pinned, key)
    val at = pinned.indexOf(key)
    DropdownMenu(expanded = expanded, onDismissRequest = onDismiss) {
        DropdownMenuItem(
            text = { Text(stringResource(if (isPinned) R.string.tools_unpin else R.string.tools_pin)) },
            leadingIcon = { Icon(if (isPinned) Icons.Outlined.PushPin else Icons.Rounded.PushPin, contentDescription = null) },
            onClick = {
                onDismiss()
                if (!isPinned && !ToolPins.canPin(pinned)) {
                    haptic.performHapticFeedback(HapticFeedbackType.Reject)
                    Toast.makeText(context, full, Toast.LENGTH_SHORT).show()
                } else {
                    haptic.performHapticFeedback(if (isPinned) HapticFeedbackType.ToggleOff else HapticFeedbackType.ToggleOn)
                    onPinnedChange(ToolPins.toggled(pinned, key))
                }
            },
        )
        if (isPinned && pinned.size > 1) {
            DropdownMenuItem(
                text = { Text(stringResource(R.string.tools_move_earlier)) },
                leadingIcon = { Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = null) },
                enabled = at > 0,
                onClick = {
                    onDismiss()
                    onPinnedChange(ToolPins.moved(pinned, key, -1))
                },
            )
            DropdownMenuItem(
                text = { Text(stringResource(R.string.tools_move_later)) },
                leadingIcon = { Icon(Icons.AutoMirrored.Rounded.ArrowForward, contentDescription = null) },
                enabled = at < pinned.lastIndex,
                onClick = {
                    onDismiss()
                    onPinnedChange(ToolPins.moved(pinned, key, 1))
                },
            )
        }
    }
}
