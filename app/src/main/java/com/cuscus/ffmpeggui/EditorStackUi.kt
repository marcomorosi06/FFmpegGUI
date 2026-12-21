@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.cuscus.ffmpeggui

import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.AccountTree
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ViewWeek
import androidx.compose.material.icons.rounded.Photo
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Gif
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.graphics.shapes.RoundedPolygon
import com.cuscus.ffmpeggui.conversion.NestedApply
import com.cuscus.ffmpeggui.onboarding.popIn
import com.cuscus.ffmpeggui.core.stack.TreeLayout
import com.cuscus.ffmpeggui.core.stack.GraphNode
import com.cuscus.ffmpeggui.core.stack.GraphNodeKind
import com.cuscus.ffmpeggui.core.stack.NestedEditor
import com.cuscus.ffmpeggui.core.stack.NestedKind
import com.cuscus.ffmpeggui.core.stack.NestedPart
import com.cuscus.ffmpeggui.core.stack.StackGraph
import com.cuscus.ffmpeggui.core.stack.StackHop
import com.cuscus.ffmpeggui.core.stack.StackStep
import com.cuscus.ffmpeggui.ui.expressive.badgeShape
import com.cuscus.ffmpeggui.ui.expressive.MorphingContainer
import com.cuscus.ffmpeggui.ui.expressive.PanelHint
import com.cuscus.ffmpeggui.ui.expressive.springPress
import com.cuscus.ffmpeggui.core.stack.HeldPart
import com.cuscus.ffmpeggui.conversion.HeldRefusal
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.runtime.LaunchedEffect
import kotlinx.coroutines.delay
import kotlin.math.abs
import androidx.compose.material3.Badge
import androidx.compose.foundation.border
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.draw.drawBehind
import androidx.compose.animation.core.animateDpAsState
import com.cuscus.ffmpeggui.ui.theme.CardTitleStyle
import com.cuscus.ffmpeggui.ui.theme.DisplayFamily
import com.cuscus.ffmpeggui.ui.theme.PanelTitleStyle
import com.cuscus.ffmpeggui.ui.theme.SheetItemStyle
import com.cuscus.ffmpeggui.ui.theme.SheetTitleStyle

/*
 * Editors in a stack (see core.stack and ARCHITECTURE.md), as the
 * editors show them, in Material 3 Expressive:
 *
 *  - OpenInEditorButton: the first tool of a selected part (a clip, a
 *    picture or video laid over, a sound; in the photo editor the picture
 *    itself too), unlike the others (a shape of its own in the tertiary
 *    tone, which blooms under the finger); it opens the "Open in" panel like
 *    any tool (OpenInPanel): a large card per editor the part can open in;
 *  - StackPath: while editors are stacked, the way to the one open now as a
 *    row of small badges in the top bar, under the file's name, out of the
 *    way of everything; tapped, it opens the map;
 *  - StackGraphSheet: the map of the editors as a calm tree, top down
 *    (core.stack.TreeLayout): the project, then every editor opened from a
 *    part under the editor it came from, the part told on the link; the
 *    stack open now lit; the map pinched and moved, nothing moving by itself;
 *    an editor tapped lights its neighbours and says what it is, with the
 *    way to it;
 *  - NestedApplyOverlay: what "Apply" is doing, and why it failed;
 *  - HeldPartNotice: a part being edited further up the map (a draft holds
 *    it, see core.stack.Drafts), with the way there and the way to throw
 *    those changes away; DiscardDraftDialog asks first, ApplyPastDraftsDialog
 *    asks before applying without the drafts further up.
 *
 * Leaving an editor without applying it loses nothing: it is kept as a
 * draft of its part, so there is nothing to ask.
 *
 * Shapes and colours tell the editors apart everywhere: the project a
 * four-sided cookie, the video editor a nine-sided one, the audio editor a
 * soft burst, the photo editor a flower, the GIF editor a sun. Motion is the theme's springs: spatial ones
 * for shapes and sizes, effects ones for colours and fades.
 */

/**
 * What an editor needs to open parts of its project (a clip, a picture or
 * video laid over, a sound) on top of itself, to apply, and to show the stack.
 */
data class EditorStackEditing(
    /** This editor is open on top of another: it applies instead of exporting. */
    val nested: Boolean,
    /** Whether [NestedKind] can open for a part now. */
    val canOpen: (partId: String, kind: NestedKind) -> Boolean,
    val onOpen: (partId: String, kind: NestedKind) -> Unit,
    val onApply: () -> Unit,
    /** The editors of the stack, the project's first and this one last; empty when it is alone. */
    val steps: List<StackStep> = emptyList(),
    /** Opens the map of the editors. */
    val onShowMap: () -> Unit = {},
    /** The parts of this editor held by drafts further up the map (see core.stack.Drafts). */
    val held: Set<HeldPart> = emptySet(),
    /** Who holds a held part (the way to that editor and its name); null when it is not held. */
    val heldBy: (HeldPart) -> HeldRefusal? = { null },
    /** Goes to the editor at a way of the map. */
    val onGo: (List<StackHop>) -> Unit = {},
    /** Throws away the draft at a way and those further up it (asked first). */
    val onDiscard: (List<StackHop>) -> Unit = {},
    /** The last change refused because a part it touches is held, until it is seen. */
    val refusal: HeldRefusal? = null,
    val onRefusalSeen: () -> Unit = {},
    /** How many editors of the map hold changes not applied (an export leaves them out). */
    val pendingDrafts: Int = 0,
    /** The map has more than the project to show (see ConversionViewModel.hasMap): offered from the project too. */
    val hasMap: Boolean = false,
) {
    /**
     * The way shown in the top bar, tapped for the map: the stack, or the
     * project alone when only it is open and the map has more to show; null
     * for no way.
     */
    val shownPath: List<StackStep>?
        get() = steps.takeIf { it.size >= 2 } ?: if (hasMap && steps.isEmpty()) listOf(StackStep("", null, null)) else null
}

