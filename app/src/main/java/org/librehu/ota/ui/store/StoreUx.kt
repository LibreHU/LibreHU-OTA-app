@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package org.librehu.ota.ui.store

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButtonColors
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.ui.unit.Constraints
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import org.librehu.ota.R

/*
 * Helpers from the UX audit of 20/12/2026 (vault: audits/ux-betas-20261220, skill librehu-ui-checklist), the same as
 * LibreHU-service's ui/CarUx.kt.
 */

/** Long text: past this many characters, only the first sentence shows until the reader asks for the rest. */
const val LONG_TEXT = 140

/** First sentence of [text] and the rest, or (text, null) when it is short (sentence ends of the 20 languages). */
fun splitLong(text: String): Pair<String, String?> {
    if (text.length <= LONG_TEXT) return text to null
    val end = Regex("""[.!?。！？।](\s|$)""").find(text, 20)?.range?.first?.plus(1)
    if (end != null && end <= 240 && end < text.length - 10) return text.substring(0, end).trim() to text.substring(end).trim()
    val cut = text.lastIndexOf(' ', 120)
    return if (cut > 40) text.substring(0, cut).trim() + " …" to text.substring(cut + 1).trim() else text to null
}

/** A long explanation shown by its first sentence; the whole block (the touch target at least) opens the rest. */
@Composable
fun LongText(
    text: String,
    style: TextStyle,
    color: Color,
) {
    val (head, rest) = remember(text) { splitLong(text) }
    if (rest == null) {
        Text(text, style = style, color = color)
        return
    }
    var open by rememberSaveable(text) { mutableStateOf(false) }
    val c = MaterialTheme.colorScheme
    val shape = MaterialTheme.shapes.medium
    val label = stringResource(if (open) R.string.store_less else R.string.store_more)
    Column(
        Modifier
            .fillMaxWidth()
            .heightIn(min = LocalStoreDims.current.target)
            .clip(shape)
            .storeFocus(shape)
            .clickable(role = Role.Button, onClickLabel = label) { open = !open },
        verticalArrangement = Arrangement.Center,
    ) {
        Text(if (open) text else head, style = style, color = color)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(label, style = MaterialTheme.typography.labelLarge, color = c.primary)
            Icon(Symbols.KeyboardArrowDown, null, tint = c.primary, modifier = Modifier.size(24.dp).graphicsLayer { rotationZ = if (open) 180f else 0f })
        }
    }
}

/**
 * Focus for the steering wheel and front keys: as soon as a key is used (input mode Keyboard), the element carrying
 * this modifier takes the focus, so the first key press lands on something visible. Touch use is unchanged.
 */
@Composable
fun Modifier.initialFocus(key: Any? = Unit): Modifier {
    val requester = remember { FocusRequester() }
    val input = LocalInputModeManager.current
    LaunchedEffect(key) {
        snapshotFlow { input.inputMode }.collect { if (it == InputMode.Keyboard) runCatching { requester.requestFocus() } }
    }
    return focusRequester(requester)
}

/**
 * Colours of the choice buttons, the same as LibreHU-service's: the chosen one in the primary colour, the others on a
 * container that stands out from the rows (surface container highest).
 */
@Composable
fun choiceColors(): ToggleButtonColors =
    ToggleButtonDefaults.colors(
        containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
        contentColor = MaterialTheme.colorScheme.onSurface,
    )

/**
 * Buttons that read as one connected group (Material 3 Expressive) when they fit on one line, and as separate
 * buttons over several lines when they do not (a connected group broken over two lines loses its shape).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FitGroup(
    count: Int,
    modifier: Modifier = Modifier,
    item: @Composable (i: Int, connected: Boolean) -> Unit,
) {
    // The slots outlive one measure and are recomposed on their own: they read the current count, never the one
    // of their first composition (with a stale count, item(i) ran past the end of a list that got shorter, and
    // Compose never got idle: crash or frozen screen going from 5 page buttons to 3).
    val n by rememberUpdatedState(count)
    SubcomposeLayout(modifier) { constraints ->
        val gap = ButtonGroupDefaults.ConnectedSpaceBetween.roundToPx()
        val widths = subcompose("probe") { for (i in 0 until n) item(i, true) }.map { it.maxIntrinsicWidth(Constraints.Infinity) }
        val connected = widths.sum() + gap * (n - 1).coerceAtLeast(0) <= constraints.maxWidth
        val content =
            subcompose("content") {
                if (connected) {
                    Row(horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween)) { for (i in 0 until n) item(i, true) }
                } else {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.sm), verticalArrangement = Arrangement.spacedBy(Space.sm)) {
                        for (i in 0 until n) item(i, false)
                    }
                }
            }.map { it.measure(constraints.copy(minWidth = 0)) }
        // At least the minimum width: a smaller layout would be centred by its parent (fillMaxWidth).
        layout(maxOf(content.maxOfOrNull { it.width } ?: 0, constraints.minWidth), content.maxOfOrNull { it.height } ?: 0) { content.forEach { it.placeRelative(0, 0) } }
    }
}

/** A state as a line of a settings block: its sign (check or warning) and its text; null = still checking. */
@Composable
fun StatusRow(
    text: String,
    ok: Boolean?,
) {
    val c = MaterialTheme.colorScheme
    Row(verticalAlignment = Alignment.CenterVertically) {
        if (ok != null) {
            Icon(if (ok) Symbols.Check else Symbols.Warning, null, tint = if (ok) c.primary else c.error, modifier = Modifier.size(24.dp))
            androidx.compose.foundation.layout.Spacer(Modifier.size(Space.md))
        }
        Text(text, style = MaterialTheme.typography.bodyLarge, color = c.onSurface)
    }
}
