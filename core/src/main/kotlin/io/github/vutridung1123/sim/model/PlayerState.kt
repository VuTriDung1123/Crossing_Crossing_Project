package io.github.vutridung1123.sim.model

import io.github.vutridung1123.sim.state.DeathCause
import io.github.vutridung1123.sim.state.MoveDir
import io.github.vutridung1123.sim.state.PlayerActionState

data class PowerUpLevels(
    val shield: Int = 1,
    val magnet: Int = 1,
    val slowmo: Int = 1,
    val wings: Int = 1,
    val score2x: Int = 1
) {
    fun shieldDuration(): Float = 10f + (shield.coerceIn(1, 5) - 1) * 2f // 10s -> 18s
    fun magnetDuration(): Float = 10f + (magnet.coerceIn(1, 5) - 1) * 2f // 10s -> 18s
    fun magnetRadius(): Float = 3.0f + (magnet.coerceIn(1, 5) - 1) * 0.375f // 3.0 -> 4.5
    fun slowMoDuration(): Float = 8f + (slowmo.coerceIn(1, 5) - 1) * 1.5f // 8s -> 14s
    fun slowMoTimeScale(): Float = 0.55f - (slowmo.coerceIn(1, 5) - 1) * 0.0125f // 0.55 (45% slow) -> 0.50 (50% slow)
    fun wingsRows(): Int = 15 + (wings.coerceIn(1, 5) - 1) * 2 + if (wings >= 5) 2 else 0 // 15,17,19,21,25
    fun score2xDuration(): Float = 10f + (score2x.coerceIn(1, 5) - 1) * 2f // 10s -> 18s
}

class PlayerState {
    var col: Float = 0f
    var row: Int = 0
    var renderRow: Float = 0f
    var elevation: Float = 0f
    var surfaceY: Float = GameConfig.SURFACE_SAFE_Y

    // Hop interpolation
    var startCol: Float = 0f
    var startRow: Int = 0
    var targetCol: Float = 0f
    var targetRow: Int = 0
    var startSurfaceY: Float = GameConfig.SURFACE_SAFE_Y
    var targetSurfaceY: Float = GameConfig.SURFACE_SAFE_Y
    var hopTimer: Float = 0f
    var hopDuration: Float = GameConfig.HOP_DURATION
    var hopCooldown: Float = 0f
    var hopDir: MoveDir = MoveDir.UP

    // Ice sliding continuation
    var pendingSlideDir: MoveDir? = null
    var lastHopWasIceSlide: Boolean = false

    // Facing & Action FSM
    var facing: MoveDir = MoveDir.UP
    var actionState: PlayerActionState = PlayerActionState.IDLE

    // Squash & Stretch (GDD 2.2)
    var scaleX: Float = 1f
    var scaleY: Float = 1f
    var scaleZ: Float = 1f
    var landSquashTimer: Float = 0f
    var bumpTimer: Float = 0f
    var bumpDirCol: Float = 0f
    var bumpDirRow: Float = 0f

    // River / Log state
    var isOnLog: Boolean = false
    var ridingEntity: LaneEntity? = null
    var lastSafeCol: Int = 0
    var lastSafeRow: Int = 0

    // Safety, Timers & Death
    var idleTimer: Float = 0f
    var invincibleTimer: Float = 0f
    var hitFlashTimer: Float = 0f
    var deathCause: DeathCause = DeathCause.NONE
    var deathTimer: Float = 0f
    var deathLaunchVelX: Float = 0f
    var flattened: Boolean = false

    // Power-ups (GDD 5.1)
    var hasShield: Boolean = false
    var shieldTimer: Float = 0f
    var magnetTimer: Float = 0f
    var magnetRadius: Float = 3.0f
    var slowMoTimer: Float = 0f
    var slowMoTimeScale: Float = 0.55f
    var score2xTimer: Float = 0f
    var wingsRemainingRows: Int = 0
    var wingsStepTimer: Float = 0f

    // Flow / Fever (GDD 5.2)
    var streakCount: Int = 0
    var timeSinceForward: Float = 0f
    var feverTimer: Float = 0f

    // Run stats
    var maxReachedRow: Int = 0
    var score: Int = 0
    var runCoins: Int = 0
    var totalJumps: Int = 0
    var runDuration: Float = 0f
    var turtlesStoodOn: Int = 0
    var revivedThisRun: Boolean = false
    var currentZone: Int = 0

    val isFeverActive: Boolean get() = feverTimer > 0f
    val isSlowMoActive: Boolean get() = slowMoTimer > 0f
    val isMagnetActive: Boolean get() = magnetTimer > 0f
    val isScore2xActive: Boolean get() = score2xTimer > 0f
    val isInvincible: Boolean get() = invincibleTimer > 0f || actionState == PlayerActionState.FLYING
    val hopProgress: Float get() = if (hopDuration > 0f) (hopTimer / hopDuration).coerceIn(0f, 1f) else 1f

    fun reset() {
        col = 0f
        row = 0
        renderRow = 0f
        elevation = 0f
        surfaceY = GameConfig.SURFACE_SAFE_Y
        startCol = 0f
        startRow = 0
        targetCol = 0f
        targetRow = 0
        startSurfaceY = GameConfig.SURFACE_SAFE_Y
        targetSurfaceY = GameConfig.SURFACE_SAFE_Y
        hopTimer = 0f
        hopDuration = GameConfig.HOP_DURATION
        hopCooldown = 0f
        hopDir = MoveDir.UP
        pendingSlideDir = null
        lastHopWasIceSlide = false
        facing = MoveDir.UP
        actionState = PlayerActionState.IDLE
        scaleX = 1f
        scaleY = 1f
        scaleZ = 1f
        landSquashTimer = 0f
        bumpTimer = 0f
        bumpDirCol = 0f
        bumpDirRow = 0f
        isOnLog = false
        ridingEntity = null
        lastSafeCol = 0
        lastSafeRow = 0
        idleTimer = 0f
        invincibleTimer = 0f
        hitFlashTimer = 0f
        deathCause = DeathCause.NONE
        deathTimer = 0f
        deathLaunchVelX = 0f
        flattened = false
        hasShield = false
        shieldTimer = 0f
        magnetTimer = 0f
        magnetRadius = 3.0f
        slowMoTimer = 0f
        slowMoTimeScale = 0.55f
        score2xTimer = 0f
        wingsRemainingRows = 0
        wingsStepTimer = 0f
        streakCount = 0
        timeSinceForward = 0f
        feverTimer = 0f
        maxReachedRow = 0
        score = 0
        runCoins = 0
        totalJumps = 0
        runDuration = 0f
        turtlesStoodOn = 0
        revivedThisRun = false
        currentZone = 0
    }
}
