package io.github.vutridung1123.platform

enum class HapticPattern {
    LIGHT_HOP,
    MEDIUM_IMPACT,
    TRAIN_WARNING,
    HEAVY_DEATH
}

interface HapticService {
    var enabled: Boolean
    fun trigger(pattern: HapticPattern)
}

data class SafeAreaInsets(
    val top: Float = 0f,
    val bottom: Float = 0f,
    val left: Float = 0f,
    val right: Float = 0f
)

interface SafeAreaProvider {
    fun getInsets(): SafeAreaInsets
}

interface StorageService {
    fun readString(key: String): String?
    fun writeString(key: String, value: String)
    fun delete(key: String)
}

enum class AdResult {
    COMPLETED,
    DISMISSED,
    FAILED_NETWORK,
    UNAVAILABLE
}

interface AdsService {
    fun isRewardedReady(placement: String): Boolean
    fun showRewarded(placement: String, onResult: (AdResult) -> Unit)
    fun showInterstitial(placement: String, onClosed: () -> Unit)
    fun setInterstitialDisabled(disabled: Boolean)
}

data class IapProduct(
    val skuId: String,
    val titleKey: String,
    val priceUsd: String,
    val coinsReward: Int = 0,
    val gemsReward: Int = 0,
    val unlocksCharacterId: String? = null,
    val removesInterstitialAds: Boolean = false,
    val unlocksSeasonPass: Boolean = false,
    val oneTimeOnly: Boolean = false
)

interface IapService {
    fun getCatalog(): List<IapProduct>
    fun purchase(skuId: String, onResult: (Boolean, String) -> Unit)
    fun restorePurchases(onRestored: (List<String>) -> Unit)
}

interface AnalyticsService {
    fun logEvent(name: String, params: Map<String, Any> = emptyMap())
}

data class LeaderboardSubmission(
    val mode: String,
    val score: Int,
    val durationSeconds: Float,
    val jumpsCount: Int,
    val seed: Long,
    val replayHash: String
)

data class LeaderboardEntry(
    val rank: Int,
    val playerName: String,
    val score: Int,
    val characterId: String,
    val isCurrentUser: Boolean = false
)

interface LeaderboardService {
    fun submitScore(submission: LeaderboardSubmission): Boolean
    fun getTopEntries(mode: String, limit: Int = 30): List<LeaderboardEntry>
}

interface CloudSaveService {
    fun sync(localJson: String, onMerged: (String) -> Unit)
}

interface ShareService {
    fun shareSnapshot(imagePath: String, caption: String): Boolean
}

data class PlatformBridge(
    val haptics: HapticService,
    val safeArea: SafeAreaProvider,
    val storage: StorageService,
    val ads: AdsService,
    val iap: IapService,
    val analytics: AnalyticsService,
    val leaderboard: LeaderboardService,
    val cloudSave: CloudSaveService,
    val share: ShareService,
    val isMobile: Boolean
)
