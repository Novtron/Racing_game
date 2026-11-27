package com.example.game

import android.media.AudioManager
import android.media.ToneGenerator
import java.util.concurrent.atomic.AtomicBoolean

class SoundEngine {
    private val muted = AtomicBoolean(false)
    private var toneGenerator: ToneGenerator? = null

    init {
        toneGenerator = try {
            ToneGenerator(AudioManager.STREAM_MUSIC, 45)
        } catch (_: Exception) {
            null
        }
    }

    fun isMuted(): Boolean = muted.get()

    fun toggleMute(): Boolean {
        val next = !muted.get()
        muted.set(next)
        return next
    }

    fun playCoin() = playTone(ToneGenerator.TONE_PROP_BEEP, 55)

    fun playFuel() = playTone(ToneGenerator.TONE_PROP_ACK, 120)

    fun playFlip() = playTone(ToneGenerator.TONE_PROP_BEEP2, 160)

    fun playTurbo() = playTone(ToneGenerator.TONE_CDMA_PIP, 140)

    fun playCrash() = playTone(ToneGenerator.TONE_SUP_ERROR, 220)

    fun playVictory() = playTone(ToneGenerator.TONE_CDMA_ALERT_CALL_GUARD, 260)

    fun playUpgrade() = playTone(ToneGenerator.TONE_PROP_PROMPT, 90)

    private fun playTone(tone: Int, durationMs: Int) {
        if (muted.get()) return
        try {
            toneGenerator?.startTone(tone, durationMs)
        } catch (_: Exception) {
            // Safe no-op on audio-restricted devices
        }
    }

    fun release() {
        try {
            toneGenerator?.release()
        } catch (_: Exception) {
            // Ignore cleanup error
        }
        toneGenerator = null
    }
}
