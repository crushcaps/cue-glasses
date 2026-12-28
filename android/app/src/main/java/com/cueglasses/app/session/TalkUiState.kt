package com.cueglasses.app.session

import com.cueglasses.app.dat.DatStatus
import com.cueglasses.app.routing.RouteDecision
import com.cueglasses.app.settings.AppSettings

enum class TalkPhase {
    IDLE,
    LISTENING,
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
    val connectionMessage: String? = null,
    val audioMessage: String? = null,
    val showSettings: Boolean = false,
)
