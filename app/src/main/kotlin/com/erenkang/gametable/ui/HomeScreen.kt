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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.erenkang.gametable.core.uno.Card as UnoCard
import com.erenkang.gametable.core.uno.CardColor
import com.erenkang.gametable.core.uno.CardKind
import com.erenkang.gametable.net.TransportKind

@Composable
fun HomeScreen(
    name: String,
    onNameChange: (String) -> Unit,
    onHost: (TransportKind) -> Unit,
    onJoin: (TransportKind) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(Modifier.height(16.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            UnoCardView(UnoCard(0, CardKind.NUMBER, CardColor.RED, 7), Modifier.size(52.dp, 78.dp))
            UnoCardView(UnoCard(1, CardKind.WILD), Modifier.size(52.dp, 78.dp))
            UnoCardView(UnoCard(2, CardKind.DRAW_TWO, CardColor.BLUE), Modifier.size(52.dp, 78.dp))
        }
        Spacer(Modifier.height(20.dp))
        Text(
            "UNO Masası",
            style = MaterialTheme.typography.headlineLarge,
            fontWeight = FontWeight.Black,
            color = MaterialTheme.colorScheme.onBackground,
        )
        Text(
            "2-4 oyuncu • Bluetooth veya Wi-Fi",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onBackground,
        )
        Spacer(Modifier.height(28.dp))

        OutlinedTextField(
            value = name,
            onValueChange = onNameChange,
            label = { Text("Takma adın") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )

        Spacer(Modifier.height(24.dp))

        SectionCard(title = "Masa Kur", subtitle = "Sunucu ol, arkadaşların sana bağlansın") {
            Button(
                onClick = { onHost(TransportKind.BLUETOOTH) },
                modifier = Modifier.fillMaxWidth(),
            ) { Text("Bluetooth ile kur") }
            Spacer(Modifier.height(8.dp))
            Button(
                onClick = { onHost(TransportKind.LAN) },
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondary),
            ) { Text("Wi-Fi / LAN ile kur") }
        }

        Spacer(Modifier.height(16.dp))

        SectionCard(title = "Masaya Katıl", subtitle = "Kurulu bir masaya bağlan") {
            OutlinedButton(
                onClick = { onJoin(TransportKind.BLUETOOTH) },
                modifier = Modifier.fillMaxWidth(),
            ) { Text("Bluetooth ile katıl") }
            Spacer(Modifier.height(8.dp))
            OutlinedButton(
                onClick = { onJoin(TransportKind.LAN) },
                modifier = Modifier.fillMaxWidth(),
            ) { Text("Wi-Fi / LAN ile katıl") }
        }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun SectionCard(
    title: String,
    subtitle: String,
    content: @Composable () -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    ) {
        Column(Modifier.padding(16.dp)) {
            Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Text(subtitle, style = MaterialTheme.typography.bodySmall)
            Spacer(Modifier.height(12.dp))
            content()
        }
    }
}
