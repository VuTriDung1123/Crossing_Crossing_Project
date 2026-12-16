package io.github.vutridung1123.meta.progression

import io.github.vutridung1123.meta.economy.CharacterCatalog
import io.github.vutridung1123.meta.economy.CharacterRarity
import io.github.vutridung1123.meta.modes.DailyChallengeProvider
import io.github.vutridung1123.meta.save.QuestRecord
import io.github.vutridung1123.meta.save.QuestType
import io.github.vutridung1123.meta.save.SaveData
import io.github.vutridung1123.sim.engine.SeededRng
import java.util.Calendar
import java.util.TimeZone

data class DailyLoginRewardResult(
    val dayNumber: Int,
    val coins: Int,
    val gems: Int,
    val unlockedCharacterId: String? = null
)

data class LeagueMember(
    val rank: Int,
    val name: String,
    val score: Int,
    val isPlayer: Boolean
)

/**
 * Full Retention Engine (GDD 6.3):
 * - Daily Login 7-day (Rare char) & 28-day (Epic char)
 * - Quest Engine (3 Daily quests reset 00:00 UTC + 5 Weekly quests + Reroll)
 * - Season Pass (30 Tiers Free & Premium)
 * - Weekly Leagues (Bronze -> Silver -> Gold -> Diamond -> Master, 30-player brackets)
 */
class RetentionEngine(private val rng: SeededRng = SeededRng(System.nanoTime())) {

    companion object {
        const val EXP_PER_SEASON_TIER = 100
        const val MAX_SEASON_TIERS = 30
        val LEAGUE_TIERS = arrayOf("Bronze", "Silver", "Gold", "Diamond", "Master")
    }

    fun refreshQuestsIfNeeded(save: SaveData, nowMs: Long = System.currentTimeMillis()) {
        val today = DailyChallengeProvider.todayUtcDateKey(nowMs)
        if (save.retention.dailyQuestDateKey != today || save.retention.dailyQuests.isEmpty()) {
            save.retention.dailyQuestDateKey = today
            save.retention.dailyRerollUsed = false
            save.retention.dailyQuests.clear()
            save.retention.dailyQuests.addAll(generateDailyQuests(today))
        }

        val weekKey = weekKeyUtc(nowMs)
        if (save.retention.weeklyQuestKey != weekKey || save.retention.weeklyQuests.isEmpty()) {
            save.retention.weeklyQuestKey = weekKey
            save.retention.weeklyQuests.clear()
            save.retention.weeklyQuests.addAll(generateWeeklyQuests(weekKey))
        }
    }

    fun canClaimDailyLogin(save: SaveData, nowMs: Long = System.currentTimeMillis()): Boolean {
        val today = DailyChallengeProvider.todayUtcDateKey(nowMs)
        return save.retention.lastLoginDateKey != today
    }

    fun claimDailyLogin(save: SaveData, nowMs: Long = System.currentTimeMillis()): DailyLoginRewardResult? {
        val today = DailyChallengeProvider.todayUtcDateKey(nowMs)
        if (save.retention.lastLoginDateKey == today) return null

        save.retention.lastLoginDateKey = today
        val day = (save.retention.dailyLoginDay % 28) + 1
        save.retention.dailyLoginDay = day

        var coins = 40 + day * 10
        var gems = if (day % 7 == 0) 15 else 2
        var charId: String? = null

        if (day == 7) {
            charId = grantRandomUnownedByRarity(save, CharacterRarity.RARE)
        } else if (day == 28) {
            charId = grantRandomUnownedByRarity(save, CharacterRarity.EPIC)
            gems += 30
        }

        save.currencies.coins += coins
        save.currencies.gems += gems
        save.retention.seasonExp += 35

        return DailyLoginRewardResult(day, coins, gems, charId)
    }

    private fun grantRandomUnownedByRarity(save: SaveData, rarity: CharacterRarity): String? {
        val pool = CharacterCatalog.byRarity(rarity, gachaOnly = true)
        val unowned = pool.filter { it.id !in save.inventory.unlockedCharacters }
        val chosen = if (unowned.isNotEmpty()) unowned[rng.nextInt(unowned.size)] else pool.firstOrNull() ?: return null
        if (chosen.id !in save.inventory.unlockedCharacters) {
            save.inventory.unlockedCharacters.add(chosen.id)
        } else {
            save.currencies.tokens += rarity.duplicateTokens
        }
        return chosen.id
    }

    fun recordRunProgress(
        save: SaveData,
        score: Int,
        coinsCollected: Int,
        jumps: Int,
        turtlesStoodOn: Int,
        feverTriggeredCount: Int
    ) {
        save.retention.seasonExp += (score / 4).coerceAtLeast(10)
        if (score > save.retention.leagueWeeklyBest) {
            save.retention.leagueWeeklyBest = score
        }
        val allQuests = save.retention.dailyQuests + save.retention.weeklyQuests
        for (q in allQuests) {
            if (q.claimed) continue
            when (q.type) {
                QuestType.REACH_SCORE -> q.progress = maxOf(q.progress, score)
                QuestType.COLLECT_COINS -> q.progress += coinsCollected
                QuestType.TOTAL_JUMPS -> q.progress += jumps
                QuestType.PLAY_RUNS -> q.progress += 1
                QuestType.STAND_ON_TURTLES -> q.progress += turtlesStoodOn
                QuestType.TRIGGER_FEVER -> q.progress += feverTriggeredCount
            }
            if (q.progress > q.target) q.progress = q.target
        }
    }

