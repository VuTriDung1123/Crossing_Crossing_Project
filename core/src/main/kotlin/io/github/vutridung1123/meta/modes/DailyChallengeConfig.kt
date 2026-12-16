package io.github.vutridung1123.meta.modes

import io.github.vutridung1123.sim.state.DailyModifier
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

data class DailyChallengeInfo(
    val dateKey: String,
    val seed: Long,
    val modifier: DailyModifier
)

/**
 * Generates a deterministic 24-hour global seed and daily modifier from UTC date (GDD 5.3).
 */
object DailyChallengeProvider {
    fun todayUtcDateKey(nowMillis: Long = System.currentTimeMillis()): String {
        val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        fmt.timeZone = TimeZone.getTimeZone("UTC")
        return fmt.format(Date(nowMillis))
    }

    fun forDate(dateKey: String): DailyChallengeInfo {
        var h = 0x517CC1B727220A95UL.toLong()
        for (ch in dateKey) {
            h = (h xor ch.code.toLong()) * 0x100000001B3L
        }
        val modifiers = arrayOf(
            DailyModifier.NO_LONG_LOGS,
            DailyModifier.SPEED_1_5X,
            DailyModifier.RAILS_AND_RIVERS
        )
        val modIdx = (((h ushr 1) % modifiers.size.toLong()).toInt() + modifiers.size) % modifiers.size
        return DailyChallengeInfo(
            dateKey = dateKey,
            seed = if (h == 0L) 1337L else h,
            modifier = modifiers[modIdx]
        )
    }

    fun today(nowMillis: Long = System.currentTimeMillis()): DailyChallengeInfo =
        forDate(todayUtcDateKey(nowMillis))
}
