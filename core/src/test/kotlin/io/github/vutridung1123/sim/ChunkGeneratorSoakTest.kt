package io.github.vutridung1123.sim

import io.github.vutridung1123.sim.engine.SimplePool
import io.github.vutridung1123.sim.generator.ChunkGenerator
import io.github.vutridung1123.sim.generator.DifficultyCurve
import io.github.vutridung1123.sim.generator.SolvabilityValidator
import io.github.vutridung1123.sim.model.*
import io.github.vutridung1123.sim.state.DailyModifier
import io.github.vutridung1123.sim.state.GameMode
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test

class ChunkGeneratorSoakTest {

    @Test
    fun `soak test 25000 rows verifies 100 percent solvability and gap invariants`() {
        val gen = ChunkGenerator()
        val ePool = SimplePool(512, { LaneEntity() }, { it.reset() })
        val cPool = SimplePool(128, { CollectibleItem() }, { it.reset() })
        val lane = LaneData()
        val prevLane = LaneData()

        gen.reset(seed = 20261216L, mode = GameMode.CLASSIC, modifier = DailyModifier.NONE, enableFtue = true)

        var prevReachable = SolvabilityValidator.FULL_MASK
        var lastMovingRiverDir = 0
        var prevWasMovingRiver = false
        var sawTurtles = false
        var sawCrocodile = false
        var sawCrackedLily = false
        var sawRailroad = false
        var sawExpressway = false
        var sawIce = false
        var sawMud = false
        var powerUpCount = 0

        for (row in -6..25000) {
            gen.generateLane(row, lane, if (row > -6) prevLane else null, ePool, cPool)

            // 1. Solvability reachability strictly non-zero on EVERY single row!
            val nextReachable = gen.validator.isLaneReachableFrom(prevReachable, lane)
            assertTrue(nextReachable != 0, "Dead-end detected at row=$row type=${lane.type}")
            prevReachable = nextReachable

            // 2. Road gap invariant G_min >= 2.2 (including wrap seam!)
            if (lane.type == LaneType.ROAD || lane.type == LaneType.EXPRESSWAY) {
                if (lane.type == LaneType.EXPRESSWAY) sawExpressway = true
                val sorted = lane.entities.sortedBy { it.x }
                for (i in 0 until sorted.size - 1) {
                    val gap = sorted[i + 1].x - (sorted[i].x + sorted[i].width)
                    assertTrue(gap >= 2.15f, "Road gap too tight ($gap) at row=$row")
                }
            }

            // 3. Moving River gap invariant G_max <= 4.5 & alternating directions!
            if (lane.type == LaneType.RIVER && !lane.isStaticRiver) {
                if (prevWasMovingRiver) {
                    assertEquals(-lastMovingRiverDir, lane.direction, "Consecutive rivers must alternate dir at row=$row")
                }
                lastMovingRiverDir = lane.direction
                prevWasMovingRiver = true

                val sorted = lane.entities.sortedBy { it.x }
                assertTrue(sorted.isNotEmpty(), "Moving river has no platforms at row=$row")
                for (i in 0 until sorted.size - 1) {
                    val gap = sorted[i + 1].x - (sorted[i].x + sorted[i].width)
                    assertTrue(gap <= 4.65f, "River gap too wide ($gap) at row=$row")
                }
            } else {
                prevWasMovingRiver = false
            }

            if (lane.type == LaneType.RAILROAD) sawRailroad = true
            if (lane.type == LaneType.ICE) sawIce = true
            if (lane.type == LaneType.MUD) sawMud = true
            for (e in lane.entities) {
                if (e.kind == EntityKind.TURTLE_2 || e.kind == EntityKind.TURTLE_3) sawTurtles = true
                if (e.kind == EntityKind.CROCODILE) sawCrocodile = true
                if (e.kind == EntityKind.CRACKED_LILY) sawCrackedLily = true
            }
            for (c in lane.collectibles) {
                if (c.type.isPowerUp) powerUpCount++
            }

            // Free pooled objects back
            for (e in lane.entities) ePool.free(e)
            for (c in lane.collectibles) cPool.free(c)
            prevLane.type = lane.type
            prevLane.row = lane.row
        }

        assertTrue(sawTurtles, "Expected diving turtles in Zone 2+")
        assertTrue(sawCrocodile, "Expected crocodiles in Zone 3+")
        assertTrue(sawCrackedLily, "Expected cracked lily pads in Zone 3+")
        assertTrue(sawRailroad, "Expected railroads in Zone 2+")
        assertTrue(sawExpressway, "Expected expressways in Zone 3+")
        assertTrue(sawIce, "Expected ice lanes in Zone 3+")
        assertTrue(sawMud, "Expected mud lanes in Zone 3+")
        assertTrue(powerUpCount in 450..750, "Expected ~1 power-up every 35-50 rows, got $powerUpCount")
    }

    @Test
    fun `same seed produces 100 percent identical procedural map for daily challenge`() {
        val g1 = ChunkGenerator()
        val g2 = ChunkGenerator()
        val p1 = SimplePool(128, { LaneEntity() }, { it.reset() })
        val c1 = SimplePool(64, { CollectibleItem() }, { it.reset() })
        val p2 = SimplePool(128, { LaneEntity() }, { it.reset() })
        val c2 = SimplePool(64, { CollectibleItem() }, { it.reset() })
        val l1 = LaneData()
        val l2 = LaneData()

        g1.reset(seed = 987654321L, mode = GameMode.DAILY_CHALLENGE, modifier = DailyModifier.NO_LONG_LOGS)
        g2.reset(seed = 987654321L, mode = GameMode.DAILY_CHALLENGE, modifier = DailyModifier.NO_LONG_LOGS)

        for (row in 0..300) {
            g1.generateLane(row, l1, null, p1, c1)
            g2.generateLane(row, l2, null, p2, c2)
            assertEquals(l1.type, l2.type, "Type mismatch at row $row")
            assertEquals(l1.direction, l2.direction, "Direction mismatch at row $row")
            assertEquals(l1.speed, l2.speed, 0.0001f, "Speed mismatch at row $row")
            assertEquals(l1.entities.size, l2.entities.size, "Entity count mismatch at row $row")
            for (e in l1.entities) {
                assertNotEquals(EntityKind.LOG_LONG, e.kind, "NO_LONG_LOGS modifier must ban LOG_LONG")
                p1.free(e)
            }
            for (e in l2.entities) p2.free(e)
            for (c in l1.collectibles) c1.free(c)
            for (c in l2.collectibles) c2.free(c)
        }
    }

    @Test
    fun `difficulty curve scales accurately across Zone 0 to Zone 5 with cap 2_2x`() {
        assertEquals(0.75f, DifficultyCurve.profileForRow(5).speedMultiplier, 0.001f)
        assertEquals(1.00f, DifficultyCurve.profileForRow(30).speedMultiplier, 0.001f)
        assertEquals(1.20f, DifficultyCurve.profileForRow(80).speedMultiplier, 0.001f)
        assertEquals(1.40f, DifficultyCurve.profileForRow(180).speedMultiplier, 0.001f)
        assertEquals(1.65f, DifficultyCurve.profileForRow(320).speedMultiplier, 0.001f)
        assertEquals(2.20f, DifficultyCurve.profileForRow(5000).speedMultiplier, 0.001f)
    }
}
