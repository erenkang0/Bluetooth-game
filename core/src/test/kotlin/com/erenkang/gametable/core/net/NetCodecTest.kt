package com.erenkang.gametable.core.net

import com.erenkang.gametable.core.uno.CardColor
import com.erenkang.gametable.core.uno.UnoAction
import com.erenkang.gametable.core.uno.UnoEngine
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class NetCodecTest {

    private fun roundTrip(message: NetMessage): NetMessage {
        val line = NetCodec.encode(message)
        assertTrue('\n' !in line, "encoded message must be a single line")
        return NetCodec.decode(line) ?: error("failed to decode: $line")
    }

    @Test
    fun `hello survives a round trip`() {
        val out = roundTrip(NetMessage.Hello(name = "Eren")) as NetMessage.Hello
        assertEquals("Eren", out.name)
        assertEquals(NetMessage.PROTOCOL_VERSION, out.protocol)
    }

    @Test
    fun `all action variants survive a round trip`() {
        val actions = listOf(
            UnoAction.Play(cardId = 42, chosenColor = CardColor.BLUE),
            UnoAction.Play(cardId = 7),
            UnoAction.Draw,
            UnoAction.Pass,
            UnoAction.CallUno,
            UnoAction.CatchUno,
            UnoAction.RespondWildFour(challenge = true),
            UnoAction.ChooseColor(CardColor.GREEN),
        )
        for (action in actions) {
            val out = roundTrip(NetMessage.Action(action)) as NetMessage.Action
            assertEquals(action, out.action)
        }
    }

    @Test
    fun `a full view and its events survive a round trip`() {
        val engine = UnoEngine(
            listOf(
                UnoEngine.UnoPlayer("p0", "Ann", isHost = true),
                UnoEngine.UnoPlayer("p1", "Bob"),
            ),
            seed = 99,
        )
        val view = engine.viewFor("p0")
        val events = engine.drainEvents()
        val out = roundTrip(NetMessage.View(view, events)) as NetMessage.View
        assertEquals(view.yourId, out.view.yourId)
        assertEquals(view.yourHand.size, out.view.yourHand.size)
        assertEquals(view.players.size, out.view.players.size)
        assertEquals(view.phase, out.view.phase)
        assertEquals(events.size, out.events.size)
    }

    @Test
    fun `garbage decodes to null instead of throwing`() {
        assertNull(NetCodec.decode("this is not json"))
        assertNull(NetCodec.decode("{\"type\":\"unknownType\"}"))
    }
}
