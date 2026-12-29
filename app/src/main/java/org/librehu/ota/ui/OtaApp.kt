package org.librehu.ota.ui

import android.content.Context
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.librehu.ota.R
import org.librehu.ota.data.AppRepository
import org.librehu.ota.ui.components.needsChoice
import org.librehu.ota.ui.components.time
import org.librehu.ota.ui.details.BulkSystemDialog
import org.librehu.ota.ui.details.ChoiceDialogs
import org.librehu.ota.ui.setup.QuickSetup
import org.librehu.ota.ui.setup.QuickSetupState
import org.librehu.ota.ui.store.StoreApp
import org.librehu.ota.ui.store.StoreTheme

/**
 * LibreHU Apps, laid out like an app store (store/StoreApp). Choices an install waits for (signature, older version,
 * /system), the bulk /system install and the quick setup open over every page.
 */
@Composable
fun OtaApp(
    repo: AppRepository,
    open: (String) -> Unit,
) {
    val apps by repo.apps.collectAsStateWithLifecycle()
    var bulk by remember { mutableStateOf(false) }
    StoreTheme {
        StoreApp(repo, open, onBulk = { bulk = true })
        apps.firstOrNull { it.needsChoice }?.let { ChoiceDialogs(it, repo) }
        if (bulk) BulkSystemDialog(repo) { bulk = false }
        // Quick setup over everything: at the first start, or from the settings.
        val setup by QuickSetupState.shown.collectAsStateWithLifecycle()
        if (setup == true) QuickSetup(repo)
    }
}

/**
 * /system installs waiting for TWRP, and the button that reboots into it: a Material surface in the primary
 * container colour (large increased corners), the action a Material 3 Expressive button at the store's size.
 */
@OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun RecoveryBanner(
    apps: List<String>,
    reboot: () -> Unit,
) {
    val c = androidx.compose.material3.MaterialTheme.colorScheme
    val h = org.librehu.ota.ui.store.LocalStoreDims.current.button
    androidx.compose.material3.Surface(
        color = c.primaryContainer,
        contentColor = c.onPrimaryContainer,
        shape = androidx.compose.foundation.shape.RoundedCornerShape(20.dp),
        modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 6.dp),
    ) {
        Row(Modifier.padding(horizontal = 20.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                stringResource(R.string.recovery_waiting, apps.joinToString(", ")),
                style = androidx.compose.material3.MaterialTheme.typography.bodyLarge,
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(12.dp))
            androidx.compose.material3.Button(
                onClick = reboot,
                shapes = androidx.compose.material3.ButtonDefaults.shapesFor(h),
                contentPadding = androidx.compose.material3.ButtonDefaults.contentPaddingFor(h),
                modifier = Modifier.heightIn(min = h),
            ) {
                Text(stringResource(R.string.recovery_reboot), style = androidx.compose.material3.ButtonDefaults.textStyleFor(h))
            }
        }
    }
}

/** State of the last check: running, GitHub limit, error, or when it was. */
internal fun status(
    context: Context,
    busy: Boolean,
    message: String?,
    last: Long,
    offline: Boolean,
    /** Name of the phone whose Internet is used, null when it is the head unit's own. */
    phone: String?,
): String {
    val state = checkState(context, busy, message, last, offline)
    return if (phone == null || offline) state else state + " · " + context.getString(R.string.via_phone, phone)
}

private fun checkState(
    context: Context,
    busy: Boolean,
    message: String?,
    last: Long,
    offline: Boolean,
): String =
    when {
        busy -> context.getString(R.string.checking)
        offline && last == 0L -> context.getString(R.string.offline_never)
        offline -> context.getString(R.string.offline_cached, org.librehu.ota.ui.components.dateTime(last))
        message != null && message.startsWith("rate:") ->
            context.getString(R.string.rate_limited, time((message.removePrefix("rate:").toLongOrNull() ?: 0) * 1000))
        message != null -> context.getString(R.string.check_failed, message)
        last == 0L -> context.getString(R.string.never_checked)
        else -> context.getString(R.string.last_check, org.librehu.ota.ui.components.dateTime(last))
    }
