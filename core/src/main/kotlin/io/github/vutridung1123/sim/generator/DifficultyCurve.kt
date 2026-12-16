package io.github.vutridung1123.sim.generator

import io.github.vutridung1123.sim.state.DailyModifier
import kotlin.math.min

data class ZoneProfile(
    val zone: Int,
    val speedMultiplier: Float,
    val maxChunkLanes: Int,
    val allowTurtles: Boolean,
    val allowRailroad: Boolean,
    val allowPolice: Boolean,
    val allowCrocodile: Boolean,
    val allowCrackedLily: Boolean,
    val allowShortLogs: Boolean,
    val allowSpecialBiomes: Boolean,
    val allowDoubleRailroad: Boolean
)

/**
 * Implements GDD Section 4.3 Difficulty Progression Curve (Zone 0..5).
 */
object DifficultyCurve {
    fun zoneForRow(row: Int): Int = when {
        row <= 15 -> 0
        row <= 50 -> 1
        row <= 120 -> 2
        row <= 250 -> 3
        row <= 400 -> 4
        else -> 5
    }

    fun profileForRow(row: Int, modifier: DailyModifier = DailyModifier.NONE): ZoneProfile {
        val zone = zoneForRow(row)
        var speedMult = when (zone) {
            0 -> 0.75f
            1 -> 1.00f
            2 -> 1.20f
            3 -> 1.40f
            4 -> 1.65f
            else -> {
                val extraSteps = ((row - 400) / 100).coerceAtLeast(0)
                min(2.20f, 1.65f + extraSteps * 0.05f)
            }
        }
        if (modifier == DailyModifier.SPEED_1_5X) {
            speedMult = min(2.45f, speedMult * 1.5f)
        }
        val maxChunk = when (zone) {
            0 -> 2
            1 -> 3
            2 -> 4
            3 -> 5
            else -> 6
        }
        return ZoneProfile(
            zone = zone,
            speedMultiplier = speedMult,
            maxChunkLanes = maxChunk,
            allowTurtles = zone >= 2,
            allowRailroad = zone >= 2 || modifier == DailyModifier.RAILS_AND_RIVERS,
            allowPolice = zone >= 2,
            allowCrocodile = zone >= 3,
            allowCrackedLily = zone >= 3,
            allowShortLogs = zone >= 3 || modifier == DailyModifier.NO_LONG_LOGS,
            allowSpecialBiomes = zone >= 3,
            allowDoubleRailroad = zone >= 4
        )
    }
}
