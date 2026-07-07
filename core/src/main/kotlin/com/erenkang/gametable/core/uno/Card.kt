package com.erenkang.gametable.core.uno

import kotlinx.serialization.Serializable

@Serializable
enum class CardColor { RED, YELLOW, GREEN, BLUE }

@Serializable
enum class CardKind { NUMBER, SKIP, REVERSE, DRAW_TWO, WILD, WILD_DRAW_FOUR }

/**
 * A single physical UNO card. [id] is unique within a deck so the engine can
 * validate the exact card a player claims to play and the UI can animate it.
 */
@Serializable
data class Card(
    val id: Int,
    val kind: CardKind,
    val color: CardColor? = null,
    val number: Int? = null,
) {
    val isWild: Boolean get() = kind == CardKind.WILD || kind == CardKind.WILD_DRAW_FOUR

    /** Classic UNO scoring value. */
    val points: Int
        get() = when (kind) {
            CardKind.NUMBER -> number ?: 0
            CardKind.SKIP, CardKind.REVERSE, CardKind.DRAW_TWO -> 20
            CardKind.WILD, CardKind.WILD_DRAW_FOUR -> 50
        }
}

object UnoDeck {
    /**
     * Builds the classic 108-card UNO deck:
     * per color one 0, two of 1-9, two Skip, two Reverse, two Draw Two,
     * plus four Wild and four Wild Draw Four.
     */
    fun newDeck(): MutableList<Card> {
        val cards = ArrayList<Card>(108)
        var id = 0
        for (color in CardColor.entries) {
            cards += Card(id++, CardKind.NUMBER, color, 0)
            for (n in 1..9) {
                repeat(2) { cards += Card(id++, CardKind.NUMBER, color, n) }
            }
            repeat(2) { cards += Card(id++, CardKind.SKIP, color) }
            repeat(2) { cards += Card(id++, CardKind.REVERSE, color) }
            repeat(2) { cards += Card(id++, CardKind.DRAW_TWO, color) }
        }
        repeat(4) { cards += Card(id++, CardKind.WILD) }
        repeat(4) { cards += Card(id++, CardKind.WILD_DRAW_FOUR) }
        return cards
    }
}
