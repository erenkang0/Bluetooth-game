package com.erenkang.gametable.game

import com.erenkang.gametable.core.net.LobbyPlayer
import com.erenkang.gametable.core.uno.UnoEvent
import com.erenkang.gametable.core.uno.UnoView
import com.erenkang.gametable.net.Endpoint
import com.erenkang.gametable.net.TransportKind

enum class AppScreen { HOME, DISCOVER, LOBBY, GAME }

enum class Role { HOST, CLIENT }

data class UiState(
    val screen: AppScreen = AppScreen.HOME,
    val playerName: String = "",
    val role: Role? = null,
    val transport: TransportKind? = null,
    val connecting: Boolean = false,

    val lobby: List<LobbyPlayer> = emptyList(),
    val isHost: Boolean = false,
    val hostAddressHint: String? = null,

    val discovered: List<Endpoint> = emptyList(),
    val discovering: Boolean = false,

    val myPlayerId: String? = null,
    val view: UnoView? = null,
    val toast: String? = null,
    val error: String? = null,
) {
    val canStart: Boolean
        get() = isHost && lobby.count { it.connected } >= 2
}
