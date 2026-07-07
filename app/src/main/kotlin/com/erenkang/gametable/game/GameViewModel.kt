package com.erenkang.gametable.game

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.erenkang.gametable.core.net.LobbyPlayer
import com.erenkang.gametable.core.net.NetLink
import com.erenkang.gametable.core.session.ClientSession
import com.erenkang.gametable.core.session.HostSession
import com.erenkang.gametable.core.uno.CardColor
import com.erenkang.gametable.core.uno.UnoAction
import com.erenkang.gametable.core.uno.UnoEvent
import com.erenkang.gametable.core.uno.UnoView
import com.erenkang.gametable.net.BluetoothTransport
import com.erenkang.gametable.net.Endpoint
import com.erenkang.gametable.net.GameTransport
import com.erenkang.gametable.net.LanTransport
import com.erenkang.gametable.net.RawConnection
import com.erenkang.gametable.net.SocketLink
import com.erenkang.gametable.net.TransportKind
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Bridges the transports and the transport-agnostic host/client sessions to the
 * Compose UI. Everything here runs on the main thread: transports marshal their
 * callbacks to it, and the sessions require single-threaded access.
 */
class GameViewModel(app: Application) : AndroidViewModel(app) {

    private val _state = MutableStateFlow(UiState())
    val state: StateFlow<UiState> = _state.asStateFlow()

    private val bluetooth = BluetoothTransport(app)
    private val lan = LanTransport(app)

    private var transport: GameTransport? = null
    private var hostSession: HostSession? = null
    private var clientSession: ClientSession? = null
    private var discoveryJob: Job? = null

    // -------------------------------------------------------------- home input

    fun setName(name: String) {
        _state.update { it.copy(playerName = name.take(20)) }
    }

    fun consumeToast() = _state.update { it.copy(toast = null) }
    fun consumeError() = _state.update { it.copy(error = null) }

    private fun transportFor(kind: TransportKind): GameTransport = when (kind) {
        TransportKind.BLUETOOTH -> bluetooth
        TransportKind.LAN -> lan
    }

    // ------------------------------------------------------------------ hosting

    fun hostGame(kind: TransportKind) {
        val name = _state.value.playerName.ifBlank { "Oyuncu" }
        val t = transportFor(kind)
        if (!t.isAvailable()) {
            _state.update { it.copy(error = availabilityError(kind)) }
            return
        }
        transport = t
        val session = HostSession(hostName = name, listener = hostListener)
        hostSession = session
        _state.update {
            it.copy(
                screen = AppScreen.LOBBY,
                role = Role.HOST,
                transport = kind,
                isHost = true,
                myPlayerId = session.hostId,
                lobby = session.lobbyPlayers(),
                hostAddressHint = (t as? LanTransport)?.hostAddressHint(),
            )
        }
        t.startHost(
            scope = viewModelScope,
            onConnection = { raw -> onHostConnection(raw) },
            onError = { msg -> _state.update { s -> s.copy(error = msg) } },
        )
    }

    private fun onHostConnection(raw: RawConnection) {
        val session = hostSession ?: return
        val link: NetLink = SocketLink(
            id = raw.id,
            closeable = raw.closeable,
            input = raw.input,
            output = raw.output,
            scope = viewModelScope,
            onLine = { linkId, line -> hostSession?.lineReceived(linkId, line) },
            onClosed = { linkId -> hostSession?.linkClosed(linkId) },
        )
        session.linkOpened(link)
        (link as SocketLink).start()
    }

    fun startGame() {
        val session = hostSession ?: return
        val error = session.startGame()
        if (error != null) {
            _state.update { it.copy(error = error) }
        }
    }

    fun nextRound() {
        hostSession?.nextRound()
    }

    fun backToLobby() {
        hostSession?.backToLobby()
    }

    // ------------------------------------------------------------------ joining

    fun browseJoin(kind: TransportKind) {
        val t = transportFor(kind)
        if (!t.isAvailable()) {
            _state.update { it.copy(error = availabilityError(kind)) }
            return
        }
        transport = t
        _state.update {
            it.copy(
                screen = AppScreen.DISCOVER,
                role = Role.CLIENT,
                transport = kind,
                isHost = false,
                discovering = true,
                discovered = emptyList(),
            )
        }
        discoveryJob?.cancel()
        discoveryJob = viewModelScope.launch {
            t.discovered().collect { list ->
                _state.update { it.copy(discovered = list) }
            }
        }
        t.startDiscovery(
            scope = viewModelScope,
            onError = { msg -> _state.update { s -> s.copy(error = msg) } },
        )
    }

    fun joinEndpoint(endpoint: Endpoint) {
        val t = transport ?: return
        t.stopDiscovery()
        val name = _state.value.playerName.ifBlank { "Oyuncu" }
        val session = ClientSession(playerName = name, listener = clientListener)
        clientSession = session
        _state.update { it.copy(connecting = true) }
        t.connect(
            endpoint = endpoint,
            scope = viewModelScope,
            onConnection = { raw -> onClientConnection(raw) },
            onError = { msg ->
                _state.update { it.copy(connecting = false, error = msg) }
            },
        )
    }

