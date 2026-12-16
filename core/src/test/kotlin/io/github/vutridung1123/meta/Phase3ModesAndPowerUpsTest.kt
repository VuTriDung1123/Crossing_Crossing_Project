package io.github.vutridung1123.meta

import io.github.vutridung1123.meta.modes.DailyChallengeProvider
import io.github.vutridung1123.meta.replay.GhostPlayer
import io.github.vutridung1123.meta.replay.InputRecorder
import io.github.vutridung1123.meta.replay.ReplayRecord
import io.github.vutridung1123.sim.engine.SimplePool
import io.github.vutridung1123.sim.generator.LaneGenerator
import io.github.vutridung1123.sim.model.*
import io.github.vutridung1123.sim.state.*
import io.github.vutridung1123.sim.world.GameWorld
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test

class Phase3ModesAndPowerUpsTest {

    private class OpenSafeGenerator(
        private val onRow: (Int, LaneData, SimplePool<CollectibleItem>) -> Unit = { _, _, _ -> }
    ) : LaneGenerator {
        override fun reset(seed: Long, mode: GameMode, modifier: DailyModifier, enableFtue: Boolean, biomeId: String) = Unit
        override fun zoneForRow(row: Int): Int = 1
        override fun generateLane(
            row: Int,
            lane: LaneData,
            prevLane: LaneData?,
            entityPool: SimplePool<LaneEntity>,
            collectiblePool: SimplePool<CollectibleItem>
        ) {
            lane.reset()
            lane.row = row
            lane.type = LaneType.SAFE
            lane.active = true
            onRow(row, lane, collectiblePool)
        }
    }

    private fun stepSec(world: GameWorld, sec: Float) {
        val ticks = (sec / GameConfig.FIXED_DT).toInt()
        repeat(ticks) { world.stepFixed(GameConfig.FIXED_DT) }
    }

    @Test
    fun `fever activates after 15 rapid forward hops and grants bonus coins`() {
        val world = GameWorld(OpenSafeGenerator())
        world.startNewRun(seed = 10L)

        repeat(15) {
            world.onMoveInput(MoveDir.UP)
            stepSec(world, 0.14f) // within 0.65s streak window!
        }

        assertTrue(world.player.isFeverActive, "Fever should activate after 15 rapid hops")
        assertTrue(world.player.feverTimer > 4.0f)

        val coinsBefore = world.player.runCoins
        world.onMoveInput(MoveDir.UP)
        stepSec(world, 0.14f)
        assertTrue(world.player.runCoins > coinsBefore, "Forward hop during Fever should award bonus coin")
    }

    @Test
    fun `wings powerup flies over 15+ rows safely and lands cleanly`() {
        val gen = OpenSafeGenerator { row, lane, cPool ->
            if (row == 1) {
                val item = cPool.obtain()
                item.type = CollectibleType.WINGS
                item.col = 0f
                item.row = 1
                item.active = true
                lane.collectibles.add(item)
            }
        }
        val world = GameWorld(gen)
        world.startNewRun(seed = 1L, levels = PowerUpLevels(wings = 5)) // Lv.5 = 25 rows!

        world.onMoveInput(MoveDir.UP)
        stepSec(world, 2.2f)

        assertTrue(world.player.row >= 25, "Lv.5 Wings should fly >= 25 rows, actual=${world.player.row}")
        assertEquals(PlayerActionState.IDLE, world.player.actionState)
        assertEquals(GamePhase.PLAYING, world.phase)
    }

