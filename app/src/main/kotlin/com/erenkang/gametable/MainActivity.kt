package com.erenkang.gametable

import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.erenkang.gametable.game.AppScreen
import com.erenkang.gametable.game.GameViewModel
import com.erenkang.gametable.game.Role
import com.erenkang.gametable.net.Permissions
import com.erenkang.gametable.net.TransportKind
import com.erenkang.gametable.ui.DiscoverScreen
import com.erenkang.gametable.ui.GameScreen
import com.erenkang.gametable.ui.HomeScreen
import com.erenkang.gametable.ui.LobbyScreen
import com.erenkang.gametable.ui.theme.GametableTheme

class MainActivity : ComponentActivity() {

    private val viewModel: GameViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        setContent {
            GametableTheme {
                AppRoot(viewModel)
            }
        }
    }
}

@Composable
private fun AppRoot(viewModel: GameViewModel) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val snackbar = remember { SnackbarHostState() }

    val adapter: BluetoothAdapter? = remember {
        (context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager)?.adapter
    }

    // Pending action awaiting a system dialog result.
    var pendingPermission by remember { mutableStateOf<Pair<Role, TransportKind>?>(null) }
    var pendingHostBt by remember { mutableStateOf(false) }
    var pendingJoinBt by remember { mutableStateOf(false) }

    fun proceed(role: Role, kind: TransportKind) {
        when {
            kind == TransportKind.BLUETOOTH && role == Role.HOST -> pendingHostBt = true
            kind == TransportKind.BLUETOOTH && role == Role.CLIENT -> {
                if (adapter?.isEnabled != true) pendingJoinBt = true else viewModel.browseJoin(kind)
            }
            role == Role.HOST -> viewModel.hostGame(kind)
            else -> viewModel.browseJoin(kind)
        }
    }

    val discoverableLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) {
        if (pendingHostBt) {
            pendingHostBt = false
            viewModel.hostGame(TransportKind.BLUETOOTH)
        }
    }

    val enableBtLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) {
        if (pendingJoinBt) {
            pendingJoinBt = false
            viewModel.browseJoin(TransportKind.BLUETOOTH)
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { result ->
        val granted = result.values.all { it }
        val pending = pendingPermission
        pendingPermission = null
        if (granted && pending != null) {
            proceed(pending.first, pending.second)
        } else if (!granted) {
            viewModel.consumeError()
        }
    }

    // Fire the Bluetooth system dialogs once their pending flag is set.
    LaunchedEffect(pendingHostBt) {
        if (pendingHostBt) {
            val intent = Intent(BluetoothAdapter.ACTION_REQUEST_DISCOVERABLE)
                .putExtra(BluetoothAdapter.EXTRA_DISCOVERABLE_DURATION, 300)
            discoverableLauncher.launch(intent)
        }
    }
    LaunchedEffect(pendingJoinBt) {
        if (pendingJoinBt) {
            enableBtLauncher.launch(Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE))
        }
    }

    fun start(role: Role, kind: TransportKind) {
        val perms = Permissions.forKind(kind)
        if (perms.isEmpty() || Permissions.allGranted(context, perms)) {
            proceed(role, kind)
        } else {
            pendingPermission = role to kind
            permissionLauncher.launch(perms)
        }
    }

    // Surface toasts and errors.
    LaunchedEffect(state.toast) {
        state.toast?.let {
            snackbar.showSnackbar(it)
            viewModel.consumeToast()
        }
    }
    LaunchedEffect(state.error) {
        state.error?.let {
            snackbar.showSnackbar(it)
            viewModel.consumeError()
        }
    }

    BackHandler(enabled = state.screen != AppScreen.HOME) {
        viewModel.leaveToHome()
    }

    Scaffold(snackbarHost = { SnackbarHost(snackbar) }) { padding ->
        val screenModifier = Modifier.fillMaxSize().padding(padding)
        when (state.screen) {
            AppScreen.HOME -> HomeScreen(
                name = state.playerName,
                onNameChange = viewModel::setName,
                onHost = { start(Role.HOST, it) },
                onJoin = { start(Role.CLIENT, it) },
                modifier = screenModifier,
            )

            AppScreen.DISCOVER -> DiscoverScreen(
                kind = state.transport ?: TransportKind.LAN,
                discovering = state.discovering,
                connecting = state.connecting,
                endpoints = state.discovered,
                onJoin = viewModel::joinEndpoint,
                onManual = viewModel::joinManualLan,
                onBack = viewModel::leaveToHome,
                modifier = screenModifier,
            )

            AppScreen.LOBBY -> LobbyScreen(
                players = state.lobby,
                isHost = state.isHost,
                canStart = state.canStart,
                transport = state.transport,
                hostAddressHint = state.hostAddressHint,
                onStart = viewModel::startGame,
                onLeave = viewModel::leaveToHome,
                modifier = screenModifier,
            )

            AppScreen.GAME -> {
                val view = state.view
                if (view == null) {
                    Text("Yükleniyor…", modifier = screenModifier.padding(24.dp))
                } else {
                    GameScreen(
                        view = view,
                        isHost = state.isHost,
                        onPlay = viewModel::play,
                        onDraw = viewModel::draw,
                        onPass = viewModel::pass,
                        onCallUno = viewModel::callUno,
                        onCatchUno = viewModel::catchUno,
                        onRespondWd4 = viewModel::respondWildFour,
                        onChooseStartColor = viewModel::chooseColor,
                        onNextRound = viewModel::nextRound,
                        onBackToLobby = viewModel::backToLobby,
                        onLeave = viewModel::leaveToHome,
                        modifier = screenModifier,
                    )
                }
            }
        }
    }
}
