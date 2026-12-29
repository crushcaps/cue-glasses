package com.cueglasses.app.audio

import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import com.cueglasses.app.settings.AppSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Locale
import java.util.UUID
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

sealed class ListenOutcome {
    data class Heard(val text: String) : ListenOutcome()
    data object Silence : ListenOutcome()
}

class GlassesAudioController(private val context: Context) {
    private val audioManager = context.getSystemService(AudioManager::class.java)
    private var tts: TextToSpeech? = null
    private var ttsEngineName: String? = null
    private var scoStarted = false
    private var focusRequest: AudioFocusRequest? = null

    suspend fun ensureTts(settings: AppSettings? = null) {
        val wantedEngine = settings?.ttsEngine?.ifBlank { null }
        if (tts != null && ttsEngineName == wantedEngine) {
            applyVoice(settings)
            return
        }
        shutdownTts()
        tts = createTts(wantedEngine)
        ttsEngineName = wantedEngine
        applyVoice(settings)
    }

    fun startSco(): Boolean {
        if (scoStarted) return true
        val manager = audioManager ?: return false
        manager.mode = AudioManager.MODE_IN_COMMUNICATION
        val scoDevice = manager.availableCommunicationDevices.firstOrNull {
            it.type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO
        }
        val routed = if (scoDevice != null) {
            manager.setCommunicationDevice(scoDevice)
        } else {
            @Suppress("DEPRECATION")
            manager.startBluetoothSco()
            @Suppress("DEPRECATION")
            manager.isBluetoothScoOn = true
            true
        }
        scoStarted = routed
        return routed
    }

    fun stopSco() {
        val manager = audioManager ?: return
        if (scoStarted) {
            manager.clearCommunicationDevice()
            @Suppress("DEPRECATION")
            manager.stopBluetoothSco()
            @Suppress("DEPRECATION")
            manager.isBluetoothScoOn = false
            scoStarted = false
        }
        manager.mode = AudioManager.MODE_NORMAL
    }

    suspend fun prepareCapture() {
        abandonFocus()
        startSco()
        waitForOutput(AudioDeviceInfo.TYPE_BLUETOOTH_SCO, timeoutMs = 700)
    }

    suspend fun preparePlayback() {
        stopSco()
        requestMediaFocus()
        waitForOutput(AudioDeviceInfo.TYPE_BLUETOOTH_A2DP, timeoutMs = 800)
        // A2DP often needs a short settle after HFP drops, otherwise the first syllable clips.
        delay(120)
    }

