package io.github.vutridung1123.sim.systems

import io.github.vutridung1123.sim.engine.SeededRng
import io.github.vutridung1123.sim.model.GameConfig
import kotlin.math.exp
import kotlin.math.min

/**
 * Camera tracking, fair auto-scroll with train dynamic pacing, SmoothDamp following,
 * and trauma-squared screen shake (GDD 2.3 + Section 3.2 refinement).
 */
class CameraSystem {
    var focusRow: Float = 1.5f
    var focusCol: Float = 0f

    var trauma: Float = 0f
        private set
    var shakeX: Float = 0f
        private set
    var shakeY: Float = 0f
        private set
    var shakeZ: Float = 0f
        private set

    var reducedMotion: Boolean = false
    private val shakeRng = SeededRng(0x5A17E123L)

    fun reset(startRow: Float = 1.5f, startCol: Float = 0f) {
        focusRow = startRow
        focusCol = startCol
        trauma = 0f
        shakeX = 0f
        shakeY = 0f
        shakeZ = 0f
    }

    fun addTrauma(amount: Float) {
        if (reducedMotion) return
        trauma = (trauma + amount).coerceIn(0f, 1f)
    }

    fun computeAutoScrollSpeed(score: Int, trainBlockingAhead: Boolean, timeScale: Float): Float {
        val bonus = min(GameConfig.CAMERA_MAX_BONUS, score * GameConfig.CAMERA_SCORE_FACTOR)
        var speed = GameConfig.CAMERA_BASE_SPEED + bonus
        if (trainBlockingAhead) {
            speed *= GameConfig.CAMERA_TRAIN_PACING_FACTOR
        }
        return speed * timeScale
    }

    fun update(
        dt: Float,
        playerCol: Float,
        playerRow: Float,
        score: Int,
        autoScrollActive: Boolean,
        trainBlockingAhead: Boolean,
        timeScale: Float
    ) {
        if (autoScrollActive) {
            val vCam = computeAutoScrollSpeed(score, trainBlockingAhead, timeScale)
            focusRow += vCam * dt
        }

        // Elastic smooth catch-up if player leads beyond threshold (GDD 2.3)
        val desiredRow = playerRow + 1.4f
        if (desiredRow - focusRow > GameConfig.CAMERA_LEAD_THRESHOLD) {
            val factor = 1f - exp(-7.5f * dt)
            focusRow += (desiredRow - focusRow) * factor
        } else if (desiredRow > focusRow) {
            val factor = 1f - exp(-3.5f * dt)
            focusRow += (desiredRow - focusRow) * factor
        }

        // Smooth horizontal follow clamped gently so edges stay well-framed
        val targetCol = (playerCol * 0.65f).coerceIn(-3.0f, 3.0f)
        val colFactor = 1f - exp(-6.0f * dt)
        focusCol += (targetCol - focusCol) * colFactor

        // Trauma^2 Screen Shake decay
        if (trauma > 0f) {
            val shake = trauma * trauma
            val maxOffset = 0.55f
            shakeX = (shakeRng.nextFloat() * 2f - 1f) * maxOffset * shake
            shakeY = (shakeRng.nextFloat() * 2f - 1f) * maxOffset * 0.6f * shake
            shakeZ = (shakeRng.nextFloat() * 2f - 1f) * maxOffset * shake
            trauma = (trauma - 1.6f * dt).coerceAtLeast(0f)
        } else {
            shakeX = 0f
            shakeY = 0f
            shakeZ = 0f
        }
    }

    fun isPlayerBehindBottomEdge(playerRow: Float): Boolean {
        return (focusRow - playerRow) > GameConfig.CAMERA_BOTTOM_DEATH_BEHIND
    }
}
