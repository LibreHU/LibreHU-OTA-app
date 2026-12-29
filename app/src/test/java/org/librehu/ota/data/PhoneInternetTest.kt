package org.librehu.ota.data

import android.app.Application
import android.content.ContentProvider
import android.content.ContentValues
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.Bundle
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.librehu.ota.install.BadDownload
import org.librehu.ota.install.DownloadPaused
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowNetworkCapabilities
import java.io.IOException
import java.net.InetSocketAddress

/** When the head unit goes through the phone, and what it does when the phone leaves in the middle of a download. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28])
class PhoneInternetTest {
    private val app = ApplicationProvider.getApplicationContext<Application>()

    /** LibreHU-service's provider. */
    class Service : ContentProvider() {
        var phone: String? = null
        var asked = 0

        override fun onCreate() = true

        override fun call(
            method: String,
            arg: String?,
            extras: Bundle?,
        ): Bundle {
            asked++
            assertEquals("relay", method)
            val name = phone ?: return Bundle.EMPTY
            return Bundle().apply {
                putInt("relay_port", 40_123)
                putString("relay_key", "k")
                putString("relay_phone", name)
            }
        }

        override fun query(
            uri: Uri,
            projection: Array<String>?,
            selection: String?,
            selectionArgs: Array<String>?,
            sortOrder: String?,
        ) = null

        override fun getType(uri: Uri) = null

        override fun insert(
            uri: Uri,
            values: ContentValues?,
        ) = null

        override fun delete(
            uri: Uri,
            selection: String?,
            selectionArgs: Array<String>?,
        ) = 0

        override fun update(
            uri: Uri,
            values: ContentValues?,
            selection: String?,
            selectionArgs: Array<String>?,
        ) = 0
    }

    private lateinit var service: Service

    @Before
    fun start() {
        // The object outlives a test, its context does not.
        PhoneInternet::class.java
            .getDeclaredField("app")
            .apply { isAccessible = true }
            .set(null, null)
        PhoneInternet.init(app)
        network(internet = false)
        service = Robolectric.buildContentProvider(Service::class.java).create("org.librehu.service.bridgepair").get()
        PhoneInternet.access()
    }

    private fun network(internet: Boolean) {
        val cm = app.getSystemService(ConnectivityManager::class.java)
        val c = ShadowNetworkCapabilities.newInstance()
        if (internet) shadowOf(c).addCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
        shadowOf(cm).setNetworkCapabilities(cm.activeNetwork, c)
    }

    @Test
    fun aPhoneIsUsedOnlyWithoutOwnInternet() {
        assertNull("no phone", PhoneInternet.access())
        service.phone = "Demo"
        val a = PhoneInternet.access()!!
        assertEquals("Demo", a.phone)
        assertEquals("Demo", PhoneInternet.phone.value)
        val address = a.proxy.address() as InetSocketAddress
        assertTrue("this head unit only", address.address.isLoopbackAddress)
        assertEquals(40_123, address.port)
        network(internet = true)
        val before = service.asked
        assertNull("the head unit has its own Internet", PhoneInternet.access())
        assertNull(PhoneInternet.phone.value)
        assertEquals("the service is not even asked", before, service.asked)
    }

    @Test
    fun aCutDownloadGoesOnWhenThePhoneIsBack() {
        service.phone = "Demo"
        PhoneInternet.access()
        var n = 0
        val done =
            PhoneInternet.resuming({ false }) {
                when (++n) {
                    1 -> {
                        service.phone = null
                        Thread {
                            Thread.sleep(1_500)
                            service.phone = "Demo"
                        }.start()
                        throw IOException("unexpected end of stream")
                    }
                    else -> "whole"
                }
            }
        assertEquals("whole", done)
        assertEquals("one try more, once the phone is back", 2, n)
    }

    @Test
    fun aWrongFileOrAPauseIsNotTriedAgain() {
        service.phone = "Demo"
        PhoneInternet.access()
        for (e in listOf(BadDownload("SHA-256"), DownloadPaused(1, 2))) {
            var n = 0
            val got =
                runCatching {
                    PhoneInternet.resuming({ false }) {
                        n++
                        throw e
                    }
                }.exceptionOrNull()
            assertEquals(e, got)
            assertEquals(1, n)
        }
    }

    @Test
    fun withoutAPhoneTheErrorComesAtOnce() {
        network(internet = true)
        PhoneInternet.access()
        var n = 0
        val e =
            runCatching {
                PhoneInternet.resuming({ false }) {
                    n++
                    throw IOException("timeout")
                }
            }.exceptionOrNull()
        assertEquals("timeout", e?.message)
        assertEquals(1, n)
        assertEquals("timeout", PhoneInternet.message(e!!))
    }

    @Test
    fun aPhoneWithoutInternetIsSaidClearly() {
        service.phone = "Demo"
        PhoneInternet.access()
        var n = 0
        val e =
            runCatching {
                PhoneInternet.resuming({ false }) {
                    n++
                    throw IOException("Unexpected response code for CONNECT: 502")
                }
            }.exceptionOrNull()!!
        assertEquals("a few tries: mobile data may just wake up", 3, n)
        val text = PhoneInternet.message(e)
        assertTrue(text, "Demo" in text && "CONNECT" !in text)
    }

    @Test
    fun aPauseWhileThePhoneIsAwayAnswersAtOnce() {
        service.phone = "Demo"
        PhoneInternet.access()
        service.phone = null
        var paused = false
        var n = 0
        val e =
            runCatching {
                PhoneInternet.resuming({ paused }) {
                    if (++n == 2) throw DownloadPaused(5, 10)
                    paused = true
                    throw IOException("unexpected end of stream")
                }
            }.exceptionOrNull()
        assertTrue("$e", e is DownloadPaused)
    }
}
