package io.github.vutridung1123.sim.generator

import io.github.vutridung1123.sim.engine.SeededRng
import io.github.vutridung1123.sim.engine.SimplePool
import io.github.vutridung1123.sim.model.*
import io.github.vutridung1123.sim.state.DailyModifier
import io.github.vutridung1123.sim.state.GameMode

/**
 * Full Procedural Chunk Generator implementing GDD Sections 3.1, 4.1, 4.2, 4.3, 5.1:
 * - Chunk-based segments (1..6 homogeneous lanes separated by >= 1 SAFE lane)
 * - Anti-repetition between hazard chunks
 * - Guaranteed wrap-safe gap invariants (Road G_min >= 2.2, Moving River G_max <= 4.5)
 * - Alternating moving River directions
 * - Scripted FTUE onboarding for Zone 0
 * - SolvabilityValidator bitmask BFS on every static/lily row
 * - Power-ups every 35..50 rows & risky Gold/Red coins
 */
class ChunkGenerator : LaneGenerator {
    private enum class ChunkKind {
        SAFE,
        ROAD,
        RIVER,
        RAILROAD,
        SPECIAL_ICE,
        SPECIAL_MUD,
        EXPRESSWAY
    }

    private val rng = SeededRng(1L)
    val validator = SolvabilityValidator()

    private var mode: GameMode = GameMode.CLASSIC
    private var modifier: DailyModifier = DailyModifier.NONE
    private var enableFtue: Boolean = false
    private var biomeId: String = "classic_meadow"

    // Chunk state machine
    private var currentChunkKind: ChunkKind = ChunkKind.SAFE
    private var lastHazardKind: ChunkKind = ChunkKind.SAFE
    private var chunkRemainingLanes: Int = 0
    private var chunkIndexInSegment: Int = 0

    // River continuity state
    private var lastMovingRiverDir: Int = 1
    private var prevRiverWasStatic: Boolean = false

    // Power-up pacing: 1 every 35..50 rows (GDD 5.1)
    private var nextPowerUpRow: Int = 38

    override fun reset(
        seed: Long,
        mode: GameMode,
        modifier: DailyModifier,
        enableFtue: Boolean,
        biomeId: String
    ) {
        rng.reseed(seed)
        validator.reset()
        this.mode = mode
        this.modifier = modifier
        this.enableFtue = enableFtue
        this.biomeId = biomeId
        currentChunkKind = ChunkKind.SAFE
        lastHazardKind = ChunkKind.SAFE
        chunkRemainingLanes = 0
        chunkIndexInSegment = 0
        lastMovingRiverDir = if (rng.nextBoolean()) 1 else -1
        prevRiverWasStatic = false
        nextPowerUpRow = if (enableFtue) 11 else rng.nextInt(35, 50)
    }

    override fun zoneForRow(row: Int): Int = DifficultyCurve.zoneForRow(row)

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

        // Rows behind start [-6..-1] and spawn rows [0..3]
        if (row <= 3) {
            generateStartZoneLane(row, lane)
            return
        }

        // Scripted FTUE Onboarding Zone 0 (rows 4..15)
        if (enableFtue && row <= 15) {
            generateFtueLane(row, lane, entityPool, collectiblePool)
            return
        }

        val profile = DifficultyCurve.profileForRow(row, modifier)

        if (chunkRemainingLanes <= 0) {
            chooseNextChunk(profile)
        }

        when (currentChunkKind) {
            ChunkKind.SAFE -> generateSafeLane(lane, profile, collectiblePool, row)
            ChunkKind.ROAD -> generateRoadLane(lane, profile, entityPool, collectiblePool, isExpressway = false)
            ChunkKind.EXPRESSWAY -> generateExpresswayLane(lane, profile, entityPool, collectiblePool)
            ChunkKind.RIVER -> generateRiverLane(lane, profile, entityPool, collectiblePool)
            ChunkKind.RAILROAD -> generateRailroadLane(lane, profile, collectiblePool)
            ChunkKind.SPECIAL_ICE -> generateSpecialSurfaceLane(lane, LaneType.ICE, collectiblePool)
            ChunkKind.SPECIAL_MUD -> generateSpecialSurfaceLane(lane, LaneType.MUD, collectiblePool)
        }

