package com.erenkang.gametable.core.uno

import kotlin.random.Random

/**
 * Host-authoritative UNO rules engine implementing the classic rule set:
 *
 * - 108-card deck, 7 cards dealt to each of 2-4 players
 * - match by color, number or symbol; Wilds always playable
 * - Skip, Reverse (acts as Skip with 2 players), Draw Two
 * - Wild and Wild Draw Four with the official challenge rule
 * - draw one when you can't (or won't) play; the drawn card may be played
 * - "UNO!" call with a 2-card catch penalty
 * - official first-flip handling (WD4 reshuffled, Wild lets starter pick color,
 *   Skip/Reverse/Draw Two apply to the starting player)
 * - round scoring (number = face value, action = 20, wild = 50) up to a target
 *   score, draw pile reshuffled from the discard pile when exhausted
 *
 * All mutating entry points must be called from a single thread.
 */
class UnoEngine(
    players: List<UnoPlayer>,
    seed: Long = System.currentTimeMillis(),
    val targetScore: Int = UnoRules.TARGET_SCORE,
    private val presetDeck: List<Card>? = null,
) {
    data class UnoPlayer(val id: String, val name: String, val isHost: Boolean = false)

    private val seats: List<UnoPlayer> = players.toList()
    private val ids: List<String> = seats.map { it.id }
    private val rng = Random(seed)

    private val hands = LinkedHashMap<String, MutableList<Card>>()
    private var drawPile = mutableListOf<Card>()
    private val discard = mutableListOf<Card>()
    private val scores = LinkedHashMap<String, Int>()
    private val connectedIds = ids.toMutableSet()
    private val calledUno = mutableSetOf<String>()
    private val pendingEvents = mutableListOf<UnoEvent>()

    var round = 0
        private set
    var phase: UnoPhase = UnoPhase.PLAY
        private set
    var direction = 1
        private set
    var activeColor: CardColor? = null
        private set
    var roundWinnerId: String? = null
        private set
    var gameWinnerId: String? = null
        private set

    private var currentIndex = 0
    private var dealerIndex = 0
    private var drawnCardId: Int? = null
    private var unoVulnerable: String? = null
    private var wd4Offender: String? = null
    private var wd4WasIllegal = false

    init {
        require(players.size in UnoRules.MIN_PLAYERS..UnoRules.MAX_PLAYERS) {
            "UNO needs ${UnoRules.MIN_PLAYERS}-${UnoRules.MAX_PLAYERS} players"
        }
        require(ids.toSet().size == ids.size) { "Player ids must be unique" }
        ids.forEach { scores[it] = 0 }
        startRoundInternal()
    }

    val currentPlayerId: String?
        get() = when (phase) {
            UnoPhase.PLAY, UnoPhase.DRAW_DECISION, UnoPhase.WD4_CHALLENGE, UnoPhase.CHOOSE_START_COLOR ->
                ids[currentIndex]
            else -> null
        }

    val drawPileCount: Int get() = drawPile.size
    val topCard: Card? get() = discard.lastOrNull()
    val unoVulnerableId: String? get() = unoVulnerable

    fun handOf(playerId: String): List<Card> = hands.getValue(playerId).toList()
    fun scoreOf(playerId: String): Int = scores.getValue(playerId)
    fun isConnected(playerId: String): Boolean = playerId in connectedIds

    fun setConnected(playerId: String, connected: Boolean) {
        if (playerId !in hands) return
        val changed = if (connected) connectedIds.add(playerId) else connectedIds.remove(playerId)
        if (changed) pendingEvents += UnoEvent.PlayerConnection(playerId, connected)
    }

    /** Returns and clears events accumulated since the last drain (deal, etc). */
    fun drainEvents(): List<UnoEvent> {
        val out = pendingEvents.toList()
        pendingEvents.clear()
        return out
    }

    fun startNextRound(): Boolean {
        if (phase != UnoPhase.ROUND_OVER) return false
        startRoundInternal()
        return true
    }

    fun handle(playerId: String, action: UnoAction): MoveResult {
        val rejection = dispatch(playerId, action)
        return if (rejection == null) MoveResult.Applied(drainEvents()) else MoveResult.Rejected(rejection)
    }

    fun viewFor(playerId: String): UnoView {
        val hand = hands.getValue(playerId)
        val playable: List<Int> = when {
            phase == UnoPhase.PLAY && playerId == ids[currentIndex] ->
                hand.filter { canPlay(it) }.map { it.id }
            phase == UnoPhase.DRAW_DECISION && playerId == ids[currentIndex] ->
                listOfNotNull(drawnCardId)
            else -> emptyList()
        }
        return UnoView(
            yourId = playerId,
            yourHand = hand.toList(),
            players = seats.map { p ->
                UnoPlayerInfo(
                    id = p.id,
                    name = p.name,
                    cardCount = hands.getValue(p.id).size,
                    calledUno = p.id in calledUno,
                    score = scores.getValue(p.id),
                    connected = p.id in connectedIds,
                    isHost = p.isHost,
                )
            },
            topCard = topCard,
            activeColor = activeColor,
            currentPlayerId = currentPlayerId,
            direction = direction,
            drawPileCount = drawPile.size,
            discardCount = discard.size,
            phase = phase,
            playableCardIds = playable,
            drawnCardId = if (playerId == ids[currentIndex]) drawnCardId else null,
            unoVulnerableId = unoVulnerable,
            wd4OffenderId = if (phase == UnoPhase.WD4_CHALLENGE) wd4Offender else null,
            roundWinnerId = roundWinnerId,
            gameWinnerId = gameWinnerId,
            round = round,
            targetScore = targetScore,
        )
    }

    // ---------------------------------------------------------------- dealing

    private fun startRoundInternal() {
        round += 1
        dealerIndex = (round - 1).mod(ids.size)
        drawPile = presetDeck?.toMutableList() ?: UnoDeck.newDeck().also { it.shuffle(rng) }
        discard.clear()
        hands.clear()
        ids.forEach { hands[it] = mutableListOf() }
        calledUno.clear()
        unoVulnerable = null
        drawnCardId = null
        wd4Offender = null
        wd4WasIllegal = false
        roundWinnerId = null
        direction = 1

        repeat(UnoRules.HAND_SIZE) {
            for (id in ids) hands.getValue(id).add(drawPile.removeAt(drawPile.lastIndex))
        }

        // Official rule: a flipped Wild Draw Four goes back into the deck.
        var first = drawPile.removeAt(drawPile.lastIndex)
        while (first.kind == CardKind.WILD_DRAW_FOUR) {
            drawPile.add(rng.nextInt(drawPile.size + 1), first)
            first = drawPile.removeAt(drawPile.lastIndex)
        }
        discard.add(first)
        activeColor = first.color
        currentIndex = normalize(dealerIndex + 1)
        phase = UnoPhase.PLAY
        pendingEvents += UnoEvent.RoundStarted(round)

        when (first.kind) {
            CardKind.SKIP -> {
                pendingEvents += UnoEvent.TurnSkipped(ids[currentIndex])
                advance(1)
            }
            CardKind.REVERSE -> {
                direction = -1
                currentIndex = dealerIndex
            }
            CardKind.DRAW_TWO -> {
                drawCards(ids[currentIndex], 2, DrawReason.FIRST_CARD)
                pendingEvents += UnoEvent.TurnSkipped(ids[currentIndex])
                advance(1)
            }
            CardKind.WILD -> phase = UnoPhase.CHOOSE_START_COLOR
            else -> {}
        }
    }

    // ---------------------------------------------------------------- actions

    private fun dispatch(pid: String, action: UnoAction): String? {
        if (pid !in hands) return "Bilinmeyen oyuncu"
        return when (action) {
            is UnoAction.Play -> doPlay(pid, action)
            UnoAction.Draw -> doDraw(pid)
            UnoAction.Pass -> doPass(pid)
            UnoAction.CallUno -> doCallUno(pid)
            UnoAction.CatchUno -> doCatchUno(pid)
            is UnoAction.RespondWildFour -> doRespondWildFour(pid, action.challenge)
            is UnoAction.ChooseColor -> doChooseColor(pid, action.color)
        }
    }

    private fun doPlay(pid: String, action: UnoAction.Play): String? {
        if (phase != UnoPhase.PLAY && phase != UnoPhase.DRAW_DECISION) return "Şu an kart oynayamazsın"
        if (pid != ids[currentIndex]) return "Sıra sende değil"
        val hand = hands.getValue(pid)
        val card = hand.firstOrNull { it.id == action.cardId } ?: return "Bu kart elinde yok"
        if (phase == UnoPhase.DRAW_DECISION && card.id != drawnCardId) {
            return "Sadece az önce çektiğin kartı oynayabilirsin"
        }
        if (!canPlay(card)) return "Bu kart üstteki kartla eşleşmiyor"
        if (card.isWild && action.chosenColor == null) return "Joker için renk seçmelisin"

        closeCatchWindow(pid)

        if (card.kind == CardKind.WILD_DRAW_FOUR) {
            wd4Offender = pid
            // Legality snapshot for the challenge rule: WD4 is only "legal" if
            // the player holds no card matching the active color.
            wd4WasIllegal = hand.any { it.id != card.id && it.color != null && it.color == activeColor }
        }

        hand.remove(card)
        discard.add(card)
        activeColor = if (card.isWild) action.chosenColor else card.color
        drawnCardId = null
        pendingEvents += UnoEvent.CardPlayed(pid, card)
        if (card.isWild) pendingEvents += UnoEvent.ColorChosen(pid, activeColor!!)

        if (hand.size == 1 && pid !in calledUno) unoVulnerable = pid

        if (hand.isEmpty()) {
            finishRound(pid, card)
            return null
        }

        when (card.kind) {
            CardKind.SKIP -> {
                pendingEvents += UnoEvent.TurnSkipped(peekNextId())
                advance(2)
                phase = UnoPhase.PLAY
            }
            CardKind.REVERSE -> {
                direction = -direction
                if (ids.size == 2) {
                    // With two players Reverse acts like Skip: same player again.
                    pendingEvents += UnoEvent.TurnSkipped(peekNextId())
                    advance(2)
                } else {
                    advance(1)
                }
                phase = UnoPhase.PLAY
            }
            CardKind.DRAW_TWO -> {
                val victim = peekNextId()
                drawCards(victim, 2, DrawReason.DRAW_TWO)
                pendingEvents += UnoEvent.TurnSkipped(victim)
                advance(2)
                phase = UnoPhase.PLAY
            }
            CardKind.WILD_DRAW_FOUR -> {
                advance(1)
                phase = UnoPhase.WD4_CHALLENGE
            }
            else -> {
                advance(1)
                phase = UnoPhase.PLAY
            }
        }
        return null
    }

    private fun doDraw(pid: String): String? {
        if (phase != UnoPhase.PLAY) return "Şu an kart çekemezsin"
        if (pid != ids[currentIndex]) return "Sıra sende değil"
        closeCatchWindow(pid)
        val drawn = drawCards(pid, 1, DrawReason.CHOICE).firstOrNull()
        if (drawn == null) {
            // Nothing left to draw anywhere: the turn simply passes.
            advance(1)
            pendingEvents += UnoEvent.TurnPassed(pid)
            return null
        }
        if (canPlay(drawn)) {
            phase = UnoPhase.DRAW_DECISION
            drawnCardId = drawn.id
        } else {
            advance(1)
        }
        return null
    }

    private fun doPass(pid: String): String? {
        if (phase != UnoPhase.DRAW_DECISION) return "Şu an pas geçemezsin"
        if (pid != ids[currentIndex]) return "Sıra sende değil"
        drawnCardId = null
        phase = UnoPhase.PLAY
        advance(1)
        pendingEvents += UnoEvent.TurnPassed(pid)
        return null
    }

    private fun doCallUno(pid: String): String? {
        val size = hands.getValue(pid).size
        if (phase == UnoPhase.ROUND_OVER || phase == UnoPhase.GAME_OVER) return "El bitti"
        if (size > 2) return "UNO ancak son 2 kartta söylenebilir"
        if (pid !in calledUno) {
            calledUno += pid
            if (unoVulnerable == pid) unoVulnerable = null
            pendingEvents += UnoEvent.UnoCalled(pid)
        }
        return null
    }

    private fun doCatchUno(pid: String): String? {
        val target = unoVulnerable ?: return "Yakalanacak kimse yok"
        if (target == pid) return "Kendini yakalayamazsın"
        if (phase == UnoPhase.ROUND_OVER || phase == UnoPhase.GAME_OVER) return "El bitti"
        unoVulnerable = null
        drawCards(target, UnoRules.UNO_PENALTY, DrawReason.UNO_CAUGHT)
        pendingEvents += UnoEvent.UnoCaught(pid, target)
        return null
    }

    private fun doRespondWildFour(pid: String, challenge: Boolean): String? {
        if (phase != UnoPhase.WD4_CHALLENGE) return "Şu an itiraz aşamasında değiliz"
        if (pid != ids[currentIndex]) return "Bu karar sana ait değil"
        val offender = wd4Offender ?: return "İtiraz edilecek hamle yok"
        if (!challenge) {
            drawCards(pid, 4, DrawReason.WILD_FOUR)
            phase = UnoPhase.PLAY
            advance(1)
        } else {
            pendingEvents += UnoEvent.WildFourChallenged(pid, wd4WasIllegal)
            if (wd4WasIllegal) {
                // Bluff caught: the offender draws 4 and the victim plays on.
                drawCards(offender, 4, DrawReason.CHALLENGE_WON)
                phase = UnoPhase.PLAY
            } else {
                // Challenge failed: the victim draws 6 and is skipped.
                drawCards(pid, 6, DrawReason.CHALLENGE_LOST)
                phase = UnoPhase.PLAY
                advance(1)
            }
        }
        wd4Offender = null
        wd4WasIllegal = false
        return null
    }

    private fun doChooseColor(pid: String, color: CardColor): String? {
        if (phase != UnoPhase.CHOOSE_START_COLOR) return "Şu an renk seçilemez"
        if (pid != ids[currentIndex]) return "Renk seçimi sana ait değil"
        activeColor = color
        phase = UnoPhase.PLAY
        pendingEvents += UnoEvent.ColorChosen(pid, color)
        return null
    }

    // ---------------------------------------------------------------- helpers

    private fun canPlay(card: Card): Boolean {
        val top = discard.lastOrNull() ?: return false
        return when (card.kind) {
            CardKind.WILD, CardKind.WILD_DRAW_FOUR -> true
            CardKind.NUMBER ->
                card.color == activeColor ||
                    (top.kind == CardKind.NUMBER && card.number == top.number)
            else -> card.color == activeColor || card.kind == top.kind
        }
    }

    private fun finishRound(winner: String, lastCard: Card) {
        // A winning Draw Two / Wild Draw Four still makes the next player draw.
        when (lastCard.kind) {
            CardKind.DRAW_TWO -> drawCards(peekNextId(), 2, DrawReason.DRAW_TWO)
            CardKind.WILD_DRAW_FOUR -> drawCards(peekNextId(), 4, DrawReason.WILD_FOUR)
            else -> {}
        }
        unoVulnerable = null
        drawnCardId = null
        wd4Offender = null
        wd4WasIllegal = false
        val points = ids.filter { it != winner }
            .sumOf { pid -> hands.getValue(pid).sumOf { it.points } }
        scores[winner] = scores.getValue(winner) + points
        roundWinnerId = winner
        pendingEvents += UnoEvent.RoundEnded(winner, points, scores.toMap())
        if (scores.getValue(winner) >= targetScore) {
            gameWinnerId = winner
            phase = UnoPhase.GAME_OVER
            pendingEvents += UnoEvent.GameEnded(winner)
        } else {
            phase = UnoPhase.ROUND_OVER
        }
    }

    private fun drawCards(pid: String, count: Int, reason: DrawReason): List<Card> {
        val got = mutableListOf<Card>()
        var k = 0
        while (k < count) {
            if (drawPile.isEmpty()) reshuffleFromDiscard()
            if (drawPile.isEmpty()) break
            got += drawPile.removeAt(drawPile.lastIndex)
            k++
        }
        if (got.isNotEmpty()) {
            hands.getValue(pid).addAll(got)
            afterHandChanged(pid)
            pendingEvents += UnoEvent.CardsDrawn(pid, got.size, reason)
        }
        return got
    }

    private fun reshuffleFromDiscard() {
        if (discard.size <= 1) return
        val top = discard.removeAt(discard.lastIndex)
        drawPile.addAll(discard)
        discard.clear()
        discard.add(top)
        drawPile.shuffle(rng)
    }

    private fun afterHandChanged(pid: String) {
        val size = hands.getValue(pid).size
        if (size > 2) calledUno.remove(pid)
        if (unoVulnerable == pid && size != 1) unoVulnerable = null
    }

    /** The catch window closes as soon as another player takes a turn action. */
    private fun closeCatchWindow(actor: String) {
        if (unoVulnerable != null && unoVulnerable != actor) unoVulnerable = null
    }

    private fun peekNextId(): String = ids[normalize(currentIndex + direction)]

    private fun advance(steps: Int) {
        currentIndex = normalize(currentIndex + direction * steps)
    }

    private fun normalize(i: Int): Int = i.mod(ids.size)
}
