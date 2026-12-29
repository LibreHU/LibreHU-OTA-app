package org.librehu.ota

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import org.librehu.ota.data.AppRepository
import org.librehu.ota.data.PhoneInternet
import org.librehu.ota.ui.OtaApp
import org.librehu.ota.ui.ThemeFollower

/** LibreHU Apps: the LibreHU apps, their versions on GitHub, install and update. */
class MainActivity : ComponentActivity() {
    /** A click on each tap, the sound chosen in LibreHU Launcher (see KeyClick). */
    override fun dispatchTouchEvent(ev: android.view.MotionEvent): Boolean {
        org.librehu.ota.ui.KeyClick.onTouch(this, ev, org.librehu.ota.ui.KeyClick.chosen)
        return super.dispatchTouchEvent(ev)
    }

    private lateinit var theme: ThemeFollower

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        theme = ThemeFollower(this).also { it.start() }
        CheckJob.schedule(this)
        org.librehu.ota.ui.setup.QuickSetupState
            .load(this)
        // Native code for the apps not compiled yet, a minute after (without LibreHU-service only).
        org.librehu.ota.install.CompileJob
            .schedule(this)
        val repo = AppRepository.get(this)
        repo.refreshInstalled()
        // Always a fresh list with network; without, the one kept from the last check, and a check as soon as the
        // network is back.
        repo.checkIfOnline()
        runCatching {
            getSystemService(android.net.ConnectivityManager::class.java)?.registerDefaultNetworkCallback(network)
        }
        // Fails without LibreHU-service: no phone then.
        runCatching { contentResolver.registerContentObserver(PhoneInternet.URI, false, phone) }
        readLaunch(intent)
        setContent { OtaApp(repo, ::open) }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        readLaunch(intent)
    }

    /** Opened on an app's page by another app (LibreHU-service's "Install"). */
    private fun readLaunch(intent: Intent?) {
        intent?.getStringExtra(org.librehu.ota.ui.store.StoreLaunch.EXTRA)?.let { org.librehu.ota.ui.store.StoreLaunch.pkg = it }
    }

    private val network =
        object : android.net.ConnectivityManager.NetworkCallback() {
            override fun onAvailable(n: android.net.Network) {
                val repo = AppRepository.get(this@MainActivity)
                if (repo.offline.value) repo.check()
            }
        }

    private val phone =
        object : android.database.ContentObserver(android.os.Handler(android.os.Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) = AppRepository.get(this@MainActivity).phoneChanged()
        }

    override fun onResume() {
        super.onResume()
        // Back from Android's installer or an uninstall.
        AppRepository.get(this).refreshInstalled()
    }

    override fun onDestroy() {
        runCatching { getSystemService(android.net.ConnectivityManager::class.java)?.unregisterNetworkCallback(network) }
        contentResolver.unregisterContentObserver(phone)
        theme.stop()
        super.onDestroy()
    }

    private fun open(pkg: String) {
        packageManager.getLaunchIntentForPackage(pkg)?.let { startActivity(it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }
}
