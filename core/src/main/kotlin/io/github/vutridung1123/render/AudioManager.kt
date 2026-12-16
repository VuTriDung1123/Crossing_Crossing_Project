package io.github.vutridung1123.render

import com.badlogic.gdx.Gdx
import com.badlogic.gdx.audio.Music
import com.badlogic.gdx.audio.Sound
import com.badlogic.gdx.math.MathUtils
import com.badlogic.gdx.utils.Disposable
import kotlin.math.abs

/**
 * Full Audio System implementing GDD Section 9.2:
 * - 3-Layer Adaptive BGM (Layer 1 Base -> Layer 2 Zone 2+ Percussion -> Layer 3 Fever Synth)
 * - Slow-Mo BGM dampening
 * - Pitch randomization (0.95..1.08) + Fever/Streak musical scale on hop & coin
 * - 2D Spatial Audio pan & distance attenuation for trains, sirens & vehicles
 */
class AudioManager : Disposable {
    private val sounds = HashMap<String, Sound>()
    private var bgmLayer1: Music? = null
    private var bgmLayer2: Music? = null
    private var bgmLayer3: Music? = null

    private var l2Blend = 0f
    private var l3Blend = 0f
    private var slowMoDamp = 1f

    var bgmVolume: Float = 0.8f
    var sfxVolume: Float = 1.0f

    init {
        loadSound("hop", "audio/hop.wav")
        loadSound("land_log", "audio/land_log.wav")
        loadSound("bump", "audio/bump.wav")
        loadSound("coin", "audio/coin.wav")
        loadSound("red_coin", "audio/red_coin.wav")
        loadSound("powerup", "audio/powerup.wav")
        loadSound("shield_break", "audio/shield_break.wav")
        loadSound("splash", "audio/splash.wav")
        loadSound("crash", "audio/crash.wav")
        loadSound("train_bell", "audio/train_bell.wav")
        loadSound("train_pass", "audio/train_pass.wav")
        loadSound("police_siren", "audio/police_siren.wav")
        loadSound("fever", "audio/fever.wav")
        loadSound("checkpoint", "audio/checkpoint.wav")
        loadSound("gacha_open", "audio/gacha_open.wav")
        loadSound("ui_click", "audio/ui_click.wav")

        bgmLayer1 = loadMusic("audio/bgm_layer1.wav")
        bgmLayer2 = loadMusic("audio/bgm_layer2.wav")
        bgmLayer3 = loadMusic("audio/bgm_layer3.wav")
        startAdaptiveBgm()
    }

    private fun loadSound(key: String, path: String) {
        try {
            val file = Gdx.files.internal(path)
            if (file.exists()) {
                sounds[key] = Gdx.audio.newSound(file)
            }
        } catch (_: Exception) {
            // Audio device unavailable or headless mode
        }
    }

    private fun loadMusic(path: String): Music? {
        return try {
            val file = Gdx.files.internal(path)
            if (file.exists()) {
                Gdx.audio.newMusic(file).apply {
                    isLooping = true
                    volume = 0f
                }
            } else null
        } catch (_: Exception) {
            null
        }
    }

    private fun startAdaptiveBgm() {
        try {
            bgmLayer1?.play()
            bgmLayer2?.play()
            bgmLayer3?.play()
        } catch (_: Exception) {
        }
    }

    fun updateBgm(dt: Float, zone: Int, isFever: Boolean, isSlowMo: Boolean, isPlaying: Boolean) {
        val targetL2 = if (isPlaying && zone >= 2) 1f else 0f
        val targetL3 = if (isPlaying && isFever) 1f else 0f
        val targetDamp = if (isSlowMo) 0.45f else 1f
        val rate = (dt * 3.0f).coerceIn(0f, 1f)

        l2Blend = MathUtils.lerp(l2Blend, targetL2, rate)
        l3Blend = MathUtils.lerp(l3Blend, targetL3, rate)
        slowMoDamp = MathUtils.lerp(slowMoDamp, targetDamp, rate)

        val master = bgmVolume.coerceIn(0f, 1f) * slowMoDamp * (if (isPlaying) 0.55f else 0.30f)
        bgmLayer1?.volume = master
        bgmLayer2?.volume = master * l2Blend * 0.90f
        bgmLayer3?.volume = master * l3Blend * 0.85f
    }

    fun playHop(pitchBonus: Float = 1.0f) {
        val pitch = (MathUtils.random(0.95f, 1.08f) * pitchBonus).coerceIn(0.6f, 1.85f)
        playSfx("hop", volume = 0.72f, pitch = pitch, pan = 0f)
    }

    fun playCoin(isRed: Boolean) {
        val pitch = MathUtils.random(0.95f, 1.08f)
        playSfx(if (isRed) "red_coin" else "coin", volume = 0.80f, pitch = pitch, pan = 0f)
    }

    fun playSpatial(
        key: String,
        obsX: Float,
        obsRow: Int,
        playerX: Float,
        playerRow: Int,
        baseVolume: Float = 0.85f,
        pitch: Float = 1.0f
    ) {
        val dx = obsX - playerX
        val dr = abs(obsRow - playerRow)
        val attenuation = 1f / (1f + dr * 0.20f + abs(dx) * 0.05f)
        val pan = (dx / 8f).coerceIn(-1f, 1f)
        playSfx(key, volume = (baseVolume * attenuation).coerceIn(0.05f, 1f), pitch = pitch, pan = pan)
    }

    fun playSfx(key: String, volume: Float = 0.85f, pitch: Float = 1.0f, pan: Float = 0f) {
        if (sfxVolume <= 0.001f) return
        val sound = sounds[key] ?: return
        try {
            sound.play((volume * sfxVolume).coerceIn(0f, 1f), pitch.coerceIn(0.5f, 2.0f), pan.coerceIn(-1f, 1f))
        } catch (_: Exception) {
        }
    }

    fun pauseAll() {
        bgmLayer1?.pause()
        bgmLayer2?.pause()
        bgmLayer3?.pause()
    }

    fun resumeAll() {
        startAdaptiveBgm()
    }

    override fun dispose() {
        for (s in sounds.values) s.dispose()
        sounds.clear()
        bgmLayer1?.dispose()
        bgmLayer2?.dispose()
        bgmLayer3?.dispose()
    }
}
