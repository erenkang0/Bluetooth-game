package com.erenkang.gametable.core.uno

import kotlin.test.Test
import kotlin.test.assertEquals

class UnoDeckTest {

    @Test
    fun `deck has 108 cards with unique ids`() {
        val deck = UnoDeck.newDeck()
        assertEquals(108, deck.size)
        assertEquals(108, deck.map { it.id }.toSet().size)
    }

    @Test
    fun `deck composition matches the classic set`() {
        val deck = UnoDeck.newDeck()
        for (color in CardColor.entries) {
            val ofColor = deck.filter { it.color == color }
            assertEquals(25, ofColor.size)
            assertEquals(1, ofColor.count { it.kind == CardKind.NUMBER && it.number == 0 })
            for (n in 1..9) {
                assertEquals(2, ofColor.count { it.kind == CardKind.NUMBER && it.number == n })
            }
            assertEquals(2, ofColor.count { it.kind == CardKind.SKIP })
            assertEquals(2, ofColor.count { it.kind == CardKind.REVERSE })
            assertEquals(2, ofColor.count { it.kind == CardKind.DRAW_TWO })
        }
        assertEquals(4, deck.count { it.kind == CardKind.WILD })
        assertEquals(4, deck.count { it.kind == CardKind.WILD_DRAW_FOUR })
    }

    @Test
    fun `card points follow classic scoring`() {
        assertEquals(7, TestDecks.num(CardColor.RED, 7).points)
        assertEquals(0, TestDecks.num(CardColor.BLUE, 0).points)
        assertEquals(20, TestDecks.skip(CardColor.RED).points)
        assertEquals(20, TestDecks.reverse(CardColor.RED).points)
        assertEquals(20, TestDecks.drawTwo(CardColor.RED).points)
        assertEquals(50, TestDecks.wild().points)
        assertEquals(50, TestDecks.wildFour().points)
    }
}
