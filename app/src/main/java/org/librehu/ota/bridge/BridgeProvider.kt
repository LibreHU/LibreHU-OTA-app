package org.librehu.ota.bridge

import android.content.Context
import android.os.SystemClock
import org.librehu.ota.CheckJob
import org.librehu.ota.R
import org.librehu.ota.data.AppRepository
import org.librehu.ota.data.AppState
import org.librehu.ota.data.Edition
import org.librehu.ota.data.InstallMethod
import org.librehu.ota.data.OtaSettings
import org.librehu.ota.data.OtaSettingsStore
import org.librehu.ota.data.PhoneInternet
import org.librehu.ota.data.SystemScope
import org.librehu.ota.data.SystemWay
import org.librehu.ota.data.Task
import org.librehu.ota.ui.components.taskText
import org.librehu.ota.ui.components.working
import org.librehu.ota.ui.status

/**
 * LibreHU Apps for LibreHU's phone app (through LibreHU-service's bridge, [BridgeKitProvider]): the apps (installed
 * version, the one available, check / install / update from the phone) and every setting (edition, checks,
 * installs, /system). Same labels and same store as the app's screens; the GitHub token and the zips index are typed
 * on the head unit.
 */
class BridgeProvider : BridgeKitProvider() {
    override fun pages(context: Context): List<KitPage> = listOf(apps(context), settings(context))

    private fun apps(c: Context): KitPage {
        val repo = AppRepository.get(c)
        val busy = repo.busy.value
        val apps = repo.apps.value
        // While it checks, downloads or installs, the phone reads the page again to show how far it is.
        val moving = busy || apps.any { it.moving } || SystemClock.elapsedRealtime() < soon
        return page(c, "apps", c.getString(R.string.app_name), "download", if (moving) REFRESH_MS else 0) {
            // The state of the last check: a line of its own, its bar while a check runs.
            info("state", status(c, busy, repo.message.value, repo.lastCheck, repo.offline.value, PhoneInternet.phone.value), "", if (busy) -1f else null)
            button("check", s(R.string.check)) {
                soon = SystemClock.elapsedRealtime() + STARTS_MS
                repo.check()
            }
            if (repo.updates().any { !it.working }) button("update_all", s(R.string.update_all), confirm = true) { repo.updateAll() }
            for (a in apps) {
                val now = a.installedName ?: s(R.string.not_installed_short)
                val next = a.release?.let { " → ${it.versionName}" }.orEmpty()
                val t = a.task
                info(
                    "v_${a.app.id}",
                    a.app.name,
                    when {
                        a.working -> taskText(c, t)
                        t is Task.Failed -> c.getString(R.string.install_failed, t.message)
                        t == Task.RebootNeeded -> s(R.string.reboot_needed)
                        a.updateAvailable || a.canInstall -> "$now$next"
                        else -> now
                    },
                    when (t) {
                        is Task.Downloading -> t.progress
                        is Task.Paused -> t.progress
                        Task.Queued -> 0f
                        Task.Installing -> -1f
                        else -> null
                    },
                )
                when {
                    a.working -> {}
                    a.updateAvailable -> button("u_${a.app.id}", "${s(R.string.update)} · ${a.app.name}") { repo.install(a.app.packageName) }
                    a.canInstall -> button("i_${a.app.id}", "${s(R.string.install)} · ${a.app.name}", confirm = true) { repo.install(a.app.packageName) }
                }
            }
        }
    }

    private val AppState.moving get() = working && task !is Task.Paused

    private fun settings(c: Context): KitPage {
        val st = OtaSettingsStore.value(c)
        val repo = AppRepository.get(c)

        fun set(
            reschedule: Boolean = false,
            f: (OtaSettings) -> OtaSettings,
        ) {
            OtaSettingsStore.update(c, f)
            if (reschedule) CheckJob.schedule(c, force = true)
        }
        return page(c, "settings", c.getString(R.string.set_general), "settings") {
            pick("edition", s(R.string.edition), repo.edition(), s(R.string.edition_hint), label = {
                s(
                    when (it) {
                        Edition.LIBREHU_SERVICE -> R.string.edition_service
                        Edition.IVI -> R.string.edition_ivi
                        Edition.GENERIC -> R.string.edition_generic
                    },
                )
            }) { v -> repo.setEdition(v) }
            section(s(R.string.set_checks))
            switch("auto_check", s(R.string.auto_check), st.autoCheck) { v -> set(true) { it.copy(autoCheck = v) } }
            choice("interval", s(R.string.set_interval), st.intervalH, OtaSettings.INTERVALS.map { h -> h to if (h % 24 == 0) c.getString(R.string.set_days, h / 24) else "$h h" }) { v ->
                set(true) { it.copy(intervalH = v) }
            }
            switch("wifi_only", s(R.string.set_wifi_only), st.wifiOnly) { v -> set(true) { it.copy(wifiOnly = v) } }
            switch("notify", s(R.string.set_notify), st.notify) { v -> set { it.copy(notify = v) } }
            switch("auto_install", s(R.string.set_auto_install), st.autoInstall, s(R.string.set_auto_install_hint)) { v -> set { it.copy(autoInstall = v) } }
            switch("notify_transfers", s(R.string.set_notify_transfers), st.notifyTransfers, s(R.string.set_notify_transfers_hint)) { v ->
                set { it.copy(notifyTransfers = v) }
            }
            section(s(R.string.set_install))
            pick("method", s(R.string.set_method), st.method, label = {
                s(
                    when (it) {
                        InstallMethod.AUTO -> R.string.set_method_auto
                        InstallMethod.ROOT -> R.string.set_method_root
                        InstallMethod.ANDROID -> R.string.set_method_android
                    },
                )
            }) { v -> set { it.copy(method = v) } }
            switch("compile", s(R.string.set_compile), st.compile, s(R.string.set_compile_hint)) { v -> set { it.copy(compile = v) } }
            slider("parallel", s(R.string.set_parallel), st.parallelDownloads, 1, 4, hint = s(R.string.set_parallel_hint)) { v -> set { it.copy(parallelDownloads = v) } }
            switch("keep_apks", s(R.string.set_keep_apks), st.keepApks) { v -> set { it.copy(keepApks = v) } }
            section(s(R.string.set_system))
            switch("system_auto", s(R.string.set_system_auto), st.systemAuto, s(R.string.set_system_auto_hint)) { v -> set { it.copy(systemAuto = v) } }
            if (st.systemAuto) {
                pick("system_scope", s(R.string.set_system_scope), st.systemScope, label = {
                    s(if (it == SystemScope.ALL) R.string.set_system_scope_all else R.string.set_system_scope_system)
                }) { v -> set { it.copy(systemScope = v) } }
                pick("system_way", s(R.string.set_system_way), st.systemWay, s(R.string.set_system_way_hint), label = {
                    s(
                        when (it) {
                            SystemWay.AUTO -> R.string.set_system_way_auto
                            SystemWay.MODULE -> R.string.set_system_way_module
                            SystemWay.DIRECT -> R.string.set_system_way_direct
                            SystemWay.RECOVERY -> R.string.set_system_way_recovery
                        },
                    )
                }) { v -> set { it.copy(systemWay = v) } }
            }
            switch("system_data", s(R.string.set_system_data), st.systemAlsoData, s(R.string.set_system_data_hint)) { v -> set { it.copy(systemAlsoData = v) } }
        }
    }

    private companion object {
        const val REFRESH_MS = 1_500

        /** Time a check takes to begin (is there a network, the phone's?): the page is read again until then too. */
        const val STARTS_MS = 5_000L

        @Volatile
        var soon = 0L
    }
}
