package com.erenkang.gametable.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.erenkang.gametable.core.uno.Card
import com.erenkang.gametable.core.uno.CardColor
import com.erenkang.gametable.core.uno.UnoPhase
import com.erenkang.gametable.core.uno.UnoPlayerInfo
import com.erenkang.gametable.core.uno.UnoView
import com.erenkang.gametable.ui.theme.Gold

@Composable
fun GameScreen(
    view: UnoView,
    isHost: Boolean,
    onPlay: (cardId: Int, color: CardColor?) -> Unit,
    onDraw: () -> Unit,
    onPass: () -> Unit,
    onCallUno: () -> Unit,
    onCatchUno: () -> Unit,
    onRespondWd4: (challenge: Boolean) -> Unit,
    onChooseStartColor: (CardColor) -> Unit,
    onNextRound: () -> Unit,
    onBackToLobby: () -> Unit,
    onLeave: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val isMyTurn = view.currentPlayerId == view.yourId
    var pendingWildId by remember { mutableStateOf<Int?>(null) }

    Box(modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().padding(12.dp)) {
            TopInfoBar(view, onLeave)
            Spacer(Modifier.height(8.dp))
            OpponentsRow(view)
            Spacer(Modifier.height(8.dp))
            TableCenter(view, isMyTurn, onDraw)
            Spacer(Modifier.weight(1f))
            TurnStatus(view, isMyTurn)
            Spacer(Modifier.height(6.dp))
            ActionBar(
                view = view,
                isMyTurn = isMyTurn,
                onDraw = onDraw,
                onPass = onPass,
                onCallUno = onCallUno,
                onCatchUno = onCatchUno,
            )
            Spacer(Modifier.height(8.dp))
            HandRow(
                view = view,
                isMyTurn = isMyTurn,
                onPlay = { card ->
                    if (card.isWild) pendingWildId = card.id else onPlay(card.id, null)
                },
            )
        }

        // Wild colour picker (playing a wild card).
        pendingWildId?.let { cardId ->
            ColorPickerDialog(
                title = "Renk seç",
                onPick = { color ->
                    onPlay(cardId, color)
                    pendingWildId = null
                },
                onDismiss = { pendingWildId = null },
            )
        }

        // First-card wild: the starter must choose a colour.
        if (view.phase == UnoPhase.CHOOSE_START_COLOR && isMyTurn) {
            ColorPickerDialog(
                title = "Başlangıç rengini seç",
                onPick = onChooseStartColor,
                onDismiss = {},
                dismissable = false,
            )
        }

        // Wild Draw Four: victim may challenge.
        if (view.phase == UnoPhase.WD4_CHALLENGE && isMyTurn) {
            Wd4Dialog(onRespondWd4)
        }

        // Round / game over overlay.
        if (view.phase == UnoPhase.ROUND_OVER || view.phase == UnoPhase.GAME_OVER) {
            RoundOverOverlay(view, isHost, onNextRound, onBackToLobby, onLeave)
        }
    }
}

@Composable
private fun TopInfoBar(view: UnoView, onLeave: () -> Unit) {
    Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column {
            Text("El ${view.round}", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onBackground)
            Text(
                "Hedef ${view.targetScore} puan",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onBackground,
            )
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            ActiveColorChip(view.activeColor)
            Spacer(Modifier.width(8.dp))
            Text(
                if (view.direction == 1) "↻" else "↺",
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onBackground,
            )
            Spacer(Modifier.width(8.dp))
            TextButton(onClick = onLeave) { Text("Ayrıl") }
        }
    }
}

@Composable
private fun ActiveColorChip(color: CardColor?) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = color?.toComposeColor() ?: Color.DarkGray,
        modifier = Modifier.size(width = 40.dp, height = 24.dp),
    ) {}
}

@Composable
private fun OpponentsRow(view: UnoView) {
    val opponents = view.players.filter { it.id != view.yourId }
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceEvenly,
    ) {
        opponents.forEach { p ->
            OpponentView(
                player = p,
                isCurrent = p.id == view.currentPlayerId,
                vulnerable = p.id == view.unoVulnerableId,
            )
        }
    }
}

