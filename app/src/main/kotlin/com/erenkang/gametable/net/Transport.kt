package com.erenkang.gametable.net

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.StateFlow
import java.io.Closeable
import java.io.InputStream
import java.io.OutputStream

enum class TransportKind { BLUETOOTH, LAN }

/** A joinable host the local device has discovered. */
data class Endpoint(
    val id: String,
    val name: String,
    val kind: TransportKind,
    val detail: String? = null,
)

/**
 * A freshly connected byte stream, before it is wrapped into a game link. Both
 * transports produce these; the [ConnectionManager] turns them into
 * [com.erenkang.gametable.core.net.NetLink]s wired to the right session.
 */
class RawConnection(
    val id: String,
    val closeable: Closeable,
    val input: InputStream,
    val output: OutputStream,
)

/**
 * A pluggable link layer (Bluetooth RFCOMM or Wi-Fi/LAN TCP). Host and client
 * both surface completed connections as [RawConnection]s; the game sessions are
 * transport-agnostic on top of them.
 */
interface GameTransport {
    val kind: TransportKind

    /** True when the phone can actually use this transport right now. */
    fun isAvailable(): Boolean

    /** Host: begin accepting connections; each becomes a [RawConnection]. */
    fun startHost(
        scope: CoroutineScope,
        onConnection: (RawConnection) -> Unit,
        onError: (String) -> Unit,
    )

    /** Live list of joinable hosts while discovery is running. */
    fun discovered(): StateFlow<List<Endpoint>>

    fun startDiscovery(scope: CoroutineScope, onError: (String) -> Unit)

    fun stopDiscovery()

    /** Client: connect to [endpoint]; the connection is delivered via [onConnection]. */
    fun connect(
        endpoint: Endpoint,
        scope: CoroutineScope,
        onConnection: (RawConnection) -> Unit,
        onError: (String) -> Unit,
    )

    /** Release sockets/registrations. Safe to call repeatedly. */
    fun shutdown()
}
