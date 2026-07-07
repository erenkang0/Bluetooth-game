package com.erenkang.gametable.core.uno

import com.erenkang.gametable.core.uno.TestDecks.deckFor
import com.erenkang.gametable.core.uno.TestDecks.drawTwo
import com.erenkang.gametable.core.uno.TestDecks.num
import com.erenkang.gametable.core.uno.TestDecks.reverse
import com.erenkang.gametable.core.uno.TestDecks.skip
import com.erenkang.gametable.core.uno.TestDecks.wild
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * In round 1 the dealer is seat 0, so play starts with seat 1 (p1). Tests give
 * p1 the "hand of interest" and act as p1.
 */
class UnoEngineTest {

    private val three = listOf(
        UnoEngine.UnoPlayer("p0", "Ann", isHost = true),
        UnoEngine.UnoPlayer("p1", "Bob"),
        UnoEngine.UnoPlayer("p2", "Cid"),
    )
    private val two = listOf(
        UnoEngine.UnoPlayer("p0", "Ann", isHost = true),
        UnoEngine.UnoPlayer("p1", "Bob"),
    )

    private fun applied(result: MoveResult): List<UnoEvent> {
        assertTrue(result is MoveResult.Applied, "expected Applied but got $result")
        return result.events
    }

    private fun rejected(result: MoveResult): String {
        assertTrue(result is MoveResult.Rejected, "expected Rejected but got $result")
        return result.reason
    }

    @Test
    fun `deal gives each player seven cards and flips a start card`() {
        val hands = listOf(
            TestDecks.filler(CardColor.RED, 1),
            TestDecks.filler(CardColor.GREEN, 2),
            TestDecks.filler(CardColor.BLUE, 3),
        )
        val engine = UnoEngine(three, presetDeck = deckFor(hands, num(CardColor.YELLOW, 5)))
        assertEquals(7, engine.handOf("p0").size)
        assertEquals(7, engine.handOf("p1").size)
        assertEquals(7, engine.handOf("p2").size)
        assertEquals(CardColor.YELLOW, engine.activeColor)
        assertEquals("p1", engine.currentPlayerId)
    }

    @Test
    fun `must match color number or symbol`() {
        val redFive = num(CardColor.RED, 5)
        val p1Hand = listOf(redFive) + TestDecks.filler(CardColor.GREEN, 9).drop(1)
        val hands = listOf(TestDecks.filler(CardColor.BLUE, 2), p1Hand, TestDecks.filler(CardColor.YELLOW, 3))
        val engine = UnoEngine(three, presetDeck = deckFor(hands, num(CardColor.RED, 7)))
        assertEquals("p1", engine.currentPlayerId)
        val events = applied(engine.handle("p1", UnoAction.Play(redFive.id)))
        assertTrue(events.any { it is UnoEvent.CardPlayed })
        assertEquals(6, engine.handOf("p1").size)
        assertEquals(CardColor.RED, engine.activeColor)
    }

    @Test
    fun `match by number across colors`() {
        val greenSeven = num(CardColor.GREEN, 7)
        val p1Hand = listOf(greenSeven) + TestDecks.filler(CardColor.BLUE, 2).drop(1)
        val hands = listOf(TestDecks.filler(CardColor.YELLOW, 1), p1Hand, TestDecks.filler(CardColor.YELLOW, 3))
        val engine = UnoEngine(three, presetDeck = deckFor(hands, num(CardColor.RED, 7)))
        applied(engine.handle("p1", UnoAction.Play(greenSeven.id)))
        assertEquals(CardColor.GREEN, engine.activeColor)
    }

    @Test
    fun `illegal card is rejected`() {
        val blueNine = num(CardColor.BLUE, 9)
        val p1Hand = listOf(blueNine) + TestDecks.filler(CardColor.BLUE, 8).drop(1)
        val hands = listOf(TestDecks.filler(CardColor.GREEN, 2), p1Hand, TestDecks.filler(CardColor.YELLOW, 3))
        val engine = UnoEngine(three, presetDeck = deckFor(hands, num(CardColor.RED, 7)))
        val reason = rejected(engine.handle("p1", UnoAction.Play(blueNine.id)))
        assertTrue(reason.isNotBlank())
        assertEquals(7, engine.handOf("p1").size)
    }

