package org.librehu.ota.data

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.librehu.ota.R
import org.librehu.ota.install.BadDownload
import org.librehu.ota.install.DownloadPaused
import java.io.IOException
import java.net.Authenticator
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.PasswordAuthentication
import java.net.Proxy

/**
 * The Internet of the phone connected to LibreHU-service (LibreHU's phone app, over Wi-Fi or Bluetooth), used when the
 * head unit has none: no hotspot to turn on. LibreHU-service gives a proxy on this head unit and its key (only to the
 * LibreHU apps, signature permission); the phone reaches GitHub and LibreHU's site only. The downloads stay HTTPS from
 * here to GitHub, and their SHA-256 and signature are checked as before.
 */
object PhoneInternet {
    /** LibreHU-service's provider; it tells its observers when a phone offers its Internet or leaves. */
    val URI: Uri = Uri.parse("content://org.librehu.service.bridgepair/relay")
    private const val USER = "librehu"
    private const val MAX_RESUMES = 10
    private const val MAX_REFUSED = 2

    /** Time for LibreHU-service to be replaced and start, then for the phone to find it again. */
    private const val BACK_S = 90

    class Access(
        val port: Int,
        val key: String,
        val phone: String,
    ) {
        val proxy = Proxy(Proxy.Type.HTTP, InetSocketAddress(InetAddress.getByAddress("127.0.0.1", byteArrayOf(127, 0, 0, 1)), port))
    }

    private var app: Context? = null

    @Volatile
    private var last: Access? = null

    private val _phone = MutableStateFlow<String?>(null)

    /** Name of the phone the last request went through, null when the head unit used its own Internet. */
    val phone: StateFlow<String?> = _phone

    fun init(context: Context) {
        if (app != null) return
        app = context.applicationContext
        // The proxy's key, asked for by Android's HTTP client when the proxy answers 407.
        Authenticator.setDefault(
            object : Authenticator() {
                override fun getPasswordAuthentication(): PasswordAuthentication? {
                    val a = last ?: return null
                    if (requestorType != RequestorType.PROXY || requestingPort != a.port) return null
                    return PasswordAuthentication(USER, a.key.toCharArray())
                }
            },
        )
    }

    /** The way through the phone, null when the head unit has its own Internet or no phone offers its. Not on the main thread. */
    fun access(): Access? {
        val context = app ?: return null
        val a = if (ownInternet(context)) null else ask(context)
        last = a
        _phone.value = a?.phone
        return a
    }

    /**
     * Runs [download], and again from where it stopped when the link with the phone breaks: LibreHU-service being updated
     * itself, the phone out of reach for a moment. [stop] (a pause was asked) is read while waiting for the phone.
     */
    fun <T> resuming(
        stop: () -> Boolean,
        download: () -> T,
    ): T {
        var tries = 0
        var refused = 0
        while (true) {
            try {
                return download()
            } catch (e: IOException) {
                val cut = last != null && e !is BadDownload && e !is DownloadPaused
                // The phone answers but has no Internet: said soon, and not after minutes of tries.
                if (cut && unreachable(e) && ++refused > MAX_REFUSED) throw e
                if (!cut || ++tries > MAX_RESUMES || !back(stop)) throw e
                Log.i("LibreHU-OTA", "phone's Internet: ${e.message}, resumed")
            }
        }
    }

    /** What to tell the person about [e]: the phone's lack of Internet, else the error itself. */
    fun message(e: Throwable): String {
        val a = last
        val context = app
        if (a != null && context != null && unreachable(e)) return context.getString(R.string.phone_no_internet, a.phone)
        return e.message ?: e.javaClass.simpleName
    }

    /** Android's HTTP client: "Unexpected response code for CONNECT: 502", the answer of the proxy for a server the phone cannot reach. */
    private fun unreachable(e: Throwable) = e.message.orEmpty().endsWith("CONNECT: 502")

    /** Waits for a phone's Internet, or the head unit's own; true as well when [stop] says so: the download then answers it. */
    private fun back(stop: () -> Boolean): Boolean {
        val context = app ?: return false
        repeat(BACK_S) {
            Thread.sleep(1_000)
            if (stop() || ownInternet(context) || ask(context) != null) return true
        }
        return false
    }

    /** Android checked that the head unit's network reaches the Internet (a Wi-Fi without Internet does not count). */
    private fun ownInternet(context: Context): Boolean =
        runCatching {
            val cm = context.getSystemService(ConnectivityManager::class.java)
            cm.getNetworkCapabilities(cm.activeNetwork)?.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) == true
        }.getOrDefault(true)

    private fun ask(context: Context): Access? =
        runCatching {
            // Null from a LibreHU-service that does not know it, or without the service.
            val b = context.contentResolver.call(URI, "relay", null, null) ?: return null
            val port = b.getInt("relay_port")
            if (port in 1..65535) Access(port, b.getString("relay_key").orEmpty(), b.getString("relay_phone").orEmpty()) else null
        }.getOrNull()
}
