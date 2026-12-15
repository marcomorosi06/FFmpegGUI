@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.cuscus.ffmpeggui.settings

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBackIosNew
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.graphics.shapes.RoundedPolygon
import com.cuscus.ffmpeggui.R
import com.cuscus.ffmpeggui.ToneColors
import com.cuscus.ffmpeggui.ui.expressive.ListBadge
import com.cuscus.ffmpeggui.ui.expressive.ListGroup
import com.cuscus.ffmpeggui.ui.expressive.ListRow
import com.cuscus.ffmpeggui.ui.expressive.MorphingContainer
import com.cuscus.ffmpeggui.ui.expressive.compactLayout
import com.cuscus.ffmpeggui.ui.expressive.listRowShape
import com.cuscus.ffmpeggui.ui.theme.DisplayFamily

/*
 * The building blocks of the settings and About pages, in the grouped list
 * style of Material 3 Expressive: the rows of a group touch, very round at
 * the group's ends and barely round between, each with a badge in its own
 * MaterialShapes shape that morphs into a circle under the finger, a spring
 * squish and a haptic tick.
 */

/*
 * The type of the settings: every title in the display face of the app's name
 * (Google Sans Flex, fully rounded, wide), heavier and larger the higher it
 * stands; the explanations under them stay in the body face, for reading.
 */

/** A page's title. */
internal val SettingsPageTitle: TextStyle
    @Composable @ReadOnlyComposable
    get() = if (compactLayout) {
        TextStyle(fontFamily = DisplayFamily, fontWeight = FontWeight(760), fontSize = 30.sp, lineHeight = 34.sp)
    } else {
        TextStyle(fontFamily = DisplayFamily, fontWeight = FontWeight(760), fontSize = 42.sp, lineHeight = 46.sp)
    }

/** A group's title, over its rows. */
internal val SettingsGroupTitle: TextStyle
    @Composable @ReadOnlyComposable
    get() = if (compactLayout) {
        TextStyle(fontFamily = DisplayFamily, fontWeight = FontWeight(760), fontSize = 18.sp, lineHeight = 22.sp)
    } else {
        TextStyle(fontFamily = DisplayFamily, fontWeight = FontWeight(760), fontSize = 20.sp, lineHeight = 24.sp)
    }

/** A row's or a card's title. */
internal val SettingsRowTitle: TextStyle
    @Composable @ReadOnlyComposable
    get() = if (compactLayout) {
        TextStyle(fontFamily = DisplayFamily, fontWeight = FontWeight(640), fontSize = 16.sp, lineHeight = 20.sp)
    } else {
        TextStyle(fontFamily = DisplayFamily, fontWeight = FontWeight(640), fontSize = 17.sp, lineHeight = 22.sp)
    }

/** The shape of row [index] of a group of [count]: round at the group's ends (see ListRows). */
internal fun groupShape(index: Int, count: Int): Shape = listRowShape(index, count)

/** Rows that belong together, with an optional [title] above them (see ListGroup). */
@Composable
internal fun SettingsGroup(title: String?, rows: List<@Composable (Shape) -> Unit>) {
    ListGroup(title = title, rows = rows, titleStyle = SettingsGroupTitle)
}

/**
 * One row: a badge ([icon] in [badge], in [colors]), a [title] and a
 * [summary], something at the end ([trailing]). Pressed it squishes, its badge
 * morphs into a circle and the phone ticks; [onClick] null makes it a plain row.
 * Its sizes follow the look in use (ListRow, ListMetrics).
 */
