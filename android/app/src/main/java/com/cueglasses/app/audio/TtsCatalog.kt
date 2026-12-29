package com.cueglasses.app.audio

import android.content.Context
import android.speech.tts.TextToSpeech
import android.speech.tts.Voice
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.util.Locale
import kotlin.coroutines.resume

data class TtsEngineOption(
    val name: String,
    val label: String,
)

data class TtsVoiceOption(
    val engine: String,
    val name: String,
    val label: String,
    val localeTag: String,
    val quality: Int,
    val latency: Int,
    val networkRequired: Boolean,
)

data class RankedVoice(
    val name: String,
    val language: String,
    val quality: Int,
    val latency: Int,
    val networkRequired: Boolean,
    val notInstalled: Boolean = false,
)

object TtsCatalog {
    suspend fun engines(context: Context): List<TtsEngineOption> = withContext(Dispatchers.Main) {
        val probe = createEngine(context, null) ?: return@withContext emptyList()
        try {
            probe.engines.orEmpty()
                .map { TtsEngineOption(name = it.name, label = it.label.ifBlank { it.name }) }
                .sortedBy { it.label.lowercase() }
        } finally {
            probe.shutdown()
        }
    }

    suspend fun voices(context: Context, engineName: String?): List<TtsVoiceOption> = withContext(Dispatchers.Main) {
        val engine = createEngine(context, engineName) ?: return@withContext emptyList()
        try {
            engine.voices.orEmpty()
                .filter { voice ->
                    voice.features?.contains(TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED) != true
                }
                .map { voice ->
                    TtsVoiceOption(
                        engine = engineName ?: engine.defaultEngine.orEmpty(),
                        name = voice.name,
                        label = voiceLabel(voice),
                        localeTag = voice.locale.toLanguageTag(),
                        quality = voice.quality,
                        latency = voice.latency,
                        networkRequired = voice.isNetworkConnectionRequired,
                    )
                }
                .sortedWith(
                    compareByDescending<TtsVoiceOption> { it.localeTag.startsWith("en") }
                        .thenByDescending { if (it.networkRequired) 0 else 1 }
                        .thenByDescending { it.quality }
                        .thenBy { it.latency }
                        .thenBy { it.label.lowercase() },
                )
        } finally {
            engine.shutdown()
        }
    }

    fun bestLocalVoice(voices: Collection<Voice>, locale: Locale = Locale.US): Voice? {
        val ranked = bestRankedVoice(
            voices.map { voice ->
                RankedVoice(
                    name = voice.name,
                    language = voice.locale.language,
                    quality = voice.quality,
                    latency = voice.latency,
                    networkRequired = voice.isNetworkConnectionRequired,
                    notInstalled = voice.features?.contains(TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED) == true,
                )
            },
            locale.language,
        ) ?: return null
        return voices.firstOrNull { it.name == ranked.name }
    }

    fun bestRankedVoice(voices: Collection<RankedVoice>, language: String = "en"): RankedVoice? {
        return voices
            .filter { voice ->
                !voice.networkRequired &&
                    !voice.notInstalled &&
                    voice.language.equals(language, ignoreCase = true)
            }
            .maxWithOrNull(
                compareBy<RankedVoice> { it.quality }
                    .thenByDescending { it.latency }
                    .thenBy { it.name },
            )
    }

    fun voiceLabel(voice: Voice): String {
        val quality = when {
            voice.quality >= Voice.QUALITY_VERY_HIGH -> "very high"
            voice.quality >= Voice.QUALITY_HIGH -> "high"
            voice.quality >= Voice.QUALITY_NORMAL -> "normal"
            else -> "basic"
        }
        val where = if (voice.isNetworkConnectionRequired) "needs internet" else "on this phone"
        return "${voice.name} · ${voice.locale.toLanguageTag()} · $quality, $where"
    }

    private suspend fun createEngine(context: Context, engineName: String?): TextToSpeech? {
        return suspendCancellableCoroutine { continuation ->
            lateinit var engine: TextToSpeech
            val listener = TextToSpeech.OnInitListener { status ->
                if (!continuation.isActive) return@OnInitListener
                if (status == TextToSpeech.SUCCESS) {
                    continuation.resume(engine)
                } else {
                    engine.shutdown()
                    continuation.resume(null)
                }
            }
            engine = if (engineName.isNullOrBlank()) {
                TextToSpeech(context.applicationContext, listener)
            } else {
                TextToSpeech(context.applicationContext, listener, engineName)
            }
            continuation.invokeOnCancellation { engine.shutdown() }
        }
    }
}