    fun joinManualLan(text: String) {
        val endpoint = LanTransport.endpointFor(text)
        if (endpoint == null) {
            _state.update { it.copy(error = "Geçersiz adres") }
            return
        }
        joinEndpoint(endpoint)
    }

    private fun onClientConnection(raw: RawConnection) {
        val session = clientSession ?: return
        val link: NetLink = SocketLink(
            id = raw.id,
            closeable = raw.closeable,
            input = raw.input,
            output = raw.output,
            scope = viewModelScope,
            onLine = { _, line -> clientSession?.lineReceived(line) },
            onClosed = { _ -> clientSession?.linkClosed() },
        )
        _state.update { it.copy(connecting = false) }
        session.attach(link)
        (link as SocketLink).start()
    }

    // ------------------------------------------------------------------ actions

    fun play(cardId: Int, color: CardColor? = null) = dispatch(UnoAction.Play(cardId, color))
    fun draw() = dispatch(UnoAction.Draw)
    fun pass() = dispatch(UnoAction.Pass)
    fun callUno() = dispatch(UnoAction.CallUno)
    fun catchUno() = dispatch(UnoAction.CatchUno)
    fun respondWildFour(challenge: Boolean) = dispatch(UnoAction.RespondWildFour(challenge))
    fun chooseColor(color: CardColor) = dispatch(UnoAction.ChooseColor(color))

    private fun dispatch(action: UnoAction) {
        if (_state.value.isHost) {
            hostSession?.localAction(action)
        } else {
            clientSession?.send(action)
        }
    }

    // -------------------------------------------------------------- leaving

    fun leaveToHome() {
        teardown()
        _state.value = UiState(playerName = _state.value.playerName)
    }

    private fun teardown() {
        discoveryJob?.cancel()
        discoveryJob = null
        hostSession?.shutdown()
        clientSession?.close()
        hostSession = null
        clientSession = null
        bluetooth.shutdown()
        lan.shutdown()
        transport = null
    }

    override fun onCleared() {
        teardown()
        super.onCleared()
    }

    private fun availabilityError(kind: TransportKind): String = when (kind) {
        TransportKind.BLUETOOTH -> "Bluetooth kapalı. Lütfen açın."
        TransportKind.LAN -> "Wi-Fi kullanılamıyor."
    }

    // -------------------------------------------------------------- listeners

    private val hostListener = object : HostSession.Listener {
        override fun onLobbyChanged(players: List<LobbyPlayer>) {
            _state.update { it.copy(lobby = players) }
        }

        override fun onLocalView(view: UnoView, events: List<UnoEvent>) {
            _state.update {
                it.copy(
                    screen = AppScreen.GAME,
                    view = view,
                    toast = eventToast(events) ?: it.toast,
                )
            }
        }

        override fun onLocalRejected(reason: String) {
            _state.update { it.copy(toast = reason) }
        }

        override fun onBackToLobby() {
            _state.update { it.copy(screen = AppScreen.LOBBY, view = null) }
        }
    }

    private val clientListener = object : ClientSession.Listener {
        override fun onWelcome(playerId: String) {
            _state.update { it.copy(screen = AppScreen.LOBBY, myPlayerId = playerId, connecting = false) }
        }

        override fun onLobby(players: List<LobbyPlayer>) {
            _state.update { it.copy(lobby = players) }
        }

        override fun onView(view: UnoView, events: List<UnoEvent>) {
            _state.update {
                it.copy(
                    screen = AppScreen.GAME,
                    view = view,
                    toast = eventToast(events) ?: it.toast,
                )
            }
        }

        override fun onRejected(reason: String) {
            _state.update { it.copy(toast = reason) }
        }

        override fun onKicked(reason: String) {
            teardown()
            _state.value = UiState(playerName = _state.value.playerName, error = reason)
        }

        override fun onBackToLobby() {
            _state.update { it.copy(screen = AppScreen.LOBBY, view = null) }
        }

        override fun onDisconnected() {
            teardown()
            _state.value = UiState(
                playerName = _state.value.playerName,
                error = "Sunucuyla bağlantı koptu",
            )
        }
    }

    private fun eventToast(events: List<UnoEvent>): String? {
        // Surface the most interesting single event as a short status line.
        events.forEach { e ->
            when (e) {
                is UnoEvent.UnoCalled -> return "UNO!"
                is UnoEvent.UnoCaught -> return "UNO yakalandı! +2 kart ceza"
                is UnoEvent.WildFourChallenged ->
                    return if (e.guilty) "İtiraz haklı! +4 kart" else "İtiraz başarısız! +6 kart"
                is UnoEvent.RoundEnded -> return "El bitti (+${e.points} puan)"
                is UnoEvent.GameEnded -> return "Oyun bitti!"
                else -> {}
            }
        }
        return null
    }
}