/** The shape of the editor of [kind] (null: the project's): one per editor, the same everywhere. */
internal fun stackShapeOf(kind: NestedKind?): RoundedPolygon = when (kind?.editor) {
    null -> MaterialShapes.Cookie4Sided
    NestedEditor.VIDEO -> MaterialShapes.Cookie9Sided
    NestedEditor.AUDIO -> MaterialShapes.SoftBurst
    NestedEditor.PHOTO -> MaterialShapes.Flower
    NestedEditor.GIF -> MaterialShapes.Sunny
}

internal fun stackIconOf(kind: NestedKind?): ImageVector = when (kind?.editor) {
    null -> Icons.Rounded.Folder
    NestedEditor.VIDEO -> Icons.Rounded.Movie
    NestedEditor.AUDIO -> Icons.Rounded.GraphicEq
    NestedEditor.PHOTO -> Icons.Rounded.Photo
    NestedEditor.GIF -> Icons.Rounded.Gif
}

@StringRes
private fun labelOf(kind: NestedKind?): Int = when (kind) {
    null -> R.string.stack_level_project
    NestedKind.CLIP_VIDEO -> R.string.stack_level_clip_video
    NestedKind.CLIP_SOUND -> R.string.stack_level_clip_sound
    NestedKind.CLIP_PHOTO -> R.string.stack_level_clip_photo
    NestedKind.OVERLAY_PICTURE -> R.string.stack_level_overlay_picture
    NestedKind.OVERLAY_VIDEO -> R.string.stack_level_overlay_video
    NestedKind.OVERLAY_GIF -> R.string.stack_level_overlay_gif
    NestedKind.OVERLAY_SOUND -> R.string.stack_level_overlay_sound
    NestedKind.SOUND -> R.string.stack_level_sound
}

/** What the "Open in" card of [kind] says it opens, and what happens then. */
private fun openTextsOf(kind: NestedKind): Pair<Int, Int> = when (kind) {
    NestedKind.CLIP_VIDEO -> R.string.stack_open_clip to R.string.stack_open_clip_hint
    NestedKind.CLIP_SOUND -> R.string.stack_open_sound to R.string.stack_open_sound_hint
    NestedKind.CLIP_PHOTO -> R.string.stack_open_picture to R.string.stack_open_still_hint
    NestedKind.OVERLAY_PICTURE -> R.string.stack_open_picture to R.string.stack_open_layer_picture_hint
    NestedKind.OVERLAY_VIDEO -> R.string.stack_open_video to R.string.stack_open_layer_video_hint
    NestedKind.OVERLAY_GIF -> R.string.stack_open_gif to R.string.stack_open_layer_gif_hint
    NestedKind.OVERLAY_SOUND -> R.string.stack_open_sound to R.string.stack_open_layer_sound_hint
    NestedKind.SOUND -> R.string.stack_open_a_sound to R.string.stack_open_a_sound_hint
}

// -- Open in ---------------------------------------------------------------------------------------

/**
 * The first tool of a selected part (see OpenInPanel): opens the "Open in" panel ([onClick]).
 * Not like the tools after it: its icon sits in a nine-sided cookie of the
 * tertiary container, which blooms into a circle under the finger, and its
 * label is in the tertiary tone.
 */
@Composable
fun OpenInEditorButton(onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val haptic = LocalHapticFeedback.current
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
        modifier = Modifier
            .width(68.dp)
            .fillMaxHeight()
            .springPress(interaction, pressedScale = 0.9f)
            .clickable(interactionSource = interaction, indication = null, role = Role.Button) {
                haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
                onClick()
            },
    ) {
        MorphingContainer(
            from = MaterialShapes.Cookie9Sided,
            to = MaterialShapes.Circle,
            morphed = pressed,
            color = scheme.tertiaryContainer,
            modifier = Modifier.size(40.dp),
        ) {
            Icon(Icons.Rounded.OpenInNew, contentDescription = null, tint = scheme.onTertiaryContainer, modifier = Modifier.size(22.dp))
        }
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            stringResource(R.string.stack_open),
            style = MaterialTheme.typography.labelMediumEmphasized.copy(fontFamily = DisplayFamily),
            color = scheme.tertiary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * The "Open in" panel of a selected part (a clip, a picture or video laid
 * over, a sound): a large card for each editor it, or a part of it, opens in
 * ([kinds]), its badge, what happens, and whether it was edited there before
 * ([edited]: it then opens with its edits). One that cannot open now is
 * greyed, and says why.
 */
@Composable
fun OpenInPanel(partId: String, kinds: List<NestedKind>, editing: EditorStackEditing, edited: NestedKind?) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp)) {
        kinds.forEach { kind ->
            OpenInCard(
                kind = kind,
                enabled = editing.canOpen(partId, kind),
                again = edited == kind,
                onOpen = { editing.onOpen(partId, kind) },
            )
        }
        PanelHint(stringResource(R.string.stack_open_hint))
    }
}