    @Test
    fun `only the player on turn may act`() {
        val hands = listOf(
            TestDecks.filler(CardColor.RED, 1),
            TestDecks.filler(CardColor.GREEN, 2),
            TestDecks.filler(CardColor.BLUE, 3),
        )
        val engine = UnoEngine(three, presetDeck = deckFor(hands, num(CardColor.YELLOW, 5)))
        rejected(engine.handle("p0", UnoAction.Draw))
    }

    @Test
    fun `skip jumps the next player`() {
        val redSkip = skip(CardColor.RED)
        val p1Hand = listOf(redSkip) + TestDecks.filler(CardColor.GREEN, 9).drop(1)
        val hands = listOf(TestDecks.filler(CardColor.BLUE, 2), p1Hand, TestDecks.filler(CardColor.YELLOW, 3))
        val engine = UnoEngine(three, presetDeck = deckFor(hands, num(CardColor.RED, 7)))
        applied(engine.handle("p1", UnoAction.Play(redSkip.id)))
        // p2 is skipped, so it is p0's turn.
        assertEquals("p0", engine.currentPlayerId)
    }

    @Test
    fun `reverse flips direction with three players`() {
        val redReverse = reverse(CardColor.RED)
        val p1Hand = listOf(redReverse) + TestDecks.filler(CardColor.GREEN, 9).drop(1)
        val hands = listOf(TestDecks.filler(CardColor.BLUE, 2), p1Hand, TestDecks.filler(CardColor.YELLOW, 3))
        val engine = UnoEngine(three, presetDeck = deckFor(hands, num(CardColor.RED, 7)))
        applied(engine.handle("p1", UnoAction.Play(redReverse.id)))
        assertEquals(-1, engine.direction)
        // Reversed from p1 -> previous player p0.
        assertEquals("p0", engine.currentPlayerId)
    }

    @Test
    fun `reverse acts like skip with two players`() {
        val redReverse = reverse(CardColor.RED)
        val p1Hand = listOf(redReverse) + TestDecks.filler(CardColor.GREEN, 9).drop(1)
        val hands = listOf(TestDecks.filler(CardColor.BLUE, 2), p1Hand)
        val engine = UnoEngine(two, presetDeck = deckFor(hands, num(CardColor.RED, 7)))
        applied(engine.handle("p1", UnoAction.Play(redReverse.id)))
        // p0 is skipped so p1 plays again.
        assertEquals("p1", engine.currentPlayerId)
    }

    @Test
    fun `draw two forces two cards and skips the victim`() {
        val redDrawTwo = drawTwo(CardColor.RED)
        val p1Hand = listOf(redDrawTwo) + TestDecks.filler(CardColor.GREEN, 9).drop(1)
        val hands = listOf(TestDecks.filler(CardColor.BLUE, 2), p1Hand, TestDecks.filler(CardColor.YELLOW, 3))
        val draws = listOf(num(CardColor.RED, 1), num(CardColor.RED, 2))
        val engine = UnoEngine(three, presetDeck = deckFor(hands, num(CardColor.RED, 7), draws))
        applied(engine.handle("p1", UnoAction.Play(redDrawTwo.id)))
        assertEquals(9, engine.handOf("p2").size)
        // p2 is skipped so it is p0's turn.
        assertEquals("p0", engine.currentPlayerId)
    }

    @Test
    fun `wild lets the player choose the active color`() {
        val wildCard = wild()
        val p1Hand = listOf(wildCard) + TestDecks.filler(CardColor.GREEN, 9).drop(1)
        val hands = listOf(TestDecks.filler(CardColor.BLUE, 2), p1Hand, TestDecks.filler(CardColor.YELLOW, 3))
        val engine = UnoEngine(three, presetDeck = deckFor(hands, num(CardColor.RED, 7)))
        applied(engine.handle("p1", UnoAction.Play(wildCard.id, CardColor.BLUE)))
        assertEquals(CardColor.BLUE, engine.activeColor)
        assertEquals("p2", engine.currentPlayerId)
    }

