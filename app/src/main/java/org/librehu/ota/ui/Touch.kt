package org.librehu.ota.ui

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AlertDialogDefaults
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.platform.ViewConfiguration
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

/**
 * Touch areas of [size] around components that keep their Material size. Two settings are needed: material3 only keeps
 * the place free around a smaller component, Compose itself decides how far a touch still reaches it (48 dp by
 * default: a touch in the rest of that place was lost).
 */
@Composable
internal fun TouchTargets(
    size: Dp,
    content: @Composable () -> Unit,
) = CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides size) { WindowTouch(content) }

/**
 * The touch areas of [TouchTargets] in a window of its own: a dialog sets Android's 48 dp back for what it holds, so
 * [TouchDialog] and [TouchAlertDialog] give them again.
 */
@Composable
private fun WindowTouch(content: @Composable () -> Unit) {
    val size = LocalMinimumInteractiveComponentSize.current
    val base = LocalViewConfiguration.current
    val touch =
        remember(base, size) {
            object : ViewConfiguration by base {
                override val minimumTouchTargetSize = DpSize(size, size)
            }
        }
    CompositionLocalProvider(LocalViewConfiguration provides touch, content = content)
}

/** [Dialog] with the touch areas of the theme. */
@Composable
internal fun TouchDialog(
    onDismissRequest: () -> Unit,
    properties: DialogProperties = DialogProperties(),
    content: @Composable () -> Unit,
) = Dialog(onDismissRequest, properties) { WindowTouch(content) }

/** Material's [AlertDialog] with the touch areas of the theme. */
@Composable
internal fun TouchAlertDialog(
    onDismissRequest: () -> Unit,
    confirmButton: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    dismissButton: @Composable (() -> Unit)? = null,
    icon: @Composable (() -> Unit)? = null,
    title: @Composable (() -> Unit)? = null,
    text: @Composable (() -> Unit)? = null,
    containerColor: Color = AlertDialogDefaults.containerColor,
    properties: DialogProperties = DialogProperties(),
) = AlertDialog(
    onDismissRequest = onDismissRequest,
    confirmButton = { WindowTouch(confirmButton) },
    modifier = modifier,
    dismissButton = dismissButton?.let { { WindowTouch(it) } },
    icon = icon,
    title = title,
    text = text?.let { { WindowTouch(it) } },
    containerColor = containerColor,
    properties = properties,
)