@Composable
private fun OpenInCard(kind: NestedKind, enabled: Boolean, again: Boolean, onOpen: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val haptic = LocalHapticFeedback.current
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val container = nodeColor(kind, scheme)
    val content = nodeContentColor(kind, scheme)
    val accent = accentOf(kind, scheme)
    val (title, hint) = openTextsOf(kind)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .alpha(if (enabled) 1f else 0.4f)
            .springPress(interaction, pressedScale = 0.97f)
            .clip(RoundedCornerShape(if (pressed) 36.dp else 28.dp))
            .background(scheme.surfaceContainerHigh)
            .clickable(interactionSource = interaction, indication = LocalIndication.current, enabled = enabled, role = Role.Button) {
                haptic.performHapticFeedback(HapticFeedbackType.Confirm)
                onOpen()
            }
            .padding(14.dp),
    ) {
        // Where it goes: this editor's badge, an arrow, the other editor's badge blooming.
        Box(contentAlignment = Alignment.Center, modifier = Modifier.size(64.dp)) {
            MorphingContainer(
                from = stackShapeOf(kind),
                to = MaterialShapes.Circle,
                morphed = pressed,
                color = container,
                modifier = Modifier.size(60.dp),
                rotationDegrees = if (pressed) 20f else 0f,
            ) {
                Icon(stackIconOf(kind), contentDescription = null, tint = content, modifier = Modifier.size(28.dp))
            }
        }
        Spacer(modifier = Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                stringResource(title),
                style = SheetItemStyle,
                color = scheme.onSurface,
            )
            Text(
                stringResource(if (enabled) hint else R.string.stack_open_unavailable),
                style = MaterialTheme.typography.bodyMedium,
                color = scheme.onSurfaceVariant,
            )
            if (again) {
                // A quiet line in the kind's own colour, not a filled chip: beside the badge it
                // shouted, and on two lines (a large font, a long language) it became a slab.
                Spacer(modifier = Modifier.height(6.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.History, contentDescription = null, tint = accent, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        stringResource(R.string.stack_open_again),
                        style = MaterialTheme.typography.labelLarge,
                        color = accent,
                    )
                }
            }
        }
        Spacer(modifier = Modifier.width(8.dp))
        Icon(Icons.AutoMirrored.Rounded.ArrowForward, contentDescription = null, tint = accent)
    }
}

// -- The way in the top bar --------------------------------------------------------------------------

/**
 * The editors of the stack as a row of small badges joined by short lines,
 * for the top bar: the one open now last, larger and lit. Long stacks show
 * the project, how many in between, and the last two.
 */
@Composable
fun StackPath(steps: List<StackStep>, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    val motion = MaterialTheme.motionScheme
    val shown: List<Pair<Int, StackStep>?> = if (steps.size <= MAX_PATH_BADGES) {
        steps.mapIndexed { i, s -> i to s }
    } else {
        listOf(0 to steps.first(), null) + steps.takeLast(2).mapIndexed { i, s -> (steps.size - 2 + i) to s }
    }
    Row(verticalAlignment = Alignment.CenterVertically, modifier = modifier) {
        shown.forEachIndexed { index, entry ->
            if (index > 0) Box(modifier = Modifier.padding(horizontal = 2.dp).size(width = 6.dp, height = 2.dp).clip(CircleShape).background(scheme.outline))
            if (entry == null) {
                Text("+${steps.size - 3}", style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant)
            } else {
                val (level, step) = entry
                val current = level == steps.lastIndex
                val side by animateFloatAsState(if (current) 18f else 14f, motion.fastSpatialSpec(), label = "pathBadge")
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(side.dp)
                        .clip(badgeShape(stackShapeOf(step.kind)))
                        .background(if (current) scheme.primary else scheme.secondaryContainer),
                ) {
                    Icon(
                        stackIconOf(step.kind),
                        contentDescription = null,
                        tint = if (current) scheme.onPrimary else scheme.onSecondaryContainer,
                        modifier = Modifier.size((side * 0.6f).dp),
                    )
                }
            }
        }
    }
}

/** Most badges the way shows before it sums up the middle of the stack. */
private const val MAX_PATH_BADGES = 4

// -- The map ------------------------------------------------------------------------------------------

/**
 * The map of the editors ([graph]) over the editor, as a calm tree, top
 * down (core.stack.TreeLayout): the project at the top, each editor opened
 * from a part under the editor it was opened from, named by that part
 * ("Clip 3") over its kind of editor, the links as an org chart's. The stack
 * open now is the strong line, the editor open now breathes; a draft (changes
 * not applied) has a pen and a dashed link, a part never applied says so.
 * Nothing moves by itself: the map is dragged and pinched, a node tapped
 * lights it and the editors next to it and says what it is, with the way
 * to it ([onGo]: the hops from the project to the editor to open).
 */
@Composable
fun StackGraphSheet(
    graph: StackGraph,
    onDismiss: () -> Unit,
    onGo: (List<StackHop>) -> Unit,
    onDiscard: (GraphNode) -> Unit = {},
) {
    val scheme = MaterialTheme.colorScheme
    val motion = MaterialTheme.motionScheme
    val haptic = LocalHapticFeedback.current
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(
            shape = RoundedCornerShape(32.dp),
            color = scheme.surfaceContainerLow,
            modifier = Modifier.fillMaxSize().safeDrawingPadding().padding(10.dp),
        ) {
            var selected by remember(graph) { mutableIntStateOf(-1) }
            Box(modifier = Modifier.fillMaxSize()) {
                TreeMap(
                    graph = graph,
                    selected = selected,
                    onSelect = { index ->
                        haptic.performHapticFeedback(if (index >= 0) HapticFeedbackType.SegmentTick else HapticFeedbackType.ContextClick)
                        selected = index
                    },
                    modifier = Modifier.fillMaxSize(),
                )
                // The title over the map, and the way out.
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(scheme.surfaceContainerLow.copy(alpha = 0.92f))
                        .padding(14.dp),
                ) {
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.size(44.dp).clip(badgeShape(MaterialShapes.Clover8Leaf)).background(scheme.primaryContainer)) {
                        Icon(Icons.Rounded.AccountTree, contentDescription = null, tint = scheme.onPrimaryContainer, modifier = Modifier.size(22.dp))
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(stringResource(R.string.stack_map_title), style = PanelTitleStyle, color = scheme.onSurface)
                        val editors = graph.nodes.size
                        Text(
                            pluralStringResource(R.plurals.stack_map_count, editors, editors),
                            style = MaterialTheme.typography.bodySmall,
                            color = scheme.onSurfaceVariant,
                        )
                    }
                    FilledTonalIconButton(onClick = onDismiss, shapes = IconButtonDefaults.shapes()) {
                        Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.stack_map_close))
                    }
                }
                // The legend and the hint, at the bottom while nothing is picked.
                AnimatedVisibility(
                    visible = selected < 0,
                    enter = fadeIn(motion.defaultEffectsSpec()),
                    exit = fadeOut(motion.fastEffectsSpec()),
                    modifier = Modifier.align(Alignment.BottomCenter),
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(16.dp)) {
                        Legend()
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(stringResource(R.string.stack_map_hint), style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
                    }
                }
                // What the node picked is, and the way to it.
                val picked = graph.nodes.getOrNull(selected)
                AnimatedVisibility(
                    visible = picked != null,
                    enter = slideInVertically(motion.defaultSpatialSpec()) { it } + fadeIn(motion.defaultEffectsSpec()),
                    exit = slideOutVertically(motion.fastSpatialSpec()) { it } + fadeOut(motion.fastEffectsSpec()),
                    modifier = Modifier.align(Alignment.BottomCenter),
                ) {
                    // Kept while it leaves, so that it does not change on its way out.
                    val shown = remember { arrayOfNulls<GraphNode>(1) }
                    if (picked != null) shown[0] = picked
                    shown[0]?.let { node ->
                        NodeCard(
                            node = node,
                            onGo = { hops ->
                                haptic.performHapticFeedback(HapticFeedbackType.Confirm)
                                onGo(hops)
                            },
                            onDiscard = { onDiscard(node) },
                        )
                    }
                }
            }
        }
    }
}

