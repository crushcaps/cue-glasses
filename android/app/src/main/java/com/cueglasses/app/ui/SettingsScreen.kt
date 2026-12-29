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
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    state: TalkUiState,
    onBack: () -> Unit,
    onSave: (AppSettings) -> Unit,
    onTestConnection: () -> Unit,
    onTestAudio: () -> Unit,
    onRegisterDat: () -> Unit,
    onRequestCameraPermission: () -> Unit,
    onEngineSelected: (String) -> Unit,
    onVoiceRemembered: (String, String) -> Unit,
    onPreviewVoice: (String, String) -> Unit,
    onCheckUpdates: () -> Unit,
    onInstallUpdate: () -> Unit,
) {
    var cloudUrl by remember(state.settings.cloudRelayUrl) { mutableStateOf(state.settings.cloudRelayUrl) }
    var apiToken by remember(state.settings.apiToken) { mutableStateOf(state.settings.apiToken) }
    var homeSsid by remember(state.settings.homeWifiSsid) { mutableStateOf(state.settings.homeWifiSsid) }
    var localUrl by remember(state.settings.localMiniPcUrl) { mutableStateOf(state.settings.localMiniPcUrl) }
    var autoRoute by remember(state.settings.autoRouteLocal) { mutableStateOf(state.settings.autoRouteLocal) }
    var ttsEngine by remember(state.settings.ttsEngine) { mutableStateOf(state.settings.ttsEngine) }
    var ttsVoice by remember(state.settings.ttsVoice) { mutableStateOf(state.settings.ttsVoice) }
    var engineMenuOpen by remember { mutableStateOf(false) }
    var voiceMenuOpen by remember { mutableStateOf(false) }
    val helper = MaterialTheme.colorScheme.onSurfaceVariant
    val busy = state.phase.name != "IDLE" && state.phase.name != "ERROR"

    LaunchedEffect(ttsEngine) {
        onEngineSelected(ttsEngine)
    }

    val engineLabel = state.ttsEngines.firstOrNull { it.name == ttsEngine }?.label
        ?: if (ttsEngine.isBlank()) "Phone default" else ttsEngine
    val voiceLabel = when {
        ttsVoice.isBlank() -> "Automatic · best offline voice on this phone"
        else -> state.ttsVoices.firstOrNull { it.name == ttsVoice }?.label ?: ttsVoice
    }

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
                Icon(
                    Icons.AutoMirrored.Outlined.ArrowBack,
                    contentDescription = "Back",
                    tint = MaterialTheme.colorScheme.onBackground,
                )
            }
            Text("Settings", fontSize = 26.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onBackground)
        }

        CueOutlinedTextField(
            value = cloudUrl,
            onValueChange = { cloudUrl = it },
            label = "Cloud Relay URL",
            placeholder = "https://your-relay.vercel.app",
        )
        CueOutlinedTextField(
            value = apiToken,
            onValueChange = { apiToken = it },
            label = "API Token",
            visualTransformation = PasswordVisualTransformation(),
        )
        CueOutlinedTextField(
            value = homeSsid,
            onValueChange = { homeSsid = it },
            label = "Home Wi-Fi SSID",
        )
        CueOutlinedTextField(
            value = localUrl,
            onValueChange = { localUrl = it },
            label = "Local Mini-PC URL",
            placeholder = "http://192.168.1.20:8787",
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                Text("Auto-route to Local Server when on Home Wi-Fi", fontWeight = FontWeight.Medium, color = MaterialTheme.colorScheme.onBackground)
                Text(
                    "Falls back to Vercel when away or if the local server is unreachable.",
                    color = helper,
                    fontSize = 14.sp,
                )
            }
            Switch(
                checked = autoRoute,
                onCheckedChange = { autoRoute = it },
                colors = SwitchDefaults.colors(
                    checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
                    checkedTrackColor = MaterialTheme.colorScheme.primary,
                    uncheckedThumbColor = MaterialTheme.colorScheme.onSurface,
                    uncheckedTrackColor = MaterialTheme.colorScheme.surfaceVariant,
                    uncheckedBorderColor = MaterialTheme.colorScheme.outline,
                ),
            )
        }

        Text("Spoken replies", fontWeight = FontWeight.SemiBold, fontSize = 18.sp, color = MaterialTheme.colorScheme.onBackground)
        Text(
            "Uses the text-to-speech engines already installed on this phone. No paid voice service.",
            color = helper,
            fontSize = 14.sp,
        )

        ExposedDropdownMenuBox(expanded = engineMenuOpen, onExpandedChange = { engineMenuOpen = it }) {
            CueOutlinedTextField(
                value = engineLabel,
                onValueChange = {},
                label = "Speech engine",
                readOnly = true,
                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = engineMenuOpen) },
                modifier = Modifier.menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable),
            )
            ExposedDropdownMenu(
                expanded = engineMenuOpen,
                onDismissRequest = { engineMenuOpen = false },
                containerColor = MaterialTheme.colorScheme.surfaceContainer,
            ) {
                DropdownMenuItem(
                    text = { Text("Phone default", color = MaterialTheme.colorScheme.onSurface) },
                    onClick = {
                        ttsEngine = ""
                        ttsVoice = ""
                        onVoiceRemembered("", "")
                        engineMenuOpen = false
                    },
                )
                state.ttsEngines.forEach { engine ->
                    DropdownMenuItem(
                        text = { Text(engine.label, color = MaterialTheme.colorScheme.onSurface) },
                        onClick = {
                            ttsEngine = engine.name
                            ttsVoice = ""
                            onVoiceRemembered(engine.name, "")
                            engineMenuOpen = false
                        },
                    )
                }
            }
        }

        ExposedDropdownMenuBox(expanded = voiceMenuOpen, onExpandedChange = { voiceMenuOpen = it }) {
            CueOutlinedTextField(
                value = voiceLabel,
                onValueChange = {},
                label = "Voice",
                readOnly = true,
                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = voiceMenuOpen) },
                modifier = Modifier.menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable),
            )
            ExposedDropdownMenu(
                expanded = voiceMenuOpen,
                onDismissRequest = { voiceMenuOpen = false },
                containerColor = MaterialTheme.colorScheme.surfaceContainer,
            ) {
                DropdownMenuItem(
                    text = { Text("Automatic · best offline voice on this phone", color = MaterialTheme.colorScheme.onSurface) },
                    onClick = {
                        ttsVoice = ""
                        onVoiceRemembered(ttsEngine, "")
                        voiceMenuOpen = false
                    },
                )
                state.ttsVoices.forEach { voice ->
                    DropdownMenuItem(
                        text = { Text(voice.label, color = MaterialTheme.colorScheme.onSurface) },
                        onClick = {
                            ttsVoice = voice.name
                            onVoiceRemembered(ttsEngine, voice.name)
                            voiceMenuOpen = false
                        },
                    )
                }
            }
        }

        CueOutlinedButton(onClick = { onPreviewVoice(ttsEngine, ttsVoice) }, modifier = Modifier.fillMaxWidth()) {
            Text("Preview voice")
        }

        CueButton(
            onClick = {
                onSave(
                    AppSettings(
                        cloudRelayUrl = cloudUrl,
                        apiToken = apiToken,
                        homeWifiSsid = homeSsid,
                        localMiniPcUrl = localUrl,
                        autoRouteLocal = autoRoute,
                        ttsEngine = ttsEngine,
                        ttsVoice = ttsVoice,
                    ),
                )
            },
            modifier = Modifier.fillMaxWidth(),
        ) { Text("Save") }

        CueOutlinedButton(onClick = onTestConnection, modifier = Modifier.fillMaxWidth()) {
            Text("Test Connection")
        }
        CueOutlinedButton(onClick = onTestAudio, modifier = Modifier.fillMaxWidth()) {
            Text("Test Glasses Audio")
        }
        CueOutlinedButton(onClick = onRegisterDat, modifier = Modifier.fillMaxWidth()) {
            Text("Register with Meta AI")
        }
        CueOutlinedButton(onClick = onRequestCameraPermission, modifier = Modifier.fillMaxWidth()) {
            Text("Allow glasses camera")
        }

        Text("App updates", fontWeight = FontWeight.SemiBold, fontSize = 18.sp, color = MaterialTheme.colorScheme.onBackground)
        Text(
            "Current version ${state.update.currentVersionName} (${state.update.currentVersionCode})",
            color = MaterialTheme.colorScheme.onBackground,
        )
        Text(
            "Checks GitHub releases automatically. Updates install in place and keep settings.",
            color = helper,
            fontSize = 14.sp,
        )
        CueOutlinedButton(
            onClick = onCheckUpdates,
            enabled = !state.update.checking && !state.update.downloading,
            modifier = Modifier.fillMaxWidth(),
        ) { Text(if (state.update.checking) "Checking…" else "Check for updates") }
        if (state.update.available != null) {
            if (state.update.downloading) {
                LinearProgressIndicator(
                    progress = { state.update.progress ?: 0f },
                    modifier = Modifier.fillMaxWidth(),
                    color = MaterialTheme.colorScheme.primary,
                    trackColor = MaterialTheme.colorScheme.surfaceVariant,
                )
            }
            CueButton(
                onClick = onInstallUpdate,
                enabled = !busy && !state.update.downloading,
                modifier = Modifier.fillMaxWidth(),
            ) { Text(if (state.update.downloading) "Downloading…" else "Download and install ${state.update.available.manifest.versionName}") }
        }
        if (busy) {
            Text("Finish talking to Cue before installing an update.", color = helper, fontSize = 14.sp)
        }
        state.update.message?.let { Text(it, color = MaterialTheme.colorScheme.primary) }

        state.connectionMessage?.let { Text(it, color = MaterialTheme.colorScheme.primary) }
        state.audioMessage?.let { Text(it, color = MaterialTheme.colorScheme.primary) }
        Text(
            "DAT: ${state.dat.registrationLabel}. ${state.voiceInvocationStatus}. Allow the glasses camera here before using “look at this”.",
            color = helper,
            fontSize = 14.sp,
        )
    }
}
