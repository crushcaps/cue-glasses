package com.cueglasses.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cueglasses.app.session.TalkUiState
import com.cueglasses.app.settings.AppSettings

@Composable
fun SettingsScreen(
    state: TalkUiState,
    onBack: () -> Unit,
    onSave: (AppSettings) -> Unit,
    onTestConnection: () -> Unit,
    onTestAudio: () -> Unit,
    onRegisterDat: () -> Unit,
) {
    var cloudUrl by remember(state.settings.cloudRelayUrl) { mutableStateOf(state.settings.cloudRelayUrl) }
    var apiToken by remember(state.settings.apiToken) { mutableStateOf(state.settings.apiToken) }
    var homeSsid by remember(state.settings.homeWifiSsid) { mutableStateOf(state.settings.homeWifiSsid) }
    var localUrl by remember(state.settings.localMiniPcUrl) { mutableStateOf(state.settings.localMiniPcUrl) }
    var autoRoute by remember(state.settings.autoRouteLocal) { mutableStateOf(state.settings.autoRouteLocal) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(20.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back")
            }
            Text("Settings", fontSize = 26.sp, fontWeight = FontWeight.SemiBold)
        }

        OutlinedTextField(
            value = cloudUrl,
            onValueChange = { cloudUrl = it },
            label = { Text("Cloud Relay URL") },
            placeholder = { Text("https://your-relay.vercel.app") },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
        )
        OutlinedTextField(
            value = apiToken,
            onValueChange = { apiToken = it },
            label = { Text("API Token") },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            visualTransformation = PasswordVisualTransformation(),
        )
        OutlinedTextField(
            value = homeSsid,
            onValueChange = { homeSsid = it },
            label = { Text("Home Wi-Fi SSID") },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
        )
        OutlinedTextField(
            value = localUrl,
            onValueChange = { localUrl = it },
            label = { Text("Local Mini-PC URL") },
            placeholder = { Text("http://192.168.1.20:8787") },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                Text("Auto-route to Local Server when on Home Wi-Fi", fontWeight = FontWeight.Medium)
                Text(
                    "Falls back to Vercel when away or if the local server is unreachable.",
                    color = MaterialTheme.colorScheme.secondary,
                    fontSize = 13.sp,
                )
            }
            Switch(checked = autoRoute, onCheckedChange = { autoRoute = it })
        }

        Button(
            onClick = {
                onSave(
                    AppSettings(
                        cloudRelayUrl = cloudUrl,
                        apiToken = apiToken,
                        homeWifiSsid = homeSsid,
                        localMiniPcUrl = localUrl,
                        autoRouteLocal = autoRoute,
                    ),
                )
            },
            modifier = Modifier.fillMaxWidth(),
        ) { Text("Save") }

        OutlinedButton(onClick = onTestConnection, modifier = Modifier.fillMaxWidth()) {
            Text("Test Connection")
        }
        OutlinedButton(onClick = onTestAudio, modifier = Modifier.fillMaxWidth()) {
            Text("Test Glasses Audio")
        }
        OutlinedButton(onClick = onRegisterDat, modifier = Modifier.fillMaxWidth()) {
            Text("Register with Meta AI")
        }

        state.connectionMessage?.let { Text(it, color = MaterialTheme.colorScheme.primary) }
        state.audioMessage?.let { Text(it, color = MaterialTheme.colorScheme.primary) }
        Text(
            "DAT: ${state.dat.registrationLabel}. Camera snapshots for “look at this” use this registration in Phase 1b.",
            color = MaterialTheme.colorScheme.secondary,
            fontSize = 13.sp,
        )
    }
}
