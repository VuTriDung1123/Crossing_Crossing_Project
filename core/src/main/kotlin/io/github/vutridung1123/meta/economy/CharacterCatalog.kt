package io.github.vutridung1123.meta.economy

enum class CharacterRarity(
    val weightStandard: Float,
    val weightPremium: Float,
    val duplicateTokens: Int,
    val directTokenCost: Int,
    val directGemCost: Int,
    val colorHex: String
) {
    COMMON(0.60f, 0.00f, 10, 25, 15, "e0e6ed"),
    RARE(0.25f, 0.45f, 25, 60, 40, "4cc9f0"),
    EPIC(0.12f, 0.40f, 50, 120, 90, "c77dff"),
    LEGENDARY(0.03f, 0.15f, 100, 240, 180, "ffbe0b")
}

data class CharacterDef(
    val id: String,
    val displayName: String,
    val rarity: CharacterRarity,
    val biomeId: String = "classic_meadow",
    val trailColorHex: String? = null,
    val secretHint: String? = null,
    val isSecretOnly: Boolean = false
)

/**
 * Complete 27-character roster matching GDD Section 6.2 (Common 60%, Rare 25% + trail VFX,
 * Epic 12% + Biome Theme Changer, Legendary/Secret 3% + Hidden Unlocks).
 */
object CharacterCatalog {
    val ALL: List<CharacterDef> = listOf(
        // 12 Common
        CharacterDef("char_chicken", "Gà Trắng", CharacterRarity.COMMON),
        CharacterDef("char_duck", "Vịt Vàng", CharacterRarity.COMMON),
        CharacterDef("char_frog", "Ếch Xanh", CharacterRarity.COMMON),
        CharacterDef("char_pig", "Heo Hồng", CharacterRarity.COMMON),
        CharacterDef("char_bunny", "Thỏ Ngọc", CharacterRarity.COMMON),
        CharacterDef("char_panda", "Gấu Trúc", CharacterRarity.COMMON),
        CharacterDef("char_fox", "Cáo Lửa", CharacterRarity.COMMON),
        CharacterDef("char_penguin", "Chim Cánh Cụt", CharacterRarity.COMMON),
        CharacterDef("char_bee", "Ong Mật", CharacterRarity.COMMON),
        CharacterDef("char_cow", "Bò Sữa", CharacterRarity.COMMON),
        CharacterDef("char_sheep", "Cừu Bông", CharacterRarity.COMMON),
        CharacterDef("char_cat", "Mèo Mướp", CharacterRarity.COMMON),

        // 8 Rare (+ custom trail VFX)
        CharacterDef("char_shiba", "Chó Shiba", CharacterRarity.RARE, trailColorHex = "ffd166"),
        CharacterDef("char_ninja", "Ninja Bóng Đêm", CharacterRarity.RARE, trailColorHex = "ef233c"),
        CharacterDef("char_knight", "Hiệp Sĩ Bạc", CharacterRarity.RARE, trailColorHex = "a8dadc"),
        CharacterDef("char_wizard", "Pháp Sư Tím", CharacterRarity.RARE, trailColorHex = "c77dff"),
        CharacterDef("char_pirate", "Hải Tặc", CharacterRarity.RARE, trailColorHex = "ff9f1c"),
        CharacterDef("char_slime", "Slime Băng", CharacterRarity.RARE, trailColorHex = "00f5d4"),
        CharacterDef("char_koala", "Gấu Koala", CharacterRarity.RARE, trailColorHex = "bde0fe"),
        CharacterDef("char_owl", "Cú Đêm", CharacterRarity.RARE, trailColorHex = "e9c46a"),

        // 4 Epic (Change entire 3D Biome palette!)
        CharacterDef("char_astronaut", "Phi Hành Gia", CharacterRarity.EPIC, biomeId = "lunar_moon", trailColorHex = "4cc9f0"),
        CharacterDef("char_samurai_cat", "Mèo Samurai", CharacterRarity.EPIC, biomeId = "sakura_village", trailColorHex = "ff9ec4"),
        CharacterDef("char_cyber_bot", "Cyber Bot", CharacterRarity.EPIC, biomeId = "neon_city", trailColorHex = "00f5d4"),
        CharacterDef("char_pharaoh", "Pharaoh Vàng", CharacterRarity.EPIC, biomeId = "golden_temple", trailColorHex = "ffbe0b"),

        // 3 Legendary / Secret
        CharacterDef("char_golden_dragon", "Rồng Vàng", CharacterRarity.LEGENDARY, biomeId = "golden_temple", trailColorHex = "ffbe0b"),
        CharacterDef(
            id = "char_turtle_sage",
            displayName = "Quy Lão Tiên",
            rarity = CharacterRarity.LEGENDARY,
            biomeId = "sakura_village",
            trailColorHex = "2ec4b6",
            secretHint = "Đứng trên 10 đàn rùa trong 1 ván",
            isSecretOnly = true
        ),
        CharacterDef(
            id = "char_phoenix",
            displayName = "Phượng Hoàng Lửa",
            rarity = CharacterRarity.LEGENDARY,
            biomeId = "neon_city",
            trailColorHex = "ff5400",
            secretHint = "Đạt 300+ điểm trong 1 ván",
            isSecretOnly = true
        )
    )

    val GACHA_POOL: List<CharacterDef> = ALL.filter { !it.isSecretOnly }

    fun byId(id: String): CharacterDef = ALL.firstOrNull { it.id == id } ?: ALL[0]

    fun byRarity(rarity: CharacterRarity, gachaOnly: Boolean = true): List<CharacterDef> =
        (if (gachaOnly) GACHA_POOL else ALL).filter { it.rarity == rarity }
}
