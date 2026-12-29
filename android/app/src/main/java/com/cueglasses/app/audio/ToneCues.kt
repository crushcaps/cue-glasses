package com.cueglasses.app.audio

import android.media.AudioManager
import android.media.ToneGenerator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

class ToneCues {
    suspend fun listening() {
        tone(ToneGenerator.TONE_PROP_BEEP, 120)
        delay(70)
        tone(ToneGenerator.TONE_PROP_BEEP, 120)
    }

    suspend fun sent() = tone(ToneGenerator.TONE_PROP_ACK, 180)

    suspend fun stopped() {
        tone(ToneGenerator.TONE_PROP_NACK, 140)
        delay(50)
        tone(ToneGenerator.TONE_CDMA_SOFT_ERROR_LITE, 180)
    }

    suspend fun chime() {
        tone(ToneGenerator.TONE_CDMA_PIP, 110)
        delay(40)
        tone(ToneGenerator.TONE_CDMA_PIP, 150)
    }

    private suspend fun tone(tone: Int, durationMs: Int) = withContext(Dispatchers.Default) {
        val generator = ToneGenerator(AudioManager.STREAM_MUSIC, 80)
        try {
            generator.startTone(tone, durationMs)
            delay(durationMs.toLong() + 30)
        } finally {
            generator.release()
        }
    }
}
