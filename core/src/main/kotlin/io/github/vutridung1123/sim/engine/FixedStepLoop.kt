package io.github.vutridung1123.sim.engine

import io.github.vutridung1123.sim.model.GameConfig

/**
 * Fixed-timestep simulation driver (60Hz) with delta clamping to prevent tunneling
 * when the app resumes from background or encounters frame hiccups.
 */
class FixedStepLoop(
    val fixedDt: Float = GameConfig.FIXED_DT,
    val maxFrameDelta: Float = GameConfig.MAX_FRAME_DELTA,
    val maxStepsPerFrame: Int = GameConfig.MAX_FIXED_STEPS_PER_FRAME
) {
    private var accumulator: Float = 0f

    /** Interpolation fraction in [0, 1) for smooth rendering between physics ticks. */
    var alpha: Float = 0f
        private set

    fun reset() {
        accumulator = 0f
        alpha = 0f
    }

    fun advance(rawDelta: Float, onStep: (Float) -> Unit): Int {
        val clamped = rawDelta.coerceIn(0f, maxFrameDelta)
        accumulator += clamped
        var steps = 0
        while (accumulator >= fixedDt && steps < maxStepsPerFrame) {
            onStep(fixedDt)
            accumulator -= fixedDt
            steps++
        }
        if (steps == maxStepsPerFrame && accumulator >= fixedDt) {
            accumulator = 0f
        }
        alpha = (accumulator / fixedDt).coerceIn(0f, 1f)
        return steps
    }
}