        chunkRemainingLanes--
        chunkIndexInSegment++
    }

    private fun generateStartZoneLane(row: Int, lane: LaneData) {
        lane.type = LaneType.SAFE
        populateHardBorders(lane)
        if (row < 0) {
            for (c in GameConfig.PLAYABLE_MIN_COL..GameConfig.PLAYABLE_MAX_COL) {
                if (c != 0 && rng.nextBoolean(0.35f)) {
                    lane.setBlocker(c, randomBlocker())
                }
            }
        } else if (row in 1..3) {
            // Keep center 3 columns completely open at start so player gets instant clarity
            for (c in GameConfig.PLAYABLE_MIN_COL..GameConfig.PLAYABLE_MAX_COL) {
                if (c in -1..1) continue
                if (rng.nextBoolean(0.22f)) {
                    lane.setBlocker(c, randomBlocker())
                }
            }
        }
        validator.validateAndRepairStaticLane(lane, rng)
    }

    private fun generateFtueLane(
        row: Int,
        lane: LaneData,
        entityPool: SimplePool<LaneEntity>,
        collectiblePool: SimplePool<CollectibleItem>
    ) {
        val profile = DifficultyCurve.profileForRow(row, modifier)
        when (row) {
            4 -> {
                lane.type = LaneType.ROAD
                lane.direction = 1
                lane.speed = 2.4f
                spawnGapVehicles(lane, entityPool, EntityKind.SEDAN, minGap = 5.5f, maxGap = 7.0f)
                validator.markDynamicLaneFullyReachable()
                spawnCoin(lane, collectiblePool, 0f, CollectibleType.COIN)
            }
            5, 8, 10, 14, 15 -> {
                lane.type = LaneType.SAFE
                populateHardBorders(lane)
                for (c in GameConfig.PLAYABLE_MIN_COL..GameConfig.PLAYABLE_MAX_COL) {
                    if (c in -1..1) continue
                    if (rng.nextBoolean(0.25f)) lane.setBlocker(c, StaticBlockerType.TREE_2)
                }
                validator.validateAndRepairStaticLane(lane, rng)
                if (row == 5 || row == 10) spawnCoin(lane, collectiblePool, 0f, CollectibleType.COIN)
            }
            6, 7 -> {
                lane.type = LaneType.RIVER
                lane.isStaticRiver = false
                lane.direction = if (row == 6) 1 else -1
                lane.speed = 1.6f
                spawnGapRiverPlatforms(lane, entityPool, EntityKind.LOG_LONG, minGap = 2.0f, maxGap = 3.2f)
                validator.markDynamicLaneFullyReachable()
            }
            9 -> {
                lane.type = LaneType.RIVER
                lane.isStaticRiver = true
                var mask = validator.colToBit(-2) or validator.colToBit(0) or validator.colToBit(2)
                mask = validator.validateAndRepairLilyMask(mask, rng)
                spawnLilyPadsFromMask(lane, entityPool, mask, allowCracked = false)
            }
            11 -> {
                lane.type = LaneType.SAFE
                populateHardBorders(lane)
                validator.validateAndRepairStaticLane(lane, rng)
                // First Power-up (Bubble Shield) right in the tutorial!
                spawnCoin(lane, collectiblePool, 0f, CollectibleType.SHIELD)
                nextPowerUpRow = 48
            }
            12, 13 -> {
                lane.type = LaneType.ROAD
                lane.direction = if (row == 12) -1 else 1
                lane.speed = 2.7f * profile.speedMultiplier
                spawnGapVehicles(lane, entityPool, EntityKind.SEDAN, minGap = 4.6f, maxGap = 6.5f)
                validator.markDynamicLaneFullyReachable()
            }
        }
    }

    private fun chooseNextChunk(profile: ZoneProfile) {
        chunkIndexInSegment = 0
        // Always separate hazard chunks with at least 1 SAFE lane (GDD 4.1)
        if (currentChunkKind != ChunkKind.SAFE) {
            currentChunkKind = ChunkKind.SAFE
            chunkRemainingLanes = rng.nextInt(1, 2)
            prevRiverWasStatic = false
            return
        }

        // Daily Modifier: Rails and Rivers only!
        if (modifier == DailyModifier.RAILS_AND_RIVERS) {
            currentChunkKind = if (lastHazardKind == ChunkKind.RIVER) ChunkKind.RAILROAD else ChunkKind.RIVER
            lastHazardKind = currentChunkKind
            chunkRemainingLanes = if (currentChunkKind == ChunkKind.RAILROAD) {
                if (profile.allowDoubleRailroad && rng.nextBoolean(0.45f)) 2 else 1
            } else {
                rng.nextInt(2, profile.maxChunkLanes.coerceAtLeast(2))
            }
            return
        }

        // Pick next hazard chunk with anti-repetition
        val candidates = ArrayList<ChunkKind>(6)
        if (lastHazardKind != ChunkKind.ROAD) candidates.add(ChunkKind.ROAD)
        if (lastHazardKind != ChunkKind.RIVER) candidates.add(ChunkKind.RIVER)
        if (profile.allowRailroad && lastHazardKind != ChunkKind.RAILROAD) candidates.add(ChunkKind.RAILROAD)
        if (profile.allowSpecialBiomes) {
            if (lastHazardKind != ChunkKind.EXPRESSWAY && rng.nextBoolean(0.45f)) candidates.add(ChunkKind.EXPRESSWAY)
            if (lastHazardKind != ChunkKind.SPECIAL_ICE && rng.nextBoolean(0.35f)) candidates.add(ChunkKind.SPECIAL_ICE)
            if (lastHazardKind != ChunkKind.SPECIAL_MUD && rng.nextBoolean(0.35f)) candidates.add(ChunkKind.SPECIAL_MUD)
        }

        val picked = candidates[rng.nextInt(candidates.size)]
        currentChunkKind = picked
        lastHazardKind = picked
        prevRiverWasStatic = false

        chunkRemainingLanes = when (picked) {
            ChunkKind.ROAD -> rng.nextInt(1, profile.maxChunkLanes.coerceAtMost(5))
            ChunkKind.RIVER -> rng.nextInt(1, profile.maxChunkLanes.coerceAtMost(6))
            ChunkKind.RAILROAD -> if (profile.allowDoubleRailroad && rng.nextBoolean(0.35f)) 2 else 1
            ChunkKind.EXPRESSWAY -> 2 // Always 2 opposite fast lanes with median divider!
            ChunkKind.SPECIAL_ICE -> rng.nextInt(1, 2)
            ChunkKind.SPECIAL_MUD -> rng.nextInt(1, 2)
            ChunkKind.SAFE -> 1
        }
    }

    private fun generateSafeLane(
        lane: LaneData,
        profile: ZoneProfile,
        collectiblePool: SimplePool<CollectibleItem>,
        row: Int
    ) {
        lane.type = LaneType.SAFE
        populateHardBorders(lane)

        val density = (0.18f + profile.zone * 0.03f).coerceAtMost(0.34f)
        for (c in GameConfig.PLAYABLE_MIN_COL..GameConfig.PLAYABLE_MAX_COL) {
            if (rng.nextBoolean(density)) {
                lane.setBlocker(c, randomBlocker())
            }
        }
        val reachable = validator.validateAndRepairStaticLane(lane, rng)
        maybeSpawnCollectibleOnStaticMask(lane, reachable, collectiblePool, row)
    }

    private fun generateSpecialSurfaceLane(
        lane: LaneData,
        surfaceType: LaneType,
        collectiblePool: SimplePool<CollectibleItem>
    ) {
        lane.type = surfaceType
        populateHardBorders(lane)
        for (c in GameConfig.PLAYABLE_MIN_COL..GameConfig.PLAYABLE_MAX_COL) {
            if (rng.nextBoolean(0.16f)) {
                lane.setBlocker(c, if (surfaceType == LaneType.ICE) StaticBlockerType.ROCK else StaticBlockerType.TREE_1)
            }
        }
        val reachable = validator.validateAndRepairStaticLane(lane, rng)
        maybeSpawnCollectibleOnStaticMask(lane, reachable, collectiblePool, lane.row)
    }

    private fun generateRoadLane(
        lane: LaneData,
        profile: ZoneProfile,
        entityPool: SimplePool<LaneEntity>,
        collectiblePool: SimplePool<CollectibleItem>,
        isExpressway: Boolean
    ) {
        lane.type = if (isExpressway) LaneType.EXPRESSWAY else LaneType.ROAD
        lane.direction = rng.nextSign()

        val kind = pickVehicleKind(profile, isExpressway)
        val baseSpeed = when (kind) {
            EntityKind.BIKE -> rng.nextFloat(4.5f, 6.0f)
            EntityKind.SEDAN -> rng.nextFloat(2.8f, 4.2f)
            EntityKind.VAN -> rng.nextFloat(2.4f, 3.5f)
            EntityKind.TRUCK -> rng.nextFloat(1.6f, 2.5f)
            EntityKind.POLICE -> rng.nextFloat(6.5f, 8.0f)
            else -> 3.2f
        }
        lane.speed = baseSpeed * profile.speedMultiplier * (if (isExpressway) 1.22f else 1.0f)

        // Gap-based spawning with G_min >= 2.2 strictly enforced (GDD 4.1)
        val minGap = when (kind) {
            EntityKind.POLICE -> 12.0f
            EntityKind.TRUCK -> 4.2f
            EntityKind.BIKE -> 4.6f
            else -> (3.8f - profile.zone * 0.25f).coerceAtLeast(2.4f)
        }
        val maxGap = minGap + when (kind) {
            EntityKind.POLICE -> 6.0f
            EntityKind.TRUCK -> 4.5f
            else -> 3.8f
        }

        spawnGapVehicles(lane, entityPool, kind, minGap = minGap, maxGap = maxGap)
        validator.markDynamicLaneFullyReachable()

        // Coins / Power-up on road
        if (lane.row >= nextPowerUpRow) {
            spawnRandomPowerUp(lane, collectiblePool, rng.nextInt(GameConfig.PLAYABLE_MIN_COL, GameConfig.PLAYABLE_MAX_COL).toFloat())
        } else if (rng.nextBoolean(if (isExpressway) 0.28f else 0.16f)) {
            val coinType = if (isExpressway && rng.nextBoolean(0.45f)) CollectibleType.RED_COIN else CollectibleType.COIN
            spawnCoin(lane, collectiblePool, rng.nextInt(GameConfig.PLAYABLE_MIN_COL, GameConfig.PLAYABLE_MAX_COL).toFloat(), coinType)
        }
    }

    private fun generateExpresswayLane(
        lane: LaneData,
        profile: ZoneProfile,
        entityPool: SimplePool<LaneEntity>,
        collectiblePool: SimplePool<CollectibleItem>
    ) {
        generateRoadLane(lane, profile, entityPool, collectiblePool, isExpressway = true)
        // Enforce strictly opposite direction between lane 0 and lane 1 of expressway + median barrier!
        lane.direction = if (chunkIndexInSegment == 0) 1 else -1
        for (i in 0 until lane.entities.size) {
            lane.entities[i].dir = lane.direction
        }
        if (chunkIndexInSegment == 1) {
            lane.hasMedianBarrier = true
        }
    }

    private fun generateRiverLane(
        lane: LaneData,
        profile: ZoneProfile,
        entityPool: SimplePool<LaneEntity>,
        collectiblePool: SimplePool<CollectibleItem>
    ) {
        lane.type = LaneType.RIVER

        // Decide Static Lily Pad lane vs Moving River lane
        // Avoid too many static lily rows in a row, and ensure solvability always holds
        val wantStatic = !prevRiverWasStatic && rng.nextBoolean(0.24f)
        if (wantStatic) {
            lane.isStaticRiver = true
            lane.direction = 0
            lane.speed = 0f
            prevRiverWasStatic = true

            var padMask = 0
            val padCount = rng.nextInt(3, 5)
            repeat(padCount) {
                val bit = rng.nextInt(GameConfig.PLAYABLE_COLS)
                padMask = padMask or (1 shl bit)
            }
            padMask = validator.validateAndRepairLilyMask(padMask, rng)
            spawnLilyPadsFromMask(lane, entityPool, padMask, allowCracked = profile.allowCrackedLily)
            maybeSpawnCollectibleOnStaticMask(lane, padMask, collectiblePool, lane.row)
            return
        }

        // Moving River lane: MUST alternate direction from previous moving river lane (GDD 4.1)
        lane.isStaticRiver = false
        prevRiverWasStatic = false
        lastMovingRiverDir = -lastMovingRiverDir
        lane.direction = lastMovingRiverDir

        val kind = pickRiverPlatformKind(profile)
        val baseSpeed = when (kind) {
            EntityKind.LOG_LONG -> rng.nextFloat(1.4f, 2.2f)
            EntityKind.LOG_MEDIUM -> rng.nextFloat(1.7f, 2.7f)
            EntityKind.LOG_SHORT -> rng.nextFloat(2.0f, 3.0f)
            EntityKind.TURTLE_2, EntityKind.TURTLE_3 -> rng.nextFloat(1.6f, 2.5f)
            EntityKind.CROCODILE -> rng.nextFloat(1.8f, 2.6f)
            else -> 2.0f
        }
        lane.speed = baseSpeed * profile.speedMultiplier

        // Gap-based spawning with G_max <= 4.5 strictly guaranteed (GDD 4.1)!
        val minGap = when (kind) {
            EntityKind.LOG_SHORT -> 1.8f
            else -> 2.0f
        }
        val maxGap = (3.4f + profile.zone * 0.20f).coerceAtMost(4.2f)

        spawnGapRiverPlatforms(lane, entityPool, kind, minGap = minGap, maxGap = maxGap)
        validator.markDynamicLaneFullyReachable()

        // Attach risky coin / red coin / powerup to one of the floating platforms!
        if (lane.entities.isNotEmpty()) {
            val host = lane.entities[rng.nextInt(lane.entities.size)]
            val risky = kind == EntityKind.TURTLE_2 || kind == EntityKind.TURTLE_3 || kind == EntityKind.CROCODILE
            if (lane.row >= nextPowerUpRow) {
                spawnPowerUpOnPlatform(lane, collectiblePool, host)
            } else if (rng.nextBoolean(if (risky) 0.38f else 0.18f)) {
                val coinType = if (risky && rng.nextBoolean(0.55f)) CollectibleType.RED_COIN else CollectibleType.COIN
                val item = collectiblePool.obtain()
                item.type = coinType
                item.row = lane.row
                item.attachedEntity = host
                item.attachedOffsetX = if (kind == EntityKind.CROCODILE) {
                    // Place coin safely on crocodile's back (away from jaws)
                    if (host.dir > 0) 0.8f else host.width - 0.8f
                } else {
                    host.width * 0.5f
                }
                item.col = host.x + item.attachedOffsetX
                item.bobPhase = rng.nextFloat(0f, 6.28f)
                item.active = true
                lane.collectibles.add(item)
            }
        }
    }

    private fun generateRailroadLane(
        lane: LaneData,
        profile: ZoneProfile,
        collectiblePool: SimplePool<CollectibleItem>
    ) {
        lane.type = LaneType.RAILROAD
        lane.trainDir = rng.nextSign()
        lane.trainSpeed = rng.nextFloat(GameConfig.TRAIN_SPEED_MIN, GameConfig.TRAIN_SPEED_MAX) *
            (0.95f + profile.zone * 0.04f)
        lane.trainLength = rng.nextFloat(GameConfig.TRAIN_LENGTH_MIN, GameConfig.TRAIN_LENGTH_MAX)
        lane.trainState = TrainState.IDLE
        lane.trainTimer = rng.nextFloat(GameConfig.TRAIN_IDLE_MIN, GameConfig.TRAIN_IDLE_MAX)
        validator.markDynamicLaneFullyReachable()

        // Risky Red Coin on railroad tracks! (GDD 5.1)
        if (rng.nextBoolean(0.32f)) {
            val col = rng.nextInt(GameConfig.PLAYABLE_MIN_COL, GameConfig.PLAYABLE_MAX_COL).toFloat()
            spawnCoin(lane, collectiblePool, col, if (rng.nextBoolean(0.5f)) CollectibleType.RED_COIN else CollectibleType.COIN)
        }
    }

    private fun pickVehicleKind(profile: ZoneProfile, isExpressway: Boolean): EntityKind {
        val r = rng.nextFloat()
        if (profile.allowPolice && r < (if (isExpressway) 0.22f else 0.12f)) return EntityKind.POLICE
        return when {
            r < 0.30f -> EntityKind.BIKE
            r < 0.62f -> EntityKind.SEDAN
            r < 0.82f -> EntityKind.VAN
            else -> EntityKind.TRUCK
        }
    }

    private fun pickRiverPlatformKind(profile: ZoneProfile): EntityKind {
        val r = rng.nextFloat()
        if (profile.allowCrocodile && r < 0.18f) return EntityKind.CROCODILE
        if (profile.allowTurtles && r < 0.38f) {
            return if (rng.nextBoolean()) EntityKind.TURTLE_2 else EntityKind.TURTLE_3
        }
        if (modifier == DailyModifier.NO_LONG_LOGS) {
            return if (rng.nextBoolean(0.55f)) EntityKind.LOG_SHORT else EntityKind.LOG_MEDIUM
        }
        if (profile.allowShortLogs && r < 0.62f) return EntityKind.LOG_SHORT
        return if (rng.nextBoolean(0.55f)) EntityKind.LOG_MEDIUM else EntityKind.LOG_LONG
    }

    /**
     * Wrap-safe gap-based vehicle spawner: guarantees gap >= minGap (always >= 2.2) between
     * EVERY adjacent pair including across the wrap boundary!
     */
    private fun spawnGapVehicles(
        lane: LaneData,
        pool: SimplePool<LaneEntity>,
        kind: EntityKind,
        minGap: Float,
        maxGap: Float
    ) {
        val safeMinGap = minGap.coerceAtLeast(2.25f)
        val safeMaxGap = maxGap.coerceAtLeast(safeMinGap + 0.5f)
        val span = GameConfig.ENTITY_WRAP_MAX_X - GameConfig.ENTITY_WRAP_MIN_X
        val w = kind.defaultWidth

        // Police car spawns single fast interceptor per loop
        if (kind == EntityKind.POLICE) {
            val e = pool.obtain()
            e.kind = kind
            e.width = w
            e.x = GameConfig.ENTITY_WRAP_MIN_X + rng.nextFloat(0f, span - w)
            e.speed = lane.speed
            e.dir = lane.direction
            e.colorVariant = 0
            e.active = true
            lane.entities.add(e)
            return
        }

        val startOffset = rng.nextFloat(0f, safeMinGap)
        var cursor = GameConfig.ENTITY_WRAP_MIN_X + startOffset
        val limit = GameConfig.ENTITY_WRAP_MAX_X - safeMinGap - w + startOffset

        while (cursor <= limit) {
            val e = pool.obtain()
            e.kind = kind
            e.width = w
            e.x = cursor
            e.speed = lane.speed
            e.dir = lane.direction
            e.colorVariant = rng.nextInt(5)
            e.active = true
            lane.entities.add(e)
            cursor += w + rng.nextFloat(safeMinGap, safeMaxGap)
        }
    }

    /**
     * Wrap-safe gap-based river platform spawner: guarantees gap <= 4.5 between
     * EVERY adjacent pair including across the wrap boundary!
     */
    private fun spawnGapRiverPlatforms(
        lane: LaneData,
        pool: SimplePool<LaneEntity>,
        kind: EntityKind,
        minGap: Float,
        maxGap: Float
    ) {
        val safeMaxGap = maxGap.coerceAtMost(4.3f)
        val safeMinGap = minGap.coerceIn(1.5f, safeMaxGap - 0.3f)
        val w = kind.defaultWidth
        val totalSpan = GameConfig.ENTITY_WRAP_MAX_X - GameConfig.ENTITY_WRAP_MIN_X + w

        // Compute deterministic count so even the wrap seam gap is guaranteed <= safeMaxGap!
        val avgStep = w + (safeMinGap + safeMaxGap) * 0.5f
        val minCount = kotlin.math.ceil(totalSpan / (w + safeMaxGap)).toInt().coerceAtLeast(4)
        val desiredCount = kotlin.math.floor(totalSpan / avgStep).toInt()
        val count = maxOf(minCount, desiredCount)
        val uniformStep = totalSpan / count
        val baseGap = uniformStep - w
        val maxJitterUp = ((safeMaxGap - baseGap) * 0.45f).coerceAtLeast(0f)
        val maxJitterDown = ((baseGap - safeMinGap) * 0.45f).coerceAtLeast(0f)
        val maxJitter = minOf(maxJitterUp, maxJitterDown)
        val baseOffset = rng.nextFloat(0f, uniformStep)

        // Phase stagger for diving turtles so not all groups submerge simultaneously
        val turtleCycle = GameConfig.TURTLE_FLOAT_TIME + GameConfig.TURTLE_WARN_TIME +
            GameConfig.TURTLE_SUBMERGE_TIME + GameConfig.TURTLE_SURFACE_TIME

        for (k in 0 until count) {
            val jitter = if (maxJitter > 0.05f) rng.nextFloat(-maxJitter, maxJitter) else 0f
            var xPos = GameConfig.ENTITY_WRAP_MIN_X + baseOffset + k * uniformStep + jitter
            if (xPos > GameConfig.ENTITY_WRAP_MAX_X) {
                xPos -= totalSpan
            }

            val e = pool.obtain()
            e.kind = kind
            e.width = w
            e.x = xPos
            e.speed = lane.speed
            e.dir = lane.direction
            e.active = true

            if (kind == EntityKind.TURTLE_2 || kind == EntityKind.TURTLE_3) {
                val offset = ((k * 0.37f) % 1.0f) * turtleCycle
                initTurtlePhase(e, offset)
            } else if (kind == EntityKind.CROCODILE) {
                e.crocMouthOpen = (k and 1) == 0
                e.stateTimer = rng.nextFloat(0.6f, GameConfig.CROC_CLOSED_TIME)
            }
            lane.entities.add(e)
        }
    }

    private fun initTurtlePhase(e: LaneEntity, cyclePos: Float) {
        var t = cyclePos
        if (t < GameConfig.TURTLE_FLOAT_TIME) {
            e.turtlePhase = TurtlePhase.FLOATING
            e.stateTimer = GameConfig.TURTLE_FLOAT_TIME - t
            return
        }
        t -= GameConfig.TURTLE_FLOAT_TIME
        if (t < GameConfig.TURTLE_WARN_TIME) {
            e.turtlePhase = TurtlePhase.WARNING
            e.stateTimer = GameConfig.TURTLE_WARN_TIME - t
            return
        }
        t -= GameConfig.TURTLE_WARN_TIME
        if (t < GameConfig.TURTLE_SUBMERGE_TIME) {
            e.turtlePhase = TurtlePhase.SUBMERGED
            e.stateTimer = GameConfig.TURTLE_SUBMERGE_TIME - t
            return
        }
        t -= GameConfig.TURTLE_SUBMERGE_TIME
        e.turtlePhase = TurtlePhase.SURFACING
        e.stateTimer = (GameConfig.TURTLE_SURFACE_TIME - t).coerceAtLeast(0.1f)
    }

    private fun spawnLilyPadsFromMask(
        lane: LaneData,
        pool: SimplePool<LaneEntity>,
        padMask: Int,
        allowCracked: Boolean
    ) {
        var solidCount = 0
        for (bit in 0 until GameConfig.PLAYABLE_COLS) {
            if ((padMask and (1 shl bit)) == 0) continue
            val col = validator.bitToCol(bit)
            val e = pool.obtain()
            // Never make every lily pad cracked; keep at least 1 solid pad!
            val cracked = allowCracked && solidCount > 0 && rng.nextBoolean(0.35f)
            if (!cracked) solidCount++
            e.kind = if (cracked) EntityKind.CRACKED_LILY else EntityKind.LILY_PAD
            e.width = 1.0f
            e.x = col - 0.5f
            e.speed = 0f
            e.dir = 0
            e.active = true
            lane.entities.add(e)
        }
    }

    private fun maybeSpawnCollectibleOnStaticMask(
        lane: LaneData,
        openMask: Int,
        collectiblePool: SimplePool<CollectibleItem>,
        row: Int
    ) {
        if (openMask == 0) return
        val cols = IntArray(GameConfig.PLAYABLE_COLS)
        var count = 0
        for (bit in 0 until GameConfig.PLAYABLE_COLS) {
            if ((openMask and (1 shl bit)) != 0) cols[count++] = validator.bitToCol(bit)
        }
        if (count == 0) return

        val pickedCol = cols[rng.nextInt(count)].toFloat()
        if (row >= nextPowerUpRow) {
            spawnRandomPowerUp(lane, collectiblePool, pickedCol)
        } else if (rng.nextBoolean(0.24f)) {
            spawnCoin(lane, collectiblePool, pickedCol, CollectibleType.COIN)
        }
    }

    private fun spawnRandomPowerUp(lane: LaneData, pool: SimplePool<CollectibleItem>, col: Float) {
        val powerUps = arrayOf(
            CollectibleType.SHIELD,
            CollectibleType.MAGNET,
            CollectibleType.SLOW_MO,
            CollectibleType.WINGS,
            CollectibleType.SCORE_2X
        )
        val picked = powerUps[rng.nextInt(powerUps.size)]
        spawnCoin(lane, pool, col, picked)
        nextPowerUpRow = lane.row + rng.nextInt(35, 50)
    }

    private fun spawnPowerUpOnPlatform(lane: LaneData, pool: SimplePool<CollectibleItem>, host: LaneEntity) {
        val powerUps = arrayOf(
            CollectibleType.SHIELD,
            CollectibleType.MAGNET,
            CollectibleType.SLOW_MO,
            CollectibleType.WINGS,
            CollectibleType.SCORE_2X
        )
        val item = pool.obtain()
        item.type = powerUps[rng.nextInt(powerUps.size)]
        item.row = lane.row
        item.attachedEntity = host
        item.attachedOffsetX = host.width * 0.5f
        item.col = host.x + item.attachedOffsetX
        item.bobPhase = rng.nextFloat(0f, 6.28f)
        item.active = true
        lane.collectibles.add(item)
        nextPowerUpRow = lane.row + rng.nextInt(35, 50)
    }

    private fun spawnCoin(lane: LaneData, pool: SimplePool<CollectibleItem>, col: Float, type: CollectibleType) {
        val item = pool.obtain()
        item.type = type
        item.col = col
        item.row = lane.row
        item.bobPhase = rng.nextFloat(0f, 6.28f)
        item.active = true
        lane.collectibles.add(item)
    }

    private fun populateHardBorders(lane: LaneData) {
        for (c in GameConfig.TERRAIN_MIN_COL..GameConfig.TERRAIN_MAX_COL) {
            if (c < GameConfig.PLAYABLE_MIN_COL || c > GameConfig.PLAYABLE_MAX_COL) {
                val isHardBorder = c in GameConfig.HARD_BORDER_MIN_COL..GameConfig.HARD_BORDER_MAX_COL
                if (isHardBorder || rng.nextBoolean(0.60f)) {
                    lane.setBlocker(c, randomBorderBlocker())
                }
            }
        }
    }

    private fun randomBorderBlocker(): StaticBlockerType {
        val r = rng.nextFloat()
        return when {
            r < 0.35f -> StaticBlockerType.TREE_1
            r < 0.70f -> StaticBlockerType.TREE_2
            r < 0.90f -> StaticBlockerType.TREE_3
            else -> StaticBlockerType.ROCK
        }
    }

    private fun randomBlocker(): StaticBlockerType {
        val r = rng.nextFloat()
        return when {
            r < 0.28f -> StaticBlockerType.TREE_1
            r < 0.58f -> StaticBlockerType.TREE_2
            r < 0.76f -> StaticBlockerType.TREE_3
            r < 0.88f -> StaticBlockerType.ROCK
            r < 0.95f -> StaticBlockerType.FENCE
            else -> StaticBlockerType.LAMP_POST
        }
    }
}
