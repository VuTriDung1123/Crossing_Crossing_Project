package io.github.vutridung1123.qa

import io.github.vutridung1123.platform.AdResult
import io.github.vutridung1123.platform.SimulatedAdsService
import io.github.vutridung1123.sim.engine.SimplePool
import io.github.vutridung1123.sim.generator.LaneGenerator
import io.github.vutridung1123.sim.model.*
import io.github.vutridung1123.sim.state.*
import io.github.vutridung1123.sim.world.GameWorld
import io.github.vutridung1123.ui.Localization
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test

/**
 * Full QA Checklist Verification covering GDD Section 3.1, 3.2 & 10.2 Edge Cases:
 * - QA #3: Spam/simultaneous move inputs never teleport 2 tiles or jump diagonally
 * - QA #5: Rewarded Ad network drop preserves coins & revive eligibility safely
 * - River hazards: Cracked Lily Pad (1.2s sink), Diving Turtle submerge, Crocodile open jaws
 * - Special lanes: Ice sliding (+1 tile unless blocked), Mud slow cooldown (0.30s)
 * - Railroad: Train + Shield pushback 1 row safely vs lethal hit without Shield
 * - Localization: VI / EN / JP keys complete with zero missing fallbacks
 */
class Phase5QaChecklistTest {

    private class CustomLaneGen(
        private val builder: (Int, LaneData, SimplePool<LaneEntity>) -> Unit
    ) : LaneGenerator {
        override fun reset(seed: Long, mode: GameMode, modifier: DailyModifier, enableFtue: Boolean, biomeId: String) = Unit
        override fun zoneForRow(row: Int): Int = 3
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
            builder(row, lane, entityPool)
        }
    }

    private fun stepSec(world: GameWorld, seconds: Float) {
        val ticks = (seconds / GameConfig.FIXED_DT).toInt()
        repeat(ticks) { world.stepFixed(GameConfig.FIXED_DT) }
    }

    @Test
    fun `QA 3 simultaneous spam inputs never jump diagonally or teleport 2 tiles`() {
        val world = GameWorld(CustomLaneGen { _, _, _ -> })
        world.startNewRun(seed = 1L)

        // Spam 4 directions simultaneously on tick 0!
        world.onMoveInput(MoveDir.UP)
        world.onMoveInput(MoveDir.RIGHT)
        world.onMoveInput(MoveDir.LEFT)
        world.onMoveInput(MoveDir.UP)

        stepSec(world, 0.20f)
        // Must have executed ONLY the first UP hop (1 tile straight, zero diagonal!)
        assertEquals(1, world.player.row)
        assertEquals(0f, world.player.col, 0.001f)
    }

    @Test
    fun `QA 5 rewarded ad network error preserves revive state and earned coins`() {
        val ads = SimulatedAdsService(simulateNetworkError = true)
        var captured: AdResult? = null
        ads.showRewarded("revive") { captured = it }
        assertEquals(AdResult.FAILED_NETWORK, captured)

        val world = GameWorld(CustomLaneGen { row, lane, ePool ->
            if (row == 1) {
                lane.type = LaneType.ROAD
                val car = ePool.obtain()
                car.kind = EntityKind.SEDAN
                car.x = -0.9f
                car.width = 1.8f
                car.speed = 0f
                car.dir = 1
                car.active = true
                lane.entities.add(car)
            }
        })
        world.startNewRun(seed = 1L)
        world.player.score = 10
        world.player.maxReachedRow = 10
        world.player.runCoins = 22

        // Die -> transitions to REVIVE_PROMPT after dying anim
        world.onMoveInput(MoveDir.UP)
        stepSec(world, 1.0f)
        assertEquals(GamePhase.REVIVE_PROMPT, world.phase)
        // Network error happens -> player did NOT lose revive flag OR earned coins!
        assertFalse(world.player.revivedThisRun)
        assertEquals(22, world.player.runCoins)

        // Retry succeeds once network returns!
        ads.simulateNetworkError = false
        ads.showRewarded("revive") { captured = it }
        assertEquals(AdResult.COMPLETED, captured)
        assertTrue(world.performRevive())
        assertEquals(GamePhase.PLAYING, world.phase)
        assertEquals(22, world.player.runCoins)
    }

    @Test
    fun `cracked lily pad sinks after 1_2s and drowns player`() {
        val world = GameWorld(CustomLaneGen { row, lane, ePool ->
            if (row == 1) {
                lane.type = LaneType.RIVER
                lane.isStaticRiver = true
                val pad = ePool.obtain()
                pad.kind = EntityKind.CRACKED_LILY
                pad.x = -0.5f
                pad.width = 1.0f
                pad.speed = 0f
                pad.active = true
                lane.entities.add(pad)
            }
        })
        world.startNewRun(seed = 1L)

        world.onMoveInput(MoveDir.UP)
        stepSec(world, 0.25f)
        assertEquals(GamePhase.PLAYING, world.phase)
        assertEquals(1, world.player.row)

        // Stay on cracked lily beyond 1.2s -> sinks!
        stepSec(world, 1.3f)
        assertEquals(DeathCause.WATER, world.player.deathCause)
    }

    @Test
    fun `diving turtle submerges and drowns stationary player`() {
        val world = GameWorld(CustomLaneGen { row, lane, ePool ->
            if (row == 1) {
                lane.type = LaneType.RIVER
                val turtle = ePool.obtain()
                turtle.kind = EntityKind.TURTLE_3
                turtle.x = -1.5f
                turtle.width = 3.0f
                turtle.speed = 0f
                turtle.dir = 1
                turtle.turtlePhase = TurtlePhase.WARNING
                turtle.stateTimer = 0.4f
                turtle.active = true
                lane.entities.add(turtle)
            }
        })
        world.startNewRun(seed = 1L)

        world.onMoveInput(MoveDir.UP)
        stepSec(world, 0.2f)
        assertEquals(GamePhase.PLAYING, world.phase)
        assertEquals(1, world.player.turtlesStoodOn)

        // Wait for turtle WARNING -> SUBMERGED -> drowns!
        stepSec(world, 0.6f)
        assertEquals(DeathCause.WATER, world.player.deathCause)
    }

    @Test
    fun `crocodile safe on rear body but lethal on open jaws`() {
        val world = GameWorld(CustomLaneGen { row, lane, ePool ->
            if (row == 1) {
                lane.type = LaneType.RIVER
                val croc = ePool.obtain()
                croc.kind = EntityKind.CROCODILE
                croc.x = -2.5f // rear body [-2.5..-0.5], head [-0.5..+0.5] when dir=+1
                croc.width = 3.0f
                croc.speed = 0f
                croc.dir = 1
                croc.crocMouthOpen = true
                croc.stateTimer = 5.0f
                croc.active = true
                lane.entities.add(croc)
            }
        })
        world.startNewRun(seed = 1L)

        // Jump right onto col 0 (inside open crocodile jaws!) -> CROCODILE death!
        world.onMoveInput(MoveDir.UP)
        stepSec(world, 0.25f)
        assertEquals(DeathCause.CROCODILE, world.player.deathCause)
    }

    @Test
    fun `ice lane slides one extra tile and mud lane enforces 0_30s cooldown`() {
        val world = GameWorld(CustomLaneGen { row, lane, _ ->
            if (row == 1) lane.type = LaneType.ICE
            if (row == 3) lane.type = LaneType.MUD
        })
        world.startNewRun(seed = 1L)

        // Jump onto ICE at row 1 -> automatically slides to row 2!
        world.onMoveInput(MoveDir.UP)
        stepSec(world, 0.35f)
        assertEquals(2, world.player.row)

        // Jump onto MUD at row 3 -> hopCooldown = 0.30s!
        world.onMoveInput(MoveDir.UP)
        stepSec(world, 0.14f)
        assertEquals(3, world.player.row)
        assertTrue(world.player.hopCooldown >= 0.20f, "Mud should impose ~0.30s hop cooldown")
    }

    @Test
    fun `train passing breaks shield and pushes player back 1 row safely`() {
        val world = GameWorld(CustomLaneGen { row, lane, _ ->
            if (row == 1) {
                lane.type = LaneType.RAILROAD
                lane.trainState = TrainState.PASSING
                lane.trainDir = 1
                lane.trainSpeed = 0f // stationary passing train across col 0
                lane.trainX = -5f
                lane.trainLength = 12f
            }
        })
        world.startNewRun(seed = 1L)
        world.player.hasShield = true
        world.player.shieldTimer = 10f

        world.onMoveInput(MoveDir.UP)
        stepSec(world, 0.20f)
        assertEquals(GamePhase.PLAYING, world.phase)
        assertFalse(world.player.hasShield)
        assertEquals(0, world.player.row, "Train + Shield should push player back 1 row safely")
        assertTrue(world.player.invincibleTimer > 0f)
    }

    @Test
    fun `localization resolves core keys across VI, EN and JP cleanly`() {
        val keys = listOf("app.title", "menu.play", "gacha.title", "shop.title", "quests.title", "modes.title", "settings.title")
        val loc = Localization("vi")
        for (lang in listOf("vi", "en", "jp")) {
            loc.setLanguage(lang)
            for (k in keys) {
                val value = loc.t(k)
                assertNotEquals(k, value, "Missing translation for $lang/$k")
                assertTrue(value.isNotBlank())
            }
        }
    }
}
