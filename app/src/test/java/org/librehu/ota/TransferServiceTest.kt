package org.librehu.ota

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.librehu.ota.data.AppState
import org.librehu.ota.data.CatalogApp
import org.librehu.ota.data.Task
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/**
 * Crash seen on an Android 9 tablet (20/12/2026): a transfer started and ended before [TransferService] reached
 * startForeground(); stopping the service then made Android kill the app ("Context.startForegroundService() did not
 * then call Service.startForeground()"). The list must never stop a service that is not in the foreground yet.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28])
class TransferServiceTest {
    private val app = ApplicationProvider.getApplicationContext<Application>()
    private val catalogApp = CatalogApp(id = "t", name = "Test", repo = "LibreHU/test", packageName = "org.librehu.test")

    @After
    fun reset() {
        TransferService.started = false
        TransferService.foreground = false
    }

    @Test
    fun transferEndingBeforeForegroundDoesNotStopTheService() {
        Transfers.update(app, listOf(AppState(catalogApp, task = Task.Queued)))
        assertEquals(TransferService::class.java.name, shadowOf(app).nextStartedService?.component?.className)
        // Ends before the service ran onStartCommand (main thread busy at start).
        Transfers.update(app, listOf(AppState(catalogApp, task = Task.Idle)))
        assertNull("stopService before startForeground kills the app on Android 8 / 9", shadowOf(app).nextStoppedService)
    }

    @Test
    fun transferEndingAfterForegroundStopsTheService() {
        Transfers.update(app, listOf(AppState(catalogApp, task = Task.Queued)))
        TransferService.foreground = true
        Transfers.update(app, listOf(AppState(catalogApp, task = Task.Idle)))
        assertEquals(TransferService::class.java.name, shadowOf(app).nextStoppedService?.component?.className)
    }
}
