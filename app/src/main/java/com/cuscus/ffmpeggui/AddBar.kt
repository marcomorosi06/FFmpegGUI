@file:OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)

package com.cuscus.ffmpeggui

import android.widget.Toast
import androidx.annotation.StringRes
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.cuscus.ffmpeggui.core.tools.AddButtons
import com.cuscus.ffmpeggui.ui.expressive.springPress
import com.cuscus.ffmpeggui.ui.theme.SheetItemStyle
import com.cuscus.ffmpeggui.ui.theme.SheetTitleStyle

/*
 * The "add" buttons (issue #46): what a video is made of, added in one tap
 * from above the tool row (media as clips, a text, an overlay, a sound, an
 * effect, a shape), as a connected button group. Which ones show, and in what
 * order, is the user's (see core.tools.AddButtons): a long press on one, or
 * "Add buttons" at the end of "All tools", opens their sheet. The tool row
 * leaves out what they show, so that nothing is there twice.
 */

/** One "add" button: its key (see core.tools.AddButtons), its short name, what it does, and how. */
class AddAction(
    val key: String,
    @StringRes val labelRes: Int,
    @StringRes val descriptionRes: Int,
    val icon: ImageVector,
    val family: ToolFamily,
    val onClick: () -> Unit,
)

/** Height of the row of "add" buttons, its margins included. */
val ADD_BAR_HEIGHT = 56.dp

/**
 * The "add" buttons, [actions] in their order, across the width: a connected
 * button group, each an icon over its short name. A tap adds; with
 * [onCustomize] a long press opens the sheet that picks them.
 */
@Composable
fun AddBar(
    actions: List<AddAction>,
    enabled: Boolean,
    onCustomize: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .fillMaxWidth()
            .height(ADD_BAR_HEIGHT)
            .padding(horizontal = 8.dp, vertical = 4.dp),
    ) {
        actions.forEachIndexed { index, action ->
            val shapes = when {
                actions.size == 1 -> null
                index == 0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                index == actions.lastIndex -> ButtonGroupDefaults.connectedTrailingButtonShapes()
                else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
            }
            AddButton(
                action = action,
                shape = shapes?.shape ?: CircleShape,
                enabled = enabled,
                onCustomize = onCustomize,
                modifier = Modifier.weight(1f).fillMaxHeight(),
            )
        }
    }
}