@Composable
internal fun SettingsRow(
    shape: Shape,
    icon: ImageVector,
    title: String,
    summary: String?,
    modifier: Modifier = Modifier,
    badge: RoundedPolygon = MaterialShapes.Cookie9Sided,
    colors: ToneColors? = null,
    enabled: Boolean = true,
    role: Role = Role.Button,
    haptic: HapticFeedbackType = HapticFeedbackType.ContextClick,
    onClick: (() -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
    /** The page [onClick] opens, said under the summary (see LinkDestination). */
    link: String? = null,
) {
    val tone = colors ?: ToneColors(MaterialTheme.colorScheme.secondaryContainer, MaterialTheme.colorScheme.onSecondaryContainer)
    ListRow(
        shape = shape,
        title = title,
        summary = summary,
        titleStyle = SettingsRowTitle,
        leading = { pressed -> ListBadge(icon, badge, tone, pressed) },
        modifier = modifier,
        enabled = enabled,
        role = role,
        haptic = haptic,
        onClick = onClick,
        below = link?.let { { com.cuscus.ffmpeggui.ui.expressive.LinkDestination(it) } },
        trailing = trailing,
    )
}

/** A row that switches [checked]: the whole row toggles, with the toggle's own haptic. */
@Composable
internal fun SettingsSwitchRow(
    shape: Shape,
    icon: ImageVector,
    title: String,
    summary: String?,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    badge: RoundedPolygon = MaterialShapes.Cookie9Sided,
    colors: ToneColors? = null,
    enabled: Boolean = true,
) {
    SettingsRow(
        shape = shape,
        icon = icon,
        title = title,
        summary = summary,
        badge = badge,
        colors = colors,
        enabled = enabled,
        role = Role.Switch,
        haptic = if (checked) HapticFeedbackType.ToggleOff else HapticFeedbackType.ToggleOn,
        onClick = { onCheckedChange(!checked) },
        trailing = {
            Switch(
                checked = checked,
                onCheckedChange = null,
                enabled = enabled,
                thumbContent = {
                    Icon(
                        imageVector = if (checked) Icons.Rounded.Check else Icons.Rounded.Close,
                        contentDescription = null,
                        modifier = Modifier.size(SwitchDefaults.IconSize),
                    )
                },
            )
        },
    )
}

/**
 * The top of a settings page: back, then the page's badge ([icon] in [shape]
 * and [colors]) and its [title] set large in the display face (Google Sans
 * Flex, rounded and wide, as the app's name), and what the page holds. Without
 * a title only back shows (the About page has its own hero).
 */
@Composable
internal fun SettingsHeader(
    title: String?,
    onBack: () -> Unit,
    icon: ImageVector? = null,
    shape: RoundedPolygon = MaterialShapes.Cookie12Sided,
    colors: ToneColors? = null,
    subtitle: String? = null,
) {
    val haptics = LocalHapticFeedback.current
    Column(modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp)) {
        FilledTonalIconButton(onClick = {
            haptics.performHapticFeedback(HapticFeedbackType.ContextClick)
            onBack()
        }) {
            Icon(Icons.Rounded.ArrowBackIosNew, contentDescription = stringResource(R.string.action_back), modifier = Modifier.size(20.dp))
        }
        if (title == null) return@Column
        // Denser with the plain look: less room above, a smaller badge.
        val compact = compactLayout
        Spacer(modifier = Modifier.height(if (compact) 12.dp else 28.dp))
        if (icon != null) {
            val tone = colors ?: ToneColors(MaterialTheme.colorScheme.primaryContainer, MaterialTheme.colorScheme.onPrimaryContainer)
            MorphingContainer(
                from = shape,
                to = shape,
                morphed = false,
                color = tone.container,
                modifier = Modifier.padding(start = 4.dp).size(if (compact) 44.dp else 56.dp),
            ) {
                Icon(icon, contentDescription = null, tint = tone.content, modifier = Modifier.size(if (compact) 22.dp else 28.dp))
            }
            Spacer(modifier = Modifier.height(if (compact) 10.dp else 16.dp))
        }
        Text(
            text = title,
            style = SettingsPageTitle,
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.padding(horizontal = 4.dp),
        )
        if (subtitle != null) {
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 4.dp),
            )
        }
    }
}

/** A round dot of [color], for palette previews. */
@Composable
internal fun ColorDot(color: Color, size: Dp) {
    val shown by animateColorAsState(color, MaterialTheme.motionScheme.slowEffectsSpec(), label = "dot")
    androidx.compose.foundation.layout.Box(
        modifier = Modifier
            .size(size)
            .clip(RoundedCornerShape(50))
            .background(shown),
    )
}

/**
 * Opens [url] in the browser; a toast when nothing can. The app itself never goes online.
 * Whatever calls it shows where it goes first (LinkDestination, or a row's link).
 */
internal fun openLink(context: Context, url: String) {
    try {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (e: ActivityNotFoundException) {
        Toast.makeText(context, context.getString(R.string.settings_link_failed), Toast.LENGTH_SHORT).show()
    }
}

/** Where the project lives. */
internal object ProjectLinks {
    const val GITHUB = "https://github.com/marcomorosi06/FFmpegGUI"
    const val KOFI = "https://ko-fi.com/marcomorosi"
    const val CC_BY = "https://creativecommons.org/licenses/by/4.0/"
    const val ANTI_VOCALE = "https://github.com/RisorseArtificiali/anti-vocale"
    const val SHERPA_ONNX = "https://github.com/k2-fsa/sherpa-onnx"
    /** The script that draws the video effects, in the repository. */
    const val EFFECTS_SCRIPT = "https://github.com/marcomorosi06/FFmpegGUI/blob/master/scripts/generate-effects.py"
    /** The record of every model the app can use: licences, sources, hashes, training data (docs/MODELS.md). */
    const val MODELS_RECORD = "https://github.com/marcomorosi06/FFmpegGUI/blob/master/docs/MODELS.md"
}
