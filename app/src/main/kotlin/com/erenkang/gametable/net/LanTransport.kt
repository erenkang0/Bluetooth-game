package com.erenkang.gametable.net

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.net.wifi.WifiManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.atomic.AtomicInteger

/**
 * Wi-Fi / LAN transport: a plain TCP server plus Network Service Discovery so
 * phones on the same network find each other automatically. Manual IP entry is
 * also supported via [endpointFor].
 */
class LanTransport(context: Context) : GameTransport {

    override val kind = TransportKind.LAN

    private val appContext = context.applicationContext
    private val nsdManager = appContext.getSystemService(Context.NSD_SERVICE) as? NsdManager
    private val wifiManager =
        appContext.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager

    private val _discovered = MutableStateFlow<List<Endpoint>>(emptyList())
    private val counter = AtomicInteger(0)

    private var serverSocket: ServerSocket? = null
    private var acceptJob: Job? = null
    private var registrationListener: NsdManager.RegistrationListener? = null
    private var discoveryListener: NsdManager.DiscoveryListener? = null
    private var multicastLock: WifiManager.MulticastLock? = null
    private var hostPort: Int = DEFAULT_PORT

    override fun isAvailable(): Boolean = true

    override fun startHost(
        scope: CoroutineScope,
        onConnection: (RawConnection) -> Unit,
        onError: (String) -> Unit,
    ) {
        acceptJob = scope.launch(Dispatchers.IO) {
            val server = try {
                ServerSocket().apply {
                    reuseAddress = true
                    bind(InetSocketAddress(DEFAULT_PORT))
                }
            } catch (_: IOException) {
                // Port busy: fall back to an ephemeral one (NSD still finds it).
                try {
                    ServerSocket(0)
                } catch (e: IOException) {
                    fail(onError, "Ağ sunucusu açılamadı: ${e.message}"); return@launch
                }
            }
            serverSocket = server
            hostPort = server.localPort
            withContext(Dispatchers.Main.immediate) { registerService(hostPort, onError) }
            try {
                while (isActive) {
                    val socket = server.accept()
                    socket.tcpNoDelay = true
                    deliver(socket, onConnection)
                }
            } catch (_: IOException) {
                // server closed
            } finally {
                try {
                    server.close()
                } catch (_: IOException) {
                }
            }
        }
    }

    override fun discovered(): StateFlow<List<Endpoint>> = _discovered.asStateFlow()

    override fun startDiscovery(scope: CoroutineScope, onError: (String) -> Unit) {
        val manager = nsdManager ?: run { onError("Bu cihazda ağ keşfi yok"); return }
        _discovered.value = emptyList()
        acquireMulticastLock()

        val listener = object : NsdManager.DiscoveryListener {
            override fun onDiscoveryStarted(serviceType: String) {}
            override fun onDiscoveryStopped(serviceType: String) {}
            override fun onStartDiscoveryFailed(serviceType: String, errorCode: Int) {
                onError("Ağ keşfi başlatılamadı ($errorCode)")
            }

            override fun onStopDiscoveryFailed(serviceType: String, errorCode: Int) {}

            override fun onServiceFound(serviceInfo: NsdServiceInfo) {
                if (serviceInfo.serviceType.trimEnd('.') == SERVICE_TYPE.trimEnd('.')) {
                    resolve(manager, serviceInfo)
                }
            }

            override fun onServiceLost(serviceInfo: NsdServiceInfo) {
                _discovered.value = _discovered.value.filterNot { it.name == serviceInfo.serviceName }
            }
        }
        discoveryListener = listener
        try {
            manager.discoverServices(SERVICE_TYPE, NsdManager.PROTOCOL_DNS_SD, listener)
        } catch (e: IllegalArgumentException) {
            onError("Ağ keşfi başlatılamadı")
        }
    }

    override fun stopDiscovery() {
        val manager = nsdManager
        discoveryListener?.let {
            try {
                manager?.stopServiceDiscovery(it)
            } catch (_: IllegalArgumentException) {
            }
        }
        discoveryListener = null
        releaseMulticastLock()
    }

    override fun connect(
        endpoint: Endpoint,
        scope: CoroutineScope,
        onConnection: (RawConnection) -> Unit,
        onError: (String) -> Unit,
    ) {
        scope.launch(Dispatchers.IO) {
            val hostPort = endpoint.id.substringAfterLast(':', "").toIntOrNull()
            val host = endpoint.id.substringBeforeLast(':', endpoint.id)
            if (hostPort == null || host.isBlank()) {
                fail(onError, "Geçersiz adres: ${endpoint.id}"); return@launch
            }
            val socket = Socket()
            try {
                socket.connect(InetSocketAddress(host, hostPort), CONNECT_TIMEOUT_MS)
                socket.tcpNoDelay = true
            } catch (e: IOException) {
                try {
                    socket.close()
                } catch (_: IOException) {
                }
                fail(onError, "Sunucuya bağlanılamadı ($host:$hostPort)"); return@launch
            }
            deliver(socket, onConnection)
        }
    }

