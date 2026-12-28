package com.cueglasses.app.session

import android.app.Activity
import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.cueglasses.app.CueGlassesApp
import com.cueglasses.app.audio.BluetoothGlassesMonitor
import com.cueglasses.app.audio.GlassesAudioController
import com.cueglasses.app.relay.RelayClient
import com.cueglasses.app.routing.RouteSelector
import com.cueglasses.app.routing.WifiSsidMonitor
import com.cueglasses.app.service.TalkSessionService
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
    private val audio = GlassesAudioController(application)
    private val bluetooth = BluetoothGlassesMonitor(application)
    private val wifi = WifiSsidMonitor(application)
    private val relay = RelayClient()

    private val _uiState = MutableStateFlow(TalkUiState())
    val uiState: StateFlow<TalkUiState> = _uiState.asStateFlow()

    private var talkJob: Job? = null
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
        startMonitors()
    }

    fun openSettings() = _uiState.update { it.copy(showSettings = true) }
    fun closeSettings() = _uiState.update { it.copy(showSettings = false) }

    fun saveSettings(settings: AppSettings) {
        viewModelScope.launch {
            settingsRepository.update { settings }
            _uiState.update { it.copy(showSettings = false, connectionMessage = "Settings saved") }
            refreshRoute()
        }
    }

    fun registerDat(activity: Activity) {
        datClient.initialize()
        datClient.startRegistration(activity)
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
        viewModelScope.launch {
            try {
                TalkSessionService.start(getApplication(), "Testing glasses audio")
                val sco = audio.startSco()
                audio.speak("Cue glasses audio check. If you can hear this, the glasses speaker path is working.")
                _uiState.update {
                    it.copy(
                        audioMessage = if (sco) {
                            "Played the test phrase through the Bluetooth SCO / glasses route."
                        } else {
                            "Played the test phrase, but Bluetooth SCO did not start. Pair the glasses and retry."
                        },
                    )
                }
            } catch (error: Exception) {
                _uiState.update { it.copy(audioMessage = error.message ?: "Audio test failed") }
            } finally {
                audio.stopSco()
                TalkSessionService.stop(getApplication())
            }
        }
    }

    fun tapToTalk() {
        if (talkJob?.isActive == true) return
        talkJob = viewModelScope.launch {
            val settings = settingsRepository.current()
            try {
                TalkSessionService.start(getApplication(), "Listening")
                _uiState.update {
                    it.copy(
                        phase = TalkPhase.LISTENING,
                        statusLine = "Listening",
                        transcript = "",
                        reply = "",
                    )
                }
                audio.startSco()
                val transcript = audio.listenOnce { partial ->
                    _uiState.update { state -> state.copy(transcript = partial) }
                }
                _uiState.update {
                    it.copy(phase = TalkPhase.THINKING, statusLine = "Asking Cue", transcript = transcript)
                }
                TalkSessionService.start(getApplication(), "Asking Cue")

                val decision = resolveRoute(settings, probeLocal = true)
                _uiState.update { it.copy(route = decision) }
                if (decision.baseUrl.isBlank() || settings.apiToken.isBlank()) {
                    throw IllegalStateException("Set the relay URL and API token in Settings")
                }

                val result = relay.askAndWait(
                    baseUrl = decision.baseUrl,
                    apiToken = settings.apiToken,
                    text = transcript,
                    source = "rayban-gen2",
                )
                _uiState.update {
                    it.copy(phase = TalkPhase.SPEAKING, statusLine = "Speaking", reply = result.replyText)
                }
                TalkSessionService.start(getApplication(), "Speaking")
                audio.speak(result.replyText)
                _uiState.update { it.copy(phase = TalkPhase.IDLE, statusLine = "Ready") }
            } catch (error: Exception) {
                _uiState.update {
                    it.copy(
                        phase = TalkPhase.ERROR,
                        statusLine = error.message ?: "Something went wrong",
                    )
                }
            } finally {
                audio.stopSco()
                TalkSessionService.stop(getApplication())
            }
        }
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
        talkJob?.cancel()
        monitorJob?.cancel()
        audio.shutdown()
        super.onCleared()
    }
}
