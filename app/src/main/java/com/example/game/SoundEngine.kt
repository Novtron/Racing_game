package com.example.game

import android.content.Context
import android.content.res.AssetFileDescriptor
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.PlaybackParams
import android.media.SoundPool
import android.media.ToneGenerator
import android.os.Build
import android.os.SystemClock
import com.example.data.GameCatalog
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Canonical audio catalog matching `assets/audio_prompt.md`.
 * Drop matching `.ogg` (or `.wav`) files into `app/src/main/assets/audio/` and SoundEngine
 * automatically loads and plays them. Missing files are handled safely with zero crashes.
 */
enum class AudioCue(
    val fileName: String,
    val looping: Boolean,
    val baseVolume: Float
) {
    // Music & Stingers
    BGM_MENU("bgm_menu.ogg", true, 0.42f),
    BGM_GARAGE("bgm_garage.ogg", true, 0.40f),
    BGM_RACE_ALPINE("bgm_race_alpine.ogg", true, 0.38f),
    BGM_RACE_COUNTRYSIDE("bgm_race_countryside.ogg", true, 0.38f),
    BGM_RACE_DESERT("bgm_race_desert.ogg", true, 0.38f),
    BGM_RACE_FOREST("bgm_race_forest.ogg", true, 0.38f),
    BGM_RACE_MOON("bgm_race_moon.ogg", true, 0.38f),
    BGM_VICTORY("bgm_victory.ogg", false, 0.62f),
    BGM_DEFEAT("bgm_defeat.ogg", false, 0.58f),

    // Vehicle & Physics SFX
    SFX_ENGINE_IDLE("sfx_engine_idle.ogg", true, 0.34f),
    SFX_ENGINE_ACCEL("sfx_engine_accel.ogg", true, 0.42f),
    SFX_BRAKE("sfx_brake.ogg", false, 0.55f),
    SFX_IMPACT("sfx_impact.ogg", false, 0.70f),
    SFX_ROLLOVER("sfx_rollover.ogg", false, 0.78f),
    SFX_ROLLCAGE_HIT("sfx_rollcage_hit.ogg", false, 0.72f),
    SFX_TURBO("sfx_turbo.ogg", false, 0.72f),

    // Gameplay & Stunts SFX
    SFX_COIN("sfx_coin.ogg", false, 0.62f),
    SFX_FUEL("sfx_fuel.ogg", false, 0.72f),
    SFX_LOW_FUEL("sfx_low_fuel.ogg", false, 0.52f),
    SFX_STUNT_FLIP("sfx_stunt_flip.ogg", false, 0.74f),
    SFX_STUNT_BONUS("sfx_stunt_bonus.ogg", false, 0.65f),

    // UI & Shop SFX
    SFX_UI_CLICK("sfx_ui_click.ogg", false, 0.48f),
    SFX_BUY("sfx_buy.ogg", false, 0.68f),
    SFX_UPGRADE("sfx_upgrade.ogg", false, 0.72f),
    SFX_VEHICLE_UNLOCK("sfx_vehicle_unlock.ogg", false, 0.80f),
    SFX_CHEST_OPEN("sfx_chest_open.ogg", false, 0.80f);

    companion object {
        fun raceMusicForStage(stageId: String): AudioCue = when (stageId) {
            GameCatalog.STAGE_COUNTRYSIDE -> BGM_RACE_COUNTRYSIDE
            GameCatalog.STAGE_DESERT -> BGM_RACE_DESERT
            GameCatalog.STAGE_FOREST -> BGM_RACE_FOREST
            GameCatalog.STAGE_MOON -> BGM_RACE_MOON
            else -> BGM_RACE_ALPINE
        }
    }
}

/**
 * Crash-safe hybrid audio engine:
 * - Loads real `.ogg` / `.wav` assets from `app/src/main/assets/audio/` when present.
 * - Uses SoundPool for low-latency one-shot SFX and MediaPlayer for looping BGM & engine audio.
 * - Gracefully falls back to lightweight ToneGenerator cues (or silent no-op for BGM/engine)
 *   whenever audio files have not been added yet, ensuring zero exceptions on any device or JVM test.
 */
class SoundEngine(context: Context? = null) {
    private val appContext: Context? = context?.applicationContext
    private val muted = AtomicBoolean(false)
    private val released = AtomicBoolean(false)

    private var toneGenerator: ToneGenerator? = null
    private var soundPool: SoundPool? = null

    private val loadedSfxIds = ConcurrentHashMap<AudioCue, Int>()
    private val missingAssets = ConcurrentHashMap.newKeySet<AudioCue>()
    private val readySoundIds = ConcurrentHashMap.newKeySet<Int>()

    private var bgmPlayer: MediaPlayer? = null
    private var currentBgmCue: AudioCue? = null

