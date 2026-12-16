package io.github.vutridung1123.meta.economy

import io.github.vutridung1123.meta.save.SaveData
import io.github.vutridung1123.sim.engine.SeededRng

data class GachaSpinResult(
    val success: Boolean,
    val character: CharacterDef? = null,
    val isDuplicate: Boolean = false,
    val refundedTokens: Int = 0,
    val pityTriggered: Boolean = false,
    val errorKey: String? = null
)

/**
 * Dual-Currency Economy, Prize Machine Gacha with 10/30 Pity & Duplicate Token Refund,
 * Power-up Upgrades (Lv.1 -> Lv.5), Direct Token/Gem Unlock, and 4-Hour Free Gift (GDD 6.1–6.2).
 */
class GachaAndShopService(
    private val rng: SeededRng = SeededRng(System.nanoTime())
) {
    companion object {
        const val STANDARD_SPIN_COINS = 100
        const val PREMIUM_SPIN_GEMS = 20
        const val FREE_GIFT_COOLDOWN_MS = 4L * 60L * 60L * 1000L // 4 hours
        val POWERUP_UPGRADE_COSTS = intArrayOf(200, 500, 1000, 2000) // Lv1->2, 2->3, 3->4, 4->5
    }

    fun spinStandard(save: SaveData): GachaSpinResult {
        if (save.currencies.coins < STANDARD_SPIN_COINS) {
            return GachaSpinResult(false, errorKey = "error.not_enough_coins")
        }
        save.currencies.coins -= STANDARD_SPIN_COINS
        return performSpin(save, premium = false)
    }

    fun spinPremium(save: SaveData): GachaSpinResult {
        if (save.currencies.gems < PREMIUM_SPIN_GEMS) {
            return GachaSpinResult(false, errorKey = "error.not_enough_gems")
        }
        save.currencies.gems -= PREMIUM_SPIN_GEMS
        return performSpin(save, premium = true)
    }

    private fun performSpin(save: SaveData, premium: Boolean): GachaSpinResult {
        save.gacha.totalSpins++
        save.gacha.pityRareCounter++
        save.gacha.pityEpicCounter++

        var pityTriggered = false
        var rolledRarity = rollRarity(premium)

        // Pity 30: Guaranteed Epic+
        if (save.gacha.pityEpicCounter >= 30) {
            if (rolledRarity == CharacterRarity.COMMON || rolledRarity == CharacterRarity.RARE) {
                rolledRarity = if (rng.nextBoolean(0.20f)) CharacterRarity.LEGENDARY else CharacterRarity.EPIC
                pityTriggered = true
            }
        }
        // Pity 10: Guaranteed Rare+ or unowned
        else if (save.gacha.pityRareCounter >= 10 && rolledRarity == CharacterRarity.COMMON) {
            rolledRarity = CharacterRarity.RARE
            pityTriggered = true
        }

        val candidates = CharacterCatalog.byRarity(rolledRarity, gachaOnly = true)
        val unowned = candidates.filter { it.id !in save.inventory.unlockedCharacters }

        val picked: CharacterDef = when {
            pityTriggered && unowned.isNotEmpty() -> unowned[rng.nextInt(unowned.size)]
            unowned.isNotEmpty() && rng.nextBoolean(0.65f) -> unowned[rng.nextInt(unowned.size)]
            else -> candidates[rng.nextInt(candidates.size)]
        }

        // Reset pity counters appropriately
        if (picked.rarity == CharacterRarity.EPIC || picked.rarity == CharacterRarity.LEGENDARY) {
            save.gacha.pityEpicCounter = 0
            save.gacha.pityRareCounter = 0
        } else if (picked.rarity == CharacterRarity.RARE) {
            save.gacha.pityRareCounter = 0
        }

        val duplicate = picked.id in save.inventory.unlockedCharacters
        val refund = if (duplicate) picked.rarity.duplicateTokens else 0
        if (duplicate) {
            save.currencies.tokens += refund
        } else {
            save.inventory.unlockedCharacters.add(picked.id)
        }

        return GachaSpinResult(
            success = true,
            character = picked,
            isDuplicate = duplicate,
            refundedTokens = refund,
            pityTriggered = pityTriggered
        )
    }

    private fun rollRarity(premium: Boolean): CharacterRarity {
        val r = rng.nextFloat()
        return if (!premium) {
            when {
                r < 0.60f -> CharacterRarity.COMMON
                r < 0.85f -> CharacterRarity.RARE
                r < 0.97f -> CharacterRarity.EPIC
                else -> CharacterRarity.LEGENDARY
            }
        } else {
            when {
                r < 0.45f -> CharacterRarity.RARE
                r < 0.85f -> CharacterRarity.EPIC
                else -> CharacterRarity.LEGENDARY
            }
        }
    }

    fun buyCharacterWithTokens(save: SaveData, characterId: String): Boolean {
        val def = CharacterCatalog.byId(characterId)
        if (def.isSecretOnly || def.id in save.inventory.unlockedCharacters) return false
        if (save.currencies.tokens < def.rarity.directTokenCost) return false
        save.currencies.tokens -= def.rarity.directTokenCost
        save.inventory.unlockedCharacters.add(def.id)
        return true
    }

    fun buyCharacterWithGems(save: SaveData, characterId: String): Boolean {
        val def = CharacterCatalog.byId(characterId)
        if (def.isSecretOnly || def.id in save.inventory.unlockedCharacters) return false
        if (save.currencies.gems < def.rarity.directGemCost) return false
        save.currencies.gems -= def.rarity.directGemCost
        save.inventory.unlockedCharacters.add(def.id)
        return true
    }

    fun upgradeCostForLevel(currentLevel: Int): Int? {
        if (currentLevel < 1 || currentLevel >= 5) return null
        return POWERUP_UPGRADE_COSTS[currentLevel - 1]
    }

    fun upgradePowerUp(save: SaveData, key: String): Boolean {
        val levels = save.inventory.powerUpLevels
        val cur = when (key) {
            "shield" -> levels.shield
            "magnet" -> levels.magnet
            "slowmo" -> levels.slowmo
            "wings" -> levels.wings
            "score2x" -> levels.score2x
            else -> return false
        }
        val cost = upgradeCostForLevel(cur) ?: return false
        if (save.currencies.coins < cost) return false
        save.currencies.coins -= cost
        when (key) {
            "shield" -> levels.shield++
            "magnet" -> levels.magnet++
            "slowmo" -> levels.slowmo++
            "wings" -> levels.wings++
            "score2x" -> levels.score2x++
        }
        return true
    }

    fun freeGiftRemainingMs(save: SaveData, nowMs: Long = System.currentTimeMillis()): Long {
        if (save.retention.lastFreeGiftEpochMs == 0L) return 0L
        return (save.retention.lastFreeGiftEpochMs + FREE_GIFT_COOLDOWN_MS - nowMs).coerceAtLeast(0L)
    }

    fun claimFreeGift(save: SaveData, nowMs: Long = System.currentTimeMillis(), bypassCooldownViaAd: Boolean = false): Int {
        if (!bypassCooldownViaAd && freeGiftRemainingMs(save, nowMs) > 0L) return 0
        val reward = rng.nextInt(50, 90)
        save.currencies.coins += reward
        save.retention.lastFreeGiftEpochMs = nowMs
        return reward
    }

    fun checkSecretUnlocks(save: SaveData, runScore: Int, turtlesStoodOn: Int): List<CharacterDef> {
        val unlocked = ArrayList<CharacterDef>()
        if (turtlesStoodOn >= 10 && "char_turtle_sage" !in save.inventory.unlockedCharacters) {
            save.inventory.unlockedCharacters.add("char_turtle_sage")
            unlocked.add(CharacterCatalog.byId("char_turtle_sage"))
        }
        if (runScore >= 300 && "char_phoenix" !in save.inventory.unlockedCharacters) {
            save.inventory.unlockedCharacters.add("char_phoenix")
            unlocked.add(CharacterCatalog.byId("char_phoenix"))
        }
        return unlocked
    }
}