/** One of [AddBar]'s buttons: squishes under the finger, its icon in its group's colour. */
@Composable
private fun AddButton(
    action: AddAction,
    shape: Shape,
    enabled: Boolean,
    onCustomize: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val haptic = LocalHapticFeedback.current
    val interaction = remember { MutableInteractionSource() }
    val description = stringResource(action.descriptionRes)
    val customizeLabel = stringResource(R.string.add_buttons_title)
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
        modifier = modifier
            .springPress(interaction, pressedScale = 0.9f)
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .combinedClickable(
                interactionSource = interaction,
                indication = LocalIndication.current,
                enabled = enabled,
                role = Role.Button,
                onLongClickLabel = if (onCustomize != null) customizeLabel else null,
                onLongClick = onCustomize?.let { open ->
                    {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        open()
                    }
                },
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    action.onClick()
                },
            )
            .semantics { contentDescription = description }
            .alpha(if (enabled) 1f else DISABLED_ALPHA)
            .padding(horizontal = 4.dp),
    ) {
        Icon(
            action.icon,
            contentDescription = null,
            tint = familyColor(action.family),
            modifier = Modifier.size(20.dp),
        )
        Text(
            stringResource(action.labelRes),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * Picks the "add" buttons: every one of [offered], [chosen] first in their
 * order, each with a check (shown or not) and, when shown, a way earlier or
 * later. [onChange] gets the new choice at once; [onDismiss] closes the sheet.
 */
@Composable
fun AddButtonsSheet(
    offered: List<AddAction>,
    chosen: List<String>,
    onChange: (List<String>) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val full = stringResource(R.string.add_buttons_full, AddButtons.MAX)
    val shown = chosen.mapNotNull { key -> offered.firstOrNull { it.key == key } }
    val rows = shown + offered.filter { it !in shown }
    val toggle: (AddAction) -> Unit = { action ->
        if (action.key !in chosen && !AddButtons.canAdd(chosen)) {
            haptic.performHapticFeedback(HapticFeedbackType.Reject)
            Toast.makeText(context, full, Toast.LENGTH_SHORT).show()
        } else {
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            onChange(AddButtons.toggled(chosen, action.key))
        }
    }
    val move: (AddAction, Int) -> Unit = { action, by ->
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        onChange(AddButtons.moved(chosen, action.key, by))
    }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(start = 16.dp, end = 16.dp, bottom = 24.dp),
        ) {
            Column(modifier = Modifier.padding(start = 8.dp, end = 8.dp, bottom = 8.dp)) {
                Text(
                    stringResource(R.string.add_buttons_title),
                    style = SheetTitleStyle,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.semantics { heading() },
                )
                Text(
                    stringResource(R.string.add_buttons_hint, AddButtons.MAX),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            rows.forEach { action ->
                val index = shown.indexOf(action)
                AddChoiceRow(
                    action = action,
                    checked = index >= 0,
                    canEarlier = index > 0,
                    canLater = index >= 0 && index < shown.lastIndex,
                    onToggle = { toggle(action) },
                    onMove = { by -> move(action, by) },
                )
            }
            TextButton(
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onChange(AddButtons.DEFAULT)
                },
                enabled = chosen != AddButtons.DEFAULT,
                modifier = Modifier.align(Alignment.End),
            ) {
                Icon(Icons.Rounded.RestartAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(stringResource(R.string.add_buttons_reset))
            }
        }
    }
}

/** One row of [AddButtonsSheet]: the button's icon and name, its check, and its arrows when shown. */
@Composable
private fun AddChoiceRow(
    action: AddAction,
    checked: Boolean,
    canEarlier: Boolean,
    canLater: Boolean,
    onToggle: () -> Unit,
    onMove: (Int) -> Unit,
) {
    val earlier = stringResource(R.string.tools_move_earlier)
    val later = stringResource(R.string.tools_move_later)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clip(MaterialTheme.shapes.large)
            .toggleable(value = checked, role = Role.Checkbox, onValueChange = { onToggle() })
            .semantics {
                // The arrows, for a screen reader, as actions of the row.
                customActions = buildList {
                    if (canEarlier) add(CustomAccessibilityAction(earlier) { onMove(-1); true })
                    if (canLater) add(CustomAccessibilityAction(later) { onMove(1); true })
                }
            }
            .padding(horizontal = 8.dp),
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surfaceContainerHigh),
        ) {
            Icon(action.icon, contentDescription = null, tint = familyColor(action.family), modifier = Modifier.size(20.dp))
        }
        Column(modifier = Modifier.weight(1f).padding(horizontal = 16.dp)) {
            Text(stringResource(action.labelRes), style = SheetItemStyle, color = MaterialTheme.colorScheme.onSurface)
            Text(
                stringResource(action.descriptionRes),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (checked) {
            // Earlier and later, by touch; a screen reader has them as the row's actions too.
            IconButton(onClick = { onMove(-1) }, enabled = canEarlier, modifier = Modifier.semantics { contentDescription = earlier }) {
                Icon(Icons.Rounded.KeyboardArrowUp, contentDescription = null)
            }
            IconButton(onClick = { onMove(1) }, enabled = canLater, modifier = Modifier.semantics { contentDescription = later }) {
                Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = null)
            }
        }
        Checkbox(checked = checked, onCheckedChange = null)
    }
}

/** How faint the buttons are while they cannot be used (a command decides the export). */
private const val DISABLED_ALPHA = 0.38f