@Composable
private fun OpponentView(player: UnoPlayerInfo, isCurrent: Boolean, vulnerable: Boolean) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(contentAlignment = Alignment.Center) {
            // small fanned card backs
            val shown = player.cardCount.coerceAtMost(5)
            Row {
                repeat(shown.coerceAtLeast(1)) { i ->
                    UnoCardView(
                        card = null,
                        faceUp = false,
                        modifier = Modifier
                            .offset(x = (i * 8).dp)
                            .size(26.dp, 39.dp),
                    )
                }
            }
            Surface(
                shape = CircleShape,
                color = Gold,
                modifier = Modifier.offset(x = 26.dp, y = (-16).dp).size(20.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text("${player.cardCount}", style = MaterialTheme.typography.labelSmall, color = Color.Black, fontWeight = FontWeight.Bold)
                }
            }
        }
        Spacer(Modifier.height(4.dp))
        Text(
            player.name,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = if (isCurrent) FontWeight.Black else FontWeight.Normal,
            color = if (isCurrent) Gold else if (player.connected) MaterialTheme.colorScheme.onBackground else Color.Gray,
        )
        Text("${player.score} p", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onBackground)
        if (player.calledUno) {
            Text("UNO", style = MaterialTheme.typography.labelSmall, color = Gold, fontWeight = FontWeight.Black)
        } else if (vulnerable) {
            Text("● yakalanabilir", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.error)
        }
    }
}

@Composable
private fun TableCenter(view: UnoView, isMyTurn: Boolean, onDraw: () -> Unit) {
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            UnoCardView(
                card = null,
                faceUp = false,
                modifier = Modifier
                    .size(64.dp, 96.dp)
                    .clickable(enabled = isMyTurn && view.phase == UnoPhase.PLAY) { onDraw() },
            )
            Text("Deste (${view.drawPileCount})", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onBackground)
        }
        Spacer(Modifier.width(28.dp))
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            UnoCardView(card = view.topCard, faceUp = true, modifier = Modifier.size(64.dp, 96.dp))
            Text("Yığın", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onBackground)
        }
    }
}

