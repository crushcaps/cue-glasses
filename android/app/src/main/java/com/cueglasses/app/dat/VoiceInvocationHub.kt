package com.cueglasses.app.dat

import android.content.Intent
import android.util.Log
import com.meta.wearable.dat.core.Wearables
import com.meta.wearable.dat.core.selectors.AutoDeviceSelector
import com.meta.wearable.dat.core.voiceinvocations.VoiceInvocationsStream
import com.meta.wearable.dat.core.voiceinvocations.isVoiceInvocationsIntent
import com.meta.wearable.dat.core.voiceinvocations.startVoiceInvocationsStream
import com.meta.wearable.dat.core.voiceinvocations.types.actions.LaunchApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class VoiceInvocationHub(
    private val datClient: MetaDatGlassesClient,
    private val onLaunch: () -> Unit,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var stream: VoiceInvocationsStream? = null

    private val _status = MutableStateFlow("Voice invocation idle")
    val status: StateFlow<String> = _status.asStateFlow()

    fun start() {
        if (!datClient.isReady) {
            datClient.initialize()
        }
        if (!datClient.isReady) {
            _status.value = "DAT not initialized"
            return
        }
        if (stream != null) return
        try {
            val created = Wearables.startVoiceInvocationsStream(AutoDeviceSelector())
            stream = created
            scope.launch {
                created.invocations.collect { invocation ->
                    when (invocation) {
                        is LaunchApp -> {
                            onLaunch()
                            val acknowledged = runCatching { invocation.responseHandle.sendSuccess(null) }
                                .onFailure { error -> Log.w(TAG, "Failed to acknowledge voice invocation", error) }
                                .getOrDefault(false)
                            if (!acknowledged) {
                                Log.w(TAG, "Voice invocation acknowledgement was not delivered")
                            }
                        }
                    }
                }
            }
            scope.launch {
                created.errors.collect { error ->
                    _status.value = error.description
                    Log.w(TAG, "Voice invocation error: ${error.description}")
                }
            }
            scope.launch {
                created.state.collect { state ->
                    _status.value = "Voice invocation ${state.name.lowercase()}"
                }
            }
        } catch (error: Exception) {
            _status.value = error.message ?: "Voice invocation unavailable"
            Log.w(TAG, "Could not start voice invocation stream", error)
        }
    }

    fun handleLaunchIntent(intent: Intent?): Boolean {
        if (intent == null) return false
        return try {
            if (!datClient.isReady) datClient.initialize()
            isVoiceInvocationsIntent(intent)
        } catch (error: Exception) {
            Log.w(TAG, "Voice invocation intent check failed", error)
            false
        }
    }

    fun stop() {
        stream?.close()
        stream = null
    }

    companion object {
        private const val TAG = "VoiceInvocationHub"
    }
}
