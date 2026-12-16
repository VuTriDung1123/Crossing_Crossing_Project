package io.github.vutridung1123.render

import com.badlogic.gdx.graphics.Color

data class BiomeVisualPalette(
    val id: String,
    val nameKey: String,
    val skyColor: Color,
    val grassLight: Color,
    val grassDark: Color,
    val roadColor: Color,
    val roadLineColor: Color,
    val expresswayColor: Color,
    val waterColor: Color,
    val waterDeepColor: Color,
    val railBedColor: Color,
    val iceColor: Color,
    val mudColor: Color,
    val treeFoliageA: Color,
    val treeFoliageB: Color,
    val treeTrunk: Color,
    val rockColor: Color,
    val logColor: Color,
    val ambientColor: Color,
    val sunColor: Color
)

object BiomePalettes {
    val CLASSIC_MEADOW = BiomeVisualPalette(
        id = "classic_meadow",
        nameKey = "biome.classic",
        skyColor = Color.valueOf("7ec8ff"),
        grassLight = Color.valueOf("8be04e"),
        grassDark = Color.valueOf("79ce40"),
        roadColor = Color.valueOf("4a4e5a"),
        roadLineColor = Color.valueOf("e8ecf2"),
        expresswayColor = Color.valueOf("343844"),
        waterColor = Color.valueOf("33bfff"),
        waterDeepColor = Color.valueOf("1b95d6"),
        railBedColor = Color.valueOf("736b64"),
        iceColor = Color.valueOf("bceeff"),
        mudColor = Color.valueOf("6d4c35"),
        treeFoliageA = Color.valueOf("379634"),
        treeFoliageB = Color.valueOf("277a2b"),
        treeTrunk = Color.valueOf("784d2a"),
        rockColor = Color.valueOf("8a939e"),
        logColor = Color.valueOf("8d5524"),
        ambientColor = Color(0.58f, 0.60f, 0.65f, 1f),
        sunColor = Color(0.95f, 0.92f, 0.85f, 1f)
    )

    val LUNAR_MOON = BiomeVisualPalette(
        id = "lunar_moon",
        nameKey = "biome.moon",
        skyColor = Color.valueOf("0b0f26"),
        grassLight = Color.valueOf("9ca3b5"),
        grassDark = Color.valueOf("8890a3"),
        roadColor = Color.valueOf("3c4154"),
        roadLineColor = Color.valueOf("7cf3ff"),
        expresswayColor = Color.valueOf("262a3a"),
        waterColor = Color.valueOf("2d1e57"),
        waterDeepColor = Color.valueOf("1b1138"),
        railBedColor = Color.valueOf("5c5c70"),
        iceColor = Color.valueOf("93d5ff"),
        mudColor = Color.valueOf("4f4b5e"),
        treeFoliageA = Color.valueOf("6c768d"),
        treeFoliageB = Color.valueOf("525b70"),
        treeTrunk = Color.valueOf("474c5c"),
        rockColor = Color.valueOf("b5bccb"),
        logColor = Color.valueOf("b07a4f"),
        ambientColor = Color(0.42f, 0.46f, 0.62f, 1f),
        sunColor = Color(0.85f, 0.90f, 1.0f, 1f)
    )

    val SAKURA_VILLAGE = BiomeVisualPalette(
        id = "sakura_village",
        nameKey = "biome.sakura",
        skyColor = Color.valueOf("ffd6e7"),
        grassLight = Color.valueOf("9bd96c"),
        grassDark = Color.valueOf("87c45a"),
        roadColor = Color.valueOf("63595c"),
        roadLineColor = Color.valueOf("fff0d9"),
        expresswayColor = Color.valueOf("4a4146"),
        waterColor = Color.valueOf("4fc3d9"),
        waterDeepColor = Color.valueOf("319ab0"),
        railBedColor = Color.valueOf("7d685e"),
        iceColor = Color.valueOf("d8f3ff"),
        mudColor = Color.valueOf("7a5844"),
        treeFoliageA = Color.valueOf("ff9ec4"),
        treeFoliageB = Color.valueOf("f279aa"),
        treeTrunk = Color.valueOf("5c3a28"),
        rockColor = Color.valueOf("918b94"),
        logColor = Color.valueOf("965a38"),
        ambientColor = Color(0.65f, 0.56f, 0.62f, 1f),
        sunColor = Color(1.0f, 0.90f, 0.92f, 1f)
    )

    val NEON_CITY = BiomeVisualPalette(
        id = "neon_city",
        nameKey = "biome.neon",
        skyColor = Color.valueOf("120a2e"),
        grassLight = Color.valueOf("2a2647"),
        grassDark = Color.valueOf("211d3a"),
        roadColor = Color.valueOf("171726"),
        roadLineColor = Color.valueOf("00f5d4"),
        expresswayColor = Color.valueOf("0e0e1a"),
        waterColor = Color.valueOf("7209b7"),
        waterDeepColor = Color.valueOf("480ca8"),
        railBedColor = Color.valueOf("322a4d"),
        iceColor = Color.valueOf("4cc9f0"),
        mudColor = Color.valueOf("3a2240"),
        treeFoliageA = Color.valueOf("f72585"),
        treeFoliageB = Color.valueOf("4cc9f0"),
        treeTrunk = Color.valueOf("3b3355"),
        rockColor = Color.valueOf("4d4770"),
        logColor = Color.valueOf("00bbf9"),
        ambientColor = Color(0.40f, 0.36f, 0.60f, 1f),
        sunColor = Color(0.90f, 0.78f, 1.0f, 1f)
    )

    val GOLDEN_TEMPLE = BiomeVisualPalette(
        id = "golden_temple",
        nameKey = "biome.golden",
        skyColor = Color.valueOf("ffcf70"),
        grassLight = Color.valueOf("e5c16c"),
        grassDark = Color.valueOf("d6af56"),
        roadColor = Color.valueOf("6e5239"),
        roadLineColor = Color.valueOf("ffe799"),
        expresswayColor = Color.valueOf("543b26"),
        waterColor = Color.valueOf("1eb3a6"),
        waterDeepColor = Color.valueOf("12857b"),
        railBedColor = Color.valueOf("826243"),
        iceColor = Color.valueOf("c9f5f0"),
        mudColor = Color.valueOf("6b4423"),
        treeFoliageA = Color.valueOf("d9483b"),
        treeFoliageB = Color.valueOf("ff9f1c"),
        treeTrunk = Color.valueOf("54301a"),
        rockColor = Color.valueOf("b59b74"),
        logColor = Color.valueOf("9c5d28"),
        ambientColor = Color(0.65f, 0.58f, 0.45f, 1f),
        sunColor = Color(1.0f, 0.92f, 0.72f, 1f)
    )

    val ALL: List<BiomeVisualPalette> = listOf(
        CLASSIC_MEADOW,
        LUNAR_MOON,
        SAKURA_VILLAGE,
        NEON_CITY,
        GOLDEN_TEMPLE
    )

    fun byId(id: String): BiomeVisualPalette = ALL.firstOrNull { it.id == id } ?: CLASSIC_MEADOW
}
