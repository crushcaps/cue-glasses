package com.cueglasses.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cueglasses.app.session.TalkPhase
import com.cueglasses.app.session.TalkUiState
import com.cueglasses.app.ui.theme.CueDarkHome
import com.cueglasses.app.ui.theme.CueLightHome

@Composable
fun MainScreen(
    state: TalkUiState,
    onTalk: () -> Unit,
    onOpenSettings: () -> Unit,
    onInstallUpdate: () -> Unit,
) {
    val routeLabel = state.route?.label ?: "Cloud Relay"
    val homeColor = if (isSystemInDarkTheme()) CueDarkHome else CueLightHome
    val routeColor = if (state.route?.label == "Home Local") homeColor else MaterialTheme.colorScheme.primary
    val busy = state.phase == TalkPhase.LISTENING ||
        state.phase == TalkPhase.CAPTURING ||
        state.phase == TalkPhase.THINKING ||
        state.phase == TalkPhase.SPEAKING
    val helper = MaterialTheme.colorScheme.onSurfaceVariant

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(20.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column {
                Text("Cue Glasses", fontSize = 28.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onBackground)
                Text(
                    text = if (state.glassesConnected) {
                        state.glassesName ?: "Glasses connected"
                    } else {
                        "Glasses not linked"
                    },
                    color = helper,
                )
            }
            IconButton(onClick = onOpenSettings) {
                Icon(
                    Icons.Outlined.Settings,
                    contentDescription = "Settings",
                    tint = MaterialTheme.colorScheme.onBackground,
                )
            }
        }

        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(999.dp))
                .background(MaterialTheme.colorScheme.surface)
                .padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(10.dp)
                    .clip(CircleShape)
                    .background(routeColor),
            )
            Text(routeLabel, fontWeight = FontWeight.Medium, color = MaterialTheme.colorScheme.onSurface)
            Text("· ${state.statusLine}", color = helper)
        }

        if (!busy && state.update.available != null) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .background(MaterialTheme.colorScheme.surface)
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    "Update available: ${state.update.available.manifest.versionName}",
                    color = MaterialTheme.colorScheme.onSurface,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    "Installs in place and keeps your settings.",
                    color = helper,
                    fontSize = 14.sp,
                )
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
                    enabled = !state.update.downloading,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(if (state.update.downloading) "Downloading…" else "Download and install")
                }
                state.update.message?.let { Text(it, color = MaterialTheme.colorScheme.primary) }
            }
        }

        Button(
            onClick = onTalk,
            modifier = Modifier
                .fillMaxWidth()
                .height(168.dp),
            shape = RoundedCornerShape(28.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                disabledContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                disabledContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
            ),
        ) {
            Text(
                text = when (state.phase) {
                    TalkPhase.LISTENING -> "Listening… tap to stop"
                    TalkPhase.CAPTURING -> "Taking a photo… tap to stop"
                    TalkPhase.THINKING -> "Asking Cue… tap to stop"
                    TalkPhase.SPEAKING -> "Speaking… tap to stop"
                    else -> "Tap to Talk"
                },
                fontSize = 28.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
            )
        }

        TranscriptCard(title = "You", body = state.transcript.ifBlank { "Your question will appear here." })
        TranscriptCard(title = "Cue", body = state.reply.ifBlank { "Cue's spoken reply will appear here." })

        Text(
            text = "DAT ${state.dat.registrationLabel} · ${state.dat.deviceCount} device(s) · ${state.voiceInvocationStatus}",
            color = helper,
            fontSize = 14.sp,
        )
        Text(
            text = "Say “Hey Meta, start Cue Glasses”, or tap to talk. After a reply, speak again or say stop.",
            color = helper,
            fontSize = 14.sp,
        )
        Spacer(Modifier.height(12.dp))
    }
}

@Composable
private fun TranscriptCard(title: String, body: String) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(MaterialTheme.colorScheme.surface)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(title, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold)
        Text(body, fontSize = 18.sp, lineHeight = 24.sp, color = MaterialTheme.colorScheme.onSurface)
    }
}
