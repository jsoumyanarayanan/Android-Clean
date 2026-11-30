package app.androidclean.adb

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.net.wifi.WifiManager
import android.os.Handler
import android.os.Looper
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** A wireless-debugging endpoint advertised on the local network. */
data class AdbService(
    val name: String,
    val kind: Kind,
    val host: String,
    val port: Int,
) {
    enum class Kind { PAIRING, CONNECT, LEGACY }

    /** adbd advertises names like "adb-R58N12ABCDE-x1Yz2"; the middle part is the serial. */
    val deviceId: String
        get() = name.removePrefix("adb-").substringBeforeLast('-').ifBlank { name }
}

/**
 * Watches the network for `_adb-tls-pairing._tcp`, `_adb-tls-connect._tcp` and `_adb._tcp`
 * so the user never has to type a port number when the device advertises one.
 */
class MdnsScanner(context: Context) {

    private val app = context.applicationContext
    private val nsd = app.getSystemService(Context.NSD_SERVICE) as NsdManager
    private val main = Handler(Looper.getMainLooper())
    private val _services = MutableStateFlow<List<AdbService>>(emptyList())
    val services: StateFlow<List<AdbService>> = _services.asStateFlow()

    private val listeners = mutableListOf<NsdManager.DiscoveryListener>()
    private val resolveQueue = ArrayDeque<Pair<NsdServiceInfo, AdbService.Kind>>()
    private var resolving = false
    private var multicastLock: WifiManager.MulticastLock? = null

    private val types = mapOf(
        "_adb-tls-pairing._tcp" to AdbService.Kind.PAIRING,
        "_adb-tls-connect._tcp" to AdbService.Kind.CONNECT,
        "_adb._tcp" to AdbService.Kind.LEGACY,
    )

    fun start() {
        if (listeners.isNotEmpty()) return
        runCatching {
            val wifi = app.getSystemService(Context.WIFI_SERVICE) as WifiManager
            multicastLock = wifi.createMulticastLock("androidclean-mdns").apply {
                setReferenceCounted(false); acquire()
            }
        }
        types.forEach { (type, kind) ->
            val l = object : NsdManager.DiscoveryListener {
                override fun onDiscoveryStarted(serviceType: String) {}
                override fun onDiscoveryStopped(serviceType: String) {}
                override fun onStartDiscoveryFailed(serviceType: String, errorCode: Int) {}
                override fun onStopDiscoveryFailed(serviceType: String, errorCode: Int) {}
                override fun onServiceFound(info: NsdServiceInfo) {
                    main.post { enqueue(info, kind) }
                }
                override fun onServiceLost(info: NsdServiceInfo) {
                    main.post {
                        _services.value = _services.value.filterNot {
                            it.name == info.serviceName && it.kind == kind
                        }
                    }
                }
            }
            runCatching { nsd.discoverServices(type, NsdManager.PROTOCOL_DNS_SD, l) }
                .onSuccess { listeners += l }
        }
    }

    fun stop() {
        listeners.forEach { runCatching { nsd.stopServiceDiscovery(it) } }
        listeners.clear()
        resolveQueue.clear()
        resolving = false
        runCatching { multicastLock?.release() }
        multicastLock = null
    }

    fun clear() { _services.value = emptyList() }

    private fun enqueue(info: NsdServiceInfo, kind: AdbService.Kind) {
        resolveQueue.addLast(info to kind)
        pump()
    }

    // Older Android versions allow one resolve at a time, so resolve serially.
    @Suppress("DEPRECATION")
    private fun pump() {
        if (resolving) return
        val (info, kind) = resolveQueue.removeFirstOrNull() ?: return
        resolving = true
        val done = {
            resolving = false
            pump()
        }
        runCatching {
            nsd.resolveService(info, object : NsdManager.ResolveListener {
                override fun onResolveFailed(si: NsdServiceInfo, errorCode: Int) {
                    main.post { done() }
                }
                override fun onServiceResolved(si: NsdServiceInfo) {
                    val host = si.host?.hostAddress
                    main.post {
                        if (host != null && !host.contains(':')) {
                            val svc = AdbService(si.serviceName, kind, host, si.port)
                            _services.value = _services.value
                                .filterNot { it.name == svc.name && it.kind == kind } + svc
                        }
                        done()
                    }
                }
            })
        }.onFailure { done() }
    }
}