/** The small key of the map: what each shape is. */
@Composable
private fun Legend() {
    val scheme = MaterialTheme.colorScheme
    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.horizontalScroll(rememberScrollState()),
    ) {
        listOf<Pair<NestedKind?, Int>>(
            null to R.string.stack_level_project,
            NestedKind.CLIP_VIDEO to R.string.stack_legend_video,
            NestedKind.CLIP_SOUND to R.string.stack_legend_sound,
            NestedKind.OVERLAY_PICTURE to R.string.stack_legend_photo,
            NestedKind.OVERLAY_GIF to R.string.stack_legend_gif,
        )
            .forEach { (kind, label) ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.clip(CircleShape).background(scheme.surfaceContainerHighest).padding(start = 6.dp, end = 10.dp, top = 4.dp, bottom = 4.dp),
                ) {
                    Box(modifier = Modifier.size(14.dp).clip(badgeShape(stackShapeOf(kind))).background(nodeColor(kind, scheme)))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(stringResource(label), style = MaterialTheme.typography.labelMedium, color = scheme.onSurfaceVariant)
                }
            }
    }
}

/** The colour of the editor of [kind] (null: the project's), on its badges, cards and nodes. */
private fun nodeColor(kind: NestedKind?, scheme: androidx.compose.material3.ColorScheme): Color = when (kind?.editor) {
    null -> scheme.secondaryContainer
    NestedEditor.VIDEO -> scheme.primaryContainer
    NestedEditor.AUDIO -> scheme.tertiaryContainer
    NestedEditor.PHOTO -> scheme.tertiary
    NestedEditor.GIF -> scheme.secondary
}

private fun nodeContentColor(kind: NestedKind?, scheme: androidx.compose.material3.ColorScheme): Color = when (kind?.editor) {
    null -> scheme.onSecondaryContainer
    NestedEditor.VIDEO -> scheme.onPrimaryContainer
    NestedEditor.AUDIO -> scheme.onTertiaryContainer
    NestedEditor.PHOTO -> scheme.onTertiary
    NestedEditor.GIF -> scheme.onSecondary
}

/** The strong tone of the editor of [kind], for an arrow towards it. */
private fun accentOf(kind: NestedKind, scheme: androidx.compose.material3.ColorScheme): Color = when (kind.editor) {
    NestedEditor.VIDEO -> scheme.primary
    NestedEditor.AUDIO, NestedEditor.PHOTO -> scheme.tertiary
    NestedEditor.GIF -> scheme.secondary
}

