package io.github.vutridung1123.meta.save

import com.badlogic.gdx.utils.Base64Coder
import com.badlogic.gdx.utils.Json
import com.badlogic.gdx.utils.JsonWriter
import io.github.vutridung1123.platform.StorageService
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.Mac
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec
import kotlin.math.abs
import kotlin.math.max

data class CloudMergeResult(
    val merged: SaveData,
    val hasLargeCurrencyConflict: Boolean
)

/**
 * Encrypted (AES-256-CBC) + Signed (HMAC-SHA256) Save Manager implementing TDD 8.3 & 8.5.
 */
class SaveManager(
    private val storage: StorageService,
    private val saveKey: String = "save_data_v2.enc"
) {
    private val json = Json(JsonWriter.OutputType.json).apply {
        setIgnoreUnknownFields(true)
    }

    private val aesKeyBytes: ByteArray = sha256("CrossyJourney::AES256::Salt#94A7F2")
    private val hmacKeyBytes: ByteArray = sha256("CrossyJourney::HMAC256::Integrity#7C1E0B")
    private val secureRng = SecureRandom()

    var lastLoadTampered: Boolean = false
        private set

    fun load(): SaveData {
        lastLoadTampered = false
        val raw = storage.readString(saveKey) ?: return SaveData()
        val decryptedJson = decryptAndVerify(raw)
        if (decryptedJson == null) {
            lastLoadTampered = true
            return SaveData()
        }
        return try {
            val loaded = json.fromJson(SaveData::class.java, decryptedJson) ?: SaveData()
            migrateIfNeeded(loaded)
        } catch (_: Exception) {
            lastLoadTampered = true
            SaveData()
        }
    }

    fun save(data: SaveData) {
        data.schemaVersion = 2
        data.checksum = ""
        val plain = json.toJson(data)
        data.checksum = computeHmacHex(plain.toByteArray(Charsets.UTF_8))
        val signedPlain = json.toJson(data)
        val envelope = encryptAndSign(signedPlain)
        storage.writeString(saveKey, envelope)
    }

    fun exportPlainJson(data: SaveData): String = json.toJson(data)

    fun importPlainJson(plain: String): SaveData? = try {
        json.fromJson(SaveData::class.java, plain)?.let { migrateIfNeeded(it) }
    } catch (_: Exception) {
        null
    }

    /**
     * TDD 8.5 Cloud Save Conflict Merge:
     * Keeps max(highScore), unions unlockedCharacters, takes max power-up levels,
     * preserves IAP entitlements, and flags large currency discrepancies for user resolution.
     */
    fun mergeCloudSave(local: SaveData, cloud: SaveData): CloudMergeResult {
        val out = SaveData()
        out.schemaVersion = 2
        out.playerId = local.playerId

        out.stats.highScore = max(local.stats.highScore, cloud.stats.highScore)
        out.stats.dailyBestScore = max(local.stats.dailyBestScore, cloud.stats.dailyBestScore)
        out.stats.timeAttackBest = max(local.stats.timeAttackBest, cloud.stats.timeAttackBest)
        out.stats.totalRuns = max(local.stats.totalRuns, cloud.stats.totalRuns)
        out.stats.totalJumps = max(local.stats.totalJumps, cloud.stats.totalJumps)
        out.stats.deathsByCar = max(local.stats.deathsByCar, cloud.stats.deathsByCar)
        out.stats.deathsByWater = max(local.stats.deathsByWater, cloud.stats.deathsByWater)
        out.stats.deathsByTrain = max(local.stats.deathsByTrain, cloud.stats.deathsByTrain)
        out.stats.ftueCompleted = local.stats.ftueCompleted || cloud.stats.ftueCompleted
        out.stats.firstPurchaseDone = local.stats.firstPurchaseDone || cloud.stats.firstPurchaseDone

        val mergedChars = LinkedHashSet<String>()
        mergedChars.addAll(local.inventory.unlockedCharacters)
        mergedChars.addAll(cloud.inventory.unlockedCharacters)
        if (mergedChars.isEmpty()) mergedChars.add("char_chicken")
        out.inventory.unlockedCharacters = ArrayList(mergedChars)
        out.inventory.selectedCharacterId = if (local.inventory.selectedCharacterId in mergedChars) {
            local.inventory.selectedCharacterId
        } else "char_chicken"

        out.inventory.powerUpLevels.shield = max(local.inventory.powerUpLevels.shield, cloud.inventory.powerUpLevels.shield)
        out.inventory.powerUpLevels.magnet = max(local.inventory.powerUpLevels.magnet, cloud.inventory.powerUpLevels.magnet)
        out.inventory.powerUpLevels.slowmo = max(local.inventory.powerUpLevels.slowmo, cloud.inventory.powerUpLevels.slowmo)
        out.inventory.powerUpLevels.wings = max(local.inventory.powerUpLevels.wings, cloud.inventory.powerUpLevels.wings)
        out.inventory.powerUpLevels.score2x = max(local.inventory.powerUpLevels.score2x, cloud.inventory.powerUpLevels.score2x)
        out.inventory.removeAdsOwned = local.inventory.removeAdsOwned || cloud.inventory.removeAdsOwned
        out.inventory.starterPackOwned = local.inventory.starterPackOwned || cloud.inventory.starterPackOwned
        out.inventory.seasonPassPremium = local.inventory.seasonPassPremium || cloud.inventory.seasonPassPremium

        val coinDiff = abs(local.currencies.coins - cloud.currencies.coins)
        val gemDiff = abs(local.currencies.gems - cloud.currencies.gems)
        val largeConflict = coinDiff >= 500 || gemDiff >= 50

        out.currencies.coins = max(local.currencies.coins, cloud.currencies.coins)
        out.currencies.gems = max(local.currencies.gems, cloud.currencies.gems)
        out.currencies.tokens = max(local.currencies.tokens, cloud.currencies.tokens)
        out.gacha = if (local.gacha.totalSpins >= cloud.gacha.totalSpins) local.gacha else cloud.gacha
        out.retention = if (local.retention.seasonExp >= cloud.retention.seasonExp) local.retention else cloud.retention
        out.settings = local.settings

        return CloudMergeResult(out, largeConflict)
    }

    private fun migrateIfNeeded(data: SaveData): SaveData {
        if (data.inventory.unlockedCharacters.isEmpty()) {
            data.inventory.unlockedCharacters.add("char_chicken")
        }
        if (data.inventory.selectedCharacterId !in data.inventory.unlockedCharacters) {
            data.inventory.selectedCharacterId = "char_chicken"
        }
        data.schemaVersion = 2
        return data
    }

    private fun encryptAndSign(plainText: String): String {
        val iv = ByteArray(16)
        secureRng.nextBytes(iv)
        val cipher = Cipher.getInstance("AES/CBC/PKCS5Padding")
        cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(aesKeyBytes, "AES"), IvParameterSpec(iv))
        val cipherBytes = cipher.doFinal(plainText.toByteArray(Charsets.UTF_8))

        val payload = ByteArray(iv.size + cipherBytes.size)
        System.arraycopy(iv, 0, payload, 0, iv.size)
        System.arraycopy(cipherBytes, 0, payload, iv.size, cipherBytes.size)

        val macHex = computeHmacHex(payload)
        val b64 = String(Base64Coder.encode(payload))
        return "CJ2|$macHex|$b64"
    }

    private fun decryptAndVerify(envelope: String): String? {
        val parts = envelope.split('|')
        if (parts.size != 3 || parts[0] != "CJ2") return null
        val expectedMac = parts[1]
        val payload = try {
            Base64Coder.decode(parts[2])
        } catch (_: Exception) {
            return null
        }
        if (payload.size <= 16) return null
        val actualMac = computeHmacHex(payload)
        if (!MessageDigest.isEqual(expectedMac.toByteArray(), actualMac.toByteArray())) {
            return null
        }
        return try {
            val iv = payload.copyOfRange(0, 16)
            val cipherBytes = payload.copyOfRange(16, payload.size)
            val cipher = Cipher.getInstance("AES/CBC/PKCS5Padding")
            cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(aesKeyBytes, "AES"), IvParameterSpec(iv))
            String(cipher.doFinal(cipherBytes), Charsets.UTF_8)
        } catch (_: Exception) {
            null
        }
    }

    private fun computeHmacHex(data: ByteArray): String {
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(hmacKeyBytes, "HmacSHA256"))
        val digest = mac.doFinal(data)
        val sb = StringBuilder(digest.size * 2)
        for (b in digest) sb.append(String.format("%02x", b))
        return sb.toString()
    }

    private fun sha256(text: String): ByteArray {
        return MessageDigest.getInstance("SHA-256").digest(text.toByteArray(Charsets.UTF_8))
    }
}
