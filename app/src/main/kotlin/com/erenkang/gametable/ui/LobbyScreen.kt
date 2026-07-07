package com.erenkang.gametable.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.erenkang.gametable.core.net.LobbyPlayer
import com.erenkang.gametable.net.TransportKind
import com.erenkang.gametable.ui.theme.CardGreen

@Composable
fun LobbyScreen(
    players: List<LobbyPlayer>,
    isHost: Boolean,
    canStart: Boolean,
    transport: TransportKind?,
    hostAddressHint: String?,
    onStart: () -> Unit,
    onLeave: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier.fillMaxSize().padding(20.dp)) {
        Text(
            "Lobi",
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Black,
            color = MaterialTheme.colorScheme.onBackground,
        )
        Text(
            "${players.size}/4 oyuncu",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onBackground,
        )

        if (isHost && transport == TransportKind.LAN && hostAddressHint != null) {
            Spacer(Modifier.height(8.dp))
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Column(Modifier.padding(12.dp)) {
                    Text("Katılım adresi", fontWeight = FontWeight.Bold)
                    Text(hostAddressHint, style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Aynı Wi-Fi'daki oyuncular otomatik bulur; bulamazsa bu adresi girsinler.",
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
        }

        if (isHost && transport == TransportKind.BLUETOOTH) {
            Spacer(Modifier.height(8.dp))
            Text(
                "Diğer oyuncular \"Bluetooth ile katıl\" deyip bu cihazı seçsin.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onBackground,
            )
        }

        Spacer(Modifier.height(16.dp))

        LazyColumn(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(players, key = { it.id }) { p -> PlayerRow(p) }
        }

        Spacer(Modifier.height(12.dp))

        if (isHost) {
            Button(
                onClick = onStart,
                enabled = canStart,
                modifier = Modifier.fillMaxWidth().height(52.dp),
            ) {
                Text(if (canStart) "Oyunu Başlat" else "En az 2 oyuncu bekleniyor…")
            }
        } else {
            Text(
                "Sunucunun oyunu başlatması bekleniyor…",
                modifier = Modifier.fillMaxWidth().padding(12.dp),
                color = MaterialTheme.colorScheme.onBackground,
            )
        }
        Spacer(Modifier.height(8.dp))
        OutlinedButton(onClick = onLeave, modifier = Modifier.fillMaxWidth()) {
            Text("Ayrıl")
        }
    }
}

@Composable
private fun PlayerRow(player: LobbyPlayer) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Surface(
                shape = CircleShape,
                color = if (player.connected) CardGreen else Color.Gray,
                modifier = Modifier.size(12.dp),
            ) {}
            Spacer(Modifier.size(12.dp))
            Text(
                player.name,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f),
            )
            if (player.isHost) {
                Text("SUNUCU", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
            }
        }
    }
}