@Composable
private fun TurnStatus(view: UnoView, isMyTurn: Boolean) {
    val text = when (view.phase) {
        UnoPhase.CHOOSE_START_COLOR ->
            if (isMyTurn) "Başlangıç rengini seç" else "Renk seçiliyor…"
        UnoPhase.WD4_CHALLENGE ->
            if (isMyTurn) "+4'e itiraz edebilirsin" else "İtiraz bekleniyor…"
        UnoPhase.DRAW_DECISION ->
            if (isMyTurn) "Çektiğin kartı oyna ya da pas geç" else "Rakip düşünüyor…"
        else -> {
            val current = view.players.firstOrNull { it.id == view.currentPlayerId }
            if (isMyTurn) "Sıra sende!" else "Sıra: ${current?.name ?: "-"}"
        }
    }
    Text(
        text,
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.Bold,
        color = if (isMyTurn) Gold else MaterialTheme.colorScheme.onBackground,
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun ActionBar(
    view: UnoView,
    isMyTurn: Boolean,
    onDraw: () -> Unit,
    onPass: () -> Unit,
    onCallUno: () -> Unit,
    onCatchUno: () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (isMyTurn && view.phase == UnoPhase.PLAY) {
            Button(onClick = onDraw, modifier = Modifier.weight(1f)) { Text("Kart Çek") }
        }
        if (isMyTurn && view.phase == UnoPhase.DRAW_DECISION) {
            OutlinedButton(onClick = onPass, modifier = Modifier.weight(1f)) { Text("Pas") }
        }
        if (view.yourHand.size <= 2) {
            Button(
                onClick = onCallUno,
                modifier = Modifier.weight(1f),
                colors = ButtonDefaults.buttonColors(containerColor = Gold, contentColor = Color.Black),
            ) { Text("UNO!") }
        }
        if (view.unoVulnerableId != null && view.unoVulnerableId != view.yourId) {
            Button(
                onClick = onCatchUno,
                modifier = Modifier.weight(1f),
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
            ) { Text("Yakala!") }
        }
    }
}

@Composable
private fun HandRow(
    view: UnoView,
    isMyTurn: Boolean,
    onPlay: (Card) -> Unit,
) {
    val playable = view.playableCardIds.toSet()
    LazyRow(
        Modifier.fillMaxWidth().height(120.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.Bottom,
    ) {
        items(view.yourHand, key = { it.id }) { card ->
            val canPlay = isMyTurn && card.id in playable
            val dim = isMyTurn && !canPlay && view.phase == UnoPhase.PLAY
            Box(
                Modifier
                    .size(72.dp, 108.dp)
                    .alpha(if (dim) 0.5f else 1f)
                    .then(
                        if (canPlay) Modifier.border(3.dp, Gold, RoundedCornerShape(10.dp)) else Modifier
                    )
                    .clickable(enabled = canPlay) { onPlay(card) },
            ) {
                UnoCardView(card = card, faceUp = true, modifier = Modifier.fillMaxSize())
            }
        }
    }
}

@Composable
private fun ColorPickerDialog(
    title: String,
    onPick: (CardColor) -> Unit,
    onDismiss: () -> Unit,
    dismissable: Boolean = true,
) {
    AlertDialog(
        onDismissRequest = { if (dismissable) onDismiss() },
        confirmButton = {},
        dismissButton = if (dismissable) {
            { TextButton(onClick = onDismiss) { Text("Vazgeç") } }
        } else null,
        title = { Text(title) },
        text = {
            Column {
                CardColor.entries.chunked(2).forEach { rowColors ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        rowColors.forEach { c ->
                            Button(
                                onClick = { onPick(c) },
                                modifier = Modifier.weight(1f).height(48.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = c.toComposeColor(), contentColor = Color.White),
                            ) { Text(c.turkishName()) }
                        }
                    }
                }
            }
        },
    )
}

@Composable
private fun Wd4Dialog(onRespond: (Boolean) -> Unit) {
    AlertDialog(
        onDismissRequest = {},
        confirmButton = {
            TextButton(onClick = { onRespond(true) }) { Text("İtiraz Et") }
        },
        dismissButton = {
            TextButton(onClick = { onRespond(false) }) { Text("Kabul et (+4 kart)") }
        },
        title = { Text("+4 oynandı") },
        text = {
            Text(
                "Rakip Joker +4 oynadı. Blöf yaptığını düşünüyorsan itiraz et: " +
                    "haklıysan o 4 kart çeker, haksızsan sen 6 kart çekersin.",
            )
        },
    )
}

@Composable
private fun RoundOverOverlay(
    view: UnoView,
    isHost: Boolean,
    onNextRound: () -> Unit,
    onBackToLobby: () -> Unit,
    onLeave: () -> Unit,
) {
    val gameOver = view.phase == UnoPhase.GAME_OVER
    val winnerId = if (gameOver) view.gameWinnerId else view.roundWinnerId
    val winner = view.players.firstOrNull { it.id == winnerId }
    Box(
        Modifier.fillMaxSize().background(Color(0xCC000000)),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surface,
            modifier = Modifier.fillMaxWidth(0.85f).padding(16.dp),
        ) {
            Column(Modifier.padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    if (gameOver) "🏆 Oyun Bitti" else "El Bitti",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Black,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    (winner?.name ?: "-") + if (gameOver) " kazandı!" else " eli aldı",
                    style = MaterialTheme.typography.titleMedium,
                )
                Spacer(Modifier.height(16.dp))
                view.players.sortedByDescending { it.score }.forEach { p ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(p.name, fontWeight = if (p.id == winnerId) FontWeight.Bold else FontWeight.Normal)
                        Text("${p.score} puan", fontWeight = if (p.id == winnerId) FontWeight.Bold else FontWeight.Normal)
                    }
                }
                Spacer(Modifier.height(20.dp))
                if (gameOver) {
                    if (isHost) {
                        Button(onClick = onBackToLobby, modifier = Modifier.fillMaxWidth()) { Text("Lobiye Dön") }
                    } else {
                        Text("Sunucu bekleniyor…")
                    }
                } else {
                    if (isHost) {
                        Button(onClick = onNextRound, modifier = Modifier.fillMaxWidth()) { Text("Sonraki El") }
                    } else {
                        Text("Sunucunun sonraki eli başlatması bekleniyor…")
                    }
                }
                Spacer(Modifier.height(8.dp))
                OutlinedButton(onClick = onLeave, modifier = Modifier.fillMaxWidth()) { Text("Ayrıl") }
            }
        }
    }
}

private fun CardColor.turkishName(): String = when (this) {
    CardColor.RED -> "Kırmızı"
    CardColor.YELLOW -> "Sarı"
    CardColor.GREEN -> "Yeşil"
    CardColor.BLUE -> "Mavi"
}