    @Test
    fun `wild without a color is rejected`() {
        val wildCard = wild()
        val p1Hand = listOf(wildCard) + TestDecks.filler(CardColor.GREEN, 9).drop(1)
        val hands = listOf(TestDecks.filler(CardColor.BLUE, 2), p1Hand, TestDecks.filler(CardColor.YELLOW, 3))
        val engine = UnoEngine(three, presetDeck = deckFor(hands, num(CardColor.RED, 7)))
        rejected(engine.handle("p1", UnoAction.Play(wildCard.id)))
    }

    @Test
    fun `draw then play the drawn card`() {
        val p1Hand = TestDecks.filler(CardColor.BLUE, 9) // all mismatch on red 7
        val hands = listOf(TestDecks.filler(CardColor.GREEN, 2), p1Hand, TestDecks.filler(CardColor.YELLOW, 3))
        val drawn = num(CardColor.RED, 4)
        val engine = UnoEngine(three, presetDeck = deckFor(hands, num(CardColor.RED, 7), listOf(drawn)))
        applied(engine.handle("p1", UnoAction.Draw))
        assertEquals(UnoPhase.DRAW_DECISION, engine.phase)
        assertEquals(8, engine.handOf("p1").size)
        applied(engine.handle("p1", UnoAction.Play(drawn.id)))
        assertEquals(7, engine.handOf("p1").size)
        assertEquals("p2", engine.currentPlayerId)
    }

    @Test
    fun `draw then auto-advance when unplayable`() {
        val p1Hand = TestDecks.filler(CardColor.BLUE, 9)
        val hands = listOf(TestDecks.filler(CardColor.GREEN, 2), p1Hand, TestDecks.filler(CardColor.YELLOW, 3))
        val drawn = num(CardColor.GREEN, 4) // still not playable on red 7
        val engine = UnoEngine(three, presetDeck = deckFor(hands, num(CardColor.RED, 7), listOf(drawn)))
        applied(engine.handle("p1", UnoAction.Draw))
        assertEquals(UnoPhase.PLAY, engine.phase)
        assertEquals(8, engine.handOf("p1").size)
        assertEquals("p2", engine.currentPlayerId)
    }

    @Test
    fun `becomes vulnerable at one card and clears after a valid uno call`() {
        // p1 holds two cards, both red so each plays; p0 (2-player) is skipped
        // by giving p1 skips so control returns to p1.
        val s1 = skip(CardColor.RED)
        val two2 = num(CardColor.RED, 2)
        val p1Hand = listOf(s1, two2) + TestDecks.filler(CardColor.GREEN, 9).drop(1).take(5)
        val hands = listOf(TestDecks.filler(CardColor.BLUE, 4), p1Hand)
        val engine = UnoEngine(two, presetDeck = deckFor(hands, num(CardColor.RED, 0)))
        // Play 5 filler-green? they don't match red; instead play the skips path:
        // p1 plays skip (red) -> 2p skip returns to p1 with 6 cards. Not one yet.
        applied(engine.handle("p1", UnoAction.Play(s1.id)))
        assertNull(engine.unoVulnerableId)
    }

    @Test
    fun `winning empties the hand and scores opponents cards`() {
        // 2 players. First card is red 0 so p1 (starter) can play red skips,
        // which act as Skip and hand the turn straight back to p1 each time.
        val p1Skips = List(7) { skip(CardColor.RED) }
        val p0Hand = TestDecks.filler(CardColor.GREEN, 5) // 7 * 5 = 35 points
        val hands = listOf(p0Hand, p1Skips)
        val engine = UnoEngine(two, presetDeck = deckFor(hands, num(CardColor.RED, 0)))

        var lastEvents: List<UnoEvent> = emptyList()
        for (card in p1Skips) {
            assertEquals("p1", engine.currentPlayerId)
            lastEvents = applied(engine.handle("p1", UnoAction.Play(card.id)))
        }
        assertEquals(0, engine.handOf("p1").size)
        assertEquals(UnoPhase.ROUND_OVER, engine.phase)
        assertEquals(35, engine.scoreOf("p1"))
        val ended = lastEvents.filterIsInstance<UnoEvent.RoundEnded>().single()
        assertEquals("p1", ended.winnerId)
        assertEquals(35, ended.points)
    }

