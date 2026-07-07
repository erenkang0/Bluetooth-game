package com.erenkang.gametable.core.game

/**
 * Catalog of games the table can host. UNO is the first one; new games plug in
 * here with their own engine and screens.
 */
data class GameInfo(
    val id: String,
    val displayName: String,
    val minPlayers: Int,
    val maxPlayers: Int,
)

object GameRegistry {
    val UNO = GameInfo(id = "uno", displayName = "UNO", minPlayers = 2, maxPlayers = 4)

    val games: List<GameInfo> = listOf(UNO)
}
