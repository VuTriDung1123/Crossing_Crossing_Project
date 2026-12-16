package io.github.vutridung1123.meta.replay

import io.github.vutridung1123.sim.model.GameConfig
import io.github.vutridung1123.sim.model.PowerUpLevels
import io.github.vutridung1123.sim.state.DailyModifier
import io.github.vutridung1123.sim.state.GameMode
import io.github.vutridung1123.sim.state.GamePhase
import io.github.vutridung1123.sim.state.MoveDir
import io.github.vutridung1123.sim.world.GameWorld
import java.security.MessageDigest

data class ReplayInputEvent(
    val tick: Int,
    val dir: MoveDir
)

data class ReplayRecord(
    val seed: Long,
    val score: Int,
    val characterId: String,
    val events: List<ReplayInputEvent>
) {
    fun computeReplayHash(): String {
        val md = MessageDigest.getInstance("SHA-256")
        val sb = StringBuilder(64 + events.size * 6)
        sb.append(seed).append('|').append(score).append('|').append(characterId).append('|')
        for (ev in events) {
            sb.append(ev.tick).append(':').append(ev.dir.ordinal).append(',')
        }
        val bytes = md.digest(sb.toString().toByteArray(Charsets.UTF_8))
        val hex = StringBuilder(bytes.size * 2)
        for (b in bytes) {
            hex.append(String.format("%02x", b))
        }
        return hex.toString()
    }

    fun serialize(): String {
        val sb = StringBuilder(64 + events.size * 8)
        sb.append("v1|").append(seed).append('|').append(score).append('|').append(characterId).append('|')
        for (i in events.indices) {
            if (i > 0) sb.append(',')
            sb.append(events[i].tick).append(':').append(events[i].dir.ordinal)
        }
        return sb.toString()
    }

    companion object {
        fun deserialize(raw: String?): ReplayRecord? {
            if (raw.isNullOrBlank()) return null
            val parts = raw.split('|')
            if (parts.size < 5 || parts[0] != "v1") return null
            val seed = parts[1].toLongOrNull() ?: return null
            val score = parts[2].toIntOrNull() ?: return null
            val charId = parts[3]
            val list = ArrayList<ReplayInputEvent>()
            val evStr = parts[4]
            if (evStr.isNotBlank()) {
                for (token in evStr.split(',')) {
                    val pair = token.split(':')
                    if (pair.size != 2) continue
                    val tick = pair[0].toIntOrNull() ?: continue
                    val ord = pair[1].toIntOrNull() ?: continue
                    val dir = MoveDir.entries.getOrNull(ord) ?: continue
                    list.add(ReplayInputEvent(tick, dir))
                }
            }
            return ReplayRecord(seed, score, charId, list)
        }
    }
}

/**
 * Records player inputs per simulation tick so personal best runs can be replayed as Ghosts (GDD 5.3)
 * and hashed for anti-cheat leaderboard validation (TDD 8.5).
 */
class InputRecorder {
    private val events = ArrayList<ReplayInputEvent>(256)
    private var seed: Long = 0L
    private var characterId: String = "char_chicken"

    fun startRecording(seed: Long, characterId: String) {
        events.clear()
        this.seed = seed
        this.characterId = characterId
    }

    fun record(tick: Int, dir: MoveDir) {
        events.add(ReplayInputEvent(tick, dir))
    }

    fun buildRecord(finalScore: Int): ReplayRecord {
        return ReplayRecord(
            seed = seed,
            score = finalScore,
            characterId = characterId,
            events = ArrayList(events)
        )
    }
}

/**
 * Deterministic Ghost Replay driver (GDD 5.3): runs a synchronized shadow GameWorld on the exact
 * same seed so a translucent ghost character races alongside the player!
 */
class GhostPlayer {
    private val ghostWorld = GameWorld()
    private var record: ReplayRecord? = null
    private var eventCursor = 0

    var active: Boolean = false
        private set

    val col: Float get() = ghostWorld.player.col
    val renderRow: Float get() = ghostWorld.player.renderRow
    val row: Int get() = ghostWorld.player.row
    val elevation: Float get() = ghostWorld.player.elevation
    val score: Int get() = ghostWorld.player.score

    fun start(
        replayRecord: ReplayRecord,
        levels: PowerUpLevels = PowerUpLevels(),
        modifier: DailyModifier = DailyModifier.NONE,
        enableFtue: Boolean = false
    ) {
        record = replayRecord
        eventCursor = 0
        ghostWorld.startNewRun(
            seed = replayRecord.seed,
            mode = GameMode.CLASSIC,
            modifier = modifier,
            levels = levels,
            enableFtue = enableFtue
        )
        active = true
    }

    fun stop() {
        active = false
        record = null
        eventCursor = 0
    }

    fun stepToTick(targetTick: Int) {
        if (!active) return
        val rec = record ?: return
        while (ghostWorld.simTick < targetTick && ghostWorld.phase == GamePhase.PLAYING) {
            val nextTick = ghostWorld.simTick
            while (eventCursor < rec.events.size && rec.events[eventCursor].tick <= nextTick) {
                ghostWorld.onMoveInput(rec.events[eventCursor].dir)
                eventCursor++
            }
            ghostWorld.stepFixed(GameConfig.FIXED_DT)
        }
        if (ghostWorld.phase != GamePhase.PLAYING) {
            active = false
        }
    }
}
