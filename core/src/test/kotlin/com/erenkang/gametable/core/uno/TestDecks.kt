package com.erenkang.gametable.core.uno

/** Helpers for building deterministic decks for engine tests. */
object TestDecks {
    private var nextId = 1000

    fun num(color: CardColor, n: Int) = Card(nextId++, CardKind.NUMBER, color, n)
    fun skip(color: CardColor) = Card(nextId++, CardKind.SKIP, color)
    fun reverse(color: CardColor) = Card(nextId++, CardKind.REVERSE, color)
    fun drawTwo(color: CardColor) = Card(nextId++, CardKind.DRAW_TWO, color)
    fun wild() = Card(nextId++, CardKind.WILD)
    fun wildFour() = Card(nextId++, CardKind.WILD_DRAW_FOUR)

    /** Seven cards of the same color/number, handy filler. */
    fun filler(color: CardColor, n: Int): List<Card> = List(7) { num(color, n) }

    /**
     * Builds a preset deck for [UnoEngine]. The engine pops from the END of the
     * list, dealing one card per player per round, then flips [first], then
     * every later draw comes from [draws] in order.
     */
    fun deckFor(hands: List<List<Card>>, first: Card, draws: List<Card> = emptyList()): List<Card> {
        require(hands.all { it.size == UnoRules.HAND_SIZE }) { "each hand needs exactly 7 cards" }
        val dealt = mutableListOf<Card>()
        for (r in 0 until UnoRules.HAND_SIZE) {
            for (h in hands) dealt += h[r]
        }
        return (dealt + first + draws).reversed()
    }
}
