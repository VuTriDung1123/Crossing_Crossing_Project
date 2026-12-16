package io.github.vutridung1123.sim.systems

import io.github.vutridung1123.sim.model.GameConfig
import io.github.vutridung1123.sim.state.MoveDir

/**
 * Input Buffer (GDD 2.1): stores 1 queued direction for up to 150ms when triggered during
 * the 65%-99% window of an active hop, preventing missed inputs during fast play and
 * guaranteeing no accidental diagonal or double-tile jumps.
 */
class InputBufferSystem(
    private val ttlSeconds: Float = GameConfig.INPUT_BUFFER_TTL
) {
    private var bufferedDir: MoveDir? = null
    private var remainingTtl: Float = 0f

    fun queue(dir: MoveDir) {
        bufferedDir = dir
        remainingTtl = ttlSeconds
    }

    fun update(dt: Float) {
        if (bufferedDir != null) {
            remainingTtl -= dt
            if (remainingTtl <= 0f) {
                clear()
            }
        }
    }

    fun consume(): MoveDir? {
        val dir = bufferedDir
        clear()
        return dir
    }

    fun peek(): MoveDir? = bufferedDir

    fun clear() {
        bufferedDir = null
        remainingTtl = 0f
    }
}
