package com.erenkang.gametable.core.session

import com.erenkang.gametable.core.net.LobbyPlayer
import com.erenkang.gametable.core.net.NetCodec
import com.erenkang.gametable.core.net.NetLink
import com.erenkang.gametable.core.net.NetMessage
import com.erenkang.gametable.core.uno.UnoAction
import com.erenkang.gametable.core.uno.UnoEvent
import com.erenkang.gametable.core.uno.UnoView

/**
 * Client side of a table: forwards actions to the host and surfaces whatever
 * the host broadcasts. All entry points must be invoked from a single thread.
 */
class ClientSession(
    private val playerName: String,
    private val listener: Listener,
) {
    interface Listener {
        fun onWelcome(playerId: String)
        fun onLobby(players: List<LobbyPlayer>)
        fun onView(view: UnoView, events: List<UnoEvent>)
        fun onRejected(reason: String)
        fun onKicked(reason: String)
        fun onBackToLobby()
        fun onDisconnected()
    }

    var playerId: String? = null
        private set

    private var link: NetLink? = null

    fun attach(link: NetLink) {
        this.link = link
        link.sendLine(NetCodec.encode(NetMessage.Hello(playerName)))
    }

    fun lineReceived(line: String) {
        when (val msg = NetCodec.decode(line)) {
            is NetMessage.Welcome -> {
                playerId = msg.playerId
                listener.onWelcome(msg.playerId)
            }
            is NetMessage.Lobby -> listener.onLobby(msg.players)
            is NetMessage.View -> listener.onView(msg.view, msg.events)
            is NetMessage.Rejected -> listener.onRejected(msg.reason)
            is NetMessage.Kicked -> listener.onKicked(msg.reason)
            NetMessage.BackToLobby -> listener.onBackToLobby()
            else -> {}
        }
    }

    fun linkClosed() {
        link = null
        listener.onDisconnected()
    }

    fun send(action: UnoAction) {
        link?.sendLine(NetCodec.encode(NetMessage.Action(action)))
    }

    fun close() {
        link?.close()
        link = null
    }
}
