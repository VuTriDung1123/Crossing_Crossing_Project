package io.github.vutridung1123.sim.world

import io.github.vutridung1123.sim.engine.GameEventBus
import io.github.vutridung1123.sim.engine.GameEventType
import io.github.vutridung1123.sim.engine.SimplePool
import io.github.vutridung1123.sim.generator.ChunkGenerator
import io.github.vutridung1123.sim.generator.LaneGenerator
import io.github.vutridung1123.sim.model.*
import io.github.vutridung1123.sim.state.*
import io.github.vutridung1123.sim.systems.CameraSystem
import io.github.vutridung1123.sim.systems.InputBufferSystem
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * Pure Kotlin core game simulation (Zero libGDX graphics dependencies).
 * Runs deterministically at 60Hz fixed timestep with full object pooling and zero per-tick allocations.
 */
class GameWorld(
    var generator: LaneGenerator = ChunkGenerator()
) {
    val player = PlayerState()
    val camera = CameraSystem()
    val inputBuffer = InputBufferSystem()
    val events = GameEventBus(128)

    private val lanePool = SimplePool(GameConfig.POOL_LANES, { LaneData() }, { it.reset() })
    private val entityPool = SimplePool(GameConfig.POOL_ENTITIES, { LaneEntity() }, { it.reset() })
    private val collectiblePool = SimplePool(GameConfig.POOL_COLLECTIBLES, { CollectibleItem() }, { it.reset() })

    private val activeLanesList = ArrayList<LaneData>(GameConfig.POOL_LANES)
    val activeLanes: List<LaneData> get() = activeLanesList

    var phase: GamePhase = GamePhase.MENU
        private set

    var gameMode: GameMode = GameMode.CLASSIC
        private set

    var dailyModifier: DailyModifier = DailyModifier.NONE
        private set

    var currentSeed: Long = 1L
        private set

    var powerUpLevels: PowerUpLevels = PowerUpLevels()
        private set

    var simTick: Int = 0
        private set

    var resumeCountdown: Float = 0f
        private set

    var revivePromptTimer: Float = 0f
        private set

    var timeAttackRemaining: Float = GameConfig.TIME_ATTACK_INITIAL_SECONDS
        private set

    var highScoreBeforeRun: Int = 0
        private set

    var hasMovedThisRun: Boolean = false
        private set

    var eagleProgress: Float = 0f // 0..1 visual swoop animation on eagle death
        private set

    var onAcceptedMove: ((tick: Int, dir: MoveDir) -> Unit)? = null

    init {
        lanePool.prewarm(GameConfig.POOL_LANES)
        entityPool.prewarm(GameConfig.POOL_ENTITIES)
        collectiblePool.prewarm(GameConfig.POOL_COLLECTIBLES)
        setupMenuWorld(seed = 42L)
    }

    fun setupMenuWorld(
        seed: Long = System.currentTimeMillis(),
        biomeId: String = "classic_meadow",
        enableFtue: Boolean = false
    ) {
        resetWorldInternal(
            seed = seed,
            mode = GameMode.CLASSIC,
            modifier = DailyModifier.NONE,
            levels = powerUpLevels,
            highScore = highScoreBeforeRun,
            enableFtue = enableFtue,
            biomeId = biomeId,
            initialPhase = GamePhase.MENU
        )
    }

    fun startNewRun(
        seed: Long = System.currentTimeMillis(),
        mode: GameMode = GameMode.CLASSIC,
        modifier: DailyModifier = DailyModifier.NONE,
        levels: PowerUpLevels = PowerUpLevels(),
        highScore: Int = 0,
        enableFtue: Boolean = false,
        biomeId: String = "classic_meadow"
    ) {
        resetWorldInternal(
            seed = seed,
            mode = mode,
            modifier = modifier,
            levels = levels,
            highScore = highScore,
            enableFtue = enableFtue,
            biomeId = biomeId,
            initialPhase = GamePhase.PLAYING
        )
    }

    /**
     * Instant-play transition directly from MENU into PLAYING without regenerating the visible start board!
     */
    fun beginFromMenu(
        mode: GameMode = GameMode.CLASSIC,
        modifier: DailyModifier = DailyModifier.NONE,
        levels: PowerUpLevels = PowerUpLevels(),
        highScore: Int = 0,
        firstDir: MoveDir? = null
    ) {
        if (phase != GamePhase.MENU) return
        gameMode = mode
        dailyModifier = modifier
        powerUpLevels = levels
        highScoreBeforeRun = highScore
        timeAttackRemaining = GameConfig.TIME_ATTACK_INITIAL_SECONDS
        phase = GamePhase.PLAYING
        if (firstDir != null) {
            onMoveInput(firstDir)
        }
    }

    private fun resetWorldInternal(
        seed: Long,
        mode: GameMode,
        modifier: DailyModifier,
        levels: PowerUpLevels,
        highScore: Int,
        enableFtue: Boolean,
        biomeId: String,
        initialPhase: GamePhase
    ) {
        releaseAllLanes()
        player.reset()
        camera.reset(startRow = 1.5f, startCol = 0f)
        inputBuffer.clear()
        events.clear()

        currentSeed = seed
        gameMode = mode
        dailyModifier = modifier
        powerUpLevels = levels
        highScoreBeforeRun = highScore
        simTick = 0
        resumeCountdown = 0f
        revivePromptTimer = 0f
        timeAttackRemaining = GameConfig.TIME_ATTACK_INITIAL_SECONDS
        hasMovedThisRun = false
        eagleProgress = 0f
        phase = initialPhase

        generator.reset(seed, mode, modifier, enableFtue, biomeId)

        // Generate initial lanes [-6 .. LANES_AHEAD]
        for (r in -6..GameConfig.LANES_AHEAD) {
            appendNextLane(r)
        }
        val startLane = getLane(0)
        player.surfaceY = startLane?.surfaceY() ?: GameConfig.SURFACE_SAFE_Y
    }

    private fun releaseAllLanes() {
        for (i in 0 until activeLanesList.size) {
            recycleLane(activeLanesList[i])
        }
        activeLanesList.clear()
    }

    private fun recycleLane(lane: LaneData) {
        for (i in 0 until lane.entities.size) {
            entityPool.free(lane.entities[i])
        }
        for (i in 0 until lane.collectibles.size) {
            collectiblePool.free(lane.collectibles[i])
        }
        lanePool.free(lane)
    }

    private fun appendNextLane(row: Int) {
        val lane = lanePool.obtain()
        val prevLane = if (activeLanesList.isNotEmpty()) activeLanesList[activeLanesList.size - 1] else null
        generator.generateLane(row, lane, prevLane, entityPool, collectiblePool)
        if (gameMode == GameMode.TIME_ATTACK && row > 0 && row % GameConfig.TIME_ATTACK_CHECKPOINT_ROWS == 0) {
            lane.isCheckpoint = true
            lane.checkpointCleared = false
        }
        // Mark curb transitions neatly between adjacent lanes
        if (prevLane != null) {
            if (prevLane.type == LaneType.SAFE && (lane.type == LaneType.ROAD || lane.type == LaneType.EXPRESSWAY)) {
                lane.hasCurbBottom = true
            }
            if ((prevLane.type == LaneType.ROAD || prevLane.type == LaneType.EXPRESSWAY) && lane.type == LaneType.SAFE) {
                prevLane.hasCurbTop = true
            }
            if ((prevLane.type == LaneType.ROAD || prevLane.type == LaneType.EXPRESSWAY) &&
                (lane.type == LaneType.ROAD || lane.type == LaneType.EXPRESSWAY)
            ) {
                lane.hasDashedLineBottom = true
            }
        }
        activeLanesList.add(lane)
    }

    /**
     * O(1) zero-allocation exact integer row lookup!
     */
    fun getLane(row: Int): LaneData? {
        if (activeLanesList.isEmpty()) return null
        val firstRow = activeLanesList[0].row
        val idx = row - firstRow
        return if (idx in 0 until activeLanesList.size) activeLanesList[idx] else null
    }

    fun onHoldStart() {
        if (phase != GamePhase.PLAYING) return
        if (player.actionState == PlayerActionState.IDLE) {
            player.actionState = PlayerActionState.CHARGING
            player.scaleY = 0.75f
            player.scaleX = 1.2f
            player.scaleZ = 1.2f
        }
    }

    fun onHoldCancel() {
        if (phase != GamePhase.PLAYING) return
        if (player.actionState == PlayerActionState.CHARGING) {
            player.actionState = PlayerActionState.IDLE
            player.scaleX = 1f
            player.scaleY = 1f
            player.scaleZ = 1f
        }
    }

    fun onMoveInput(dir: MoveDir) {
        if (phase != GamePhase.PLAYING) return
        when (player.actionState) {
            PlayerActionState.IDLE, PlayerActionState.CHARGING -> {
                if (player.hopCooldown <= 0f) {
                    tryExecuteMove(dir)
                } else {
                    inputBuffer.queue(dir)
                }
            }
            PlayerActionState.HOPPING -> {
                // Input buffer accepts moves during 65%-99% of active hop (GDD 2.1)
                if (player.hopProgress >= GameConfig.INPUT_BUFFER_MIN_PROGRESS) {
                    inputBuffer.queue(dir)
                }
            }
            else -> Unit
        }
    }

    fun pauseGame() {
        if (phase == GamePhase.PLAYING || phase == GamePhase.RESUMING) {
            phase = GamePhase.PAUSED
            onHoldCancel()
            inputBuffer.clear()
        }
    }

    fun requestResumeWithCountdown() {
        if (phase == GamePhase.PAUSED) {
            phase = GamePhase.RESUMING
            resumeCountdown = GameConfig.RESUME_COUNTDOWN_DURATION
        }
    }

    fun skipRevivePrompt() {
        if (phase == GamePhase.REVIVE_PROMPT) {
            phase = GamePhase.GAME_OVER
        }
    }

    fun performRevive(): Boolean {
        if (phase != GamePhase.REVIVE_PROMPT || player.revivedThisRun) return false
        val safeRow = findNearestSafeRowBehind(player.row)
        val safeLane = getLane(safeRow)
        var targetCol = player.lastSafeCol.coerceIn(GameConfig.PLAYABLE_MIN_COL, GameConfig.PLAYABLE_MAX_COL)
        if (safeLane != null && safeLane.isBlockedAt(targetCol)) {
            targetCol = findOpenColOnLane(safeLane)
        }
        player.revivedThisRun = true
        player.col = targetCol.toFloat()
        player.row = safeRow
        player.renderRow = safeRow.toFloat()
        player.elevation = 0f
        player.surfaceY = safeLane?.surfaceY() ?: GameConfig.SURFACE_SAFE_Y
        player.actionState = PlayerActionState.IDLE
        player.deathCause = DeathCause.NONE
        player.deathTimer = 0f
        player.flattened = false
        player.isOnLog = false
        player.ridingEntity = null
        player.idleTimer = 0f
        player.invincibleTimer = GameConfig.REVIVE_INVINCIBLE
        player.scaleX = 1f
        player.scaleY = 1f
        player.scaleZ = 1f
        eagleProgress = 0f
        camera.reset(startRow = safeRow + 1.0f, startCol = player.col)
        inputBuffer.clear()
        phase = GamePhase.PLAYING
        events.emit(GameEventType.REVIVE_USED) {
            it.row = safeRow
            it.col = player.col
        }
        return true
    }

    private fun findNearestSafeRowBehind(fromRow: Int): Int {
        var r = fromRow
        val minRow = activeLanesList.firstOrNull()?.row ?: 0
        while (r >= minRow) {
            val lane = getLane(r)
            if (lane != null && lane.type == LaneType.SAFE) return r
            r--
        }
        // Fallback: force current lane to have a clear open spot if all behind were non-safe
        val fallbackRow = max(minRow + 1, player.lastSafeRow)
        getLane(fallbackRow)?.let { lane ->
            if (lane.type == LaneType.SAFE) lane.setBlocker(0, StaticBlockerType.NONE)
        }
        return fallbackRow
    }

    private fun findOpenColOnLane(lane: LaneData): Int {
        for (offset in 0..GameConfig.PLAYABLE_MAX_COL) {
            if (!lane.isBlockedAt(offset)) return offset
            if (!lane.isBlockedAt(-offset)) return -offset
        }
        lane.setBlocker(0, StaticBlockerType.NONE)
        return 0
    }

    fun stepFixed(dt: Float) {
        when (phase) {
            GamePhase.MENU -> {
                updateWorldEntities(dt, timeScale = 1f)
                camera.update(
                    dt = dt,
                    playerCol = 0f,
                    playerRow = 0.5f,
                    score = 0,
                    autoScrollActive = false,
                    trainBlockingAhead = false,
                    timeScale = 1f
                )
            }
            GamePhase.PAUSED, GamePhase.GAME_OVER -> Unit
            GamePhase.RESUMING -> {
                resumeCountdown -= dt
                if (resumeCountdown <= 0f) {
                    resumeCountdown = 0f
                    phase = GamePhase.PLAYING
                }
            }
            GamePhase.REVIVE_PROMPT -> {
                updateWorldEntities(dt, timeScale = 0.25f)
                revivePromptTimer -= dt
                if (revivePromptTimer <= 0f) {
                    revivePromptTimer = 0f
                    phase = GamePhase.GAME_OVER
                }
            }
            GamePhase.DYING -> {
                updateWorldEntities(dt, timeScale = 1f)
                updateDyingAnimation(dt)
                camera.update(
                    dt = dt,
                    playerCol = player.col,
                    playerRow = player.renderRow,
                    score = player.score,
                    autoScrollActive = false,
                    trainBlockingAhead = false,
                    timeScale = 1f
                )
            }
            GamePhase.PLAYING -> stepPlaying(dt)
        }
    }

    private fun stepPlaying(dt: Float) {
        simTick++
        player.runDuration += dt
        val worldTimeScale = if (player.isSlowMoActive) player.slowMoTimeScale else 1.0f

        // 1. Timers: Power-ups, Fever, Invincibility, Input Buffer
        updatePlayerTimers(dt)
        inputBuffer.update(dt)

        // 2. Time Attack clock
        if (gameMode == GameMode.TIME_ATTACK && hasMovedThisRun) {
            timeAttackRemaining -= dt
            if (timeAttackRemaining <= 0f) {
                timeAttackRemaining = 0f
                killPlayer(DeathCause.TIME_UP, 0f)
                return
            }
        }

        // 3. Stream new lanes ahead & recycle lanes behind camera
        streamAndRecycleLanes()

        // 4. Update lane entities (vehicles, logs, turtles, crocs, cracked lilies, trains)
        updateWorldEntities(dt, worldTimeScale)

        // 5. Update player movement (Hopping / Flying / Standing on Log / Cooldowns)
        updatePlayerMovement(dt, worldTimeScale)
        if (phase != GamePhase.PLAYING) return

        // 6. Check Vehicle, Train, River Bounds, Collectible collisions
        checkCollectibles(dt)
        checkHazards(dt)
        if (phase != GamePhase.PLAYING) return

        // 7. Camera auto-scroll + bottom edge / idle eagle check
        val trainAhead = isTrainBlockingAhead()
        camera.update(
            dt = dt,
            playerCol = player.col,
            playerRow = player.renderRow,
            score = player.score,
            autoScrollActive = hasMovedThisRun && player.actionState != PlayerActionState.FLYING,
            trainBlockingAhead = trainAhead,
            timeScale = worldTimeScale
        )

        if (hasMovedThisRun && player.actionState != PlayerActionState.FLYING) {
            player.idleTimer += dt
            if (camera.isPlayerBehindBottomEdge(player.renderRow)) {
                killPlayer(DeathCause.EAGLE_CAMERA, 0f)
                return
            }
            if (player.idleTimer >= GameConfig.IDLE_EAGLE_TIMEOUT) {
                killPlayer(DeathCause.EAGLE_IDLE, 0f)
                return
            }
        }
    }

    private fun updatePlayerTimers(dt: Float) {
        if (player.hopCooldown > 0f) {
            player.hopCooldown = (player.hopCooldown - dt).coerceAtLeast(0f)
        }
        if (player.invincibleTimer > 0f) {
            player.invincibleTimer = (player.invincibleTimer - dt).coerceAtLeast(0f)
        }
        if (player.hitFlashTimer > 0f) {
            player.hitFlashTimer = (player.hitFlashTimer - dt).coerceAtLeast(0f)
        }
        if (player.hasShield) {
            player.shieldTimer -= dt
            if (player.shieldTimer <= 0f) {
                player.hasShield = false
                player.shieldTimer = 0f
            }
        }
        if (player.magnetTimer > 0f) {
            player.magnetTimer = (player.magnetTimer - dt).coerceAtLeast(0f)
        }
        if (player.slowMoTimer > 0f) {
            player.slowMoTimer = (player.slowMoTimer - dt).coerceAtLeast(0f)
        }
        if (player.score2xTimer > 0f) {
            player.score2xTimer = (player.score2xTimer - dt).coerceAtLeast(0f)
        }
        if (player.feverTimer > 0f) {
            player.feverTimer -= dt
            if (player.feverTimer <= 0f) {
                player.feverTimer = 0f
                events.emit(GameEventType.FEVER_ENDED)
            }
        }
        if (hasMovedThisRun) {
            player.timeSinceForward += dt
            if (player.timeSinceForward > GameConfig.STREAK_WINDOW_SECONDS && player.streakCount > 0) {
                player.streakCount = 0
            }
        }
        // Bump animation decay
        if (player.bumpTimer > 0f) {
            player.bumpTimer = (player.bumpTimer - dt).coerceAtLeast(0f)
        }
        // Landing squash recovery (GDD 2.2: 0.05s)
        if (player.landSquashTimer > 0f) {
            player.landSquashTimer = (player.landSquashTimer - dt).coerceAtLeast(0f)
            val t = player.landSquashTimer / GameConfig.LAND_SQUASH_DURATION
            player.scaleY = 1f - 0.18f * t
            player.scaleX = 1f + 0.14f * t
            player.scaleZ = 1f + 0.14f * t
        } else if (player.actionState == PlayerActionState.IDLE) {
            player.scaleX = 1f
            player.scaleY = 1f
            player.scaleZ = 1f
        }
    }

    private fun streamAndRecycleLanes() {
        val desiredTopRow = ceil(max(camera.focusRow, player.renderRow)).toInt() + GameConfig.LANES_AHEAD
        var topRow = activeLanesList.lastOrNull()?.row ?: -7
        while (topRow < desiredTopRow) {
            topRow++
            appendNextLane(topRow)
        }

        val minKeepRow = floor(camera.focusRow).toInt() - GameConfig.LANES_BEHIND_KEEP
        while (activeLanesList.isNotEmpty() && activeLanesList[0].row < minKeepRow) {
            val oldLane = activeLanesList.removeAt(0)
            recycleLane(oldLane)
        }
    }

    private fun updateWorldEntities(dt: Float, timeScale: Float) {
        val scaledDt = dt * timeScale
        val wrapSpan = GameConfig.ENTITY_WRAP_MAX_X - GameConfig.ENTITY_WRAP_MIN_X

        for (i in 0 until activeLanesList.size) {
            val lane = activeLanesList[i]

            if (lane.sirenActiveTimer > 0f) {
                lane.sirenActiveTimer = (lane.sirenActiveTimer - dt).coerceAtLeast(0f)
            }

            // Update lane entities
            for (j in 0 until lane.entities.size) {
                val e = lane.entities[j]
                if (!e.active) continue

                if (e.buoyancyDip > 0f) {
                    e.buoyancyDip = (e.buoyancyDip - dt * 0.9f).coerceAtLeast(0f)
                }

                // Horizontal motion & wrapping
                if (e.speed > 0f) {
                    e.x += e.speed * e.dir * scaledDt
                    if (e.dir > 0 && e.x > GameConfig.ENTITY_WRAP_MAX_X) {
                        e.x -= wrapSpan + e.width
                        e.sirenWarned = false
                    } else if (e.dir < 0 && e.x + e.width < GameConfig.ENTITY_WRAP_MIN_X) {
                        e.x += wrapSpan + e.width
                        e.sirenWarned = false
                    }

                    // Emergency vehicle 1.0s pre-warning near screen edge (GDD 3.1B)
                    if (e.kind == EntityKind.POLICE && !e.sirenWarned && abs(lane.row - player.row) <= 10) {
                        val edgeDist = if (e.dir > 0) (GameConfig.PLAYABLE_MIN_COL - 2f) - (e.x + e.width)
                        else e.x - (GameConfig.PLAYABLE_MAX_COL + 2f)
                        if (edgeDist > 0f && edgeDist <= e.speed * GameConfig.POLICE_WARN_TIME) {
                            e.sirenWarned = true
                            lane.sirenActiveTimer = GameConfig.POLICE_WARN_TIME
                            lane.sirenDir = e.dir
                            events.emit(GameEventType.EMERGENCY_SIREN) {
                                it.row = lane.row
                                it.intArg = e.dir
                            }
                        }
                    }
                }

                // Diving Turtle FSM (GDD 3.1C)
                if (e.kind == EntityKind.TURTLE_2 || e.kind == EntityKind.TURTLE_3) {
                    e.stateTimer -= scaledDt
                    if (e.stateTimer <= 0f) {
                        when (e.turtlePhase) {
                            TurtlePhase.FLOATING -> {
                                e.turtlePhase = TurtlePhase.WARNING
                                e.stateTimer = GameConfig.TURTLE_WARN_TIME
                            }
                            TurtlePhase.WARNING -> {
                                e.turtlePhase = TurtlePhase.SUBMERGED
                                e.stateTimer = GameConfig.TURTLE_SUBMERGE_TIME
                            }
                            TurtlePhase.SUBMERGED -> {
                                e.turtlePhase = TurtlePhase.SURFACING
                                e.stateTimer = GameConfig.TURTLE_SURFACE_TIME
                            }
                            TurtlePhase.SURFACING -> {
                                e.turtlePhase = TurtlePhase.FLOATING
                                e.stateTimer = GameConfig.TURTLE_FLOAT_TIME
                            }
                        }
                    }
                }

                // Crocodile jaw toggle (GDD 3.1C)
                if (e.kind == EntityKind.CROCODILE) {
                    e.stateTimer -= scaledDt
                    if (e.stateTimer <= 0f) {
                        e.crocMouthOpen = !e.crocMouthOpen
                        e.stateTimer = if (e.crocMouthOpen) GameConfig.CROC_OPEN_TIME else GameConfig.CROC_CLOSED_TIME
                    }
                }

                // Cracked Lily Pad timer (GDD 3.1C: 1.2s after player steps on it)
                if (e.kind == EntityKind.CRACKED_LILY && e.crackedStanding && !e.crackedSunk) {
                    e.crackedTimer += dt
                    if (e.crackedTimer >= GameConfig.CRACKED_LILY_DURATION) {
                        e.crackedSunk = true
                    }
                }
            }

            // Update lane collectibles attached to logs/turtles
            for (cIdx in 0 until lane.collectibles.size) {
                val item = lane.collectibles[cIdx]
                if (!item.active || item.collected) continue
                item.bobPhase += dt * 3.5f
                val host = item.attachedEntity
                if (host != null && host.active && !item.attracted) {
                    item.col = host.x + item.attachedOffsetX
                }
            }

            // Update Railroad FSM (GDD 3.1D)
            if (lane.type == LaneType.RAILROAD) {
                updateRailroadLane(lane, scaledDt)
            }
        }
    }

    private fun updateRailroadLane(lane: LaneData, scaledDt: Float) {
        when (lane.trainState) {
            TrainState.IDLE -> {
                lane.trainTimer -= scaledDt
                if (lane.trainTimer <= 0f) {
                    lane.trainState = TrainState.WARNING
                    lane.trainTimer = GameConfig.TRAIN_WARNING_DURATION
                    if (abs(lane.row - player.row) <= 12) {
                        events.emit(GameEventType.TRAIN_WARNING) { it.row = lane.row }
                    }
                }
            }
            TrainState.WARNING -> {
                lane.trainTimer -= scaledDt
                if (lane.trainTimer <= 0f) {
                    lane.trainState = TrainState.PASSING
                    lane.trainX = if (lane.trainDir > 0) {
                        GameConfig.ENTITY_WRAP_MIN_X - lane.trainLength - 2f
                    } else {
                        GameConfig.ENTITY_WRAP_MAX_X + 2f
                    }
                    if (abs(lane.row - player.row) <= 10) {
                        camera.addTrauma(0.35f)
                        events.emit(GameEventType.TRAIN_PASSING) {
                            it.row = lane.row
                            it.intArg = lane.trainDir
                        }
                    }
                }
            }
            TrainState.PASSING -> {
                lane.trainX += lane.trainSpeed * lane.trainDir * scaledDt
                val done = if (lane.trainDir > 0) {
                    lane.trainX > GameConfig.ENTITY_WRAP_MAX_X + 4f
                } else {
                    lane.trainX + lane.trainLength < GameConfig.ENTITY_WRAP_MIN_X - 4f
                }
                if (done) {
                    lane.trainState = TrainState.COOLDOWN
                    lane.trainTimer = 0.6f
                }
            }
            TrainState.COOLDOWN -> {
                lane.trainTimer -= scaledDt
                if (lane.trainTimer <= 0f) {
                    lane.trainState = TrainState.IDLE
                    // Deterministic pseudo-random interval without extra RNG needed
                    val frac = abs(((lane.row * 7919 + simTick * 104729) and 0xFF) / 255f)
                    lane.trainTimer = GameConfig.TRAIN_IDLE_MIN +
                        frac * (GameConfig.TRAIN_IDLE_MAX - GameConfig.TRAIN_IDLE_MIN)
                }
            }
        }
    }

    private fun updatePlayerMovement(dt: Float, worldTimeScale: Float) {
        when (player.actionState) {
            PlayerActionState.FLYING -> updateWingsFlight(dt)
            PlayerActionState.HOPPING -> updateHopping(dt)
            PlayerActionState.IDLE, PlayerActionState.CHARGING -> {
                // Consume buffered move if hop cooldown just expired
                if (player.hopCooldown <= 0f) {
                    val buffered = inputBuffer.consume()
                    if (buffered != null) {
                        tryExecuteMove(buffered)
                        return
                    }
                }

                // Standing on River lane: drift with platform or drown if submerged/sunk
                val lane = getLane(player.row)
                if (lane != null && lane.type == LaneType.RIVER) {
                    val support = findRiverSupport(lane, player.col)
                    if (support != null) {
                        player.isOnLog = true
                        player.ridingEntity = support
                        player.surfaceY = GameConfig.SURFACE_LOG_Y - support.buoyancyDip
                        if (support.speed > 0f) {
                            player.col += support.speed * support.dir * dt * worldTimeScale
                        }
                        if (support.isCrocHeadLethalAt(player.col) && !player.isInvincible) {
                            handleHazardImpact(DeathCause.CROCODILE, 0f, isTrain = false, fromWater = false)
                            return
                        }
                        // Screen Bounds death on River (GDD 3.2)
                        if (player.col < GameConfig.RIVER_BOUNDS_MIN_COL || player.col > GameConfig.RIVER_BOUNDS_MAX_COL) {
                            if (player.hasShield) {
                                triggerWaterShieldSave()
                            } else {
                                killPlayer(DeathCause.OUT_OF_BOUNDS, support.dir * support.speed * 0.3f)
                            }
                            return
                        }
                    } else {
                        // Platform sank or dove under player!
                        if (!player.isInvincible) {
                            if (player.hasShield) {
                                triggerWaterShieldSave()
                            } else {
                                player.surfaceY = GameConfig.SURFACE_RIVER_WATER_Y - 0.3f
                                killPlayer(DeathCause.WATER, 0f)
                            }
                            return
                        }
                    }
                } else if (lane != null) {
                    player.isOnLog = false
                    player.ridingEntity = null
                    player.surfaceY = lane.surfaceY()
                }
            }
            else -> Unit
        }
    }

    private fun updateWingsFlight(dt: Float) {
        player.wingsStepTimer -= dt
        player.elevation = 1.65f
        player.scaleX = 0.92f
        player.scaleY = 1.15f
        player.scaleZ = 1.15f
        player.idleTimer = 0f

        if (player.wingsStepTimer <= 0f) {
            player.wingsStepTimer = 0.055f
            player.row++
            player.renderRow = player.row.toFloat()
            awardForwardProgress()

            if (player.wingsRemainingRows > 0) {
                player.wingsRemainingRows--
            }
            if (player.wingsRemainingRows <= 0) {
                // Find a guaranteed safe landing lane (SAFE/ROAD open col, or safe Log on RIVER)
                val lane = getLane(player.row)
                val canLandHere = when {
                    lane == null -> false
                    lane.type == LaneType.SAFE || lane.type == LaneType.ICE || lane.type == LaneType.MUD -> {
                        val open = findClosestOpenCol(lane, player.col)
                        if (open != null) {
                            player.col = open.toFloat()
                            true
                        } else false
                    }
                    lane.type == LaneType.ROAD || lane.type == LaneType.EXPRESSWAY -> {
                        player.col = player.col.roundToInt().coerceIn(GameConfig.PLAYABLE_MIN_COL, GameConfig.PLAYABLE_MAX_COL).toFloat()
                        true
                    }
                    lane.type == LaneType.RIVER -> {
                        val safePlatform = lane.entities.firstOrNull {
                            it.isSafePlatform() && it.centerX in GameConfig.PLAYABLE_MIN_COL.toFloat()..GameConfig.PLAYABLE_MAX_COL.toFloat()
                        }
                        if (safePlatform != null) {
                            player.col = safePlatform.centerX
                            true
                        } else false
                    }
                    else -> false
                }
                if (canLandHere) {
                    player.actionState = PlayerActionState.IDLE
                    player.elevation = 0f
                    player.invincibleTimer = max(player.invincibleTimer, 1.0f)
                    player.landSquashTimer = GameConfig.LAND_SQUASH_DURATION
                    if (lane != null) {
                        player.surfaceY = if (lane.type == LaneType.RIVER) GameConfig.SURFACE_LOG_Y else lane.surfaceY()
                        if (lane.type == LaneType.SAFE) {
                            player.lastSafeCol = player.col.roundToInt()
                            player.lastSafeRow = player.row
                        }
                    }
                }
            }
        }
    }

    private fun findClosestOpenCol(lane: LaneData, currentCol: Float): Int? {
        val preferred = currentCol.roundToInt().coerceIn(GameConfig.PLAYABLE_MIN_COL, GameConfig.PLAYABLE_MAX_COL)
        if (!lane.isBlockedAt(preferred)) return preferred
        for (d in 1..GameConfig.PLAYABLE_COLS) {
            if (preferred + d <= GameConfig.PLAYABLE_MAX_COL && !lane.isBlockedAt(preferred + d)) return preferred + d
            if (preferred - d >= GameConfig.PLAYABLE_MIN_COL && !lane.isBlockedAt(preferred - d)) return preferred - d
        }
        return null
    }

    private fun updateHopping(dt: Float) {
        player.hopTimer += dt
        val u = (player.hopTimer / player.hopDuration).coerceIn(0f, 1f)
        player.col = player.startCol + (player.targetCol - player.startCol) * u
        player.renderRow = player.startRow + (player.targetRow - player.startRow) * u
        player.surfaceY = player.startSurfaceY + (player.targetSurfaceY - player.startSurfaceY) * u
        player.elevation = 4f * GameConfig.HOP_MAX_HEIGHT * u * (1f - u)

        // Stretch near launch, return to neutral toward apex/landing
        val stretch = (1f - u).coerceIn(0f, 1f)
        player.scaleY = 1f + 0.20f * stretch
        player.scaleX = 1f - 0.15f * stretch
        player.scaleZ = 1f - 0.15f * stretch

        if (u >= 1f) {
            completeHopLanding()
        }
    }

    private fun completeHopLanding() {
        player.col = player.targetCol
        player.row = player.targetRow
        player.renderRow = player.targetRow.toFloat()
        player.elevation = 0f
        player.actionState = PlayerActionState.IDLE
        player.landSquashTimer = GameConfig.LAND_SQUASH_DURATION

        val lane = getLane(player.row)
        var onLog = false
        var nearEdge = false

        if (lane != null) {
            // Check checkpoint (Time Attack)
            if (lane.isCheckpoint && !lane.checkpointCleared) {
                lane.checkpointCleared = true
                timeAttackRemaining += GameConfig.TIME_ATTACK_BONUS_SECONDS
                events.emit(GameEventType.CHECKPOINT_REACHED) {
                    it.row = lane.row
                    it.floatArg = GameConfig.TIME_ATTACK_BONUS_SECONDS
                }
            }

            when (lane.type) {
                LaneType.SAFE -> {
                    player.surfaceY = GameConfig.SURFACE_SAFE_Y
                    player.lastSafeCol = player.col.roundToInt().coerceIn(GameConfig.PLAYABLE_MIN_COL, GameConfig.PLAYABLE_MAX_COL)
                    player.lastSafeRow = player.row
                }
                LaneType.MUD -> {
                    player.surfaceY = GameConfig.SURFACE_SAFE_Y
                    player.hopCooldown = GameConfig.MUD_HOP_COOLDOWN
                    player.lastSafeCol = player.col.roundToInt().coerceIn(GameConfig.PLAYABLE_MIN_COL, GameConfig.PLAYABLE_MAX_COL)
                    player.lastSafeRow = player.row
                }
                LaneType.ICE -> {
                    player.surfaceY = GameConfig.SURFACE_SAFE_Y
                    player.lastSafeCol = player.col.roundToInt().coerceIn(GameConfig.PLAYABLE_MIN_COL, GameConfig.PLAYABLE_MAX_COL)
                    player.lastSafeRow = player.row
                    // Slide 1 extra tile in the same direction (only on initial step, not recursively forever)
                    if (!player.lastHopWasIceSlide) {
                        player.pendingSlideDir = player.hopDir
                    }
                }
                LaneType.ROAD, LaneType.EXPRESSWAY, LaneType.RAILROAD -> {
                    player.surfaceY = lane.surfaceY()
                }
                LaneType.RIVER -> {
                    val support = findRiverSupport(lane, player.col)
                    if (support != null) {
                        onLog = true
                        player.isOnLog = true
                        player.ridingEntity = support
                        support.buoyancyDip = 0.14f
                        player.surfaceY = GameConfig.SURFACE_LOG_Y - support.buoyancyDip

                        if (support.kind == EntityKind.CRACKED_LILY) {
                            support.crackedStanding = true
                        }
                        if ((support.kind == EntityKind.TURTLE_2 || support.kind == EntityKind.TURTLE_3) && !support.stoodOnCounted) {
                            support.stoodOnCounted = true
                            player.turtlesStoodOn++
                        }

                        val distLeft = abs(player.col - support.x)
                        val distRight = abs((support.x + support.width) - player.col)
                        nearEdge = minOf(distLeft, distRight) < 0.28f

                        if (support.isCrocHeadLethalAt(player.col) && !player.isInvincible) {
                            handleHazardImpact(DeathCause.CROCODILE, 0f, isTrain = false, fromWater = false)
                            return
                        }
                    } else {
                        // Missed all logs/lily pads -> Water death (or Shield bounce back)
                        if (!player.isInvincible) {
                            if (player.hasShield) {
                                triggerWaterShieldSave()
                                return
                            } else {
                                player.surfaceY = GameConfig.SURFACE_RIVER_WATER_Y - 0.3f
                                killPlayer(DeathCause.WATER, 0f)
                                return
                            }
                        }
                    }
                }
            }
        }

        // Award score & Flow/Fever progress if new highest row reached (FIX F1!)
        if (player.row > player.maxReachedRow) {
            awardForwardProgress()
        }

        events.emit(GameEventType.HOP_LAND) {
            it.col = player.col
            it.row = player.row
            it.laneType = lane?.type ?: LaneType.SAFE
            it.boolArg = onLog
            it.intArg = if (nearEdge) 1 else 0
        }

        // Execute ice slide if triggered, else immediately execute buffered input (zero-frame delay!)
        val slideDir = player.pendingSlideDir
        player.pendingSlideDir = null
        if (slideDir != null) {
            tryExecuteMove(slideDir, isIceSlide = true)
            return
        }

        if (player.hopCooldown <= 0f) {
            val buffered = inputBuffer.consume()
            if (buffered != null) {
                tryExecuteMove(buffered)
            }
        }
    }

    private fun awardForwardProgress() {
        val gainedRows = player.row - player.maxReachedRow
        if (gainedRows <= 0) return
        player.maxReachedRow = player.row

        val scoreMult = if (player.isScore2xActive) 2 else 1
        player.score += gainedRows * scoreMult

        // Fever bonus coins per forward hop (GDD 5.2)
        if (player.isFeverActive) {
            player.runCoins += gainedRows
        }

        // Flow / Streak progression (only for manual hops, not Wings flight)
        if (player.actionState != PlayerActionState.FLYING) {
            if (player.timeSinceForward <= GameConfig.STREAK_WINDOW_SECONDS) {
                player.streakCount++
            } else {
                player.streakCount = 1
            }
            player.timeSinceForward = 0f
            events.emit(GameEventType.STREAK_STEP) { it.intArg = player.streakCount }
            if (!player.isFeverActive && player.streakCount >= GameConfig.FEVER_REQUIRED_STREAK) {
                player.feverTimer = GameConfig.FEVER_DURATION
                player.streakCount = 0
                events.emit(GameEventType.FEVER_STARTED) {
                    it.col = player.col
                    it.row = player.row
                }
            }
        }

        val newZone = generator.zoneForRow(player.maxReachedRow)
        if (newZone != player.currentZone) {
            player.currentZone = newZone
            events.emit(GameEventType.ZONE_CHANGED) { it.intArg = newZone }
        }

        events.emit(GameEventType.SCORE_CHANGED) {
            it.intArg = player.score
            it.boolArg = player.score > highScoreBeforeRun
        }
    }

    private fun tryExecuteMove(dir: MoveDir, isIceSlide: Boolean = false): Boolean {
        val currentLane = getLane(player.row)
        val nextRow = player.row + dir.dRow
        val targetLane = getLane(nextRow) ?: return false

        // Prevent walking below visible camera bottom or past generated tail
        if (nextRow < (activeLanesList.firstOrNull()?.row ?: -6) + 1) return false

        val resolvedCol: Float = when (dir) {
            MoveDir.LEFT, MoveDir.RIGHT -> {
                if (currentLane?.type == LaneType.RIVER && !currentLane.isStaticRiver) {
                    val desired = player.col + dir.dCol
                    if (desired < GameConfig.PLAYABLE_MIN_COL - 0.35f || desired > GameConfig.PLAYABLE_MAX_COL + 0.35f) {
                        triggerBump(dir)
                        return false
                    }
                    desired
                } else {
                    val colInt = player.col.roundToInt() + dir.dCol
                    if (targetLane.isBlockedAt(colInt)) {
                        triggerBump(dir)
                        return false
                    }
                    colInt.toFloat()
                }
            }
            MoveDir.UP, MoveDir.DOWN -> {
                if (targetLane.type == LaneType.RIVER && !targetLane.isStaticRiver) {
                    player.col.coerceIn(GameConfig.PLAYABLE_MIN_COL.toFloat(), GameConfig.PLAYABLE_MAX_COL.toFloat())
                } else {
                    // Smart Snap Assistance (Plan Section 3.4 & QA Edge Case #1)
                    val primary = player.col.roundToInt().coerceIn(GameConfig.PLAYABLE_MIN_COL, GameConfig.PLAYABLE_MAX_COL)
                    if (!targetLane.isBlockedAt(primary)) {
                        primary.toFloat()
                    } else if (currentLane?.type == LaneType.RIVER) {
                        val secondary = if (player.col >= primary) primary + 1 else primary - 1
                        if (secondary in GameConfig.PLAYABLE_MIN_COL..GameConfig.PLAYABLE_MAX_COL &&
                            abs(secondary - player.col) <= GameConfig.SMART_SNAP_MAX_DIST &&
                            !targetLane.isBlockedAt(secondary)
                        ) {
                            secondary.toFloat()
                        } else {
                            triggerBump(dir)
                            return false
                        }
                    } else {
                        triggerBump(dir)
                        return false
                    }
                }
            }
        }

        // Valid hop!
        hasMovedThisRun = true
        player.facing = dir
        player.hopDir = dir
        player.startCol = player.col
        player.startRow = player.row
        player.targetCol = resolvedCol
        player.targetRow = nextRow
        player.startSurfaceY = player.surfaceY
        player.targetSurfaceY = if (targetLane.type == LaneType.RIVER) GameConfig.SURFACE_LOG_Y else targetLane.surfaceY()
        player.hopTimer = 0f
        player.hopDuration = if (isIceSlide) GameConfig.HOP_DURATION * 0.85f else GameConfig.HOP_DURATION
        player.actionState = PlayerActionState.HOPPING
        player.isOnLog = false
        player.ridingEntity = null
        player.idleTimer = 0f
        player.scaleY = 1.2f
        player.scaleX = 0.85f
        player.scaleZ = 0.85f

        player.lastHopWasIceSlide = isIceSlide
        if (!isIceSlide) {
            player.pendingSlideDir = null
            player.totalJumps++
            onAcceptedMove?.invoke(simTick, dir)
        }

        // Musical pitch progression during Fever or Streak!
        val pitchScale = if (player.isFeverActive) {
            1.0f + (player.maxReachedRow % 8) * 0.045f
        } else {
            1.0f + (player.streakCount.coerceAtMost(14) * 0.015f)
        }

        events.emit(GameEventType.HOP_START) {
            it.col = player.col
            it.row = player.row
            it.dir = dir
            it.laneType = currentLane?.type ?: LaneType.SAFE
            it.floatArg = pitchScale
        }
        return true
    }

    private fun triggerBump(dir: MoveDir) {
        player.facing = dir
        player.bumpTimer = GameConfig.BUMP_ANIM_DURATION
        player.bumpDirCol = dir.dCol * 0.18f
        player.bumpDirRow = dir.dRow * 0.18f
        if (player.actionState == PlayerActionState.CHARGING) {
            player.actionState = PlayerActionState.IDLE
        }
        events.emit(GameEventType.BUMP_BLOCKER) {
            it.col = player.col
            it.row = player.row
            it.dir = dir
        }
    }

    private fun findRiverSupport(lane: LaneData, col: Float): LaneEntity? {
        val tol = GameConfig.RIVER_EDGE_FORGIVENESS
        for (i in 0 until lane.entities.size) {
            val e = lane.entities[i]
            if (!e.isSafePlatform()) continue
            if (col >= e.x - tol && col <= e.x + e.width + tol) {
                return e
            }
        }
        return null
    }

    private fun checkCollectibles(dt: Float) {
        val magnetActive = player.isMagnetActive
        val magnetRadius = player.magnetRadius
        val checkMinRow = player.row - 4
        val checkMaxRow = player.row + 4

        for (r in checkMinRow..checkMaxRow) {
            val lane = getLane(r) ?: continue
            for (i in 0 until lane.collectibles.size) {
                val item = lane.collectibles[i]
                if (!item.active || item.collected) continue

                val dx = player.col - item.col
                val dr = player.renderRow - item.row
                val dist = sqrt(dx * dx + dr * dr)

                if (magnetActive && (item.type == CollectibleType.COIN || item.type == CollectibleType.RED_COIN) && dist <= magnetRadius) {
                    item.attracted = true
                    item.attachedEntity = null
                    val pull = 12f * dt
                    if (dist > 0.05f) {
                        item.col += (dx / dist) * pull
                    }
                }

                if (dist <= GameConfig.COIN_PICKUP_RADIUS || (item.attracted && abs(dx) < 0.8f && abs(dr) < 1.2f)) {
                    collectItem(item)
                }
            }
        }
    }

    private fun collectItem(item: CollectibleItem) {
        item.collected = true
        item.active = false
        when (item.type) {
            CollectibleType.COIN -> {
                player.runCoins += 1
                events.emit(GameEventType.COIN_COLLECTED) {
                    it.col = item.col
                    it.row = item.row
                    it.intArg = 1
                    it.boolArg = false
                }
            }
            CollectibleType.RED_COIN -> {
                player.runCoins += 5
                events.emit(GameEventType.COIN_COLLECTED) {
                    it.col = item.col
                    it.row = item.row
                    it.intArg = 5
                    it.boolArg = true
                }
            }
            CollectibleType.SHIELD -> {
                player.hasShield = true
                player.shieldTimer = powerUpLevels.shieldDuration()
                emitPowerUp(item)
            }
            CollectibleType.MAGNET -> {
                player.magnetTimer = powerUpLevels.magnetDuration()
                player.magnetRadius = powerUpLevels.magnetRadius()
                emitPowerUp(item)
            }
            CollectibleType.SLOW_MO -> {
                player.slowMoTimer = powerUpLevels.slowMoDuration()
                player.slowMoTimeScale = powerUpLevels.slowMoTimeScale()
                emitPowerUp(item)
            }
            CollectibleType.WINGS -> {
                player.wingsRemainingRows = powerUpLevels.wingsRows()
                player.wingsStepTimer = 0.04f
                player.actionState = PlayerActionState.FLYING
                player.isOnLog = false
                player.ridingEntity = null
                inputBuffer.clear()
                emitPowerUp(item)
            }
            CollectibleType.SCORE_2X -> {
                player.score2xTimer = powerUpLevels.score2xDuration()
                emitPowerUp(item)
            }
        }
    }

    private fun emitPowerUp(item: CollectibleItem) {
        events.emit(GameEventType.POWERUP_COLLECTED) {
            it.col = item.col
            it.row = item.row
            it.collectibleType = item.type
        }
    }

    private fun checkHazards(@Suppress("UNUSED_PARAMETER") dt: Float) {
        if (player.isInvincible) return
        val checkRow = player.renderRow.roundToInt()
        val lane = getLane(checkRow) ?: return

        val pMin = player.col - GameConfig.PLAYER_HITBOX_HALF_W
        val pMax = player.col + GameConfig.PLAYER_HITBOX_HALF_W

        // 1. Vehicles on Road / Expressway
        if (lane.type == LaneType.ROAD || lane.type == LaneType.EXPRESSWAY) {
            for (i in 0 until lane.entities.size) {
                val e = lane.entities[i]
                if (!e.active || !e.kind.isVehicle) continue
                val eMin = e.x + 0.08f
                val eMax = e.x + e.width - 0.08f
                if (pMax > eMin && pMin < eMax) {
                    handleHazardImpact(DeathCause.CAR, e.dir * e.speed * 0.45f, isTrain = false, fromWater = false)
                    return
                }
            }
        }

        // 2. Train on Railroad
        if (lane.type == LaneType.RAILROAD && lane.trainState == TrainState.PASSING) {
            val tMin = lane.trainX
            val tMax = lane.trainX + lane.trainLength
            if (pMax > tMin && pMin < tMax) {
                handleHazardImpact(DeathCause.TRAIN, lane.trainDir * 9f, isTrain = true, fromWater = false, hazardRow = checkRow)
                return
            }
        }
    }

    private fun handleHazardImpact(
        cause: DeathCause,
        launchVelX: Float,
        isTrain: Boolean,
        fromWater: Boolean,
        hazardRow: Int = player.row
    ) {
        if (player.hasShield) {
            player.hasShield = false
            player.shieldTimer = 0f
            player.invincibleTimer = GameConfig.SHIELD_SAVED_INVINCIBLE
            player.hitFlashTimer = 0.14f
            camera.addTrauma(if (isTrain) 0.55f else 0.40f)
            if (isTrain) {
                // GDD 3.2: Train breaks Shield and pushes player back 1 row safely behind the track
                val backRow = hazardRow - 1
                val backLane = getLane(backRow)
                if (backLane != null) {
                    player.row = backRow
                    player.renderRow = backRow.toFloat()
                    player.actionState = PlayerActionState.IDLE
                    player.elevation = 0f
                    player.surfaceY = backLane.surfaceY()
                }
            }
            events.emit(GameEventType.SHIELD_TRIGGERED) {
                it.col = player.col
                it.row = player.row
                it.boolArg = fromWater
            }
            return
        }
        if (cause == DeathCause.CAR) {
            player.flattened = true
        }
        killPlayer(cause, launchVelX)
    }

    private fun triggerWaterShieldSave() {
        player.hasShield = false
        player.shieldTimer = 0f
        player.invincibleTimer = GameConfig.SHIELD_SAVED_INVINCIBLE
        player.col = player.lastSafeCol.toFloat()
        player.row = player.lastSafeRow
        player.renderRow = player.lastSafeRow.toFloat()
        player.elevation = 0f
        player.surfaceY = getLane(player.lastSafeRow)?.surfaceY() ?: GameConfig.SURFACE_SAFE_Y
        player.actionState = PlayerActionState.IDLE
        player.isOnLog = false
        player.ridingEntity = null
        inputBuffer.clear()
        events.emit(GameEventType.SHIELD_TRIGGERED) {
            it.col = player.col
            it.row = player.row
            it.boolArg = true
        }
    }

    private fun killPlayer(cause: DeathCause, launchVelX: Float) {
        if (phase != GamePhase.PLAYING) return
        player.deathCause = cause
        player.deathTimer = 0f
        player.deathLaunchVelX = launchVelX
        player.actionState = PlayerActionState.DYING
        player.hitFlashTimer = 0.12f
        inputBuffer.clear()
        phase = GamePhase.DYING

        val trauma = when (cause) {
            DeathCause.CAR -> 0.80f
            DeathCause.TRAIN -> 0.90f
            DeathCause.CROCODILE -> 0.65f
            DeathCause.WATER -> 0.45f
            else -> 0.50f
        }
        camera.addTrauma(trauma)

        val laneType = getLane(player.row)?.type ?: LaneType.SAFE
        events.emit(GameEventType.PLAYER_DIED) {
            it.col = player.col
            it.row = player.row
            it.deathCause = cause
            it.laneType = laneType
            it.intArg = player.currentZone
            it.floatArg = launchVelX
        }
    }

    private fun updateDyingAnimation(dt: Float) {
        player.deathTimer += dt
        if (player.hitFlashTimer > 0f) {
            player.hitFlashTimer = (player.hitFlashTimer - dt).coerceAtLeast(0f)
        }
        when (player.deathCause) {
            DeathCause.CAR -> {
                player.scaleY = 0.16f
                player.scaleX = 1.45f
                player.scaleZ = 1.45f
                player.col += player.deathLaunchVelX * dt * 0.25f
            }
            DeathCause.TRAIN -> {
                player.col += player.deathLaunchVelX * dt
                player.elevation += 2.0f * dt
            }
            DeathCause.WATER, DeathCause.OUT_OF_BOUNDS -> {
                player.surfaceY -= dt * 1.1f
            }
            DeathCause.EAGLE_CAMERA, DeathCause.EAGLE_IDLE -> {
                eagleProgress = (player.deathTimer / GameConfig.DYING_ANIM_DURATION).coerceIn(0f, 1f)
                if (eagleProgress > 0.45f) {
                    player.elevation += dt * 7.5f
                }
            }
            else -> Unit
        }

        if (player.deathTimer >= GameConfig.DYING_ANIM_DURATION) {
            player.actionState = PlayerActionState.DEAD
            if (!player.revivedThisRun && gameMode != GameMode.TIME_ATTACK && player.score > 0) {
                phase = GamePhase.REVIVE_PROMPT
                revivePromptTimer = 5.0f
            } else {
                phase = GamePhase.GAME_OVER
            }
        }
    }

    private fun isTrainBlockingAhead(): Boolean {
        for (offset in 1..2) {
            val lane = getLane(player.row + offset) ?: continue
            if (lane.type == LaneType.RAILROAD &&
                (lane.trainState == TrainState.WARNING || lane.trainState == TrainState.PASSING)
            ) {
                return true
            }
        }
        return false
    }
}
