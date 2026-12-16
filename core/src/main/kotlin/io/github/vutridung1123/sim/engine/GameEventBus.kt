package io.github.vutridung1123.sim.engine

import io.github.vutridung1123.sim.model.CollectibleType
import io.github.vutridung1123.sim.model.LaneType
import io.github.vutridung1123.sim.state.DeathCause
import io.github.vutridung1123.sim.state.MoveDir

enum class GameEventType {
    HOP_START,
    HOP_LAND,
    BUMP_BLOCKER,
    COIN_COLLECTED,
    POWERUP_COLLECTED,
    SHIELD_TRIGGERED,
    STREAK_STEP,
    FEVER_STARTED,
    FEVER_ENDED,
    TRAIN_WARNING,
    TRAIN_PASSING,
    EMERGENCY_SIREN,
    PLAYER_DIED,
    CHECKPOINT_REACHED,
    SCORE_CHANGED,
    ZONE_CHANGED,
    REVIVE_USED
}

/**
 * Pooled mutable event payload to guarantee zero allocations during gameplay ticks.
 */
class GameEvent {
    var type: GameEventType = GameEventType.HOP_START
    var col: Float = 0f
    var row: Int = 0
    var dir: MoveDir = MoveDir.UP
    var laneType: LaneType = LaneType.SAFE
    var collectibleType: CollectibleType = CollectibleType.COIN
    var deathCause: DeathCause = DeathCause.NONE
    var intArg: Int = 0
    var floatArg: Float = 0f
    var boolArg: Boolean = false

    fun reset() {
        col = 0f
        row = 0
        dir = MoveDir.UP
        laneType = LaneType.SAFE
        collectibleType = CollectibleType.COIN
        deathCause = DeathCause.NONE
        intArg = 0
        floatArg = 0f
        boolArg = false
    }
}

class GameEventBus(capacity: Int = 64) {
    private val buffer = Array(capacity) { GameEvent() }
    private var count = 0

    fun emit(type: GameEventType, configure: (GameEvent) -> Unit = {}) {
        if (count >= buffer.size) return
        val ev = buffer[count++]
        ev.reset()
        ev.type = type
        configure(ev)
    }

    fun drain(consumer: (GameEvent) -> Unit) {
        val n = count
        var i = 0
        while (i < n) {
            consumer(buffer[i])
            i++
        }
        count = 0
    }

    fun clear() {
        count = 0
    }

    val pendingCount: Int get() = count
}
