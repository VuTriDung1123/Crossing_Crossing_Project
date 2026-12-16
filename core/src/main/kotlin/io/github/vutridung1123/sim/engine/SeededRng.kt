package io.github.vutridung1123.sim.engine

/**
 * Deterministic SplitMix64 PRNG with zero heap allocations.
 * Ensures identical procedural worlds across Android and Desktop for Daily Challenge and Ghost Replay.
 */
class SeededRng(seed: Long = System.nanoTime()) {
    private var state: Long = if (seed == 0L) 0x9E3779B97F4A7C15UL.toLong() else seed

    fun reseed(seed: Long) {
        state = if (seed == 0L) 0x9E3779B97F4A7C15UL.toLong() else seed
    }

    fun nextLong(): Long {
        state += 0x9E3779B97F4A7C15UL.toLong()
        var z = state
        z = (z xor (z ushr 30)) * 0xBF58476D1CE4E5B9UL.toLong()
        z = (z xor (z ushr 27)) * 0x94D049BB133111EBUL.toLong()
        return z xor (z ushr 31)
    }

    fun nextFloat(): Float {
        return ((nextLong() ushr 40).toInt()) / (1 shl 24).toFloat()
    }

    fun nextInt(bound: Int): Int {
        require(bound > 0) { "bound must be positive" }
        return ((nextLong() ushr 1) % bound.toLong()).toInt()
    }

    fun nextInt(minInclusive: Int, maxInclusive: Int): Int {
        if (maxInclusive <= minInclusive) return minInclusive
        return minInclusive + nextInt(maxInclusive - minInclusive + 1)
    }

    fun nextFloat(min: Float, max: Float): Float {
        return min + nextFloat() * (max - min)
    }

    fun nextBoolean(chance: Float = 0.5f): Boolean = nextFloat() < chance

    fun nextSign(): Int = if (nextBoolean()) 1 else -1
}

/**
 * Pure Kotlin generic Object Pool for zero-allocation simulation updates.
 */
class SimplePool<T>(
    private val maxCapacity: Int,
    private val factory: () -> T,
    private val onReset: (T) -> Unit = {}
) {
    private val freeItems = ArrayList<T>(maxCapacity)

    fun prewarm(count: Int) {
        val target = count.coerceAtMost(maxCapacity)
        while (freeItems.size < target) {
            freeItems.add(factory())
        }
    }

    fun obtain(): T {
        val item = if (freeItems.isNotEmpty()) {
            freeItems.removeAt(freeItems.size - 1)
        } else {
            factory()
        }
        onReset(item)
        return item
    }

    fun free(item: T) {
        onReset(item)
        if (freeItems.size < maxCapacity) {
            freeItems.add(item)
        }
    }

    val freeCount: Int get() = freeItems.size
}
