package com.erenkang.gametable.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.erenkang.gametable.net.Endpoint
import com.erenkang.gametable.net.TransportKind

@Composable
fun DiscoverScreen(
    kind: TransportKind,
    discovering: Boolean,
    connecting: Boolean,
    endpoints: List<Endpoint>,
    onJoin: (Endpoint) -> Unit,
    onManual: (String) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier.fillMaxSize().padding(20.dp)) {
        TextButton(onClick = onBack) { Text("← Geri") }
        Text(
            if (kind == TransportKind.BLUETOOTH) "Bluetooth masaları" else "Wi-Fi masaları",
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (discovering || connecting) {
                CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(8.dp))
            }
            Text(
                when {
                    connecting -> "Bağlanılıyor…"
                    discovering -> "Aranıyor…"
                    else -> "Hazır"
                },
                style = MaterialTheme.typography.bodySmall,
            )
        }

        Spacer(Modifier.height(12.dp))

        if (kind == TransportKind.LAN) {
            ManualJoin(onManual)
            Spacer(Modifier.height(12.dp))
        }

        if (endpoints.isEmpty()) {
            Text(
                if (kind == TransportKind.BLUETOOTH)
                    "Cihaz bulunamadı. Sunucunun görünür ve eşleştirilmiş olduğundan emin ol."
                else
                    "Masa bulunamadı. Aynı Wi-Fi ağında olun veya IP'yi elle girin.",
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(vertical = 12.dp),
            )
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(endpoints, key = { it.id }) { ep ->
                    EndpointRow(ep, enabled = !connecting) { onJoin(ep) }
                }
            }
        }
    }
}

@Composable
private fun EndpointRow(endpoint: Endpoint, enabled: Boolean, onClick: () -> Unit) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = enabled, onClick = onClick),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    ) {
        Column(Modifier.padding(16.dp)) {
            Text(endpoint.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            endpoint.detail?.let {
                Text(it, style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

@Composable
private fun ManualJoin(onManual: (String) -> Unit) {
    var text by remember { mutableStateOf("") }
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
        Column(Modifier.padding(16.dp)) {
            Text("Elle bağlan", fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                label = { Text("Sunucu IP (örn. 192.168.1.5)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(8.dp))
            Button(
                onClick = { onManual(text) },
                enabled = text.isNotBlank(),
                modifier = Modifier.fillMaxWidth(),
            ) { Text("Bağlan") }
        }
    }
}
