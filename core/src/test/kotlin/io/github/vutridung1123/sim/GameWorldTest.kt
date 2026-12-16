package io.github.vutridung1123.sim

import io.github.vutridung1123.sim.engine.SimplePool
import io.github.vutridung1123.sim.generator.LaneGenerator
import io.github.vutridung1123.sim.model.*
import io.github.vutridung1123.sim.state.*
import io.github.vutridung1123.sim.world.GameWorld
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import kotlin.math.abs

class GameWorldTest {

    private class ScriptedGenerator(
        private val laneBuilder: (row: Int, lane: LaneData, entityPool: SimplePool<LaneEntity>, collectiblePool: SimplePool<CollectibleItem>) -> Unit
    ) : LaneGenerator {
        override fun reset(seed: Long, mode: GameMode, modifier: DailyModifier, enableFtue: Boolean, biomeId: String) = Unit
        override fun zoneForRow(row: Int): Int = if (row > 50) 2 else 1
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
            laneBuilder(row, lane, entityPool, collectiblePool)
        }
    }

    private fun stepSeconds(world: GameWorld, seconds: Float) {
        val ticks = (seconds / GameConfig.FIXED_DT).toInt()
        repeat(ticks) { world.stepFixed(GameConfig.FIXED_DT) }
    }

    @Test
    fun `score cannot be farmed by stepping forward and backward`() {
        val gen = ScriptedGenerator { _, lane, _, _ -> lane.type = LaneType.SAFE }
        val world = GameWorld(gen)
        world.startNewRun(seed = 1L)

        world.onMoveInput(MoveDir.UP)
        stepSeconds(world, 0.2f)
        assertEquals(1, world.player.score)
        assertEquals(1, world.player.row)

        world.onMoveInput(MoveDir.DOWN)
        stepSeconds(world, 0.2f)
        assertEquals(0, world.player.row)
        assertEquals(1, world.player.score)

        // Stepping forward back onto row 1 MUST NOT increase score!
        world.onMoveInput(MoveDir.UP)
        stepSeconds(world, 0.2f)
        assertEquals(1, world.player.row)
        assertEquals(1, world.player.score)

        // Reaching new row 2 DOES increase score
        world.onMoveInput(MoveDir.UP)
        stepSeconds(world, 0.2f)
        assertEquals(2, world.player.row)
        assertEquals(2, world.player.score)
    }

    @Test
    fun `input buffer triggers chained hop immediately upon landing`() {
        val gen = ScriptedGenerator { _, lane, _, _ -> lane.type = LaneType.SAFE }
        val world = GameWorld(gen)
        world.startNewRun(seed = 1L)

        world.onMoveInput(MoveDir.UP)
        // Advance to ~75% of 0.12s hop (0.09s = ~5-6 ticks)
        repeat(5) { world.stepFixed(GameConfig.FIXED_DT) }
        assertTrue(world.player.hopProgress >= 0.65f)

        // Buffer second forward hop while mid-air
        world.onMoveInput(MoveDir.UP)

        // Finish first hop and second hop
        stepSeconds(world, 0.25f)
        assertEquals(2, world.player.row)
        assertEquals(2, world.player.score)
    }

    @Test
    fun `smart snap lands on adjacent open shore tile when nearest rounded tile has a tree`() {
        val gen = ScriptedGenerator { row, lane, ePool, _ ->
            if (row == 1) {
                lane.type = LaneType.RIVER
                lane.direction = 1
                lane.speed = 0f // stationary wide log for deterministic test
                val log = ePool.obtain()
                log.kind = EntityKind.LOG_LONG
                log.x = -1.0f
                log.width = 4.0f
                log.speed = 0f
                log.dir = 1
                log.active = true
                lane.entities.add(log)
            } else {
                lane.type = LaneType.SAFE
                if (row == 2) {
                    // Block col 0 (nearest), leave col 1 open!
                    lane.setBlocker(0, StaticBlockerType.TREE_2)
                }
            }
        }
        val world = GameWorld(gen)
        world.startNewRun(seed = 1L)

        // Hop onto log at row 1
        world.onMoveInput(MoveDir.UP)
        stepSeconds(world, 0.2f)
        assertEquals(1, world.player.row)
        assertTrue(world.player.isOnLog)

        // Drift slightly toward col 1 (col = 0.42 -> round=0 is blocked, secondary=1 is within 0.65!)
        world.player.col = 0.42f
        world.onMoveInput(MoveDir.UP)
        stepSeconds(world, 0.2f)

        // Should have smart-snapped cleanly onto open col 1 at row 2!
        assertEquals(2, world.player.row)
        assertEquals(1.0f, world.player.col, 0.01f)
    }

    @Test
    fun `jumping between two consecutive river logs never drowns mid-air`() {
        val gen = ScriptedGenerator { row, lane, ePool, _ ->
            if (row == 1 || row == 2) {
                lane.type = LaneType.RIVER
                lane.direction = if (row == 1) 1 else -1
                lane.speed = 1.0f
                val log = ePool.obtain()
                log.kind = EntityKind.LOG_LONG
                log.x = -2.0f
                log.width = 4.5f
                log.speed = 1.0f
                log.dir = lane.direction
                log.active = true
                lane.entities.add(log)
            } else {
                lane.type = LaneType.SAFE
            }
        }
        val world = GameWorld(gen)
        world.startNewRun(seed = 1L)

        world.onMoveInput(MoveDir.UP)
        stepSeconds(world, 0.18f)
        assertEquals(GamePhase.PLAYING, world.phase)
        assertEquals(1, world.player.row)

        world.onMoveInput(MoveDir.UP)
        stepSeconds(world, 0.18f)
        assertEquals(GamePhase.PLAYING, world.phase)
        assertEquals(2, world.player.row)
        assertTrue(world.player.isOnLog)
    }

    @Test
    fun `shield blocks car collision and grants invincibility then second hit kills cleanly`() {
        val gen = ScriptedGenerator { row, lane, ePool, _ ->
            if (row == 1) {
                lane.type = LaneType.ROAD
                lane.direction = 1
                lane.speed = 3.0f
                val car = ePool.obtain()
                car.kind = EntityKind.SEDAN
                car.x = -0.9f
                car.width = 1.8f
                car.speed = 0f
                car.dir = 1
                car.active = true
                lane.entities.add(car)
            } else {
                lane.type = LaneType.SAFE
            }
        }
        val world = GameWorld(gen)
        world.startNewRun(seed = 1L)
        world.player.hasShield = true
        world.player.shieldTimer = 10f

        // Jump right into stationary car with shield -> shield breaks, player survives!
        world.onMoveInput(MoveDir.UP)
        stepSeconds(world, 0.2f)
        assertEquals(GamePhase.PLAYING, world.phase)
        assertFalse(world.player.hasShield)
        assertTrue(world.player.invincibleTimer > 0f)

        // Wait for invincibility (1.5s) to expire while still inside car -> dies once
        stepSeconds(world, 1.7f)
        assertEquals(DeathCause.CAR, world.player.deathCause)
        assertTrue(world.phase == GamePhase.DYING || world.phase == GamePhase.REVIVE_PROMPT || world.phase == GamePhase.GAME_OVER)
    }

    @Test
    fun `pause and 3-2-1 resume preserves exact player position on log`() {
        val gen = ScriptedGenerator { row, lane, ePool, _ ->
            if (row == 1) {
                lane.type = LaneType.RIVER
                lane.direction = 1
                lane.speed = 2.0f
                val log = ePool.obtain()
                log.kind = EntityKind.LOG_LONG
                log.x = -2.0f
                log.width = 4.0f
                log.speed = 2.0f
                log.dir = 1
                log.active = true
                lane.entities.add(log)
            } else {
                lane.type = LaneType.SAFE
            }
        }
        val world = GameWorld(gen)
        world.startNewRun(seed = 1L)

        world.onMoveInput(MoveDir.UP)
        stepSeconds(world, 0.2f)
        val colBeforePause = world.player.col

        world.pauseGame()
        assertEquals(GamePhase.PAUSED, world.phase)
        stepSeconds(world, 2.0f)
        assertEquals(colBeforePause, world.player.col, 0.0001f)

        world.requestResumeWithCountdown()
        assertEquals(GamePhase.RESUMING, world.phase)
        stepSeconds(world, 2.5f)
        assertEquals(GamePhase.RESUMING, world.phase)
        assertEquals(colBeforePause, world.player.col, 0.0001f)

        stepSeconds(world, 0.6f)
        assertEquals(GamePhase.PLAYING, world.phase)
        assertTrue(abs(world.player.col - colBeforePause) > 0.01f)
    }

    @Test
    fun `camera auto-scroll slows down fairly when train warning or passing ahead`() {
        val gen = ScriptedGenerator { _, lane, _, _ -> lane.type = LaneType.SAFE }
        val world = GameWorld(gen)
        val normalSpeed = world.camera.computeAutoScrollSpeed(score = 300, trainBlockingAhead = false, timeScale = 1f)
        val trainSpeed = world.camera.computeAutoScrollSpeed(score = 300, trainBlockingAhead = true, timeScale = 1f)
        assertTrue(trainSpeed < normalSpeed * 0.5f)
        assertTrue(normalSpeed <= GameConfig.CAMERA_BASE_SPEED + GameConfig.CAMERA_MAX_BONUS + 0.001f)
    }

    @Test
    fun `long run beyond 10000 rows keeps exact integer row indexing and healthy pools`() {
        val gen = ScriptedGenerator { _, lane, _, _ -> lane.type = LaneType.SAFE }
        val world = GameWorld(gen)
        world.startNewRun(seed = 1L)

        // Simulate 10,050 forward jumps cleanly!
        var jumped = 0
        while (jumped < 10050) {
            if (world.player.actionState == PlayerActionState.IDLE) {
                world.onMoveInput(MoveDir.UP)
                jumped++
            }
            world.stepFixed(GameConfig.FIXED_DT)
        }
        // Finish final hop
        stepSeconds(world, 0.2f)

        assertEquals(10050, world.player.row)
        assertEquals(10050, world.player.score)
        assertNotNull(world.getLane(10050))
        // Active lanes stays bounded around LANES_AHEAD + LANES_BEHIND_KEEP (~35 lanes), never leaks!
        assertTrue(world.activeLanes.size <= GameConfig.POOL_LANES)
    }
}
