package dev.venice.relay.net

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.net.wifi.WifiManager
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow

data class Peer(val name: String, val host: String, val port: Int)

class LanDiscovery(private val context: Context) {

    private val nsd = context.getSystemService(Context.NSD_SERVICE) as NsdManager
    private val wifi = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
    private var lock: WifiManager.MulticastLock? = null
    private var registration: NsdManager.RegistrationListener? = null

    fun advertise(name: String, token: String, onReady: (Int) -> Unit, onFail: (String) -> Unit) {
        takeLock()
        val info = NsdServiceInfo().apply {
            serviceName = name
            serviceType = SERVICE_TYPE
            setAttribute(TXT_NAME, name)
            setAttribute(TXT_TOKEN, token)
        }
        val listener = object : NsdManager.RegistrationListener {
            override fun onServiceRegistered(info: NsdServiceInfo) {
                // Service name may be renamed by the daemon; port is what matters.
                onReady(serverPort)
            }
            override fun onRegistrationFailed(info: NsdServiceInfo, err: Int) =
                onFail("register failed: $err")
            override fun onServiceUnregistered(info: NsdServiceInfo) = Unit
            override fun onUnregistrationFailed(info: NsdServiceInfo, err: Int) = Unit
        }
        registration = listener
        nsd.registerService(info, NsdManager.PROTOCOL_DNS_SD, listener)
    }

    var serverPort: Int = 0
        set(value) { field = value }

    fun stopAdvertise() {
        registration?.let { runCatching { nsd.unregisterService(it) } }
        registration = null
        releaseLock()
    }

    fun discover(): Flow<Peer> = callbackFlow {
        takeLock()
        val listener = object : NsdManager.DiscoveryListener {
            override fun onDiscoveryStarted(type: String) = Unit
            override fun onStartDiscoveryFailed(type: String, err: Int) = close()
            override fun onStopDiscoveryFailed(type: String, err: Int) = Unit
            override fun onDiscoveryStopped(type: String) = Unit
            override fun onServiceLost(info: NsdServiceInfo) = Unit

            override fun onServiceFound(info: NsdServiceInfo) {
                if (!info.serviceType.startsWith("_relay")) return
                runCatching {
                    nsd.resolveService(info, object : NsdManager.ResolveListener {
                        override fun onResolveFailed(info: NsdServiceInfo, err: Int) = Unit
                        override fun onServiceResolved(resolved: NsdServiceInfo) {
                            val host = resolved.host?.hostAddress ?: return
                            val name = resolved.attributes?.get(TXT_NAME)?.decodeToString()
                                ?: resolved.serviceName
                            trySend(Peer(name, host, resolved.port))
                        }
                    })
                }
            }
        }
        nsd.discoverServices(SERVICE_TYPE, NsdManager.PROTOCOL_DNS_SD, listener)
        awaitClose { runCatching { nsd.stopServiceDiscovery(listener) } }
    }

    private fun takeLock() {
        if (lock == null) {
            lock = wifi.createMulticastLock("relay-mdns").apply {
                setReferenceCounted(false)
                acquire()
            }
        }
    }

    private fun releaseLock() {
        lock?.let { if (it.isHeld) it.release() }
        lock = null
    }
}
