package io.github.vutridung1123.sim.generator

import io.github.vutridung1123.sim.engine.SeededRng
import io.github.vutridung1123.sim.engine.SimplePool
import io.github.vutridung1123.sim.model.*
import io.github.vutridung1123.sim.state.DailyModifier
import io.github.vutridung1123.sim.state.GameMode

interface LaneGenerator {
    fun reset(
        seed: Long,
        mode: GameMode = GameMode.CLASSIC,
        modifier: DailyModifier = DailyModifier.NONE,
        enableFtue: Boolean = false,
        biomeId: String = "classic_meadow"
    )

    fun generateLane(
        row: Int,
        lane: LaneData,
        prevLane: LaneData?,
        entityPool: SimplePool<LaneEntity>,
        collectiblePool: SimplePool<CollectibleItem>
    )

    fun zoneForRow(row: Int): Int
}

/**
 * Clean Phase 1 baseline generator with hard borders, guaranteed open path,
 * gap-spaced vehicles/logs, and basic coins so Phase 1 is immediately playable & testable.
 * Replaced/upgraded by full ChunkGenerator + SolvabilityValidator in Phase 2.
 */
class BasicLaneGenerator : LaneGenerator {
    private val rng = SeededRng(1L)
    private var lastRiverDir = 1
    private var openCol = 0

    override fun reset(
        seed: Long,
        mode: GameMode,
        modifier: DailyModifier,
        enableFtue: Boolean,
        biomeId: String
    ) {
        rng.reseed(seed)
        lastRiverDir = 1
        openCol = 0
    }

    override fun zoneForRow(row: Int): Int = when {
        row <= 15 -> 0
        row <= 50 -> 1
        row <= 120 -> 2
        row <= 250 -> 3
        row <= 400 -> 4
        else -> 5
    }

    override fun generateLane(
        row: Int,
        lane: LaneData,
        prevLane: LaneData?,
        entityPool: SimplePool<LaneEntity>,
        collectiblePool: SimplePool<CollectibleItem>
    ) {
        lane.reset()
        lane.row = row
        lane.active = true

        // Starting safe platform rows [-6..3]
        if (row <= 3) {
            lane.type = LaneType.SAFE
            populateHardBorders(lane)
            if (row < 0) {
                // Behind start: sparse trees leaving center clear
                for (c in GameConfig.PLAYABLE_MIN_COL..GameConfig.PLAYABLE_MAX_COL) {
                    if (c != 0 && rng.nextBoolean(0.35f)) {
                        lane.setBlocker(c, StaticBlockerType.TREE_2)
                    }
                }
            }
            return
        }

        val r = rng.nextFloat()
        lane.type = when {
            r < 0.34f -> LaneType.SAFE
            r < 0.68f -> LaneType.ROAD
            r < 0.90f -> LaneType.RIVER
            else -> LaneType.RAILROAD
        }

        when (lane.type) {
            LaneType.SAFE -> {
                populateHardBorders(lane)
                val nextOpen = (openCol + rng.nextInt(-1, 1)).coerceIn(GameConfig.PLAYABLE_MIN_COL, GameConfig.PLAYABLE_MAX_COL)
                for (c in GameConfig.PLAYABLE_MIN_COL..GameConfig.PLAYABLE_MAX_COL) {
                    if (c == openCol || c == nextOpen) continue
                    if (rng.nextBoolean(0.22f)) {
                        lane.setBlocker(c, if (rng.nextBoolean(0.75f)) StaticBlockerType.TREE_2 else StaticBlockerType.ROCK)
                    }
                }
                openCol = nextOpen
            }
            LaneType.ROAD -> {
                lane.direction = rng.nextSign()
                lane.speed = rng.nextFloat(2.8f, 4.4f)
                lane.hasDashedLineBottom = prevLane?.type == LaneType.ROAD
                lane.hasCurbBottom = prevLane?.type == LaneType.SAFE
                spawnSpacedEntities(lane, entityPool, EntityKind.SEDAN, minGap = 4.2f, maxGap = 6.5f)
            }
            LaneType.RIVER -> {
                lastRiverDir = -lastRiverDir
                lane.direction = lastRiverDir
                lane.speed = rng.nextFloat(1.8f, 3.0f)
                spawnSpacedEntities(lane, entityPool, EntityKind.LOG_MEDIUM, minGap = 2.6f, maxGap = 4.0f)
            }
            LaneType.RAILROAD -> {
                lane.trainDir = rng.nextSign()
                lane.trainSpeed = rng.nextFloat(GameConfig.TRAIN_SPEED_MIN, GameConfig.TRAIN_SPEED_MAX)
                lane.trainLength = rng.nextFloat(GameConfig.TRAIN_LENGTH_MIN, GameConfig.TRAIN_LENGTH_MAX)
                lane.trainTimer = rng.nextFloat(GameConfig.TRAIN_IDLE_MIN, GameConfig.TRAIN_IDLE_MAX)
                lane.trainState = TrainState.IDLE
            }
            else -> Unit
        }
    }

    private fun populateHardBorders(lane: LaneData) {
        for (c in GameConfig.TERRAIN_MIN_COL..GameConfig.TERRAIN_MAX_COL) {
            if (c < GameConfig.PLAYABLE_MIN_COL || c > GameConfig.PLAYABLE_MAX_COL) {
                val isHardBorder = c in GameConfig.HARD_BORDER_MIN_COL..GameConfig.HARD_BORDER_MAX_COL
                if (isHardBorder || rng.nextBoolean(0.55f)) {
                    lane.setBlocker(c, if (rng.nextBoolean(0.8f)) StaticBlockerType.TREE_2 else StaticBlockerType.ROCK)
                }
            }
        }
    }

    private fun spawnSpacedEntities(
        lane: LaneData,
        pool: SimplePool<LaneEntity>,
        kind: EntityKind,
        minGap: Float,
        maxGap: Float
    ) {
        var cursor = GameConfig.ENTITY_WRAP_MIN_X + rng.nextFloat(0f, 3f)
        while (cursor < GameConfig.ENTITY_WRAP_MAX_X - kind.defaultWidth) {
            val e = pool.obtain()
            e.kind = kind
            e.width = kind.defaultWidth
            e.x = cursor
            e.speed = lane.speed
            e.dir = lane.direction
            e.colorVariant = rng.nextInt(5)
            e.active = true
            lane.entities.add(e)
            cursor += e.width + rng.nextFloat(minGap, maxGap)
        }
    }
}