    @Test
    fun `2x score star and magnet pull coins properly`() {
        val gen = OpenSafeGenerator { row, lane, cPool ->
            if (row == 1) {
                val star = cPool.obtain()
                star.type = CollectibleType.SCORE_2X
                star.col = 0f
                star.row = 1
                star.active = true
                lane.collectibles.add(star)

                val mag = cPool.obtain()
                mag.type = CollectibleType.MAGNET
                mag.col = 0f
                mag.row = 1
                mag.active = true
                lane.collectibles.add(mag)
            }
            if (row == 2) {
                val farCoin = cPool.obtain()
                farCoin.type = CollectibleType.RED_COIN
                farCoin.col = 2.5f // outside normal pickup (0.75), inside Magnet radius (3.0+)!
                farCoin.row = 2
                farCoin.active = true
                lane.collectibles.add(farCoin)
            }
        }
        val world = GameWorld(gen)
        world.startNewRun(seed = 1L, levels = PowerUpLevels(magnet = 3, score2x = 2))

        world.onMoveInput(MoveDir.UP) // row 1 -> picks up 2x Star + Magnet
        stepSec(world, 0.25f)
        assertTrue(world.player.isScore2xActive)
        assertTrue(world.player.isMagnetActive)

        val scoreBefore = world.player.score
        world.onMoveInput(MoveDir.UP) // row 2 -> +2 score instead of +1, Magnet pulls Red Coin (+5)
        stepSec(world, 0.45f)

        assertEquals(scoreBefore + 2, world.player.score)
        assertEquals(5, world.player.runCoins)
    }

    @Test
    fun `time attack checkpoint adds 10s bonus and timeout triggers TIME_UP`() {
        val world = GameWorld(OpenSafeGenerator())
        world.startNewRun(seed = 1L, mode = GameMode.TIME_ATTACK)

        // Hop 30 rows to cross checkpoint at row 30
        repeat(30) {
            world.onMoveInput(MoveDir.UP)
            stepSec(world, 0.15f)
        }
        assertEquals(30, world.player.row)
        // Started at 60s, spent ~4.5s, got +10s bonus -> should be > 64s!
        assertTrue(world.timeAttackRemaining > 63.0f, "Expected checkpoint bonus, remaining=${world.timeAttackRemaining}")

        // Keep player active (preventing camera/idle eagle death) until the Time Attack clock expires
        var sideToggle = true
        repeat(4200) { tick ->
            if (world.phase != GamePhase.PLAYING) return@repeat
            if (tick % 30 == 0) {
                world.onMoveInput(if (sideToggle) MoveDir.RIGHT else MoveDir.LEFT)
                sideToggle = !sideToggle
            }
            world.camera.reset(startRow = world.player.renderRow, startCol = world.player.col)
            world.stepFixed(GameConfig.FIXED_DT)
        }
        assertEquals(DeathCause.TIME_UP, world.player.deathCause)
    }

    @Test
    fun `daily challenge seed is deterministic per UTC day`() {
        val a = DailyChallengeProvider.forDate("2026-12-16")
        val b = DailyChallengeProvider.forDate("2026-12-16")
        val c = DailyChallengeProvider.forDate("2026-12-17")
        assertEquals(a.seed, b.seed)
        assertEquals(a.modifier, b.modifier)
        assertNotEquals(a.seed, c.seed)
    }

    @Test
    fun `input recorder and ghost player replay run deterministically with exact coordinates`() {
        val seed = 777777L
        val recorder = InputRecorder()
        val mainWorld = GameWorld()
        mainWorld.onAcceptedMove = { tick, dir -> recorder.record(tick, dir) }
        mainWorld.startNewRun(seed = seed, enableFtue = false)
        recorder.startRecording(seed, "char_chicken")

        // Record a short sequence of safe initial moves on rows 0..3
        val script = listOf(MoveDir.UP, MoveDir.RIGHT, MoveDir.UP, MoveDir.LEFT, MoveDir.UP)
        for (dir in script) {
            mainWorld.onMoveInput(dir)
            stepSec(mainWorld, 0.20f)
        }
        val finalTick = mainWorld.simTick
        val expectedRow = mainWorld.player.row
        val expectedCol = mainWorld.player.col
        val expectedScore = mainWorld.player.score

        val record = recorder.buildRecord(expectedScore)
        val raw = record.serialize()
        val restored = ReplayRecord.deserialize(raw)
        assertNotNull(restored)
        assertEquals(record.computeReplayHash(), restored!!.computeReplayHash())

        val ghost = GhostPlayer()
        ghost.start(restored, enableFtue = false)
        ghost.stepToTick(finalTick)

        assertEquals(expectedRow, ghost.row)
        assertEquals(expectedCol, ghost.col, 0.01f)
        assertEquals(expectedScore, ghost.score)
    }
}