    override fun shutdown() {
        stopDiscovery()
        unregisterService()
        acceptJob?.cancel()
        try {
            serverSocket?.close()
        } catch (_: IOException) {
        }
        serverSocket = null
        _discovered.value = emptyList()
    }

    /** The address other phones on this Wi-Fi can type to join manually. */
    fun hostAddressHint(): String? {
        val ip = localIpv4() ?: return null
        return "$ip:$hostPort"
    }

    // ----------------------------------------------------------------- helpers

    private fun registerService(port: Int, onError: (String) -> Unit) {
        val manager = nsdManager ?: return
        val info = NsdServiceInfo().apply {
            serviceName = "$SERVICE_PREFIX-${(1000..9999).random()}"
            serviceType = SERVICE_TYPE
            setPort(port)
        }
        val listener = object : NsdManager.RegistrationListener {
            override fun onRegistrationFailed(serviceInfo: NsdServiceInfo, errorCode: Int) {
                onError("Ağ servisi yayınlanamadı ($errorCode)")
            }

            override fun onUnregistrationFailed(serviceInfo: NsdServiceInfo, errorCode: Int) {}
            override fun onServiceRegistered(serviceInfo: NsdServiceInfo) {}
            override fun onServiceUnregistered(serviceInfo: NsdServiceInfo) {}
        }
        registrationListener = listener
        try {
            manager.registerService(info, NsdManager.PROTOCOL_DNS_SD, listener)
        } catch (_: IllegalArgumentException) {
            onError("Ağ servisi yayınlanamadı")
        }
    }

    private fun unregisterService() {
        val manager = nsdManager
        registrationListener?.let {
            try {
                manager?.unregisterService(it)
            } catch (_: IllegalArgumentException) {
            }
        }
        registrationListener = null
    }

    @Suppress("DEPRECATION")
    private fun resolve(manager: NsdManager, serviceInfo: NsdServiceInfo) {
        val resolveListener = object : NsdManager.ResolveListener {
            override fun onResolveFailed(serviceInfo: NsdServiceInfo, errorCode: Int) {}
            override fun onServiceResolved(resolved: NsdServiceInfo) {
                val host = resolved.host?.hostAddress ?: return
                val endpoint = Endpoint(
                    id = "$host:${resolved.port}",
                    name = resolved.serviceName ?: "UNO Masası",
                    kind = TransportKind.LAN,
                    detail = "$host:${resolved.port}",
                )
                addEndpoint(endpoint)
            }
        }
        try {
            manager.resolveService(serviceInfo, resolveListener)
        } catch (_: IllegalArgumentException) {
            // A resolve is already in flight; the service will reappear.
        }
    }

    private suspend fun deliver(socket: Socket, onConnection: (RawConnection) -> Unit) {
        val raw = RawConnection(
            id = "lan-${counter.incrementAndGet()}",
            closeable = socket,
            input = socket.getInputStream(),
            output = socket.getOutputStream(),
        )
        withContext(Dispatchers.Main.immediate) { onConnection(raw) }
    }

    private suspend fun fail(onError: (String) -> Unit, message: String) {
        withContext(Dispatchers.Main.immediate) { onError(message) }
    }

    private fun addEndpoint(endpoint: Endpoint) {
        _discovered.value = (_discovered.value.filterNot { it.id == endpoint.id } + endpoint)
            .sortedBy { it.name.lowercase() }
    }

    private fun acquireMulticastLock() {
        if (multicastLock != null) return
        multicastLock = wifiManager?.createMulticastLock("unomasasi-nsd")?.apply {
            setReferenceCounted(true)
            runCatching { acquire() }
        }
    }

    private fun releaseMulticastLock() {
        multicastLock?.let {
            if (it.isHeld) runCatching { it.release() }
        }
        multicastLock = null
    }

    private fun localIpv4(): String? {
        return try {
            NetworkInterface.getNetworkInterfaces().asSequence()
                .filter { it.isUp && !it.isLoopback }
                .flatMap { it.inetAddresses.asSequence() }
                .filterIsInstance<InetAddress>()
                .firstOrNull { !it.isLoopbackAddress && it.address.size == 4 }
                ?.hostAddress
        } catch (_: Exception) {
            null
        }
    }

    companion object {
        const val DEFAULT_PORT = 8899
        const val SERVICE_TYPE = "_unomasasi._tcp"
        const val SERVICE_PREFIX = "UNO"
        const val CONNECT_TIMEOUT_MS = 8000

        /** Builds an endpoint from a manually typed "host" or "host:port". */
        fun endpointFor(text: String): Endpoint? {
            val trimmed = text.trim()
            if (trimmed.isEmpty()) return null
            val host = trimmed.substringBeforeLast(':', trimmed)
            val port = trimmed.substringAfterLast(':', DEFAULT_PORT.toString()).toIntOrNull()
                ?: DEFAULT_PORT
            if (host.isBlank()) return null
            return Endpoint(
                id = "$host:$port",
                name = "$host:$port",
                kind = TransportKind.LAN,
                detail = "Elle girildi",
            )
        }
    }
}