/** The node picked: its badge, what it is, where it stands, and the way to it. */
@Composable
private fun NodeCard(node: GraphNode, onGo: (List<StackHop>) -> Unit, onDiscard: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Surface(
        shape = RoundedCornerShape(28.dp),
        color = scheme.surfaceContainerHighest,
        modifier = Modifier.padding(12.dp).widthIn(max = 480.dp).fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.size(44.dp).clip(badgeShape(stackShapeOf(node.nested))).background(nodeColor(node.nested, scheme)),
                ) {
                    Icon(stackIconOf(node.nested), contentDescription = null, tint = nodeContentColor(node.nested, scheme), modifier = Modifier.size(22.dp))
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(nodeNames(node).first, style = SheetItemStyle, color = scheme.onSurface, maxLines = 1, overflow = TextOverflow.MiddleEllipsis)
                    val what = stringResource(labelOf(node.nested))
                    Text(
                        if (node.number > 0) {
                            val from = when (node.nested?.part) {
                                NestedPart.OVERLAY -> R.string.stack_node_from_layer
                                NestedPart.SOUND -> R.string.stack_node_from_sound
                                else -> R.string.stack_node_from_clip
                            }
                            stringResource(from, what, node.number)
                        } else {
                            what
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    // Its file, when it has a name a person gave it.
                    friendlyName(node.title)?.takeIf { node.nested != null }?.let { file ->
                        Text(file, style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.MiddleEllipsis)
                    }
                }
            }
            // Where it stands: open now, on the stack, applied or not yet.
            val chips = buildList {
                if (node.current) add(R.string.stack_here) else if (node.level != null) add(R.string.stack_on_stack)
                if (node.kind == GraphNodeKind.NESTED) add(if (node.applied) R.string.stack_applied else R.string.stack_not_applied)
                if (node.draft) add(R.string.stack_draft)
            }
            if (chips.isNotEmpty()) {
                Spacer(modifier = Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    chips.forEach { label ->
                        val here = label == R.string.stack_here
                        val draft = label == R.string.stack_draft
                        Text(
                            stringResource(label),
                            style = MaterialTheme.typography.labelMedium,
                            color = when {
                                here -> scheme.onPrimary
                                draft -> scheme.onTertiary
                                else -> scheme.onSecondaryContainer
                            },
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(
                                    when {
                                        here -> scheme.primary
                                        draft -> scheme.tertiary
                                        else -> scheme.secondaryContainer
                                    },
                                )
                                .padding(horizontal = 10.dp, vertical = 4.dp),
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(12.dp))
            if (node.current) {
                Text(stringResource(R.string.stack_here_text), style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant)
            } else {
                Button(onClick = { onGo(node.path) }, shapes = ButtonDefaults.shapes(), modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(if (node.level != null) R.string.stack_go_back else R.string.stack_go_open))
                }
            }
            // Its changes not applied, thrown away (asked first): here, or kept as a draft; not one
            // under the editor open now (leaving it first is the way).
            if (node.draft && node.kind == GraphNodeKind.NESTED && (node.current || node.level == null)) {
                TextButton(onClick = onDiscard, modifier = Modifier.fillMaxWidth()) {
                    Icon(Icons.Rounded.DeleteSweep, contentDescription = null, modifier = Modifier.size(18.dp), tint = scheme.error)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(stringResource(R.string.stack_discard_here), color = scheme.error)
                }
            }
        }
    }
}

/**
 * The tree itself: real badges (the shapes of their editors, which bloom
 * when picked) on a sheet as large as the tree, the links drawn under them,
 * the sheet zoomed and moved as a whole. It starts fitted to the screen,
 * the editor open now in view.
 */
@Composable
private fun TreeMap(graph: StackGraph, selected: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    val density = LocalDensity.current
    val nodes = graph.nodes
    val links = remember(graph) { graph.links }
    val placed = remember(graph) { TreeLayout.place(IntArray(nodes.size) { nodes[it].parent }) }
    val columns = (placed.maxX - placed.minX + 1f).coerceAtLeast(1f)
    val sheetWidth = COLUMN * columns
    val sheetHeight = TOP_ROOM + ROW * placed.rows.coerceAtLeast(1)
    fun centreOf(i: Int): Offset = with(density) {
        Offset(
            (COLUMN * (placed.x[i] - placed.minX) + COLUMN / 2).toPx(),
            (TOP_ROOM + ROW * placed.depth[i] + CARD_HEIGHT / 2).toPx(),
        )
    }
    var zoom by remember(graph) { mutableFloatStateOf(1f) }
    var pan by remember(graph) { mutableStateOf(Offset.Zero) }
    var fitted by remember(graph) { mutableStateOf(false) }
    val currentOnSelect by rememberUpdatedState(onSelect)
    val pulse by rememberInfiniteTransition(label = "mapPulse").animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1800, easing = LinearEasing), RepeatMode.Restart),
        label = "mapPulseValue",
    )
    Box(
        modifier = modifier
            .clipToBounds()
            .onSizeChanged { box ->
                if (fitted || box.width == 0) return@onSizeChanged
                // Fitted once: the whole tree when it fits, else the editor open now in the middle.
                val width = with(density) { sheetWidth.toPx() }
                val height = with(density) { sheetHeight.toPx() }
                val room = box.height - with(density) { (HEADER + FOOTER).toPx() }
                val fit = minOf(1f, box.width / width, room / height).coerceIn(MIN_ZOOM, 1f)
                val current = graph.currentIndex.coerceAtLeast(0)
                val focusX = if (width * fit <= box.width) width / 2f else centreOf(current).x
                zoom = fit
                pan = Offset(box.width / 2f - focusX * fit, with(density) { HEADER.toPx() })
                fitted = true
            }
            .pointerInput(graph) {
                detectTransformGestures { centroid, move, gain, _ ->
                    val next = (zoom * gain).coerceIn(MIN_ZOOM, MAX_ZOOM)
                    val under = (centroid - pan) / zoom
                    pan = centroid - under * next + move
                    zoom = next
                }
            }
            .pointerInput(graph) { detectTapGestures { currentOnSelect(-1) } },
    ) {
        Box(
            modifier = Modifier
                .size(sheetWidth, sheetHeight)
                .graphicsLayer {
                    transformOrigin = TransformOrigin(0f, 0f)
                    scaleX = zoom
                    scaleY = zoom
                    translationX = pan.x
                    translationY = pan.y
                },
        ) {
            // A node picked lights it and its neighbours; the rest steps back.
            fun lit(i: Int): Boolean = selected < 0 || i == selected || graph.linked(i, selected)
            Canvas(modifier = Modifier.matchParentSize()) {
                val half = CARD_HEIGHT.toPx() / 2f
                val radius = 14.dp.toPx()
                links.forEach { (from, to) ->
                    val child = nodes[to]
                    val onStack = nodes[from].level != null && child.level != null
                    // From the bottom of the parent's card to the top of the child's, as an org chart:
                    // down, across on a rail halfway, down again, the corners rounded.
                    val start = centreOf(from) + Offset(0f, half)
                    val end = centreOf(to) - Offset(0f, half + 6.dp.toPx())
                    val rail = (start.y + end.y) / 2f
                    val dx = end.x - start.x
                    val path = androidx.compose.ui.graphics.Path().apply {
                        moveTo(start.x, start.y)
                        if (abs(dx) < 1f) {
                            lineTo(end.x, end.y)
                        } else {
                            val r = minOf(radius, abs(dx) / 2f, (rail - start.y).coerceAtLeast(0f), (end.y - rail).coerceAtLeast(0f))
                            val side = if (dx > 0f) 1f else -1f
                            lineTo(start.x, rail - r)
                            quadraticTo(start.x, rail, start.x + side * r, rail)
                            lineTo(end.x - side * r, rail)
                            quadraticTo(end.x, rail, end.x, rail + r)
                            lineTo(end.x, end.y)
                        }
                    }
                    val strength = if (lit(from) && lit(to)) 1f else 0.3f
                    val color = when {
                        onStack -> scheme.primary
                        child.draft -> scheme.tertiary
                        else -> scheme.outlineVariant
                    }
                    drawPath(
                        path,
                        color = color.copy(alpha = strength),
                        style = Stroke(
                            width = (if (onStack) 3.dp else 2.dp).toPx(),
                            cap = StrokeCap.Round,
                            pathEffect = if (child.applied && !child.draft) null else PathEffect.dashPathEffect(floatArrayOf(8.dp.toPx(), 6.dp.toPx())),
                        ),
                    )
                }
            }
            nodes.forEachIndexed { i, node ->
                val centre = centreOf(i)
                MapNode(
                    node = node,
                    picked = i == selected,
                    dim = !lit(i),
                    pulse = pulse,
                    order = placed.depth[i],
                    onClick = { currentOnSelect(i) },
                    modifier = Modifier.offset {
                        androidx.compose.ui.unit.IntOffset(
                            (centre.x - with(density) { CARD_WIDTH.toPx() } / 2f).toInt(),
                            (centre.y - with(density) { CARD_HEIGHT.toPx() } / 2f).toInt(),
                        )
                    },
                )
            }
        }
    }
}

