package org.librehu.ota.ui.settings

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.librehu.ota.R
import org.librehu.ota.data.AppRepository
import org.librehu.ota.data.OtaSettingsStore
import org.librehu.ota.ui.components.Body
import org.librehu.ota.ui.components.Choices
import org.librehu.ota.ui.components.Hint

/**
 * Stable or beta channel for every app at once (quick setup and settings). Each app's page still changes its own
 * channel: then this choice shows none selected (some apps picked one by one) or says how many stayed on stable.
 * [showTitle] false when the card around it has the title.
 */
@Composable
fun ChannelForAll(
    repo: AppRepository,
    showTitle: Boolean = true,
) {
    val context = LocalContext.current
    val s by OtaSettingsStore.get(context).collectAsStateWithLifecycle()
    val edition by repo.editionFlow.collectAsStateWithLifecycle()
    val apps by repo.apps.collectAsStateWithLifecycle()
    // Only the apps that have a beta channel for this edition count.
    val withBeta = apps.filter { it.app.betaFor(edition).isNotEmpty() }
    val byHand =
        if (s.betaAll) {
            withBeta.count { it.app.packageName in s.notBeta }
        } else {
            withBeta.count { it.app.packageName in s.beta }
        }
    // Some apps on beta, picked one by one: neither choice is true for all of them.
    val selected: Boolean? =
        when {
            s.betaAll -> true
            byHand == 0 -> false
            else -> null
        }
    // In the quick setup the card already says it.
    if (showTitle) Body(stringResource(R.string.channel_all))
    Choices(
        listOf<Pair<Boolean?, String>>(
            false to stringResource(R.string.store_channel_stable),
            true to stringResource(R.string.store_channel_beta),
        ),
        selected,
    ) { on -> if (on != null && on != selected) repo.setBetaAll(on) }
    Hint(stringResource(R.string.channel_all_hint))
    if (byHand > 0) Hint(stringResource(if (s.betaAll) R.string.channel_all_except else R.string.channel_all_some, byHand))
}
