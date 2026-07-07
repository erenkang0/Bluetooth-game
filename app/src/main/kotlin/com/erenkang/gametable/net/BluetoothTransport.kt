package com.erenkang.gametable.net

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothServerSocket
import android.bluetooth.BluetoothSocket
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import androidx.core.content.ContextCompat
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
import java.util.UUID
import java.util.concurrent.atomic.AtomicInteger

/**
 * Bluetooth RFCOMM transport. The host advertises a service record under a
 * fixed UUID; clients discover nearby / paired devices and connect to it.
 * Callers must hold BLUETOOTH_CONNECT / BLUETOOTH_SCAN (or legacy equivalents)
 * before invoking; every SDK call here defends against SecurityException too.
 */
@SuppressLint("MissingPermission")
class BluetoothTransport(context: Context) : GameTransport {

    override val kind = TransportKind.BLUETOOTH

    private val appContext = context.applicationContext
    private val adapter: BluetoothAdapter? =
        (appContext.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager)?.adapter

    private val _discovered = MutableStateFlow<List<Endpoint>>(emptyList())
    private val counter = AtomicInteger(0)

    private var serverSocket: BluetoothServerSocket? = null
    private var acceptJob: Job? = null
    private var receiver: BroadcastReceiver? = null

    override fun isAvailable(): Boolean = adapter?.isEnabled == true

    override fun startHost(
        scope: CoroutineScope,
        onConnection: (RawConnection) -> Unit,
        onError: (String) -> Unit,
    ) {
        val a = adapter ?: run { onError("Bu cihazda Bluetooth yok"); return }
        acceptJob = scope.launch(Dispatchers.IO) {
            val server = try {
                a.listenUsingRfcommWithServiceRecord(SERVICE_NAME, SERVICE_UUID)
            } catch (e: IOException) {
                fail(onError, "Bluetooth sunucusu açılamadı: ${e.message}"); return@launch
            } catch (e: SecurityException) {
                fail(onError, "Bluetooth bağlantı izni gerekli"); return@launch
            }
            serverSocket = server
            try {
                while (isActive) {
                    val socket = server.accept()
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
        val a = adapter ?: run { onError("Bu cihazda Bluetooth yok"); return }
        _discovered.value = try {
            a.bondedDevices.orEmpty().map { it.toEndpoint() }
        } catch (_: SecurityException) {
            emptyList()
        }

        val filter = IntentFilter(BluetoothDevice.ACTION_FOUND)
        val rcv = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context, intent: Intent) {
                if (intent.action == BluetoothDevice.ACTION_FOUND) {
                    val device: BluetoothDevice? =
                        intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE)
                    device?.let { addEndpoint(it.toEndpoint()) }
                }
            }
        }
        receiver = rcv
        ContextCompat.registerReceiver(appContext, rcv, filter, ContextCompat.RECEIVER_EXPORTED)
        try {
            if (a.isDiscovering) a.cancelDiscovery()
            a.startDiscovery()
        } catch (_: SecurityException) {
            onError("Cihaz tarama izni gerekli")
        }
    }

    override fun stopDiscovery() {
        try {
            adapter?.cancelDiscovery()
        } catch (_: SecurityException) {
        }
        receiver?.let {
            try {
                appContext.unregisterReceiver(it)
            } catch (_: IllegalArgumentException) {
            }
        }
        receiver = null
    }

    override fun connect(
        endpoint: Endpoint,
        scope: CoroutineScope,
        onConnection: (RawConnection) -> Unit,
        onError: (String) -> Unit,
    ) {
        val a = adapter ?: run { onError("Bu cihazda Bluetooth yok"); return }
        scope.launch(Dispatchers.IO) {
            try {
                a.cancelDiscovery()
            } catch (_: SecurityException) {
            }
            val device = try {
                a.getRemoteDevice(endpoint.id)
            } catch (e: IllegalArgumentException) {
                fail(onError, "Geçersiz cihaz adresi"); return@launch
            }
            val socket = try {
                device.createRfcommSocketToServiceRecord(SERVICE_UUID)
            } catch (e: IOException) {
                fail(onError, "Bağlantı soketi açılamadı"); return@launch
            } catch (e: SecurityException) {
                fail(onError, "Bluetooth bağlantı izni gerekli"); return@launch
            }
            try {
                socket.connect()
            } catch (e: IOException) {
                closeQuietly(socket)
                fail(onError, "Sunucuya bağlanılamadı"); return@launch
            } catch (e: SecurityException) {
                closeQuietly(socket)
                fail(onError, "Bluetooth bağlantı izni gerekli"); return@launch
            }
            deliver(socket, onConnection)
        }
    }

    override fun shutdown() {
        stopDiscovery()
        acceptJob?.cancel()
        try {
            serverSocket?.close()
        } catch (_: IOException) {
        }
        serverSocket = null
        _discovered.value = emptyList()
    }

    // ----------------------------------------------------------------- helpers

    private suspend fun deliver(socket: BluetoothSocket, onConnection: (RawConnection) -> Unit) {
        val raw = RawConnection(
            id = "bt-${counter.incrementAndGet()}",
            closeable = socket,
            input = socket.inputStream,
            output = socket.outputStream,
        )
        withContext(Dispatchers.Main.immediate) { onConnection(raw) }
    }

    private suspend fun fail(onError: (String) -> Unit, message: String) {
        withContext(Dispatchers.Main.immediate) { onError(message) }
    }

    private fun closeQuietly(socket: BluetoothSocket) {
        try {
            socket.close()
        } catch (_: IOException) {
        }
    }

    private fun addEndpoint(endpoint: Endpoint) {
        _discovered.value = (_discovered.value.filterNot { it.id == endpoint.id } + endpoint)
            .sortedBy { it.name.lowercase() }
    }

    private fun BluetoothDevice.toEndpoint(): Endpoint {
        val label = try {
            name ?: address
        } catch (_: SecurityException) {
            address
        }
        return Endpoint(id = address, name = label, kind = TransportKind.BLUETOOTH, detail = address)
    }

    companion object {
        const val SERVICE_NAME = "UnoMasasi"
        val SERVICE_UUID: UUID = UUID.fromString("6f2a9b10-3c4d-4e5f-8a90-1b2c3d4e5f60")
    }
}