/**
 * What a node is called on the map: the project by its name (its own, unless
 * that is only a file name the app made up), an editor by the part it was
 * opened on ("Clip 2"); and, under it, what kind of editor it is.
 */
@Composable
private fun nodeNames(node: GraphNode): Pair<String, String?> {
    val kind = node.nested ?: return (friendlyName(node.title) ?: stringResource(R.string.stack_level_project)) to
        friendlyName(node.title)?.let { stringResource(R.string.stack_level_project) }
    val part = when (kind.part) {
        NestedPart.CLIP -> R.string.stack_part_clip
        NestedPart.OVERLAY -> R.string.stack_part_layer
        NestedPart.SOUND -> R.string.stack_part_sound
    }
    val editor = when (kind.editor) {
        NestedEditor.VIDEO -> R.string.stack_legend_video
        NestedEditor.AUDIO -> R.string.stack_legend_sound
        NestedEditor.PHOTO -> R.string.stack_legend_photo
        NestedEditor.GIF -> R.string.stack_legend_gif
    }
    return stringResource(part, node.number.coerceAtLeast(1)) to stringResource(editor)
}

/** [name] as a person would call it; null when it is only a name the app made up (a random id). */
internal fun friendlyName(name: String): String? {
    val bare = name.trim()
    if (bare.isEmpty()) return null
    return if (MADE_UP_NAME.containsMatchIn(bare)) null else bare
}

/** A name the app made up: a random id, before any extension. */
private val MADE_UP_NAME = Regex("^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}")

/**
 * An editor on the map, as a card: the badge of its editor on the left (its
 * shape, blooming into a circle under the finger and when picked), its name
 * and its kind of editor beside it. The one open now is lit in the primary
 * tone and breathes an outline; a draft carries a "Draft" badge on its corner;
 * one never applied has a dashed edge. Picked, its corners tighten.
 */
