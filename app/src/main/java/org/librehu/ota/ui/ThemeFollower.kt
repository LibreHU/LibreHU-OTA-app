package org.librehu.ota.ui

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.res.Configuration
import android.database.ContentObserver
import android.database.Cursor
import android.net.Uri
import android.os.Handler
import android.os.Looper
import androidx.core.content.ContextCompat

/**
 * Light / dark and accent of LibreHU Launcher (provider `org.librehu.launcher.theme` + THEME_CHANGED broadcast) into
 * [CarThemeState], and the key click chosen there ([KeyClick]); Android's night mode without the launcher. The
 * launcher's own styles are not followed: one look for every LibreHU app, in the colour the user chose.
 */
class ThemeFollower(
    private val context: Context,
) {
    private val main = Handler(Looper.getMainLooper())

    private val receiver =
        object : BroadcastReceiver() {
            override fun onReceive(
                c: Context,
                intent: Intent,
            ) {
                if (intent.action != ACTION_THEME_CHANGED || !intent.hasExtra("dark")) return refresh() // system night mode
                KeyClick.follow(intent.getStringExtra("click"), intent.getStringExtra("style"))
                CarThemeState.dark = intent.getBooleanExtra("dark", true)
                CarThemeState.accent = intent.getIntExtra("accent", 0)
            }
        }

    private val observer =
        object : ContentObserver(main) {
            override fun onChange(selfChange: Boolean) = refresh()
        }

    fun start() {
        val filter =
            IntentFilter().apply {
                addAction(ACTION_THEME_CHANGED)
                addAction(Intent.ACTION_CONFIGURATION_CHANGED) // system night mode
            }
        ContextCompat.registerReceiver(context, receiver, filter, ContextCompat.RECEIVER_EXPORTED)
        runCatching { context.contentResolver.registerContentObserver(URI, false, observer) }
        refresh()
    }

    fun stop() {
        runCatching { context.unregisterReceiver(receiver) }
        runCatching { context.contentResolver.unregisterContentObserver(observer) }
    }

    /** Reads the launcher's theme again, or the system's night mode when the launcher is missing. */
    fun refresh() {
        val (dark, accent) = read(context) ?: (nightMode(context) to 0)
        CarThemeState.dark = dark
        CarThemeState.accent = accent
    }

    companion object {
        const val ACTION_THEME_CHANGED = "org.librehu.action.THEME_CHANGED"
        val URI: Uri = Uri.parse("content://org.librehu.launcher.theme/theme")

        private fun nightMode(context: Context): Boolean = context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK != Configuration.UI_MODE_NIGHT_NO

        /** (dark, accent ARGB or 0) from the launcher, null without it. */
        private fun read(context: Context): Pair<Boolean, Int>? =
            runCatching {
                context.contentResolver.query(URI, null, null, null, null)?.use { c ->
                    if (!c.moveToFirst()) return@use null
                    KeyClick.follow(c.text("click"), c.text("style"))
                    (c.getInt(c.getColumnIndexOrThrow("dark")) != 0) to c.getInt(c.getColumnIndexOrThrow("accent"))
                }
            }.getOrNull()

        /** Column [name], null when the launcher (an older one) does not publish it. */
        private fun Cursor.text(name: String): String? = getColumnIndex(name).takeIf { it >= 0 }?.let { getString(it) }
    }
}
