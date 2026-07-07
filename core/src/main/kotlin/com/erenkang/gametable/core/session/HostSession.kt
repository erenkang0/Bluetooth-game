package com.erenkang.gametable.core.session

import com.erenkang.gametable.core.net.LobbyPlayer
import com.erenkang.gametable.core.net.NetCodec
import com.erenkang.gametable.core.net.NetLink
import com.erenkang.gametable.core.net.NetMessage
import com.erenkang.gametable.core.uno.CardColor
import com.erenkang.gametable.core.uno.MoveResult
import com.erenkang.gametable.core.uno.UnoAction
import com.erenkang.gametable.core.uno.UnoEngine
import com.erenkang.gametable.core.uno.UnoEvent
import com.erenkang.gametable.core.uno.UnoPhase
import com.erenkang.gametable.core.uno.UnoRules
import com.erenkang.gametable.core.uno.UnoView
import kotlin.random.Random

/**
 * The authoritative table host: owns the lobby, the engine, and all links to
 * remote players. Transport-agnostic — Bluetooth and LAN links look the same.
 * All entry points must be invoked from a single thread.
 */
class HostSession(
    hostName: String,
    private val listener: Listener,
    private val maxPlayers: Int = UnoRules.MAX_PLAYERS,
) {
    interface Listener {
        fun onLobbyChanged(players: List<LobbyPlayer>)
        fun onLocalView(view: UnoView, events: List<UnoEvent>)
        fun onLocalRejected(reason: String)
        fun onBackToLobby()
    }

    val hostId = "p0"

    private class Peer(val link: NetLink) {
        var playerId: String? = null
        var name: String? = null
    }

    private val peers = LinkedHashMap<String, Peer>()
    private val seatOrder = mutableListOf(hostId)
    private val names = mutableMapOf(hostId to hostName.ifBlank { "Oyuncu" })
    private var engine: UnoEngine? = null
    private var nextSeat = 1

    val isGameRunning: Boolean get() = engine != null && engine?.phase != UnoPhase.GAME_OVER
    val playerCount: Int get() = seatOrder.size

    fun lobbyPlayers(): List<LobbyPlayer> = seatOrder.map { pid ->
        LobbyPlayer(
            id = pid,
            name = names.getValue(pid),
            isHost = pid == hostId,
            connected = engine?.isConnected(pid) ?: true,
        )
    }

    // ------------------------------------------------------------- transport

    fun linkOpened(link: NetLink) {
        peers[link.id] = Peer(link)
    }

    fun lineReceived(linkId: String, line: String) {
        val peer = peers[linkId] ?: return
        when (val msg = NetCodec.decode(line)) {
            is NetMessage.Hello -> onHello(peer, msg)
            is NetMessage.Action -> {
                val pid = peer.playerId ?: return
                applyAction(pid, msg.action, peer)
            }
            else -> {}
        }
    }

    fun linkClosed(linkId: String) {
        val peer = peers.remove(linkId) ?: return
        val pid = peer.playerId ?: return
        val e = engine
        if (e == null) {
            seatOrder.remove(pid)
            names.remove(pid)
            broadcastLobby()
        } else {
            e.setConnected(pid, false)
            broadcastViews(e.drainEvents())
            autoplayDisconnected()
        }
    }

    private fun onHello(peer: Peer, hello: NetMessage.Hello) {
        if (peer.playerId != null) return
        if (hello.protocol != NetMessage.PROTOCOL_VERSION) {
            kick(peer, "Uygulama sürümleri uyumsuz")
            return
        }
        if (engine != null) {
            kick(peer, "Oyun çoktan başladı")
            return
        }
        if (seatOrder.size >= maxPlayers) {
            kick(peer, "Masa dolu")
            return
        }
        val pid = "p${nextSeat++}"
        peer.playerId = pid
        val name = hello.name.trim().take(20).ifBlank { "Oyuncu $pid" }
        peer.name = name
        seatOrder += pid
        names[pid] = name
        send(peer, NetMessage.Welcome(pid))
        broadcastLobby()
    }

    private fun kick(peer: Peer, reason: String) {
        send(peer, NetMessage.Kicked(reason))
        peers.remove(peer.link.id)
        peer.link.close()
    }

    // ------------------------------------------------------------- game flow

    /** Returns null on success, otherwise a user-facing error message. */
    fun startGame(seed: Long = Random.nextLong()): String? {
        if (isGameRunning) return "Oyun zaten devam ediyor"
        if (seatOrder.size < UnoRules.MIN_PLAYERS) return "En az ${UnoRules.MIN_PLAYERS} oyuncu gerekli"
        val players = seatOrder.map { pid ->
            UnoEngine.UnoPlayer(id = pid, name = names.getValue(pid), isHost = pid == hostId)
        }
        val e = UnoEngine(players, seed)
        engine = e
        broadcastViews(e.drainEvents())
        autoplayDisconnected()
        return null
    }

    fun nextRound() {
        val e = engine ?: return
        if (e.startNextRound()) {
            broadcastViews(e.drainEvents())
            autoplayDisconnected()
        }
    }

    fun backToLobby() {
        engine = null
        // Seats whose links died during the game are released now.
        val alive = buildSet {
            add(hostId)
            peers.values.forEach { it.playerId?.let(::add) }
        }
        seatOrder.retainAll { it in alive }
        names.keys.retainAll(alive)
        broadcast(NetMessage.BackToLobby)
        listener.onBackToLobby()
        broadcastLobby()
    }

    fun localAction(action: UnoAction) {
        applyAction(hostId, action, replyTo = null)
    }

    fun shutdown() {
        peers.values.toList().forEach { it.link.close() }
        peers.clear()
    }

    // -------------------------------------------------------------- internal

    private fun applyAction(pid: String, action: UnoAction, replyTo: Peer?) {
        val e = engine ?: return
        when (val result = e.handle(pid, action)) {
            is MoveResult.Applied -> {
                broadcastViews(result.events)
                autoplayDisconnected()
            }
            is MoveResult.Rejected -> {
                if (replyTo == null) listener.onLocalRejected(result.reason)
                else send(replyTo, NetMessage.Rejected(result.reason))
            }
        }
    }

    /**
     * Keeps the game moving when the player on turn has dropped: draw & pass,
     * accept penalties, pick a color. Stops as soon as a connected player is up.
     */
    private fun autoplayDisconnected() {
        val e = engine ?: return
        var guard = 0
        while (guard++ < 64) {
            val current = e.currentPlayerId ?: return
            if (e.isConnected(current)) return
            val auto: UnoAction = when (e.phase) {
                UnoPhase.CHOOSE_START_COLOR -> UnoAction.ChooseColor(CardColor.entries.random())
                UnoPhase.PLAY -> UnoAction.Draw
                UnoPhase.DRAW_DECISION -> UnoAction.Pass
                UnoPhase.WD4_CHALLENGE -> UnoAction.RespondWildFour(challenge = false)
                else -> return
            }
            when (val result = e.handle(current, auto)) {
                is MoveResult.Applied -> broadcastViews(result.events)
                is MoveResult.Rejected -> return
            }
        }
    }

    private fun broadcastLobby() {
        val lobby = lobbyPlayers()
        listener.onLobbyChanged(lobby)
        broadcast(NetMessage.Lobby(lobby))
    }

    private fun broadcastViews(events: List<UnoEvent>) {
        val e = engine ?: return
        for (pid in seatOrder) {
            val view = e.viewFor(pid)
            if (pid == hostId) {
                listener.onLocalView(view, events)
            } else {
                peerFor(pid)?.let { send(it, NetMessage.View(view, events)) }
            }
        }
    }

    private fun peerFor(pid: String): Peer? = peers.values.firstOrNull { it.playerId == pid }

    private fun broadcast(message: NetMessage) {
        val line = NetCodec.encode(message)
        peers.values.forEach { peer ->
            if (peer.playerId != null) peer.link.sendLine(line)
        }
    }

    private fun send(peer: Peer, message: NetMessage) {
        peer.link.sendLine(NetCodec.encode(message))
    }
}
