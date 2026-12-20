@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package org.librehu.ota.ui.store

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.vectorResource
import org.librehu.ota.R

/**
 * Material Symbols (Outlined, and Filled for the selected navigation destination) used by the store, as vector
 * drawables from github.com/google/material-design-icons (Apache License 2.0): the icon set of Material 3.
 */
object Symbols {
    val Apps: ImageVector
        @Composable get() = ImageVector.vectorResource(R.drawable.ms_apps)

    val AppsFill1: ImageVector
        @Composable get() = ImageVector.vectorResource(R.drawable.ms_apps_fill1)

    val ArrowBack: ImageVector
        @Composable get() = ImageVector.vectorResource(R.drawable.ms_arrow_back)

    val Article: ImageVector
        @Composable get() = ImageVector.vectorResource(R.drawable.ms_article)

    val Check: ImageVector
        @Composable get() = ImageVector.vectorResource(R.drawable.ms_check)

    val Close: ImageVector
        @Composable get() = ImageVector.vectorResource(R.drawable.ms_close)

    val Download: ImageVector
        @Composable get() = ImageVector.vectorResource(R.drawable.ms_download)

    val Folder: ImageVector
        @Composable get() = ImageVector.vectorResource(R.drawable.ms_folder)

    val FolderFill1: ImageVector
        @Composable get() = ImageVector.vectorResource(R.drawable.ms_folder_fill1)

    val History: ImageVector
        @Composable get() = ImageVector.vectorResource(R.drawable.ms_history)

    val Home: ImageVector
        @Composable get() = ImageVector.vectorResource(R.drawable.ms_home)

    val HomeFill1: ImageVector
        @Composable get() = ImageVector.vectorResource(R.drawable.ms_home_fill1)

    val Info: ImageVector
        @Composable get() = ImageVector.vectorResource(R.drawable.ms_info)

    val KeyboardArrowDown: ImageVector
        @Composable get() = ImageVector.vectorResource(R.drawable.ms_keyboard_arrow_down)

    val Memory: ImageVector
        @Composable get() = ImageVector.vectorResource(R.drawable.ms_memory)

    val MemoryFill1: ImageVector
        @Composable get() = ImageVector.vectorResource(R.drawable.ms_memory_fill1)

    val MoreVert: ImageVector
        @Composable get() = ImageVector.vectorResource(R.drawable.ms_more_vert)

    val NotificationsActive: ImageVector
        @Composable get() = ImageVector.vectorResource(R.drawable.ms_notifications_active)

    val NotificationsOff: ImageVector
        @Composable get() = ImageVector.vectorResource(R.drawable.ms_notifications_off)

    val Pause: ImageVector
        @Composable get() = ImageVector.vectorResource(R.drawable.ms_pause)

    val PhonelinkSetup: ImageVector
        @Composable get() = ImageVector.vectorResource(R.drawable.ms_phonelink_setup)

    val PlayArrow: ImageVector
        @Composable get() = ImageVector.vectorResource(R.drawable.ms_play_arrow)

    val PowerSettingsNew: ImageVector
        @Composable get() = ImageVector.vectorResource(R.drawable.ms_power_settings_new)

    val Refresh: ImageVector
        @Composable get() = ImageVector.vectorResource(R.drawable.ms_refresh)

    val RestartAlt: ImageVector
        @Composable get() = ImageVector.vectorResource(R.drawable.ms_restart_alt)

    val Search: ImageVector
        @Composable get() = ImageVector.vectorResource(R.drawable.ms_search)

    val Security: ImageVector
        @Composable get() = ImageVector.vectorResource(R.drawable.ms_security)

    val Settings: ImageVector
        @Composable get() = ImageVector.vectorResource(R.drawable.ms_settings)

    val SettingsFill1: ImageVector
        @Composable get() = ImageVector.vectorResource(R.drawable.ms_settings_fill1)

    val SystemUpdateAlt: ImageVector
        @Composable get() = ImageVector.vectorResource(R.drawable.ms_system_update_alt)

    val Warning: ImageVector
        @Composable get() = ImageVector.vectorResource(R.drawable.ms_warning)

    val OpenInNew: ImageVector
        @Composable get() = ImageVector.vectorResource(R.drawable.ms_open_in_new)

    val KeyboardArrowRight: ImageVector
        @Composable get() = ImageVector.vectorResource(R.drawable.ms_keyboard_arrow_right)
}
