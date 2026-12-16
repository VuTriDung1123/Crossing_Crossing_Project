package io.github.vutridung1123.meta

import io.github.vutridung1123.meta.economy.CharacterCatalog
import io.github.vutridung1123.meta.economy.CharacterRarity
import io.github.vutridung1123.meta.economy.GachaAndShopService
import io.github.vutridung1123.meta.monetization.AdPacingPolicy
import io.github.vutridung1123.meta.progression.RetentionEngine
import io.github.vutridung1123.meta.save.SaveData
import io.github.vutridung1123.meta.save.SaveManager
import io.github.vutridung1123.platform.InMemoryStorageService
import io.github.vutridung1123.sim.engine.SeededRng
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test

class Phase4MetaAndSecurityTest {

    @Test
    fun `save manager encrypts with AES-256 and detects HMAC tampering`() {
        val storage = InMemoryStorageService()
        val mgr = SaveManager(storage)

        val save = SaveData()
        save.currencies.coins = 1250
        save.currencies.gems = 45
        save.stats.highScore = 342
        save.inventory.unlockedCharacters.add("char_samurai_cat")
        save.inventory.selectedCharacterId = "char_samurai_cat"

        mgr.save(save)
        val rawStored = storage.readString("save_data_v2.enc")
        assertNotNull(rawStored)
        assertFalse(rawStored!!.contains("1250"), "Plaintext coins must not appear in encrypted save!")

        val loaded = mgr.load()
        assertFalse(mgr.lastLoadTampered)
        assertEquals(1250, loaded.currencies.coins)
        assertEquals(45, loaded.currencies.gems)
        assertEquals(342, loaded.stats.highScore)
        assertEquals("char_samurai_cat", loaded.inventory.selectedCharacterId)

        // Tamper 1 character in stored ciphertext -> HMAC check MUST reject!
        val tampered = rawStored.dropLast(2) + if (rawStored.endsWith("AA")) "BB" else "AA"
        storage.writeString("save_data_v2.enc", tampered)
        val afterTamper = mgr.load()
        assertTrue(mgr.lastLoadTampered)
        assertEquals(0, afterTamper.stats.highScore)
    }

    @Test
    fun `cloud merge preserves max high score, unions characters and flags big currency delta`() {
        val mgr = SaveManager(InMemoryStorageService())
        val local = SaveData().apply {
            stats.highScore = 200
            currencies.coins = 100
            inventory.unlockedCharacters = arrayListOf("char_chicken", "char_duck")
        }
        val cloud = SaveData().apply {
            stats.highScore = 450
            currencies.coins = 1200
            inventory.unlockedCharacters = arrayListOf("char_chicken", "char_astronaut")
            inventory.removeAdsOwned = true
        }
        val res = mgr.mergeCloudSave(local, cloud)
        assertEquals(450, res.merged.stats.highScore)
        assertTrue("char_duck" in res.merged.inventory.unlockedCharacters)
        assertTrue("char_astronaut" in res.merged.inventory.unlockedCharacters)
        assertTrue(res.merged.inventory.removeAdsOwned)
        assertTrue(res.hasLargeCurrencyConflict)
    }

    @Test
    fun `gacha pity system guarantees Rare+ within 10 and Epic+ within 30 and refunds duplicate tokens`() {
        val gacha = GachaAndShopService(SeededRng(2026L))
        val save = SaveData()
        save.currencies.coins = 200_000

        var maxGapWithoutRarePlus = 0
        var maxGapWithoutEpicPlus = 0
        var gapRare = 0
        var gapEpic = 0
        var duplicatesRefunded = 0

        repeat(500) {
            val res = gacha.spinStandard(save)
            assertTrue(res.success)
            assertNotNull(res.character)
            val rarity = res.character!!.rarity
            if (rarity == CharacterRarity.COMMON) {
                gapRare++
                gapEpic++
            } else if (rarity == CharacterRarity.RARE) {
                gapRare = 0
                gapEpic++
            } else {
                gapRare = 0
                gapEpic = 0
            }
            if (gapRare > maxGapWithoutRarePlus) maxGapWithoutRarePlus = gapRare
            if (gapEpic > maxGapWithoutEpicPlus) maxGapWithoutEpicPlus = gapEpic
            if (res.isDuplicate) {
                assertTrue(res.refundedTokens > 0)
                duplicatesRefunded++
            }
        }

        assertTrue(maxGapWithoutRarePlus < 10, "Pity 10 violated: maxGapRare=$maxGapWithoutRarePlus")
        assertTrue(maxGapWithoutEpicPlus < 30, "Pity 30 violated: maxGapEpic=$maxGapWithoutEpicPlus")
        assertTrue(duplicatesRefunded > 0)
        assertTrue(save.currencies.tokens > 0)
        // Verify catalog has 27 characters total
        assertEquals(27, CharacterCatalog.ALL.size)
    }

