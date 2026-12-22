@file:OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalMaterial3Api::class)

package com.cuscus.ffmpeggui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cuscus.ffmpeggui.ui.expressive.ConnectedChoiceGroup
import com.cuscus.ffmpeggui.ui.expressive.ListGroup
import com.cuscus.ffmpeggui.ui.expressive.ListRow
import com.cuscus.ffmpeggui.ui.expressive.listMetrics
import com.cuscus.ffmpeggui.ui.theme.DisplayFamily
import com.cuscus.ffmpeggui.ui.theme.SheetItemStyle
import com.cuscus.ffmpeggui.ui.theme.SheetSectionStyle
import com.cuscus.ffmpeggui.ui.theme.SheetTitleStyle

/*
 * A choice among many values that keeps the export sheet small: its row shows
 * only the values that suit the file (with the one chosen always among them)
 * and "More", which opens a sheet with every value, named and explained, the
 * ones beyond the file's own set apart, and a field for a value of one's own.
 * The sizes, frame rates, bitrates and sample rates of the sheet are made of it.
 */

/** A value typed by hand: its [hint] (range and unit in words), [min]..[max], rounded down to even when [even]. */
internal class CustomValue(val hint: String, val min: Int, val max: Int, val even: Boolean = false)

/**
 * The values of a [SmartChoice]. [all] are every value offered, in the order
 * the sheet lists them; [row] the ones on the row (a few, those that suit the
 * file); [beyond] the ones the sheet sets apart, under [beyondTitle] with
 * [beyondNote] (larger than the file: nothing gained). [label] is a value on
 * a button, [title] and [summary] its row in the sheet.
 */
internal class ChoiceValues(
    val all: List<Int>,
    val row: List<Int>,
    val beyond: Set<Int> = emptySet(),
    val beyondTitle: String? = null,
    val beyondNote: String? = null,
    val custom: CustomValue? = null,
    val label: @Composable (Int) -> String,
    val title: @Composable (Int) -> String,
    val summary: @Composable (Int) -> String?,
)

/** The value of the "More" button: never a value. */
private const val MORE = Int.MIN_VALUE

/** The most buttons on a row, "More" included: they keep a readable width. */
private const val MAX_ROW_BUTTONS = 5

/**
 * A connected row of [values]' row values, the [selected] one always among
 * them (it takes the place of the last when it is not), and "More" when the
 * sheet has more to offer. "More" opens [values] as a sheet titled [sheetTitle]
 * (and [sheetSubtitle]); choosing there closes it.
 */
@Composable
internal fun SmartChoice(
    values: ChoiceValues,
    selected: Int,
    onSelect: (Int) -> Unit,
    sheetTitle: String,
    sheetSubtitle: String?,
    enabled: Boolean = true,
) {
    var open by rememberSaveable { mutableStateOf(false) }
    val more = values.custom != null || values.all.any { it !in values.row }
    val room = if (more) MAX_ROW_BUTTONS - 1 else MAX_ROW_BUTTONS
    var shown = values.row.take(room)
    if (selected !in shown) shown = (shown.take(room - 1) + selected).sortedBy { values.all.indexOf(it).let { i -> if (i < 0) Int.MAX_VALUE else i } }
    val options = if (more) shown + MORE else shown
    val moreLabel = stringResource(R.string.export_choice_more)
    ConnectedChoiceGroup(
        options = options,
        selected = selected,
        label = { if (it == MORE) moreLabel else values.label(it) },
        onSelect = { if (it == MORE) open = true else onSelect(it) },
        enabled = enabled,
    )
    if (open) {
        ChoiceSheet(
            values = values,
            selected = selected,
            title = sheetTitle,
            subtitle = sheetSubtitle,
            onSelect = {
                open = false
                onSelect(it)
            },
            onDismiss = { open = false },
        )
    }
}

/** Every value of [values], in the app's lists: the file's own range, the ones beyond it, and a value of one's own. */
@Composable
private fun ChoiceSheet(
    values: ChoiceValues,
    selected: Int,
    title: String,
    subtitle: String?,
    onSelect: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scheme = MaterialTheme.colorScheme
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = scheme.surfaceContainerLow,
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(16.dp),
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(start = 16.dp, end = 16.dp, bottom = 24.dp),
        ) {
            Column(modifier = Modifier.padding(horizontal = 8.dp)) {
                Text(title, style = SheetTitleStyle, color = scheme.onSurface, modifier = Modifier.semantics { heading() })
                if (subtitle != null) {
                    Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant)
                }
            }
            val within = values.all.filter { it !in values.beyond }
            val beyond = values.all.filter { it in values.beyond }
            ListGroup(
                title = null,
                rows = within.map<Int, @Composable (Shape) -> Unit> { value -> { shape -> ChoiceRow(shape, values, value, value == selected, warn = false, onSelect = onSelect) } },
                titleStyle = SheetSectionStyle,
            )
            if (beyond.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    ListGroup(
                        title = values.beyondTitle,
                        rows = beyond.map<Int, @Composable (Shape) -> Unit> { value -> { shape -> ChoiceRow(shape, values, value, value == selected, warn = true, onSelect = onSelect) } },
                        titleStyle = SheetSectionStyle,
                        titleColor = scheme.tertiary,
                    )
                    values.beyondNote?.let { note ->
                        Row(verticalAlignment = Alignment.Top, modifier = Modifier.padding(horizontal = 20.dp)) {
                            Icon(Icons.Rounded.WarningAmber, contentDescription = null, tint = scheme.tertiary, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(note, style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
                        }
                    }
                }
            }
            values.custom?.let { custom ->
                CustomRow(custom = custom, current = selected.takeIf { it > 0 && it !in values.all }, onSelect = onSelect)
            }
        }
    }
}

