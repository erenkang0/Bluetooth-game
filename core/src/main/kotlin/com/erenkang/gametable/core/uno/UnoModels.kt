package com.erenkang.gametable.core.uno

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

object UnoRules {
    const val MIN_PLAYERS = 2
    const val MAX_PLAYERS = 4
    const val HAND_SIZE = 7
    const val TARGET_SCORE = 500
    const val UNO_PENALTY = 2
}

@Serializable
enum class UnoPhase {
    /** First flipped card was a Wild: the starting player must pick a color. */
    CHOOSE_START_COLOR,
    PLAY,

    /** Current player drew a playable card and may play it or pass. */
    DRAW_DECISION,

    /** A Wild Draw Four was played; the victim may accept or challenge. */
    WD4_CHALLENGE,
    ROUND_OVER,
    GAME_OVER,
}

@Serializable
sealed class UnoAction {
    @Serializable
    @SerialName("play")
    data class Play(val cardId: Int, val chosenColor: CardColor? = null) : UnoAction()

    @Serializable
    @SerialName("draw")
    data object Draw : UnoAction()

    @Serializable
    @SerialName("pass")
    data object Pass : UnoAction()

    @Serializable
    @SerialName("callUno")
    data object CallUno : UnoAction()

    @Serializable
    @SerialName("catchUno")
    data object CatchUno : UnoAction()

    @Serializable
    @SerialName("respondWd4")
    data class RespondWildFour(val challenge: Boolean) : UnoAction()

    @Serializable
    @SerialName("chooseColor")
    data class ChooseColor(val color: CardColor) : UnoAction()
}

@Serializable
enum class DrawReason {
    CHOICE, FIRST_CARD, DRAW_TWO, WILD_FOUR, CHALLENGE_WON, CHALLENGE_LOST, UNO_CAUGHT
}

@Serializable
sealed class UnoEvent {
    @Serializable
    @SerialName("roundStarted")
    data class RoundStarted(val round: Int) : UnoEvent()

    @Serializable
    @SerialName("cardPlayed")
    data class CardPlayed(val playerId: String, val card: Card) : UnoEvent()

    @Serializable
    @SerialName("colorChosen")
    data class ColorChosen(val playerId: String, val color: CardColor) : UnoEvent()

    @Serializable
    @SerialName("cardsDrawn")
    data class CardsDrawn(val playerId: String, val count: Int, val reason: DrawReason) : UnoEvent()

    @Serializable
    @SerialName("turnPassed")
    data class TurnPassed(val playerId: String) : UnoEvent()

    @Serializable
    @SerialName("turnSkipped")
    data class TurnSkipped(val playerId: String) : UnoEvent()

    @Serializable
    @SerialName("unoCalled")
    data class UnoCalled(val playerId: String) : UnoEvent()

    @Serializable
    @SerialName("unoCaught")
    data class UnoCaught(val byId: String, val targetId: String) : UnoEvent()

    @Serializable
    @SerialName("wd4Challenged")
    data class WildFourChallenged(val byId: String, val guilty: Boolean) : UnoEvent()

    @Serializable
    @SerialName("roundEnded")
    data class RoundEnded(val winnerId: String, val points: Int, val totals: Map<String, Int>) : UnoEvent()

    @Serializable
    @SerialName("gameEnded")
    data class GameEnded(val winnerId: String) : UnoEvent()

    @Serializable
    @SerialName("playerConnection")
    data class PlayerConnection(val playerId: String, val connected: Boolean) : UnoEvent()
}

@Serializable
data class UnoPlayerInfo(
    val id: String,
    val name: String,
    val cardCount: Int,
    val calledUno: Boolean,
    val score: Int,
    val connected: Boolean,
    val isHost: Boolean,
)

/** What a single player is allowed to see. Hands of others are only counts. */
@Serializable
data class UnoView(
    val yourId: String,
    val yourHand: List<Card>,
    val players: List<UnoPlayerInfo>,
    val topCard: Card?,
    val activeColor: CardColor?,
    val currentPlayerId: String?,
    val direction: Int,
    val drawPileCount: Int,
    val discardCount: Int,
    val phase: UnoPhase,
    val playableCardIds: List<Int>,
    val drawnCardId: Int? = null,
    val unoVulnerableId: String? = null,
    val wd4OffenderId: String? = null,
    val roundWinnerId: String? = null,
    val gameWinnerId: String? = null,
    val round: Int,
    val targetScore: Int,
)

sealed class MoveResult {
    data class Applied(val events: List<UnoEvent>) : MoveResult()
    data class Rejected(val reason: String) : MoveResult()
}