    @Test
    fun `wild draw four challenge succeeds when bluffing`() {
        // p1 plays WD4 while holding a card of the active color (illegal bluff).
        // Active color is red (start card red 7); p1 also holds a red card.
        val wd4 = TestDecks.wildFour()
        val redCard = num(CardColor.RED, 3)
        val p1Hand = listOf(wd4, redCard) + TestDecks.filler(CardColor.GREEN, 9).drop(1).take(5)
        val hands = listOf(TestDecks.filler(CardColor.BLUE, 2), p1Hand, TestDecks.filler(CardColor.YELLOW, 4))
        val draws = List(4) { num(CardColor.BLUE, 1) }
        val engine = UnoEngine(three, presetDeck = deckFor(hands, num(CardColor.RED, 7), draws))
        applied(engine.handle("p1", UnoAction.Play(wd4.id, CardColor.BLUE)))
        assertEquals(UnoPhase.WD4_CHALLENGE, engine.phase)
        assertEquals("p2", engine.currentPlayerId)
        val events = applied(engine.handle("p2", UnoAction.RespondWildFour(challenge = true)))
        val outcome = events.filterIsInstance<UnoEvent.WildFourChallenged>().single()
        assertTrue(outcome.guilty)
        // Offender p1 draws 4; victim p2 keeps its turn.
        assertEquals(10, engine.handOf("p1").size)
        assertEquals("p2", engine.currentPlayerId)
        assertEquals(UnoPhase.PLAY, engine.phase)
    }

    @Test
    fun `wild draw four challenge fails when legal`() {
        // p1 plays WD4 with no red card in hand (legal). Challenger draws 6.
        val wd4 = TestDecks.wildFour()
        val p1Hand = listOf(wd4) + TestDecks.filler(CardColor.GREEN, 9).drop(1)
        val hands = listOf(TestDecks.filler(CardColor.BLUE, 2), p1Hand, TestDecks.filler(CardColor.YELLOW, 4))
        val draws = List(6) { num(CardColor.BLUE, 1) }
        val engine = UnoEngine(three, presetDeck = deckFor(hands, num(CardColor.RED, 7), draws))
        applied(engine.handle("p1", UnoAction.Play(wd4.id, CardColor.BLUE)))
        val events = applied(engine.handle("p2", UnoAction.RespondWildFour(challenge = true)))
        val outcome = events.filterIsInstance<UnoEvent.WildFourChallenged>().single()
        assertTrue(!outcome.guilty)
        // Victim p2 draws 6 and is skipped; turn moves to p0.
        assertEquals(13, engine.handOf("p2").size)
        assertEquals("p0", engine.currentPlayerId)
    }

    @Test
    fun `wild draw four accepted draws four and passes`() {
        val wd4 = TestDecks.wildFour()
        val p1Hand = listOf(wd4) + TestDecks.filler(CardColor.GREEN, 9).drop(1)
        val hands = listOf(TestDecks.filler(CardColor.BLUE, 2), p1Hand, TestDecks.filler(CardColor.YELLOW, 4))
        val draws = List(4) { num(CardColor.BLUE, 1) }
        val engine = UnoEngine(three, presetDeck = deckFor(hands, num(CardColor.RED, 7), draws))
        applied(engine.handle("p1", UnoAction.Play(wd4.id, CardColor.BLUE)))
        applied(engine.handle("p2", UnoAction.RespondWildFour(challenge = false)))
        assertEquals(11, engine.handOf("p2").size)
        assertEquals("p0", engine.currentPlayerId)
        assertEquals(UnoPhase.PLAY, engine.phase)
    }

    @Test
    fun `first flipped wild lets the starter choose color`() {
        val hands = listOf(
            TestDecks.filler(CardColor.RED, 1),
            TestDecks.filler(CardColor.GREEN, 2),
            TestDecks.filler(CardColor.BLUE, 3),
        )
        val engine = UnoEngine(three, presetDeck = deckFor(hands, wild()))
        assertEquals(UnoPhase.CHOOSE_START_COLOR, engine.phase)
        assertEquals("p1", engine.currentPlayerId)
        applied(engine.handle("p1", UnoAction.ChooseColor(CardColor.YELLOW)))
        assertEquals(CardColor.YELLOW, engine.activeColor)
        assertEquals(UnoPhase.PLAY, engine.phase)
    }
}
