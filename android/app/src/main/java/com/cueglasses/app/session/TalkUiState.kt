package com.cueglasses.app.session

import com.cueglasses.app.audio.TtsEngineOption
import com.cueglasses.app.audio.TtsVoiceOption
import com.cueglasses.app.dat.DatStatus
import com.cueglasses.app.routing.RouteDecision
import com.cueglasses.app.settings.AppSettings
import com.cueglasses.app.update.UpdateUiState

enum class TalkPhase {
    IDLE,
    LISTENING,
    CAPTURING,
    THINKING,
    SPEAKING,
    ERROR,
}

data class TalkUiState(
    val phase: TalkPhase = TalkPhase.IDLE,
    val statusLine: String = "Ready",
    val transcript: String = "",
    val reply: String = "",
    val route: RouteDecision? = null,
    val glassesName: String? = null,
    val glassesConnected: Boolean = false,
    val bluetoothEnabled: Boolean = false,
    val settings: AppSettings = AppSettings(),
    val dat: DatStatus = DatStatus(false, false, "Not initialized", 0),
    val voiceInvocationStatus: String = "Voice invocation idle",
    val connectionMessage: String? = null,
    val audioMessage: String? = null,
    val ttsEngines: List<TtsEngineOption> = emptyList(),
    val ttsVoices: List<TtsVoiceOption> = emptyList(),
    val showSettings: Boolean = false,
    val update: UpdateUiState = UpdateUiState(),
)
