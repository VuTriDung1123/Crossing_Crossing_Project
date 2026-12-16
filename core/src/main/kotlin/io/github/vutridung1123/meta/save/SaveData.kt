package io.github.vutridung1123.meta.save

import io.github.vutridung1123.sim.model.PowerUpLevels
import java.util.UUID

enum class QuestType {
    REACH_SCORE,
    COLLECT_COINS,
    TOTAL_JUMPS,
    PLAY_RUNS,
    STAND_ON_TURTLES,
    TRIGGER_FEVER
}

class QuestRecord {
    var id: String = ""
    var type: QuestType = QuestType.REACH_SCORE
    var target: Int = 50
    var progress: Int = 0
    var rewardCoins: Int = 50
    var rewardExp: Int = 40
    var claimed: Boolean = false
    var isWeekly: Boolean = false

    val isCompleted: Boolean get() = progress >= target
}

class CurrenciesData {
    var coins: Int = 150
    var gems: Int = 25
    var tokens: Int = 0
}

class PlayerStatsData {
    var highScore: Int = 0
    var dailyBestScore: Int = 0
    var timeAttackBest: Int = 0
    var totalRuns: Int = 0
    var totalJumps: Int = 0
    var deathsByWater: Int = 0
    var deathsByCar: Int = 0
    var deathsByTrain: Int = 0
    var totalPlaySeconds: Float = 0f
    var ftueCompleted: Boolean = false
    var firstPurchaseDone: Boolean = false
}

class PowerUpLevelsData {
    var shield: Int = 1
    var magnet: Int = 1
    var slowmo: Int = 1
    var wings: Int = 1
    var score2x: Int = 1

    fun toSimLevels(): PowerUpLevels = PowerUpLevels(shield, magnet, slowmo, wings, score2x)
}

class InventoryData {
    var selectedCharacterId: String = "char_chicken"
    var unlockedCharacters: ArrayList<String> = arrayListOf("char_chicken")
    var powerUpLevels: PowerUpLevelsData = PowerUpLevelsData()
    var removeAdsOwned: Boolean = false
    var starterPackOwned: Boolean = false
    var seasonPassPremium: Boolean = false
}

class GachaData {
    var pityRareCounter: Int = 0
    var pityEpicCounter: Int = 0
    var totalSpins: Int = 0
}

class RetentionData {
    var lastFreeGiftEpochMs: Long = 0L
    var dailyLoginDay: Int = 0
    var lastLoginDateKey: String = ""
    var dailyQuestDateKey: String = ""
    var dailyRerollUsed: Boolean = false
    var weeklyQuestKey: String = ""
    var dailyQuests: ArrayList<QuestRecord> = arrayListOf()
    var weeklyQuests: ArrayList<QuestRecord> = arrayListOf()
    var seasonExp: Int = 0
    var claimedFreeTiers: ArrayList<Int> = arrayListOf()
    var claimedPremiumTiers: ArrayList<Int> = arrayListOf()
    var leagueTierIndex: Int = 0 // 0=Bronze, 1=Silver, 2=Gold, 3=Diamond, 4=Master
    var leagueWeeklyBest: Int = 0
    var lastDailyChallengeDate: String = ""
}

class SettingsData {
    var bgmVolume: Float = 0.8f
    var sfxVolume: Float = 1.0f
    var haptics: Boolean = true
    var reducedMotion: Boolean = false
    var weatherEnabled: Boolean = true
    var colorblindMode: Boolean = false
    var language: String = "vi" // vi, en, jp
}

/**
 * Schema v2 matching TDD Section 8.3 (`save_data.json`).
 */
class SaveData {
    var schemaVersion: Int = 2
    var playerId: String = UUID.randomUUID().toString()
    var currencies: CurrenciesData = CurrenciesData()
    var stats: PlayerStatsData = PlayerStatsData()
    var inventory: InventoryData = InventoryData()
    var gacha: GachaData = GachaData()
    var retention: RetentionData = RetentionData()
    var settings: SettingsData = SettingsData()
    var checksum: String = ""
}
