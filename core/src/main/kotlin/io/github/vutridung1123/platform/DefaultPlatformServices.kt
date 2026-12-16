package io.github.vutridung1123.platform

import com.badlogic.gdx.Gdx
import kotlin.math.ceil

class NoOpHapticService : HapticService {
    override var enabled: Boolean = true
    override fun trigger(pattern: HapticPattern) = Unit
}

class ZeroSafeAreaProvider : SafeAreaProvider {
    override fun getInsets(): SafeAreaInsets = SafeAreaInsets()
}

class GdxLocalStorageService(private val baseDir: String = "save") : StorageService {
    override fun readString(key: String): String? {
        val handle = Gdx.files.local("$baseDir/$key")
        return if (handle.exists()) handle.readString("UTF-8") else null
    }

    override fun writeString(key: String, value: String) {
        val handle = Gdx.files.local("$baseDir/$key")
        handle.parent().mkdirs()
        handle.writeString(value, false, "UTF-8")
    }

    override fun delete(key: String) {
        val handle = Gdx.files.local("$baseDir/$key")
        if (handle.exists()) handle.delete()
    }
}

class InMemoryStorageService : StorageService {
    private val map = LinkedHashMap<String, String>()
    override fun readString(key: String): String? = map[key]
    override fun writeString(key: String, value: String) {
        map[key] = value
    }

    override fun delete(key: String) {
        map.remove(key)
    }
}

/**
 * Offline/Dev Ads adapter that respects disable flags and lets you test rewarded/interstitial flows
 * safely without external SDK keys. Replace with AdMob/AppLovin mediation in production builds.
 */
class SimulatedAdsService(
    var simulateNetworkError: Boolean = false
) : AdsService {
    private var interstitialDisabled = false

    override fun isRewardedReady(placement: String): Boolean = !simulateNetworkError

    override fun showRewarded(placement: String, onResult: (AdResult) -> Unit) {
        if (simulateNetworkError) {
            onResult(AdResult.FAILED_NETWORK)
        } else {
            onResult(AdResult.COMPLETED)
        }
    }

    override fun showInterstitial(placement: String, onClosed: () -> Unit) {
        if (!interstitialDisabled && !simulateNetworkError) {
            Gdx.app?.log("AdsService", "Interstitial displayed at placement=$placement")
        }
        onClosed()
    }

    override fun setInterstitialDisabled(disabled: Boolean) {
        interstitialDisabled = disabled
    }
}

object StoreCatalog {
    val products: List<IapProduct> = listOf(
        IapProduct(
            skuId = "starter_pack",
            titleKey = "shop.iap.starter_pack",
            priceUsd = "$1.99",
            coinsReward = 500,
            unlocksCharacterId = "char_samurai_cat",
            removesInterstitialAds = true,
            oneTimeOnly = true
        ),
        IapProduct(
            skuId = "remove_ads",
            titleKey = "shop.iap.remove_ads",
            priceUsd = "$3.99",
            removesInterstitialAds = true,
            oneTimeOnly = true
        ),
        IapProduct(
            skuId = "season_pass",
            titleKey = "shop.iap.season_pass",
            priceUsd = "$4.99",
            unlocksSeasonPass = true,
            oneTimeOnly = true
        ),
        IapProduct(
            skuId = "gems_small",
            titleKey = "shop.iap.gems_small",
            priceUsd = "$0.99",
            gemsReward = 60
        ),
        IapProduct(
            skuId = "gems_medium",
            titleKey = "shop.iap.gems_medium",
            priceUsd = "$4.99",
            gemsReward = 350
        ),
        IapProduct(
            skuId = "gems_large",
            titleKey = "shop.iap.gems_large",
            priceUsd = "$14.99",
            gemsReward = 1200
        ),
        IapProduct(
            skuId = "gems_mega",
            titleKey = "shop.iap.gems_mega",
            priceUsd = "$49.99",
            gemsReward = 4800
        )
    )
}

class SimulatedIapService : IapService {
    private val purchasedOneTime = linkedSetOf<String>()

    override fun getCatalog(): List<IapProduct> = StoreCatalog.products

    override fun purchase(skuId: String, onResult: (Boolean, String) -> Unit) {
        val product = StoreCatalog.products.firstOrNull { it.skuId == skuId }
        if (product == null) {
            onResult(false, "Unknown SKU: $skuId")
            return
        }
        if (product.oneTimeOnly && skuId in purchasedOneTime) {
            onResult(false, "Already owned")
            return
        }
        if (product.oneTimeOnly) purchasedOneTime.add(skuId)
        onResult(true, "Purchased $skuId")
    }