@Composable
private fun MapNode(
    node: GraphNode,
    picked: Boolean,
    dim: Boolean,
    pulse: Float,
    order: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val motion = MaterialTheme.motionScheme
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val fade by animateFloatAsState(if (dim) 0.32f else 1f, motion.defaultEffectsSpec(), label = "mapNodeFade")
    val corner by animateDpAsState(if (picked || pressed) 14.dp else 26.dp, motion.fastSpatialSpec(), label = "mapNodeCorner")
    val (name, under) = nodeNames(node)
    val description = listOfNotNull(
        name,
        under,
        friendlyName(node.title)?.takeIf { node.nested != null },
        when {
            node.draft -> stringResource(R.string.stack_draft)
            !node.applied -> stringResource(R.string.stack_not_applied)
            else -> null
        },
    ).joinToString(", ")
    val container = when {
        node.current -> scheme.primaryContainer
        picked -> scheme.secondaryContainer
        else -> scheme.surfaceContainerHigh
    }
    val content = when {
        node.current -> scheme.onPrimaryContainer
        picked -> scheme.onSecondaryContainer
        else -> scheme.onSurface
    }
    val shape = RoundedCornerShape(corner)
    val dashed = !node.applied && !node.draft && node.kind == GraphNodeKind.NESTED
    val edge = scheme.outline
    Box(
        modifier = modifier
            .size(CARD_WIDTH, CARD_HEIGHT)
            .popIn(true, order)
            .alpha(fade)
            .springPress(interaction, pressedScale = 0.95f),
    ) {
        if (node.current) {
            // The editor open now breathes out an outline.
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .graphicsLayer {
                        val grow = 1f + 0.12f * pulse
                        scaleX = grow
                        scaleY = grow
                        alpha = 0.6f * (1f - pulse)
                    }
                    .border(2.dp, scheme.primary, shape),
            )
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .matchParentSize()
                .shadow(if (node.current || picked) 6.dp else 1.dp, shape)
                .clip(shape)
                .background(container)
                .then(if (node.current) Modifier.border(2.dp, scheme.primary, shape) else Modifier)
                .drawBehind {
                    if (dashed) {
                        drawRoundRect(
                            edge,
                            cornerRadius = androidx.compose.ui.geometry.CornerRadius(corner.toPx()),
                            style = Stroke(width = 1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 5.dp.toPx()))),
                        )
                    }
                }
                .clickable(interactionSource = interaction, indication = LocalIndication.current, role = Role.Button, onClickLabel = description, onClick = onClick)
                .semantics { contentDescription = description }
                .padding(horizontal = 10.dp),
        ) {
            MorphingContainer(
                from = stackShapeOf(node.nested),
                to = MaterialShapes.Circle,
                morphed = picked || pressed,
                color = if (node.current) scheme.primary else nodeColor(node.nested, scheme),
                modifier = Modifier.size(NODE_BADGE),
            ) {
                Icon(
                    stackIconOf(node.nested),
                    contentDescription = null,
                    tint = if (node.current) scheme.onPrimary else nodeContentColor(node.nested, scheme),
                    modifier = Modifier.size(NODE_BADGE * 0.5f),
                )
            }
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    name,
                    style = CardTitleStyle,
                    color = content,
                    maxLines = 1,
                    overflow = TextOverflow.MiddleEllipsis,
                )
                if (under != null) {
                    Text(
                        under,
                        style = MaterialTheme.typography.labelSmall,
                        color = content.copy(alpha = 0.75f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
        // Changes not applied: a badge on its corner, as the app's other badges are.
        if (node.draft) {
            Badge(
                containerColor = scheme.tertiary,
                contentColor = scheme.onTertiary,
                modifier = Modifier.align(Alignment.TopEnd).offset(x = 6.dp, y = (-8).dp),
            ) {
                Icon(Icons.Rounded.EditNote, contentDescription = null, modifier = Modifier.size(12.dp))
                Spacer(modifier = Modifier.width(3.dp))
                Text(stringResource(R.string.stack_draft_chip), style = MaterialTheme.typography.labelSmall)
            }
        }
    }
}

/** A column and a row of the tree (a card and the room around it), and the room above it. */
private val COLUMN = 192.dp
private val ROW = 132.dp
private val TOP_ROOM = 24.dp
private val CARD_WIDTH = 172.dp
private val CARD_HEIGHT = 68.dp
private val NODE_BADGE = 44.dp
private val HEADER = 84.dp
private val FOOTER = 96.dp
private const val MIN_ZOOM = 0.4f
private const val MAX_ZOOM = 2.5f

// -- Apply and leave ----------------------------------------------------------------------------------

/**
 * What "Apply" does while it does it: the editor dimmed, a card with the
 * expressive loading shape, how far the render is and a way to stop it; or,
 * when it failed, why, with the way to try again.
 */
@Composable
fun NestedApplyOverlay(state: NestedApply, onStop: () -> Unit, onRetry: () -> Unit, onDismiss: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val motion = MaterialTheme.motionScheme
    AnimatedVisibility(visible = state is NestedApply.Rendering, enter = fadeIn(motion.defaultEffectsSpec()), exit = fadeOut(motion.fastEffectsSpec())) {
        // Takes every touch: nothing changes while the part is made.
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .fillMaxSize()
                .background(scheme.scrim.copy(alpha = 0.42f))
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {},
        ) {
            Surface(shape = RoundedCornerShape(32.dp), color = scheme.surfaceContainerHigh, tonalElevation = 3.dp, modifier = Modifier.padding(32.dp).widthIn(max = 360.dp)) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(24.dp)) {
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.size(72.dp).clip(CircleShape).background(scheme.primaryContainer)) {
                        LoadingIndicator(color = scheme.onPrimaryContainer, modifier = Modifier.size(56.dp))
                    }
                    Spacer(modifier = Modifier.height(16.dp))
                    Text(stringResource(R.string.stack_applying), style = SheetItemStyle, color = scheme.onSurface)
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(stringResource(R.string.stack_applying_text), style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant)
                    Spacer(modifier = Modifier.height(16.dp))
                    val progress = (state as? NestedApply.Rendering)?.progress ?: 0f
                    val shown by animateFloatAsState(progress, motion.defaultEffectsSpec(), label = "applyProgress")
                    LinearWavyProgressIndicator(progress = { shown }, modifier = Modifier.fillMaxWidth())
                    Spacer(modifier = Modifier.height(16.dp))
                    FilledTonalButton(onClick = onStop, shapes = ButtonDefaults.shapes()) {
                        Text(stringResource(R.string.stack_apply_stop))
                    }
                }
            }
        }
    }
    if (state is NestedApply.Failed) {
        AlertDialog(
            onDismissRequest = onDismiss,
            title = { Text(stringResource(R.string.stack_apply_failed_title), style = SheetTitleStyle) },
            text = { Text(state.message ?: stringResource(R.string.stack_apply_failed_text)) },
            confirmButton = {
                Button(onClick = onRetry, shapes = ButtonDefaults.shapes()) { Text(stringResource(R.string.stack_apply_retry)) }
            },
            dismissButton = {
                TextButton(onClick = onDismiss) { Text(stringResource(R.string.stack_keep_editing)) }
            },
        )
    }
}

// -- Drafts --------------------------------------------------------------------------------------------

/**
 * A part being edited further up the map, not applied yet: a draft holds it,
 * so it cannot be taken away nor changed here (see core.stack.Drafts). Shown
 * over the editor when such a part is selected, or when a change to it was
 * refused ([stack]'s refusal, seen after a while); the way to the editor that
 * holds it, and the way to throw those changes away.
 */