    fun claimQuest(save: SaveData, quest: QuestRecord): Boolean {
        if (!quest.isCompleted || quest.claimed) return false
        quest.claimed = true
        save.currencies.coins += quest.rewardCoins
        save.retention.seasonExp += quest.rewardExp
        if (quest.isWeekly) {
            save.currencies.gems += 5
        }
        return true
    }

    fun rerollDailyQuest(save: SaveData, index: Int, viaAd: Boolean = false): Boolean {
        if (index !in save.retention.dailyQuests.indices) return false
        if (!viaAd && save.retention.dailyRerollUsed) return false
        if (!viaAd) save.retention.dailyRerollUsed = true

        val existingTypes = save.retention.dailyQuests.map { it.type }.toSet()
        val alternatives = QuestType.entries.filter { it !in existingTypes }
        val newType = if (alternatives.isNotEmpty()) alternatives[rng.nextInt(alternatives.size)] else QuestType.TOTAL_JUMPS
        save.retention.dailyQuests[index] = createQuest(newType, isWeekly = false, idx = index)
        return true
    }

    fun seasonTier(save: SaveData): Int =
        (save.retention.seasonExp / EXP_PER_SEASON_TIER).coerceIn(0, MAX_SEASON_TIERS)

    fun claimSeasonReward(save: SaveData, tier: Int, premiumTrack: Boolean): Boolean {
        if (tier !in 1..MAX_SEASON_TIERS) return false
        if (seasonTier(save) < tier) return false
        if (premiumTrack && !save.inventory.seasonPassPremium) return false

        val claimedList = if (premiumTrack) save.retention.claimedPremiumTiers else save.retention.claimedFreeTiers
        if (tier in claimedList) return false
        claimedList.add(tier)

        if (!premiumTrack) {
            save.currencies.coins += 60 + tier * 5
            if (tier % 5 == 0) save.currencies.gems += 5
        } else {
            save.currencies.coins += 120 + tier * 10
            save.currencies.gems += 10
            if (tier == 30) {
                grantRandomUnownedByRarity(save, CharacterRarity.EPIC)
            }
        }
        return true
    }

    fun buildWeeklyLeagueBracket(save: SaveData): List<LeagueMember> {
        val tier = save.retention.leagueTierIndex.coerceIn(0, LEAGUE_TIERS.lastIndex)
        val baseScore = 40 + tier * 65
        val bracketRng = SeededRng(save.retention.weeklyQuestKey.hashCode().toLong() + tier * 997L)
        val names = listOf(
            "PixelFox", "SakuraHop", "TurboDuck", "VoxelKing", "LogRunner",
            "RiverNinja", "NeonFrog", "StarChick", "SwiftCat", "TrainDodger",
            "AstroBear", "IceSlider", "GoldKoi", "CloudOwl", "MechaShiba",
            "BreezeJay", "MintSlime", "LunaHare", "BlazeRex", "EchoPug",
            "SkyPanda", "JadeTurtle", "VoltBee", "CoralCrab", "FrostWolf",
            "SunnyPig", "KoiSamurai", "HyperGoat", "ZestKiwi"
        )
        val raw = ArrayList<Pair<String, Int>>(30)
        for (n in names) {
            raw.add(n to (baseScore + bracketRng.nextInt(0, 140 + tier * 40)))
        }
        raw.add("YOU" to save.retention.leagueWeeklyBest)
        raw.sortByDescending { it.second }
        return raw.mapIndexed { idx, pair ->
            LeagueMember(rank = idx + 1, name = pair.first, score = pair.second, isPlayer = pair.first == "YOU")
        }
    }

    private fun generateDailyQuests(dateKey: String): List<QuestRecord> {
        val qRng = SeededRng(dateKey.hashCode().toLong() xor 0x3311L)
        val types = QuestType.entries.toMutableList()
        val chosen = ArrayList<QuestRecord>(3)
        for (i in 0 until 3) {
            val pick = types.removeAt(qRng.nextInt(types.size))
            chosen.add(createQuest(pick, isWeekly = false, idx = i))
        }
        return chosen
    }

    private fun generateWeeklyQuests(weekKey: String): List<QuestRecord> {
        val qRng = SeededRng(weekKey.hashCode().toLong() xor 0x7722L)
        val types = QuestType.entries.toMutableList()
        val chosen = ArrayList<QuestRecord>(5)
        for (i in 0 until 5) {
            val pick = types.removeAt(qRng.nextInt(types.size))
            chosen.add(createQuest(pick, isWeekly = true, idx = i))
        }
        return chosen
    }

    private fun createQuest(type: QuestType, isWeekly: Boolean, idx: Int): QuestRecord {
        val q = QuestRecord()
        q.id = "${if (isWeekly) "W" else "D"}_${type.name}_$idx"
        q.type = type
        q.isWeekly = isWeekly
        q.target = when (type) {
            QuestType.REACH_SCORE -> if (isWeekly) 180 else 45
            QuestType.COLLECT_COINS -> if (isWeekly) 120 else 25
            QuestType.TOTAL_JUMPS -> if (isWeekly) 500 else 90
            QuestType.PLAY_RUNS -> if (isWeekly) 15 else 3
            QuestType.STAND_ON_TURTLES -> if (isWeekly) 15 else 3
            QuestType.TRIGGER_FEVER -> if (isWeekly) 5 else 1
        }
        q.rewardCoins = if (isWeekly) 180 else 60
        q.rewardExp = if (isWeekly) 120 else 45
        return q
    }

    private fun weekKeyUtc(nowMs: Long): String {
        val cal = Calendar.getInstance(TimeZone.getTimeZone("UTC"))
        cal.timeInMillis = nowMs
        return "${cal.get(Calendar.YEAR)}-W${cal.get(Calendar.WEEK_OF_YEAR)}"
    }
}