    override fun restorePurchases(onRestored: (List<String>) -> Unit) {
        onRestored(purchasedOneTime.toList())
    }
}

class ConsoleAnalyticsService : AnalyticsService {
    val recordedEvents = mutableListOf<Pair<String, Map<String, Any>>>()

    override fun logEvent(name: String, params: Map<String, Any>) {
        recordedEvents.add(name to params)
        Gdx.app?.debug("Analytics", "event=$name params=$params")
    }
}

/**
 * Local leaderboard + anti-cheat sanity validator implementing TDD Section 8.5:
 * rejects impossible score rates exceeding 1 / t_hop (~8.33 rows/s) sustained.
 */
class LocalLeaderboardService(
    private val maxScorePerSecond: Float = 9.0f
) : LeaderboardService {
    private val modeBoards = linkedMapOf<String, MutableList<LeaderboardEntry>>()

    init {
        seedDefaultEntries("classic")
        seedDefaultEntries("daily")
        seedDefaultEntries("time_attack")
    }

    private fun seedDefaultEntries(mode: String) {
        val base = listOf(
            LeaderboardEntry(1, "SakuraDash", 320, "char_samurai_cat"),
            LeaderboardEntry(2, "AstroHop", 245, "char_astronaut"),
            LeaderboardEntry(3, "NeonBot99", 190, "char_cyber_bot"),
            LeaderboardEntry(4, "RiverFrog", 142, "char_frog"),
            LeaderboardEntry(5, "DuckMaster", 96, "char_duck"),
            LeaderboardEntry(6, "PixelChick", 58, "char_chicken")
        ).toMutableList()
        modeBoards[mode] = base
    }

    override fun submitScore(submission: LeaderboardSubmission): Boolean {
        if (!validateSubmission(submission)) return false
        val list = modeBoards.getOrPut(submission.mode) { mutableListOf() }
        val existingIdx = list.indexOfFirst { it.isCurrentUser }
        if (existingIdx >= 0) {
            if (submission.score <= list[existingIdx].score) return true
            list.removeAt(existingIdx)
        }
        list.add(
            LeaderboardEntry(
                rank = 0,
                playerName = "YOU",
                score = submission.score,
                characterId = "player",
                isCurrentUser = true
            )
        )
        list.sortByDescending { it.score }
        for (i in list.indices) {
            list[i] = list[i].copy(rank = i + 1)
        }
        return true
    }

    fun validateSubmission(submission: LeaderboardSubmission): Boolean {
        if (submission.score < 0 || submission.durationSeconds < 0f || submission.jumpsCount < 0) return false
        if (submission.score == 0) return true
        // Allow brief Rocket/Wings burst (+25 rows) plus max continuous hop rate
        val maxPlausible = ceil(submission.durationSeconds * maxScorePerSecond).toInt() + 30
        if (submission.score > maxPlausible) return false
        if (submission.replayHash.isBlank()) return false
        return true
    }

    override fun getTopEntries(mode: String, limit: Int): List<LeaderboardEntry> {
        return modeBoards[mode]?.take(limit) ?: emptyList()
    }
}

class LocalCloudSaveService : CloudSaveService {
    override fun sync(localJson: String, onMerged: (String) -> Unit) {
        onMerged(localJson)
    }
}

class LoggingShareService : ShareService {
    override fun shareSnapshot(imagePath: String, caption: String): Boolean {
        Gdx.app?.log("ShareService", "Snapshot saved at $imagePath | $caption")
        return true
    }
}

object DefaultPlatformBridge {
    fun createDesktop(): PlatformBridge = PlatformBridge(
        haptics = NoOpHapticService(),
        safeArea = ZeroSafeAreaProvider(),
        storage = GdxLocalStorageService(),
        ads = SimulatedAdsService(),
        iap = SimulatedIapService(),
        analytics = ConsoleAnalyticsService(),
        leaderboard = LocalLeaderboardService(),
        cloudSave = LocalCloudSaveService(),
        share = LoggingShareService(),
        isMobile = false
    )

    fun createHeadlessForTests(): PlatformBridge = PlatformBridge(
        haptics = NoOpHapticService(),
        safeArea = ZeroSafeAreaProvider(),
        storage = InMemoryStorageService(),
        ads = SimulatedAdsService(),
        iap = SimulatedIapService(),
        analytics = ConsoleAnalyticsService(),
        leaderboard = LocalLeaderboardService(),
        cloudSave = LocalCloudSaveService(),
        share = LoggingShareService(),
        isMobile = false
    )
}