    suspend fun listenOnce(onPartial: (String) -> Unit = {}): ListenOutcome = withContext(Dispatchers.Main) {
        if (!SpeechRecognizer.isRecognitionAvailable(context)) {
            throw IllegalStateException("Speech recognition is not available on this phone")
        }
        suspendCancellableCoroutine { continuation ->
            val recognizer = SpeechRecognizer.createSpeechRecognizer(context)
            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.US.toLanguageTag())
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
                putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 650L)
                putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 400L)
                putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_MINIMUM_LENGTH_MILLIS, 350L)
            }
            recognizer.setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) = Unit
                override fun onBeginningOfSpeech() = Unit
                override fun onRmsChanged(rmsdB: Float) = Unit
                override fun onBufferReceived(buffer: ByteArray?) = Unit
                override fun onEndOfSpeech() = Unit
                override fun onEvent(eventType: Int, params: Bundle?) = Unit

                override fun onPartialResults(partialResults: Bundle?) {
                    val text = partialResults
                        ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        ?.firstOrNull()
                    if (!text.isNullOrBlank()) onPartial(text)
                }

                override fun onResults(results: Bundle?) {
                    val text = results
                        ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        ?.firstOrNull()
                        ?.trim()
                    recognizer.destroy()
                    if (text.isNullOrBlank()) {
                        continuation.resume(ListenOutcome.Silence)
                    } else {
                        continuation.resume(ListenOutcome.Heard(text))
                    }
                }

                override fun onError(error: Int) {
                    recognizer.destroy()
                    if (error == SpeechRecognizer.ERROR_NO_MATCH || error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT) {
                        continuation.resume(ListenOutcome.Silence)
                    } else {
                        continuation.resumeWithException(IllegalStateException(speechError(error)))
                    }
                }
            })
            continuation.invokeOnCancellation {
                recognizer.cancel()
                recognizer.destroy()
            }
            recognizer.startListening(intent)
        }
    }

    suspend fun speak(text: String, settings: AppSettings? = null) {
        ensureTts(settings)
        preparePlayback()
        val engine = tts ?: throw IllegalStateException("TextToSpeech is not ready")
        withContext(Dispatchers.Main) {
            suspendCancellableCoroutine { continuation ->
                val utteranceId = UUID.randomUUID().toString()
                engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) = Unit
                    override fun onDone(utteranceId: String?) {
                        if (continuation.isActive) continuation.resume(Unit)
                    }
                    @Deprecated("Deprecated in Java")
                    @Suppress("OVERRIDE_DEPRECATION")
                    override fun onError(utteranceId: String?) {
                        if (continuation.isActive) {
                            continuation.resumeWithException(IllegalStateException("Could not speak the reply"))
                        }
                    }
                    override fun onError(utteranceId: String?, errorCode: Int) {
                        if (continuation.isActive) {
                            continuation.resumeWithException(IllegalStateException("Could not speak the reply"))
                        }
                    }
                })
                continuation.invokeOnCancellation { engine.stop() }
                val result = engine.speak(text, TextToSpeech.QUEUE_FLUSH, null, utteranceId)
                if (result != TextToSpeech.SUCCESS && continuation.isActive) {
                    continuation.resumeWithException(IllegalStateException("TextToSpeech rejected the reply"))
                }
            }
        }
    }

    fun shutdown() {
        stopSco()
        abandonFocus()
        shutdownTts()
    }

    private suspend fun createTts(engineName: String?): TextToSpeech {
        return suspendCancellableCoroutine { continuation ->
            lateinit var created: TextToSpeech
            val listener = TextToSpeech.OnInitListener { status ->
                if (!continuation.isActive) return@OnInitListener
                if (status == TextToSpeech.SUCCESS) {
                    created.language = Locale.US
                    created.setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_MEDIA)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                            .build(),
                    )
                    continuation.resume(created)
                } else {
                    continuation.resumeWithException(IllegalStateException("TextToSpeech failed to initialize"))
                }
            }
            created = if (engineName.isNullOrBlank()) {
                TextToSpeech(context.applicationContext, listener)
            } else {
                TextToSpeech(context.applicationContext, listener, engineName)
            }
        }
    }

    private fun applyVoice(settings: AppSettings?) {
        val engine = tts ?: return
        val voices = engine.voices.orEmpty()
        val selected = settings?.ttsVoice?.takeIf { it.isNotBlank() }?.let { name ->
            voices.firstOrNull { it.name == name }
        } ?: TtsCatalog.bestLocalVoice(voices)
        if (selected != null) {
            engine.voice = selected
        }
        engine.setSpeechRate(0.98f)
        engine.setPitch(1.0f)
    }

    private suspend fun waitForOutput(type: Int, timeoutMs: Long) {
        val manager = audioManager ?: return
        withTimeoutOrNull(timeoutMs) {
            while (true) {
                val found = manager.getDevices(AudioManager.GET_DEVICES_OUTPUTS).any { it.type == type }
                if (found) return@withTimeoutOrNull
                delay(40)
            }
        }
    }

    private fun requestMediaFocus() {
        val manager = audioManager ?: return
        val request = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build(),
            )
            .build()
        focusRequest = request
        manager.requestAudioFocus(request)
    }

    private fun abandonFocus() {
        val manager = audioManager ?: return
        focusRequest?.let { manager.abandonAudioFocusRequest(it) }
        focusRequest = null
    }

    private fun shutdownTts() {
        tts?.stop()
        tts?.shutdown()
        tts = null
        ttsEngineName = null
    }

    private fun speechError(error: Int): String = when (error) {
        SpeechRecognizer.ERROR_AUDIO -> "Microphone error"
        SpeechRecognizer.ERROR_CLIENT -> "Speech client error"
        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Microphone permission is required"
        SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "Speech network error"
        SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "Speech recognizer is busy"
        else -> "Speech recognition failed ($error)"
    }
}