    @Test
    fun `secret character unlocks on 10 turtles in one run and powerup upgrades cost 200-2000`() {
        val shop = GachaAndShopService(SeededRng(1L))
        val save = SaveData()
        save.currencies.coins = 5000

        assertTrue(shop.upgradePowerUp(save, "shield"))
        assertEquals(2, save.inventory.powerUpLevels.shield)
        assertEquals(4800, save.currencies.coins)

        assertTrue(shop.upgradePowerUp(save, "shield")) // 500
        assertTrue(shop.upgradePowerUp(save, "shield")) // 1000
        assertTrue(shop.upgradePowerUp(save, "shield")) // 2000
        assertEquals(5, save.inventory.powerUpLevels.shield)
        assertFalse(shop.upgradePowerUp(save, "shield")) // maxed!

        val secrets = shop.checkSecretUnlocks(save, runScore = 120, turtlesStoodOn = 10)
        assertTrue(secrets.any { it.id == "char_turtle_sage" })
        assertTrue("char_turtle_sage" in save.inventory.unlockedCharacters)
    }

    @Test
    fun `retention engine quests, daily login day 7 rare char, season pass and 30-player league`() {
        val retention = RetentionEngine(SeededRng(99L))
        val save = SaveData()
        retention.refreshQuestsIfNeeded(save, nowMs = 1_700_000_000_000L)
        assertEquals(3, save.retention.dailyQuests.size)
        assertEquals(5, save.retention.weeklyQuests.size)

        // Claim 7 consecutive daily logins -> Day 7 grants a Rare character!
        var dayMs = 1_700_000_000_000L
        var day7RewardChar: String? = null
        repeat(7) {
            val res = retention.claimDailyLogin(save, nowMs = dayMs)
            assertNotNull(res)
            if (res!!.dayNumber == 7) day7RewardChar = res.unlockedCharacterId
            dayMs += 86_400_000L
        }
        assertNotNull(day7RewardChar)
        assertEquals(CharacterRarity.RARE, CharacterCatalog.byId(day7RewardChar!!).rarity)

        // Record run progress and verify Season Pass & 30-player league bracket
        retention.recordRunProgress(save, score = 150, coinsCollected = 30, jumps = 200, turtlesStoodOn = 4, feverTriggeredCount = 1)
        assertTrue(retention.seasonTier(save) >= 1)
        assertTrue(retention.claimSeasonReward(save, tier = 1, premiumTrack = false))
        assertFalse(retention.claimSeasonReward(save, tier = 1, premiumTrack = true)) // requires Premium!

        val league = retention.buildWeeklyLeagueBracket(save)
        assertEquals(30, league.size)
        assertTrue(league.any { it.isPlayer && it.score == 150 })
    }

    @Test
    fun `ad pacing enforces grace period, 180s interval, 3 runs and skips after rewarded ad`() {
        val policy = AdPacingPolicy()
        val save = SaveData()

        // Grace period: first 3 runs -> NEVER show interstitial
        save.stats.totalRuns = 2
        save.stats.totalPlaySeconds = 400f
        assertFalse(policy.shouldShowInterstitialOnGameOver(save, 400f))

        // Past grace period & 3 runs -> allowed!
        save.stats.totalRuns = 5
        assertFalse(policy.shouldShowInterstitialOnGameOver(save, 400f)) // run 2 since last
        assertTrue(policy.shouldShowInterstitialOnGameOver(save, 400f))  // run 3 since last!

        // Immediately after (< 180s) -> blocked even after 3 runs!
        assertFalse(policy.shouldShowInterstitialOnGameOver(save, 450f))
        assertFalse(policy.shouldShowInterstitialOnGameOver(save, 460f))
        assertFalse(policy.shouldShowInterstitialOnGameOver(save, 470f))

        // After 180s passed, if Rewarded Ad watched this run -> skipped!
        policy.onRunStarted()
        policy.onRewardedCompleted()
        assertFalse(policy.shouldShowInterstitialOnGameOver(save, 700f))

        // Next run without Rewarded Ad -> shown!
        policy.onRunStarted()
        assertTrue(policy.shouldShowInterstitialOnGameOver(save, 710f))

        // Remove Ads IAP disables interstitials permanently
        save.inventory.removeAdsOwned = true
        assertFalse(policy.shouldShowInterstitialOnGameOver(save, 1200f))

        // x2 Coins threshold >= 15
        assertFalse(policy.shouldOfferDoubleCoins(14))
        assertTrue(policy.shouldOfferDoubleCoins(15))
    }
}
