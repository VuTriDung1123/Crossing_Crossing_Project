package io.github.vutridung1123.meta.monetization

import io.github.vutridung1123.meta.save.SaveData

/**
 * Balanced Monetization & Ad Pacing Policy (GDD Section 6.4):
 * - Grace Period: NEVER show Interstitial during first 3 runs OR first 5 minutes (300s)
 * - Frequency Capping: >= 180 seconds AND >= 3 runs since last Interstitial
 * - Skips Interstitial automatically if Rewarded Ad was watched this run or Remove Ads owned
 * - x2 Coins Rewarded offer shown when runCoins >= 15
 */
class AdPacingPolicy {
    companion object {
        const val GRACE_MIN_RUNS = 3
        const val GRACE_MIN_PLAY_SECONDS = 300f
        const val INTERSTITIAL_MIN_INTERVAL_SEC = 180f
        const val INTERSTITIAL_MIN_RUNS_BETWEEN = 3
        const val X2_COINS_MIN_THRESHOLD = 15
    }

    private var lastInterstitialTimeSec: Float = -999f
    private var runsSinceLastInterstitial: Int = 0
    private var watchedRewardedThisRun: Boolean = false

    fun onRunStarted() {
        watchedRewardedThisRun = false
    }

    fun onRewardedCompleted() {
        watchedRewardedThisRun = true
    }

    fun shouldOfferDoubleCoins(runCoins: Int): Boolean = runCoins >= X2_COINS_MIN_THRESHOLD

    fun shouldShowInterstitialOnGameOver(save: SaveData, sessionPlayTimeSec: Float): Boolean {
        runsSinceLastInterstitial++
        if (save.inventory.removeAdsOwned) return false
        if (watchedRewardedThisRun) return false
        if (save.stats.totalRuns < GRACE_MIN_RUNS) return false
        if (save.stats.totalPlaySeconds + sessionPlayTimeSec < GRACE_MIN_PLAY_SECONDS) return false
        if (runsSinceLastInterstitial < INTERSTITIAL_MIN_RUNS_BETWEEN) return false
        if (sessionPlayTimeSec - lastInterstitialTimeSec < INTERSTITIAL_MIN_INTERVAL_SEC) return false

        lastInterstitialTimeSec = sessionPlayTimeSec
        runsSinceLastInterstitial = 0
        return true
    }
}
