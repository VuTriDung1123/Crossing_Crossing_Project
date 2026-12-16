package io.github.vutridung1123.sim.model

enum class LaneType {
    SAFE,
    ROAD,
    RIVER,
    RAILROAD,
    ICE,
    MUD,
    EXPRESSWAY
}

enum class StaticBlockerType {
    NONE,
    TREE_1,
    TREE_2,
    TREE_3,
    ROCK,
    FENCE,
    LAMP_POST
}

enum class EntityKind(val defaultWidth: Float, val isVehicle: Boolean, val isPlatform: Boolean) {
    BIKE(1.0f, true, false),
    SEDAN(1.8f, true, false),
    VAN(2.2f, true, false),
    TRUCK(3.5f, true, false),
    POLICE(2.0f, true, false),

    LOG_SHORT(2.0f, false, true),
    LOG_MEDIUM(3.0f, false, true),
    LOG_LONG(4.0f, false, true),
    LILY_PAD(1.0f, false, true),
    CRACKED_LILY(1.0f, false, true),
    TURTLE_2(2.0f, false, true),
    TURTLE_3(3.0f, false, true),
    CROCODILE(3.0f, false, true),

    TRAIN(14.0f, true, false)
}

enum class TurtlePhase {
    FLOATING,
    WARNING,
    SUBMERGED,
    SURFACING
}

enum class TrainState {
    IDLE,
    WARNING,
    PASSING,
    COOLDOWN
}

enum class CollectibleType {
    COIN,
    RED_COIN,
    SHIELD,
    MAGNET,
    SLOW_MO,
    WINGS,
    SCORE_2X;

    val isPowerUp: Boolean
        get() = this != COIN && this != RED_COIN
}

/**
 * Pooled moving or static entity on a lane (vehicle, log, lily pad, turtle, crocodile).
 * Coordinates represent the LEFT edge `x` and horizontal `width` in grid tile units!
 * That way center = x + width * 0.5f, matching GDD 3.1C `[obs.x - 0.15, obs.x + obs.width + 0.15]`.
 */
class LaneEntity {
    var kind: EntityKind = EntityKind.SEDAN
    var x: Float = 0f
    var width: Float = 1.8f
    var speed: Float = 0f
    var dir: Int = 1
    var colorVariant: Int = 0

    // Turtle FSM
    var turtlePhase: TurtlePhase = TurtlePhase.FLOATING
    var stateTimer: Float = 0f
    var stoodOnCounted: Boolean = false

    // Crocodile mouth state (front 1.0 tile in direction of travel)
    var crocMouthOpen: Boolean = false

    // Cracked lily pad state
    var crackedStanding: Boolean = false
    var crackedTimer: Float = 0f
    var crackedSunk: Boolean = false

    // Visual buoyancy dip when player lands on a floating platform
    var buoyancyDip: Float = 0f

    // Emergency vehicle siren pre-warning
    var sirenWarned: Boolean = false

    var active: Boolean = false

    fun reset() {
        kind = EntityKind.SEDAN
        x = 0f
        width = 1.8f
        speed = 0f
        dir = 1
        colorVariant = 0
        turtlePhase = TurtlePhase.FLOATING
        stateTimer = 0f
        stoodOnCounted = false
        crocMouthOpen = false
        crackedStanding = false
        crackedTimer = 0f
        crackedSunk = false
        buoyancyDip = 0f
        sirenWarned = false
        active = false
    }

    val centerX: Float get() = x + width * 0.5f

    fun isSafePlatform(): Boolean {
        if (!active || !kind.isPlatform) return false
        if (kind == EntityKind.CRACKED_LILY && crackedSunk) return false
        if ((kind == EntityKind.TURTLE_2 || kind == EntityKind.TURTLE_3) && turtlePhase == TurtlePhase.SUBMERGED) {
            return false
        }
        return true
    }

    /**
     * For Crocodile (3.0 tiles): the front 1.0 tile (in travel direction) is lethal when mouth is open.
     */
    fun isCrocHeadLethalAt(playerCol: Float): Boolean {
        if (kind != EntityKind.CROCODILE || !crocMouthOpen) return false
        return if (dir > 0) {
            playerCol >= (x + width - 1.05f) && playerCol <= (x + width + 0.1f)
        } else {
            playerCol >= (x - 0.1f) && playerCol <= (x + 1.05f)
        }
    }
}

