package com.cueglasses.app.session

import android.app.Activity
import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.cueglasses.app.CueGlassesApp
import com.cueglasses.app.audio.BluetoothGlassesMonitor
import com.cueglasses.app.audio.TtsCatalog
import com.cueglasses.app.audio.TtsEngineOption
import com.cueglasses.app.audio.TtsVoiceOption
import com.cueglasses.app.relay.RelayClient
import com.cueglasses.app.routing.RouteSelector
import com.cueglasses.app.routing.WifiSsidMonitor
import com.cueglasses.app.settings.AppSettings
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class TalkViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as CueGlassesApp
    private val settingsRepository = app.settingsRepository
    private val datClient = app.datClient
    private val session = app.sessionController
    private val bluetooth = BluetoothGlassesMonitor(application)
    private val wifi = WifiSsidMonitor(application)
    private val relay = RelayClient()

    private val _uiState = MutableStateFlow(TalkUiState())
    val uiState: StateFlow<TalkUiState> = _uiState.asStateFlow()

    private var monitorJob: Job? = null

    init {
        viewModelScope.launch {
            settingsRepository.settings.collect { settings ->
                _uiState.update { it.copy(settings = settings) }
                refreshRoute()
            }
        }
        viewModelScope.launch {
            datClient.status.collect { status ->
                _uiState.update { it.copy(dat = status) }
            }
        }
        viewModelScope.launch {
            app.voiceHub.status.collect { status ->
                _uiState.update { it.copy(voiceInvocationStatus = status) }
                session.update { it.copy(voiceInvocationStatus = status) }
            }
        }
        viewModelScope.launch {
            app.updateManager.state.collect { updateState ->
                _uiState.update { it.copy(update = updateState) }
            }
        }
        viewModelScope.launch {
            session.state.collect { sessionState ->
                _uiState.update {
                    it.copy(
                        phase = sessionState.phase,
                        statusLine = sessionState.statusLine,
                        transcript = sessionState.transcript,
                        reply = sessionState.reply,
                        route = sessionState.route ?: it.route,
                    )
                }
            }
        }
        startMonitors()
    }

    fun openSettings() {
        _uiState.update { it.copy(showSettings = true) }
        loadTtsOptions(_uiState.value.settings.ttsEngine)
    }

    fun closeSettings() = _uiState.update { it.copy(showSettings = false) }

    fun saveSettings(settings: AppSettings) {
        viewModelScope.launch {
            settingsRepository.update { settings }
            _uiState.update { it.copy(showSettings = false, connectionMessage = "Settings saved") }
            refreshRoute()
        }
    }

    fun rememberVoice(engine: String, voice: String) {
        viewModelScope.launch {
            settingsRepository.update { it.copy(ttsEngine = engine, ttsVoice = voice) }
        }
    }

    fun loadTtsOptions(engine: String) {
        viewModelScope.launch {
            val engines = runCatching { TtsCatalog.engines(getApplication()) }.getOrDefault(emptyList())
            val voices = runCatching {
                TtsCatalog.voices(getApplication(), engine.ifBlank { null })
            }.getOrDefault(emptyList())
            _uiState.update { it.copy(ttsEngines = engines, ttsVoices = voices) }
        }
    }

    fun previewVoice(engine: String, voice: String) {
        if (session.isActive) {
            _uiState.update { it.copy(audioMessage = "Stop the current talk session before previewing a voice") }
            return
        }
        viewModelScope.launch {
            val draft = settingsRepository.current().copy(ttsEngine = engine, ttsVoice = voice)
            rememberVoice(engine, voice)
            val message = session.previewVoice(draft)
            _uiState.update { it.copy(audioMessage = message) }
        }
    }

    fun registerDat(activity: Activity) {
        datClient.initialize()
        datClient.startRegistration(activity)
        app.voiceHub.start()
    }

    fun onCameraPermissionResult(granted: Boolean, error: String?) {
        _uiState.update {
            it.copy(
                connectionMessage = if (granted) {
                    "Glasses camera permission granted"
                } else {
                    error ?: "Glasses camera permission was not granted"
                },
            )
        }
    }

    fun testConnection() {
        viewModelScope.launch {
            val settings = settingsRepository.current()
            if (!settings.hasCloudConfig && !settings.hasLocalConfig) {
                _uiState.update { it.copy(connectionMessage = "Add a relay URL and API token first") }
                return@launch
            }
            val decision = resolveRoute(settings, probeLocal = true)
            if (decision.baseUrl.isBlank()) {
                _uiState.update { it.copy(connectionMessage = "No reachable relay URL") }
                return@launch
            }
            val health = relay.health(decision.baseUrl, settings.apiToken)
            val authNote = if (health.authenticated) "token accepted" else "health ok, token not confirmed"
            _uiState.update {
                it.copy(
                    route = decision,
                    connectionMessage = if (health.ok) {
                        "${decision.label}: ${health.message} ($authNote${health.store?.let { store -> ", store $store" } ?: ""})"
                    } else {
                        "${decision.label}: ${health.message}"
                    },
                )
            }
        }
    }

    fun testGlassesAudio() {
        if (session.isActive) {
            _uiState.update { it.copy(audioMessage = "Stop the current talk session before testing audio") }
            return
        }
        viewModelScope.launch {
            val (_, message) = session.testGlassesAudio()
            _uiState.update { it.copy(audioMessage = message) }
        }
    }

    fun tapToTalk() {
        if (session.isActive) {
            session.stop()
        } else {
            session.start(SessionTrigger.TAP)
        }
    }

    fun startFromNotification() {
        session.start(SessionTrigger.NOTIFICATION)
    }

    fun startFromVoice() {
        session.start(SessionTrigger.VOICE)
    }

    fun onAppVisible(activity: android.app.Activity) {
        app.updateManager.onResume(activity)
    }

    fun checkForUpdates() {
        app.updateManager.check(manual = true)
    }

    fun installUpdate(activity: android.app.Activity) {
        if (session.isActive) {
            _uiState.update { it.copy(update = it.update.copy(message = "Finish talking to Cue before installing an update")) }
            return
        }
        app.updateManager.startUpdate(activity)
    }

    private fun startMonitors() {
        monitorJob?.cancel()
        monitorJob = viewModelScope.launch {
            while (isActive) {
                val link = bluetooth.snapshot()
                _uiState.update {
                    it.copy(
                        glassesName = link.pairedGlassesName,
                        glassesConnected = link.connected,
                        bluetoothEnabled = link.bluetoothEnabled,
                    )
                }
                refreshRoute()
                delay(4_000)
            }
        }
    }

    private suspend fun refreshRoute() {
        val settings = settingsRepository.current()
        val decision = resolveRoute(settings, probeLocal = false)
        _uiState.update { it.copy(route = decision) }
    }

    private suspend fun resolveRoute(settings: AppSettings, probeLocal: Boolean) =
        RouteSelector.choose(
            autoRouteLocal = settings.autoRouteLocal,
            homeSsid = settings.homeWifiSsid,
            currentSsid = wifi.currentSsid(),
            localUrl = settings.localMiniPcUrl,
            cloudUrl = settings.cloudRelayUrl,
            localReachable = if (probeLocal && settings.hasLocalConfig) {
                val onHome = RouteSelector.normalizeSsid(wifi.currentSsid())
                    ?.equals(settings.homeWifiSsid.trim().trim('"'), ignoreCase = true) == true
                if (settings.autoRouteLocal && onHome) {
                    relay.health(settings.localMiniPcUrl, settings.apiToken).ok
                } else {
                    null
                }
            } else {
                null
            },
        )

    override fun onCleared() {
        monitorJob?.cancel()
        super.onCleared()
    }
}

data class TtsPickerState(
    val engines: List<TtsEngineOption> = emptyList(),
    val voices: List<TtsVoiceOption> = emptyList(),
)
