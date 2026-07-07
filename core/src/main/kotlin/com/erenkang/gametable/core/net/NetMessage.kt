package com.erenkang.gametable.core.net

import com.erenkang.gametable.core.uno.UnoAction
import com.erenkang.gametable.core.uno.UnoEvent
import com.erenkang.gametable.core.uno.UnoView
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * A bidirectional line-based link (Bluetooth RFCOMM, TCP, ...). Implementations
 * live in the Android module; the core only needs to push single-line strings.
 */
interface NetLink {
    val id: String
    fun sendLine(line: String)
    fun close()
}

@Serializable
data class LobbyPlayer(
    val id: String,
    val name: String,
    val isHost: Boolean = false,
    val connected: Boolean = true,
)

/** Everything that travels over the wire, as newline-delimited JSON. */
@Serializable
sealed class NetMessage {

    // client -> host
    @Serializable
    @SerialName("hello")
    data class Hello(val name: String, val protocol: Int = PROTOCOL_VERSION) : NetMessage()

    @Serializable
    @SerialName("action")
    data class Action(val action: UnoAction) : NetMessage()

    // host -> client
    @Serializable
    @SerialName("welcome")
    data class Welcome(val playerId: String, val gameName: String = "UNO") : NetMessage()

    @Serializable
    @SerialName("lobby")
    data class Lobby(val players: List<LobbyPlayer>) : NetMessage()

    @Serializable
    @SerialName("view")
    data class View(val view: UnoView, val events: List<UnoEvent> = emptyList()) : NetMessage()

    @Serializable
    @SerialName("rejected")
    data class Rejected(val reason: String) : NetMessage()

    @Serializable
    @SerialName("kicked")
    data class Kicked(val reason: String) : NetMessage()

    @Serializable
    @SerialName("backToLobby")
    data object BackToLobby : NetMessage()

    companion object {
        const val PROTOCOL_VERSION = 1
    }
}

object NetCodec {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    fun encode(message: NetMessage): String = json.encodeToString(NetMessage.serializer(), message)

    fun decode(line: String): NetMessage? = try {
        json.decodeFromString(NetMessage.serializer(), line)
    } catch (_: Exception) {
        null
    }
}