/**
 * Pooled collectible item (Gold Coin, Red Coin, Power-ups).
 */
class CollectibleItem {
    var type: CollectibleType = CollectibleType.COIN
    var col: Float = 0f
    var row: Int = 0
    var bobPhase: Float = 0f
    var attachedEntity: LaneEntity? = null
    var attachedOffsetX: Float = 0f
    var attracted: Boolean = false
    var collected: Boolean = false
    var active: Boolean = false

    fun reset() {
        type = CollectibleType.COIN
        col = 0f
        row = 0
        bobPhase = 0f
        attachedEntity = null
        attachedOffsetX = 0f
        attracted = false
        collected = false
        active = false
    }
}

/**
 * Pooled horizontal lane data indexed by exact integer `row`.
 */
class LaneData {
    var row: Int = 0
    var type: LaneType = LaneType.SAFE
    var direction: Int = 1
    var speed: Float = 0f
    var isStaticRiver: Boolean = false
    var hasCurbBottom: Boolean = false
    var hasCurbTop: Boolean = false
    var hasDashedLineBottom: Boolean = false
    var hasMedianBarrier: Boolean = false

    // Static blockers for columns [-16 .. +16] -> index = col - TERRAIN_MIN_COL
    val staticBlockers = Array(GameConfig.TERRAIN_COLS) { StaticBlockerType.NONE }

    val entities = ArrayList<LaneEntity>(8)
    val collectibles = ArrayList<CollectibleItem>(4)

    // Railroad FSM fields
    var trainState: TrainState = TrainState.IDLE
    var trainTimer: Float = 5f
    var trainX: Float = -40f
    var trainLength: Float = 14f
    var trainSpeed: Float = 30f
    var trainDir: Int = 1

    // Emergency siren indicator at screen edge
    var sirenActiveTimer: Float = 0f
    var sirenDir: Int = 1

    // Time Attack checkpoint gate
    var isCheckpoint: Boolean = false
    var checkpointCleared: Boolean = false

    var active: Boolean = false

    fun reset() {
        row = 0
        type = LaneType.SAFE
        direction = 1
        speed = 0f
        isStaticRiver = false
        hasCurbBottom = false
        hasCurbTop = false
        hasDashedLineBottom = false
        hasMedianBarrier = false
        for (i in staticBlockers.indices) {
            staticBlockers[i] = StaticBlockerType.NONE
        }
        entities.clear()
        collectibles.clear()
        trainState = TrainState.IDLE
        trainTimer = 5f
        trainX = -40f
        trainLength = 14f
        trainSpeed = 30f
        trainDir = 1
        sirenActiveTimer = 0f
        sirenDir = 1
        isCheckpoint = false
        checkpointCleared = false
        active = false
    }

    fun getBlocker(col: Int): StaticBlockerType {
        val idx = col - GameConfig.TERRAIN_MIN_COL
        if (idx < 0 || idx >= staticBlockers.size) return StaticBlockerType.TREE_1
        return staticBlockers[idx]
    }

    fun setBlocker(col: Int, blocker: StaticBlockerType) {
        val idx = col - GameConfig.TERRAIN_MIN_COL
        if (idx in staticBlockers.indices) {
            staticBlockers[idx] = blocker
        }
    }

    fun isBlockedAt(col: Int): Boolean {
        if (col < GameConfig.PLAYABLE_MIN_COL || col > GameConfig.PLAYABLE_MAX_COL) return true
        return getBlocker(col) != StaticBlockerType.NONE
    }

    fun surfaceY(): Float = when (type) {
        LaneType.SAFE, LaneType.ICE, LaneType.MUD -> GameConfig.SURFACE_SAFE_Y
        LaneType.ROAD, LaneType.EXPRESSWAY -> GameConfig.SURFACE_ROAD_Y
        LaneType.RIVER -> GameConfig.SURFACE_RIVER_WATER_Y
        LaneType.RAILROAD -> GameConfig.SURFACE_RAIL_Y
    }
}