/** One value in the sheet: its label in a pill, its name and what it is good for, a tick when chosen. */
@Composable
private fun ChoiceRow(shape: Shape, values: ChoiceValues, value: Int, chosen: Boolean, warn: Boolean, onSelect: (Int) -> Unit) {
    val scheme = MaterialTheme.colorScheme
    ListRow(
        shape = shape,
        title = values.title(value),
        summary = values.summary(value),
        titleStyle = SheetItemStyle,
        container = if (chosen) scheme.secondaryContainer else scheme.surfaceContainerHigh,
        titleColor = if (chosen) scheme.onSecondaryContainer else scheme.onSurface,
        summaryColor = if (chosen) scheme.onSecondaryContainer else scheme.onSurfaceVariant,
        leading = {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .widthIn(min = 64.dp)
                    .height(36.dp)
                    .clip(CircleShape)
                    .background(
                        when {
                            chosen -> scheme.primary
                            warn -> scheme.tertiaryContainer
                            else -> scheme.surfaceContainerHighest
                        },
                    )
                    .padding(horizontal = 10.dp),
            ) {
                Text(
                    text = values.label(value),
                    style = MaterialTheme.typography.labelLarge.copy(fontFamily = DisplayFamily, fontWeight = FontWeight(700), fontFeatureSettings = "tnum"),
                    color = when {
                        chosen -> scheme.onPrimary
                        warn -> scheme.onTertiaryContainer
                        else -> scheme.onSurface
                    },
                    maxLines = 1,
                    textAlign = TextAlign.Center,
                )
            }
        },
        trailing = if (chosen) {
            { Icon(Icons.Rounded.Check, contentDescription = null, tint = scheme.primary) }
        } else {
            null
        },
        onClick = { onSelect(value) },
    )
}

/** A value of one's own: a number field and Use, checked against [custom]'s range. */
@Composable
private fun CustomRow(custom: CustomValue, current: Int?, onSelect: (Int) -> Unit) {
    val scheme = MaterialTheme.colorScheme
    var text by rememberSaveable { mutableStateOf(current?.toString().orEmpty()) }
    val number = text.trim().toIntOrNull()
    val valid = number != null && number in custom.min..custom.max
    val use = {
        if (valid && number != null) onSelect(if (custom.even) (number / 2) * 2 else number)
    }
    Column(
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(listMetrics.outerRadius))
            .background(scheme.surfaceContainerHigh)
            .padding(listMetrics.paddingHorizontal),
    ) {
        Text(stringResource(R.string.export_choice_custom), style = SheetItemStyle, color = scheme.onSurface)
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = text,
                onValueChange = { typed -> text = typed.filter { it.isDigit() }.take(6) },
                singleLine = true,
                isError = text.isNotEmpty() && !valid,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { use() }),
                shape = RoundedCornerShape(16.dp),
                textStyle = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"),
                modifier = Modifier.weight(1f).heightIn(min = 56.dp),
            )
            Spacer(modifier = Modifier.width(12.dp))
            FilledTonalButton(onClick = use, enabled = valid, modifier = Modifier.height(56.dp)) {
                Text(stringResource(R.string.export_choice_use), style = MaterialTheme.typography.labelLarge.copy(fontSize = 15.sp))
            }
        }
        Text(
            custom.hint,
            style = MaterialTheme.typography.bodySmall,
            color = if (text.isNotEmpty() && !valid) scheme.error else scheme.onSurfaceVariant,
        )
    }
}

/**
 * The values of a ladder [ladder] (smallest first) that suit a file whose own
 * value is [own] (0 when not known): on the row, [count] of them just below
 * it, largest first; beyond it, the ones above. [fallback] is the row when
 * [own] is not known.
 */
internal fun ladderRow(ladder: List<Int>, own: Int, count: Int, fallback: List<Int>): List<Int> =
    if (own <= 0) fallback else ladder.filter { it < own }.takeLast(count).reversed()

/**
 * What is exported, as it is, for the export sheet's choices: the whole
 * video's frame ([width] x [height], 0 when not known) and its first clip's
 * frame rate ([fps], 0 when not known).
 */
data class ExportSource(val width: Int = 0, val height: Int = 0, val fps: Float = 0f) {
    /** How high the exported video is at [resolution] (a GIF's size is its own, in [height] already); 0 while not known. */
    fun heightAt(resolution: com.cuscus.ffmpeggui.core.model.Resolution, gif: Boolean): Int = when {
        width <= 0 || height <= 0 -> 0
        gif || resolution.isOriginal -> height
        else -> com.cuscus.ffmpeggui.core.model.frameAtSide(width, height, resolution.side).second
    }
}