@Composable
fun HeldPartNotice(stack: EditorStackEditing?, selected: HeldPart?, modifier: Modifier = Modifier) {
    val refusal = stack?.refusal
    // The selected part, once closed, stays closed until another one is selected.
    var closedFor by remember { mutableStateOf<HeldPart?>(null) }
    if (selected == null && closedFor != null) closedFor = null
    val fromSelection = selected?.takeIf { it != closedFor && it in stack?.held.orEmpty() }?.let { stack?.heldBy?.invoke(it) }
    val shown = refusal ?: fromSelection
    LaunchedEffect(refusal) {
        if (refusal != null) {
            delay(REFUSAL_SHOWN_MS)
            stack?.onRefusalSeen?.invoke()
        }
    }
    val motion = MaterialTheme.motionScheme
    // Kept while it leaves, so that it does not change on its way out.
    val last = remember { arrayOfNulls<Pair<HeldRefusal, Boolean>>(1) }
    if (shown != null) last[0] = shown to (shown === refusal)
    AnimatedVisibility(
        visible = shown != null && stack != null,
        enter = slideInVertically(motion.defaultSpatialSpec()) { -it } + fadeIn(motion.defaultEffectsSpec()),
        exit = slideOutVertically(motion.fastSpatialSpec()) { -it } + fadeOut(motion.fastEffectsSpec()),
        modifier = modifier,
    ) {
        val (held, refused) = last[0] ?: return@AnimatedVisibility
        val scheme = MaterialTheme.colorScheme
        val haptic = LocalHapticFeedback.current
        val close: () -> Unit = {
            if (refused) stack?.onRefusalSeen?.invoke() else closedFor = held.part
        }
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = scheme.tertiaryContainer,
            shadowElevation = 6.dp,
            modifier = Modifier.padding(horizontal = 12.dp).widthIn(max = 520.dp).fillMaxWidth(),
        ) {
            Column(modifier = Modifier.padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 8.dp)) {
                Row(verticalAlignment = Alignment.Top) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.size(40.dp).clip(badgeShape(MaterialShapes.Cookie6Sided)).background(scheme.tertiary),
                    ) {
                        Icon(Icons.Rounded.EditNote, contentDescription = null, tint = scheme.onTertiary, modifier = Modifier.size(22.dp))
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f).padding(top = 2.dp)) {
                        Text(
                            stringResource(R.string.stack_held_title, held.title),
                            style = CardTitleStyle,
                            color = scheme.onTertiaryContainer,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            stringResource(if (refused) R.string.stack_held_refused else R.string.stack_held_text),
                            style = MaterialTheme.typography.bodySmall,
                            color = scheme.onTertiaryContainer.copy(alpha = 0.85f),
                        )
                    }
                    IconButton(onClick = close) {
                        Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.stack_held_close), tint = scheme.onTertiaryContainer)
                    }
                }
                Row(horizontalArrangement = Arrangement.End, modifier = Modifier.fillMaxWidth().padding(top = 4.dp)) {
                    TextButton(onClick = {
                        close()
                        stack?.onDiscard?.invoke(held.way)
                    }) {
                        Text(stringResource(R.string.stack_held_discard), color = scheme.onTertiaryContainer)
                    }
                    Spacer(modifier = Modifier.width(4.dp))
                    FilledTonalButton(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.Confirm)
                            close()
                            stack?.onGo?.invoke(held.way)
                        },
                        shapes = ButtonDefaults.shapes(),
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowForward, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(stringResource(R.string.stack_held_go))
                    }
                }
            }
        }
    }
}

/** How long a refusal stays over the editor. */
private const val REFUSAL_SHOWN_MS = 6_000L

/**
 * Asks before the changes not applied of [title] are thrown away, with
 * [others] drafts further up its way that go with it.
 */
@Composable
fun DiscardDraftDialog(title: String, others: Int, onDiscard: () -> Unit, onKeep: () -> Unit) {
    AlertDialog(
        onDismissRequest = onKeep,
        icon = { Icon(Icons.Rounded.DeleteSweep, contentDescription = null) },
        title = { Text(stringResource(R.string.stack_discard_title), style = SheetTitleStyle) },
        text = {
            Text(
                if (others > 0) {
                    pluralStringResource(R.plurals.stack_discard_text_more, others, title, others)
                } else {
                    stringResource(R.string.stack_discard_text, title)
                },
            )
        },
        confirmButton = {
            Button(
                onClick = onDiscard,
                shapes = ButtonDefaults.shapes(),
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error, contentColor = MaterialTheme.colorScheme.onError),
            ) { Text(stringResource(R.string.stack_discard_confirm)) }
        },
        dismissButton = {
            TextButton(onClick = onKeep) { Text(stringResource(R.string.stack_keep_editing)) }
        },
    )
}

/**
 * Asks before applying the editor open now while [drafts] editors further up
 * its way hold changes not applied: what is applied leaves them out (they
 * stay, as drafts, to be applied later).
 */
@Composable
fun ApplyPastDraftsDialog(drafts: Int, onApply: () -> Unit, onKeep: () -> Unit) {
    AlertDialog(
        onDismissRequest = onKeep,
        icon = { Icon(Icons.Rounded.EditNote, contentDescription = null) },
        title = { Text(stringResource(R.string.stack_apply_past_title), style = SheetTitleStyle) },
        text = { Text(pluralStringResource(R.plurals.stack_apply_past_text, drafts, drafts)) },
        confirmButton = {
            Button(onClick = onApply, shapes = ButtonDefaults.shapes()) { Text(stringResource(R.string.stack_apply)) }
        },
        dismissButton = {
            TextButton(onClick = onKeep) { Text(stringResource(R.string.stack_keep_editing)) }
        },
    )
}

/**
 * In the export sheet: [count] editors of the map hold changes not applied,
 * which this export leaves out. Shown only when there are some.
 */
@Composable
fun UnappliedEditorsCard(count: Int) {
    if (count <= 0) return
    val scheme = MaterialTheme.colorScheme
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(scheme.tertiaryContainer)
            .padding(14.dp),
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.size(36.dp).clip(badgeShape(MaterialShapes.Cookie6Sided)).background(scheme.tertiary),
        ) {
            Icon(Icons.Rounded.EditNote, contentDescription = null, tint = scheme.onTertiary, modifier = Modifier.size(20.dp))
        }
        Spacer(modifier = Modifier.width(12.dp))
        Text(
            pluralStringResource(R.plurals.export_unapplied_editors, count, count),
            style = MaterialTheme.typography.bodyMedium,
            color = scheme.onTertiaryContainer,
            modifier = Modifier.weight(1f),
        )
    }
}