    private var engineIdlePlayer: MediaPlayer? = null
    private var engineAccelPlayer: MediaPlayer? = null
    private var engineLoopsPrepared = false

    private var lastBrakeMs = 0L
    private var lastImpactMs = 0L
    private var lastLowFuelMs = 0L
    private var lastClickMs = 0L

    init {
        toneGenerator = runCatching {
            ToneGenerator(AudioManager.STREAM_MUSIC, 42)
        }.getOrNull()

        if (appContext != null) {
            soundPool = runCatching {
                val attrs = AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_GAME)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
                SoundPool.Builder()
                    .setMaxStreams(8)
                    .setAudioAttributes(attrs)
                    .build()
                    .apply {
                        setOnLoadCompleteListener { _, sampleId, status ->
                            if (status == 0) readySoundIds.add(sampleId)
                        }
                    }
            }.getOrNull()

            preloadAvailableSfx()
        }
    }

    private fun preloadAvailableSfx() {
        val pool = soundPool ?: return
        for (cue in AudioCue.entries) {
            if (cue.looping || cue == AudioCue.BGM_VICTORY || cue == AudioCue.BGM_DEFEAT) continue
            val afd = openAssetSafely(cue) ?: continue
            runCatching {
                val id = pool.load(afd, 1)
                if (id > 0) loadedSfxIds[cue] = id
            }
            runCatching { afd.close() }
        }
    }

    private fun openAssetSafely(cue: AudioCue): AssetFileDescriptor? {
        if (released.get() || missingAssets.contains(cue)) return null
        val assets = appContext?.assets ?: return null
        val primaryPath = "$AUDIO_ASSET_DIR/${cue.fileName}"
        val primary = runCatching { assets.openFd(primaryPath) }.getOrNull()
        if (primary != null) return primary

        val wavFallbackName = cue.fileName.substringBeforeLast('.') + ".wav"
        val wavPath = "$AUDIO_ASSET_DIR/$wavFallbackName"
        val fallback = runCatching { assets.openFd(wavPath) }.getOrNull()
        if (fallback != null) return fallback

        missingAssets.add(cue)
        return null
    }

    fun isMuted(): Boolean = muted.get()

    fun toggleMute(): Boolean {
        val next = !muted.get()
        setMuted(next)
        return next
    }

    fun setMuted(isMuted: Boolean) {
        muted.set(isMuted)
        if (isMuted) {
            runCatching { bgmPlayer?.setVolume(0f, 0f) }
            runCatching { engineIdlePlayer?.setVolume(0f, 0f) }
            runCatching { engineAccelPlayer?.setVolume(0f, 0f) }
        } else {
            val vol = currentBgmCue?.baseVolume ?: 0.4f
            runCatching { bgmPlayer?.setVolume(vol, vol) }
        }
    }

    fun playMusic(cue: AudioCue) {
        if (released.get()) return
        if (currentBgmCue == cue && bgmPlayer != null) {
            if (!muted.get()) {
                runCatching {
                    bgmPlayer?.setVolume(cue.baseVolume, cue.baseVolume)
                    if (bgmPlayer?.isPlaying == false) bgmPlayer?.start()
                }
            }
            return
        }

        val resolvedCue = if (hasAsset(cue)) {
            cue
        } else if (cue.name.startsWith("BGM_RACE_") && hasAsset(AudioCue.BGM_RACE_ALPINE)) {
            AudioCue.BGM_RACE_ALPINE
        } else {
            stopMusic()
            return
        }

        stopMusic()
        val afd = openAssetSafely(resolvedCue) ?: return
        runCatching {
            val mp = MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_GAME)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build()
                )
                setDataSource(afd.fileDescriptor, afd.startOffset, afd.length)
                isLooping = resolvedCue.looping
                val vol = if (muted.get()) 0f else resolvedCue.baseVolume
                setVolume(vol, vol)
                prepare()
                start()
            }
            bgmPlayer = mp
            currentBgmCue = resolvedCue
        }
        runCatching { afd.close() }
    }

    fun playRaceMusic(stageId: String) {
        playMusic(AudioCue.raceMusicForStage(stageId))
    }

    private var bgmWasPlayingBeforePause = false

    fun pauseMusicAndEngine() {
        bgmWasPlayingBeforePause = runCatching { bgmPlayer?.isPlaying == true }.getOrDefault(false)
        runCatching { if (bgmPlayer?.isPlaying == true) bgmPlayer?.pause() }
        runCatching { if (engineIdlePlayer?.isPlaying == true) engineIdlePlayer?.pause() }
        runCatching { if (engineAccelPlayer?.isPlaying == true) engineAccelPlayer?.pause() }
    }

    fun resumeMusicAndEngine() {
        if (released.get()) return
        runCatching {
            bgmPlayer?.let { mp ->
                val vol = if (muted.get()) 0f else (currentBgmCue?.baseVolume ?: 0.4f)
                mp.setVolume(vol, vol)
                if (!mp.isPlaying && (bgmWasPlayingBeforePause || currentBgmCue?.looping == true)) {
                    mp.start()
                }
            }
        }
        bgmWasPlayingBeforePause = false
        runCatching { if (engineIdlePlayer != null && engineIdlePlayer?.isPlaying == false) engineIdlePlayer?.start() }
        runCatching { if (engineAccelPlayer != null && engineAccelPlayer?.isPlaying == false) engineAccelPlayer?.start() }
    }

    fun stopMusic() {
        currentBgmCue = null
        bgmWasPlayingBeforePause = false
        runCatching { bgmPlayer?.stop() }
        runCatching { bgmPlayer?.release() }
        bgmPlayer = null
    }

    private var lastEngineUpdateMs = 0L
    private var lastIdlePitch = -1f
    private var lastAccelPitch = -1f

    fun updateEngineLoop(rpmNormalized: Float, throttle: Float, active: Boolean) {
        if (released.get() || appContext == null) return
        if (!engineLoopsPrepared) {
            engineLoopsPrepared = true
            engineIdlePlayer = createLoopingPlayer(AudioCue.SFX_ENGINE_IDLE)
            engineAccelPlayer = createLoopingPlayer(AudioCue.SFX_ENGINE_ACCEL)
        }
        val idle = engineIdlePlayer
        val accel = engineAccelPlayer
        if (idle == null && accel == null) return

        if (!active || muted.get()) {
            runCatching { idle?.setVolume(0f, 0f) }
            runCatching { accel?.setVolume(0f, 0f) }
            return
        }

        val now = nowMs()
        if (now - lastEngineUpdateMs < 55L) return
        lastEngineUpdateMs = now

        val rpm = rpmNormalized.coerceIn(0f, 1f)
        val thr = throttle.coerceIn(0f, 1f)
        val idleVol = AudioCue.SFX_ENGINE_IDLE.baseVolume * (1f - thr * 0.65f)
        val accelVol = AudioCue.SFX_ENGINE_ACCEL.baseVolume * (0.18f + thr * 0.82f) * (0.35f + rpm * 0.65f)
        val targetIdlePitch = 0.85f + rpm * 0.45f
        val targetAccelPitch = 0.75f + rpm * 0.85f

        runCatching {
            idle?.let {
                if (!it.isPlaying) it.start()
                it.setVolume(idleVol, idleVol)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && kotlin.math.abs(targetIdlePitch - lastIdlePitch) >= 0.025f) {
                    it.playbackParams = PlaybackParams().setPitch(targetIdlePitch)
                    lastIdlePitch = targetIdlePitch
                }
            }
        }
        runCatching {
            accel?.let {
                if (!it.isPlaying) it.start()
                it.setVolume(accelVol, accelVol)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && kotlin.math.abs(targetAccelPitch - lastAccelPitch) >= 0.025f) {
                    it.playbackParams = PlaybackParams().setPitch(targetAccelPitch)
                    lastAccelPitch = targetAccelPitch
                }
            }
        }
    }

    fun stopEngineLoops() {
        runCatching { engineIdlePlayer?.stop() }
        runCatching { engineIdlePlayer?.release() }
        engineIdlePlayer = null
        runCatching { engineAccelPlayer?.stop() }
        runCatching { engineAccelPlayer?.release() }
        engineAccelPlayer = null
        engineLoopsPrepared = false
        lastEngineUpdateMs = 0L
        lastIdlePitch = -1f
        lastAccelPitch = -1f
    }

    private fun createLoopingPlayer(cue: AudioCue): MediaPlayer? {
        val afd = openAssetSafely(cue) ?: return null
        val player = runCatching {
            MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_GAME)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                )
                setDataSource(afd.fileDescriptor, afd.startOffset, afd.length)
                isLooping = true
                setVolume(0f, 0f)
                prepare()
            }
        }.getOrNull()
        runCatching { afd.close() }
        return player
    }

    private fun hasAsset(cue: AudioCue): Boolean {
        val afd = openAssetSafely(cue) ?: return false
        runCatching { afd.close() }
        return true
    }

    // --- Gameplay & UI Sound Triggers ---

    fun playCoin() = playSfxOrTone(AudioCue.SFX_COIN, ToneGenerator.TONE_PROP_BEEP, 55)

    fun playFuel() = playSfxOrTone(AudioCue.SFX_FUEL, ToneGenerator.TONE_PROP_ACK, 120)

    fun playLowFuel() {
        val now = nowMs()
        if (now - lastLowFuelMs < 2400L) return
        lastLowFuelMs = now
        playSfxOrTone(AudioCue.SFX_LOW_FUEL, ToneGenerator.TONE_CDMA_SOFT_ERROR_LITE, 80)
    }

    fun playFlip() = playSfxOrTone(AudioCue.SFX_STUNT_FLIP, ToneGenerator.TONE_PROP_BEEP2, 160)

    fun playStuntBonus() = playSfxOrTone(AudioCue.SFX_STUNT_BONUS, ToneGenerator.TONE_PROP_BEEP, 95)

    fun playTurbo() = playSfxOrTone(AudioCue.SFX_TURBO, ToneGenerator.TONE_CDMA_PIP, 140)

    fun playBrake() {
        val now = nowMs()
        if (now - lastBrakeMs < 420L) return
        lastBrakeMs = now
        playSfxOnly(AudioCue.SFX_BRAKE, volumeScale = 1f)
    }

    fun playImpact(intensity: Float = 1f) {
        val now = nowMs()
        if (now - lastImpactMs < 180L) return
        lastImpactMs = now
        val scale = intensity.coerceIn(0.35f, 1.0f)
        if (!playSfxOnly(AudioCue.SFX_IMPACT, volumeScale = scale) && scale > 0.72f) {
            playTone(ToneGenerator.TONE_PROP_NACK, 70)
        }
    }

    fun playRollcageHit() = playSfxOrTone(AudioCue.SFX_ROLLCAGE_HIT, ToneGenerator.TONE_SUP_ERROR, 150)

    fun playRollover() = playSfxOrTone(AudioCue.SFX_ROLLOVER, ToneGenerator.TONE_SUP_ERROR, 240)

    fun playCrash() = playRollover()

    fun playVictory() {
        stopEngineLoops()
        if (hasAsset(AudioCue.BGM_VICTORY)) {
            playMusic(AudioCue.BGM_VICTORY)
        } else {
            playTone(ToneGenerator.TONE_CDMA_ALERT_CALL_GUARD, 260)
        }
    }

    fun playDefeat() {
        stopEngineLoops()
        if (hasAsset(AudioCue.BGM_DEFEAT)) {
            playMusic(AudioCue.BGM_DEFEAT)
        } else {
            playTone(ToneGenerator.TONE_SUP_ERROR, 220)
        }
    }

    fun playUiClick() {
        val now = nowMs()
        if (now - lastClickMs < 60L) return
        lastClickMs = now
        playSfxOnly(AudioCue.SFX_UI_CLICK, volumeScale = 1f)
    }

    fun playPurchase() = playSfxOrTone(AudioCue.SFX_BUY, ToneGenerator.TONE_PROP_ACK, 110)

    fun playUpgrade() = playSfxOrTone(AudioCue.SFX_UPGRADE, ToneGenerator.TONE_PROP_PROMPT, 90)

    fun playVehicleUnlock() = playSfxOrTone(AudioCue.SFX_VEHICLE_UNLOCK, ToneGenerator.TONE_CDMA_ALERT_CALL_GUARD, 200)

    fun playChestOpen() = playSfxOrTone(AudioCue.SFX_CHEST_OPEN, ToneGenerator.TONE_CDMA_PIP, 180)

    private fun playSfxOrTone(cue: AudioCue, fallbackTone: Int, fallbackDurationMs: Int) {
        if (muted.get() || released.get()) return
        if (!playSfxOnly(cue, volumeScale = 1f)) {
            playTone(fallbackTone, fallbackDurationMs)
        }
    }

    private fun playSfxOnly(cue: AudioCue, volumeScale: Float): Boolean {
        if (muted.get() || released.get()) return false
        val pool = soundPool ?: return false
        val sampleId = loadedSfxIds[cue] ?: return false
        if (!readySoundIds.contains(sampleId)) return false
        val vol = (cue.baseVolume * volumeScale).coerceIn(0f, 1f)
        return runCatching {
            pool.play(sampleId, vol, vol, 1, 0, 1f) > 0
        }.getOrDefault(false)
    }

    private fun playTone(tone: Int, durationMs: Int) {
        if (muted.get() || released.get()) return
        runCatching {
            toneGenerator?.startTone(tone, durationMs)
        }
    }

    private fun nowMs(): Long = runCatching { SystemClock.elapsedRealtime() }.getOrElse { System.currentTimeMillis() }

    fun release() {
        if (!released.compareAndSet(false, true)) return
        stopMusic()
        stopEngineLoops()
        runCatching { soundPool?.release() }
        soundPool = null
        loadedSfxIds.clear()
        readySoundIds.clear()
        runCatching { toneGenerator?.release() }
        toneGenerator = null
    }

    companion object {
        const val AUDIO_ASSET_DIR = "audio"
    }
}
