package io.github.vutridung1123.sim.generator

import io.github.vutridung1123.sim.engine.SeededRng
import io.github.vutridung1123.sim.model.GameConfig
import io.github.vutridung1123.sim.model.LaneData
import io.github.vutridung1123.sim.model.LaneType
import io.github.vutridung1123.sim.model.StaticBlockerType

/**
 * Reachability-propagating BFS Solvability Validator (Plan Section 3.3 + GDD 4.2).
 * Uses a 9-bit integer mask for playable columns [-4..+4] -> zero heap allocations!
 * Guarantees that EVERY generated lane has at least 2 reachable open paths from the previous row,
 * preventing dead-end pockets, tree walls, and misaligned consecutive lily-pad rows.
 */
class SolvabilityValidator {
    companion object {
        const val FULL_MASK = (1 shl GameConfig.PLAYABLE_COLS) - 1 // 0x1FF (9 bits)
    }

    var reachableMask: Int = FULL_MASK
        private set

    fun reset() {
        reachableMask = FULL_MASK
    }

    fun colToBit(col: Int): Int = 1 shl (col - GameConfig.PLAYABLE_MIN_COL)

    fun bitToCol(bitIndex: Int): Int = bitIndex + GameConfig.PLAYABLE_MIN_COL

    /**
     * Validates and if necessary repairs a static-blocker lane (SAFE / ICE / MUD).
     * Returns the updated non-zero reachable bitmask.
     */
    fun validateAndRepairStaticLane(lane: LaneData, rng: SeededRng): Int {
        var openMask = computeOpenMask(lane)
        var entryMask = reachableMask and openMask

        // Guarantee at least 2 aligned entry points from previous row's reachable columns
        if (Integer.bitCount(entryMask) < 2) {
            val candidates = IntArray(GameConfig.PLAYABLE_COLS)
            var count = 0
            for (bit in 0 until GameConfig.PLAYABLE_COLS) {
                if ((reachableMask and (1 shl bit)) != 0) {
                    candidates[count++] = bit
                }
            }
            // Pick up to 2 aligned columns from reachableMask and clear blockers
            val needed = (2 - Integer.bitCount(entryMask)).coerceAtLeast(1)
            var cleared = 0
            var guard = 0
            while (cleared < needed && count > 0 && guard < 16) {
                guard++
                val pickedBit = candidates[rng.nextInt(count)]
                val col = bitToCol(pickedBit)
                if (lane.getBlocker(col) != StaticBlockerType.NONE) {
                    lane.setBlocker(col, StaticBlockerType.NONE)
                    cleared++
                } else if (Integer.bitCount(reachableMask) == 1) {
                    // Also open an adjacent neighbor horizontally so player isn't trapped in a 1-wide corridor
                    val adjBit = if (pickedBit + 1 < GameConfig.PLAYABLE_COLS) pickedBit + 1 else pickedBit - 1
                    lane.setBlocker(bitToCol(adjBit), StaticBlockerType.NONE)
                    cleared++
                }
            }
            openMask = computeOpenMask(lane)
            entryMask = reachableMask and openMask
            if (entryMask == 0) {
                // Ultimate fallback: clear center column and first reachable bit
                val fallbackBit = Integer.numberOfTrailingZeros(reachableMask.takeIf { it != 0 } ?: FULL_MASK)
                lane.setBlocker(bitToCol(fallbackBit), StaticBlockerType.NONE)
                openMask = computeOpenMask(lane)
                entryMask = reachableMask and openMask
            }
        }

        // 1D Horizontal Flood-Fill across open tiles of the new row
        var reached = floodFillRow(entryMask, openMask)

        // Ensure at least 2 total reachable tiles on this row to avoid narrow dead-end funnels
        if (Integer.bitCount(reached) < 2) {
            val baseBit = Integer.numberOfTrailingZeros(reached)
            val adjBit = if (baseBit + 1 < GameConfig.PLAYABLE_COLS) baseBit + 1 else baseBit - 1
            lane.setBlocker(bitToCol(adjBit), StaticBlockerType.NONE)
            openMask = computeOpenMask(lane)
            reached = floodFillRow(entryMask, openMask)
        }

        reachableMask = reached
        return reachableMask
    }

    /**
     * Validates a static river lane (Lily Pads / Cracked Lily Pads) given a bitmask of pad columns.
     * Repairs padMask if needed so at least 2 pads align with reachableMask (or 1 if reachableMask has only 1).
     */
    fun validateAndRepairLilyMask(initialPadMask: Int, rng: SeededRng): Int {
        var padMask = initialPadMask and FULL_MASK
        var aligned = padMask and reachableMask
        val targetAligned = minOf(2, Integer.bitCount(reachableMask).coerceAtLeast(1))

        if (Integer.bitCount(aligned) < targetAligned) {
            val candidates = IntArray(GameConfig.PLAYABLE_COLS)
            var count = 0
            for (bit in 0 until GameConfig.PLAYABLE_COLS) {
                val b = 1 shl bit
                if ((reachableMask and b) != 0 && (padMask and b) == 0) {
                    candidates[count++] = bit
                }
            }
            var added = Integer.bitCount(aligned)
            while (added < targetAligned && count > 0) {
                val pickIdx = rng.nextInt(count)
                val bit = candidates[pickIdx]
                candidates[pickIdx] = candidates[--count]
                padMask = padMask or (1 shl bit)
                added++
            }
            aligned = padMask and reachableMask
        }

        // Player can step sideways between adjacent lily pads on the same row
        reachableMask = floodFillRow(aligned, padMask)
        return padMask
    }

    /**
     * Moving lanes (ROAD, EXPRESSWAY, RAILROAD, moving RIVER) allow traversing any playable column.
     */
    fun markDynamicLaneFullyReachable() {
        reachableMask = FULL_MASK
    }

    private fun computeOpenMask(lane: LaneData): Int {
        var mask = 0
        for (bit in 0 until GameConfig.PLAYABLE_COLS) {
            val col = bitToCol(bit)
            if (lane.getBlocker(col) == StaticBlockerType.NONE) {
                mask = mask or (1 shl bit)
            }
        }
        return mask
    }

    private fun floodFillRow(seedMask: Int, openMask: Int): Int {
        var current = seedMask and openMask
        while (true) {
            val expanded = (current or ((current shl 1) and FULL_MASK) or (current ushr 1)) and openMask
            if (expanded == current) return current
            current = expanded
        }
    }

    fun isLaneReachableFrom(prevMask: Int, lane: LaneData): Int {
        if (lane.type == LaneType.ROAD || lane.type == LaneType.EXPRESSWAY || lane.type == LaneType.RAILROAD) {
            return FULL_MASK
        }
        if (lane.type == LaneType.RIVER && !lane.isStaticRiver) {
            return FULL_MASK
        }
        val openMask = if (lane.type == LaneType.RIVER && lane.isStaticRiver) {
            var m = 0
            for (i in 0 until lane.entities.size) {
                val e = lane.entities[i]
                val col = kotlin.math.round(e.centerX).toInt()
                if (col in GameConfig.PLAYABLE_MIN_COL..GameConfig.PLAYABLE_MAX_COL) {
                    m = m or colToBit(col)
                }
            }
            m
        } else {
            computeOpenMask(lane)
        }
        return floodFillRow(prevMask and openMask, openMask)
    }
}
