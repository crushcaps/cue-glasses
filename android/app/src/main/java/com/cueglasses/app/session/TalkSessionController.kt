package com.cueglasses.app.session

import android.content.Context
import android.os.PowerManager
import com.cueglasses.app.CueGlassesApp
import com.cueglasses.app.audio.GlassesAudioController
import com.cueglasses.app.audio.ListenOutcome
import com.cueglasses.app.audio.ToneCues
import com.cueglasses.app.relay.RelayClient
import com.cueglasses.app.routing.RouteSelector
import com.cueglasses.app.routing.WifiSsidMonitor
import com.cueglasses.app.service.TalkSessionService
import com.cueglasses.app.settings.AppSettings
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class SessionTrigger {
    TAP,
    NOTIFICATION,
    VOICE,
}

class TalkSessionController(private val app: CueGlassesApp) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val audio = GlassesAudioController(app)
    private val tones = ToneCues()
    private val wifi = WifiSsidMonitor(app)
    private val relay = RelayClient()

    private val _state = MutableStateFlow(TalkUiState())
    val state: StateFlow<TalkUiState> = _state.asStateFlow()

    private var sessionJob: Job? = null
    private var wakeLock: PowerManager.WakeLock? = null

    val isActive: Boolean
        get() = sessionJob?.isActive == true

    fun update(transform: (TalkUiState) -> TalkUiState) {
        _state.update(transform)
    }

    fun start(trigger: SessionTrigger) {
        if (sessionJob?.isActive == true) return
        sessionJob = scope.launch {
            runSession(trigger)
        }
    }

    fun stop() {
        sessionJob?.cancel()
        sessionJob = null
        scope.launch { finishSession(playStoppedCue = true) }
    }

    suspend fun testGlassesAudio(): Pair<Boolean, String> {
        return try {
            val settings = app.settingsRepository.current()
            TalkSessionService.start(app, "Testing glasses audio")
            audio.ensureTts(settings)
            audio.speak(
                "Cue glasses audio check. If you can hear this, replies are playing on the high quality glasses speaker.",
                settings,
            )
            true to "Played the test phrase over Bluetooth media audio. Replies use that clearer speaker path."
        } catch (error: Exception) {
            false to (error.message ?: "Audio test failed")
        } finally {
            audio.stopSco()
            TalkSessionService.stop(app)
        }
    }

    suspend fun previewVoice(settings: AppSettings): String {
        return try {
            audio.ensureTts(settings)
            audio.speak("Hi, this is Cue. I'll speak replies in this voice.", settings)
            "Preview played"
        } catch (error: Exception) {
            error.message ?: "Could not preview that voice"
        } finally {
            audio.stopSco()
        }
    }

    private suspend fun runSession(trigger: SessionTrigger) {
        val settings = app.settingsRepository.current()
        acquireWakeLock()
        try {
            TalkSessionService.start(app, "Listening")
            _state.update {
                it.copy(
                    phase = TalkPhase.LISTENING,
                    statusLine = "Listening",
                    transcript = "",
                    reply = "",
                )
            }
            audio.ensureTts(settings)
            audio.preparePlayback()
            if (trigger == SessionTrigger.VOICE) {
                tones.chime()
            }

            val routeDeferred = scope.async(Dispatchers.IO) { resolveRoute(settings, probeLocal = true) }
            var firstTurn = true
            while (true) {
                _state.update { it.copy(phase = TalkPhase.LISTENING, statusLine = "Listening") }
                TalkSessionService.start(app, "Listening")
                audio.preparePlayback()
                tones.listening()
                audio.prepareCapture()
                val outcome = audio.listenOnce { partial ->
                    _state.update { state -> state.copy(transcript = partial) }
                }
                val transcript = when (outcome) {
                    is ListenOutcome.Heard -> outcome.text
                    ListenOutcome.Silence -> {
                        if (firstTurn) {
                            audio.speak("I didn't catch that.", settings)
                        }
                        break
                    }
                }
                firstTurn = false
                _state.update { it.copy(transcript = transcript) }
                if (SpokenCommands.isStop(transcript)) break

                var imageUrl: String? = null
                if (SpokenCommands.wantsPhoto(transcript)) {
                    _state.update { it.copy(phase = TalkPhase.CAPTURING, statusLine = "Taking a photo") }
                    TalkSessionService.start(app, "Taking a photo")
                    imageUrl = captureAndUpload(settings, routeDeferred.await().baseUrl)
                }

                _state.update { it.copy(phase = TalkPhase.THINKING, statusLine = "Asking Cue") }
                TalkSessionService.start(app, "Asking Cue")
                audio.preparePlayback()
                tones.sent()

                val decision = routeDeferred.await()
                _state.update { it.copy(route = decision) }
                if (decision.baseUrl.isBlank() || settings.apiToken.isBlank()) {
                    throw IllegalStateException("Set the relay URL and API token in Settings")
                }

                val result = relay.askAndWait(
                    baseUrl = decision.baseUrl,
                    apiToken = settings.apiToken,
                    text = transcript,
                    source = "rayban-gen2",
                    imageUrl = imageUrl,
                )
                _state.update {
                    it.copy(phase = TalkPhase.SPEAKING, statusLine = "Speaking", reply = result.replyText)
                }
                TalkSessionService.start(app, "Speaking")
                audio.speak(result.replyText, settings)
            }
            finishSession(playStoppedCue = true)
            _state.update { it.copy(phase = TalkPhase.IDLE, statusLine = "Ready") }
        } catch (error: CancellationException) {
            finishSession(playStoppedCue = false)
            throw error
        } catch (error: Exception) {
            val message = error.message ?: "Something went wrong"
            _state.update { it.copy(phase = TalkPhase.ERROR, statusLine = message) }
            runCatching { audio.speak(message, settings) }
            finishSession(playStoppedCue = true)
        }
    }

    private suspend fun captureAndUpload(settings: AppSettings, baseUrl: String): String? {
        return try {
            if (!app.datClient.isCameraPermissionGranted()) {
                throw IllegalStateException("Glasses camera permission is needed. Open Cue Glasses and allow camera access.")
            }
            val image = app.datClient.captureJpeg()
            if (baseUrl.isBlank() || settings.apiToken.isBlank()) {
                throw IllegalStateException("Set the relay URL and API token in Settings")
            }
            relay.uploadImage(baseUrl, settings.apiToken, image)
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            val spoken = error.message?.takeIf { it.isNotBlank() }
                ?: "I couldn't take a photo from the glasses."
            audio.speak(
                if (spoken.contains("photo", ignoreCase = true) || spoken.contains("camera", ignoreCase = true)) {
                    spoken
                } else {
                    "I couldn't take a photo from the glasses."
                },
                settings,
            )
            null
        }
    }

    private suspend fun finishSession(playStoppedCue: Boolean) {
        if (playStoppedCue) {
            runCatching {
                audio.preparePlayback()
                tones.stopped()
            }
        }
        audio.stopSco()
        releaseWakeLock()
        TalkSessionService.stop(app)
        sessionJob = null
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

    private fun acquireWakeLock() {
        if (wakeLock?.isHeld == true) return
        val manager = app.getSystemService(Context.POWER_SERVICE) as PowerManager
        wakeLock = manager.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "cueglasses:talk").apply {
            setReferenceCounted(false)
            acquire(5 * 60 * 1000L)
        }
    }

    private fun releaseWakeLock() {
        wakeLock?.let { lock ->
            if (lock.isHeld) lock.release()
        }
        wakeLock = null
    }
}
