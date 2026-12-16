package io.github.vutridung1123.render

import com.badlogic.gdx.Gdx
import com.badlogic.gdx.graphics.Color
import com.badlogic.gdx.graphics.GL20
import com.badlogic.gdx.graphics.VertexAttributes
import com.badlogic.gdx.graphics.g3d.Material
import com.badlogic.gdx.graphics.g3d.Model
import com.badlogic.gdx.graphics.g3d.attributes.BlendingAttribute
import com.badlogic.gdx.graphics.g3d.attributes.ColorAttribute
import com.badlogic.gdx.graphics.g3d.utils.MeshPartBuilder
import com.badlogic.gdx.graphics.g3d.utils.ModelBuilder
import com.badlogic.gdx.math.Matrix4
import com.badlogic.gdx.utils.Disposable
import io.github.vutridung1123.sim.model.CollectibleType
import io.github.vutridung1123.sim.model.EntityKind
import io.github.vutridung1123.sim.model.GameConfig
import net.mgsx.gltf.loaders.glb.GLBLoader

/**
 * Builds crisp multi-part 3D voxel models procedurally (zero external asset bottleneck!)
 * and automatically overrides any asset if a matching `assets/models/<id>.glb` file exists.
 */
class VoxelModelLibrary(palette: BiomeVisualPalette = BiomePalettes.CLASSIC_MEADOW) : Disposable {
    private val builder = ModelBuilder()
    private val attr = (VertexAttributes.Usage.Position or VertexAttributes.Usage.Normal).toLong()
    private val ownedModels = ArrayList<Model>()
    private val customGlbCache = HashMap<String, Model>()

    // Terrain strips (width = TERRAIN_COLS = 33f, depth = 1.0f)
    var grassLightStrip: Model private set
    var grassDarkStrip: Model private set
    var roadStrip: Model private set
    var expresswayStrip: Model private set
    var waterStrip: Model private set
    var railStrip: Model private set
    var iceStrip: Model private set
    var mudStrip: Model private set
    var roadDashModel: Model private set
    var roadCurbModel: Model private set
    var medianBarrierModel: Model private set
    var checkpointArchModel: Model private set

    // Static Blockers
    var tree1Model: Model private set
    var tree2Model: Model private set
    var tree3Model: Model private set
    var rockModel: Model private set
    var fenceModel: Model private set
    var lampModel: Model private set

    // Vehicles (color variants)
    val sedanModels = ArrayList<Model>()
    val vanModels = ArrayList<Model>()
    val truckModels = ArrayList<Model>()
    val bikeModels = ArrayList<Model>()
    lateinit var policeModel: Model private set

    // River Platforms
    lateinit var logShortModel: Model private set
    lateinit var logMedModel: Model private set
    lateinit var logLongModel: Model private set
    lateinit var lilyPadModel: Model private set
    lateinit var crackedLilyModel: Model private set
    lateinit var turtle2Model: Model private set
    lateinit var turtle3Model: Model private set
    lateinit var turtleWarn2Model: Model private set
    lateinit var turtleWarn3Model: Model private set
    lateinit var crocClosedModel: Model private set
    lateinit var crocOpenModel: Model private set

    // Railroad
    lateinit var trainModel: Model private set
    lateinit var railSignalIdleModel: Model private set
    lateinit var railSignalWarnAModel: Model private set
    lateinit var railSignalWarnBModel: Model private set
    lateinit var railSignalColorblindModel: Model private set

    // Collectibles & Power-ups
    val collectibleModels = HashMap<CollectibleType, Model>()

    // Characters (by characterId)
    val characterModels = HashMap<String, Model>()
    lateinit var ghostModel: Model private set

    // VFX & Shadows
    lateinit var shadowDiscModel: Model private set
    lateinit var shieldBubbleModel: Model private set
    lateinit var magnetRingModel: Model private set
    lateinit var feverAuraModel: Model private set
    lateinit var headlightConeModel: Model private set
    lateinit var eagleModel: Model private set
    lateinit var particleCubeModel: Model private set
    lateinit var rippleRingModel: Model private set

    var currentPalette: BiomeVisualPalette = palette
        private set

    init {
        grassLightStrip = buildStrip(palette.grassLight, 0.30f)
        grassDarkStrip = buildStrip(palette.grassDark, 0.30f)
        roadStrip = buildStrip(palette.roadColor, 0.24f)
        expresswayStrip = buildStrip(palette.expresswayColor, 0.24f)
        waterStrip = buildStrip(palette.waterColor, 0.14f)
        railStrip = buildRailStrip(palette.railBedColor)
        iceStrip = buildStrip(palette.iceColor, 0.28f)
        mudStrip = buildStrip(palette.mudColor, 0.26f)
        roadDashModel = track(builder.createBox(0.45f, 0.02f, 0.09f, mat(palette.roadLineColor), attr))
        roadCurbModel = track(builder.createBox(GameConfig.TERRAIN_COLS.toFloat(), 0.05f, 0.08f, mat(Color.valueOf("d4d8e0")), attr))
        medianBarrierModel = track(builder.createBox(GameConfig.TERRAIN_COLS.toFloat(), 0.22f, 0.12f, mat(Color.valueOf("f5b700")), attr))
        checkpointArchModel = buildCheckpointArch()

        tree1Model = buildTree(palette, tiers = 1)
        tree2Model = buildTree(palette, tiers = 2)
        tree3Model = buildTree(palette, tiers = 3)
        rockModel = buildRock(palette.rockColor)
        fenceModel = buildFence(palette.treeTrunk)
        lampModel = buildLampPost()

        buildSharedEntities(palette)
        buildCharacters()
        buildCollectibles()
        buildVfxModels()
    }

    fun rebuildForBiome(palette: BiomeVisualPalette) {
        if (palette.id == currentPalette.id) return
        dispose()
        ownedModels.clear()
        sedanModels.clear()
        vanModels.clear()
        truckModels.clear()
        bikeModels.clear()
        collectibleModels.clear()
        characterModels.clear()
        currentPalette = palette

        grassLightStrip = buildStrip(palette.grassLight, 0.30f)
        grassDarkStrip = buildStrip(palette.grassDark, 0.30f)
        roadStrip = buildStrip(palette.roadColor, 0.24f)
        expresswayStrip = buildStrip(palette.expresswayColor, 0.24f)
        waterStrip = buildStrip(palette.waterColor, 0.14f)
        railStrip = buildRailStrip(palette.railBedColor)
        iceStrip = buildStrip(palette.iceColor, 0.28f)
        mudStrip = buildStrip(palette.mudColor, 0.26f)
        roadDashModel = track(builder.createBox(0.45f, 0.02f, 0.09f, mat(palette.roadLineColor), attr))
        roadCurbModel = track(builder.createBox(GameConfig.TERRAIN_COLS.toFloat(), 0.05f, 0.08f, mat(Color.valueOf("d4d8e0")), attr))
        medianBarrierModel = track(builder.createBox(GameConfig.TERRAIN_COLS.toFloat(), 0.22f, 0.12f, mat(Color.valueOf("f5b700")), attr))
        checkpointArchModel = buildCheckpointArch()

        tree1Model = buildTree(palette, tiers = 1)
        tree2Model = buildTree(palette, tiers = 2)
        tree3Model = buildTree(palette, tiers = 3)
        rockModel = buildRock(palette.rockColor)
        fenceModel = buildFence(palette.treeTrunk)
        lampModel = buildLampPost()

        buildSharedEntities(palette)
        buildCharacters()
        buildCollectibles()
        buildVfxModels()
    }

    fun getCharacterModel(characterId: String): Model {
        tryLoadGlb("char_$characterId")?.let { return it }
        return characterModels[characterId] ?: characterModels["char_chicken"]!!
    }

    fun getVehicleModel(kind: EntityKind, colorVariant: Int): Model {
        return when (kind) {
            EntityKind.BIKE -> bikeModels[colorVariant % bikeModels.size]
            EntityKind.SEDAN -> sedanModels[colorVariant % sedanModels.size]
            EntityKind.VAN -> vanModels[colorVariant % vanModels.size]
            EntityKind.TRUCK -> truckModels[colorVariant % truckModels.size]
            EntityKind.POLICE -> policeModel
            else -> sedanModels[0]
        }
    }

    private fun tryLoadGlb(key: String): Model? {
        customGlbCache[key]?.let { return it }
        val file = Gdx.files.internal("models/$key.glb")
        if (!file.exists()) return null
        return try {
            val sceneAsset = GLBLoader().load(file)
            val model = sceneAsset.scene.model
            customGlbCache[key] = model
            ownedModels.add(model)
            model
        } catch (_: Exception) {
            null
        }
    }

    private fun buildSharedEntities(palette: BiomeVisualPalette) {
        val carColors = listOf(
            Color.valueOf("e63946"),
            Color.valueOf("f4a261"),
            Color.valueOf("2a9d8f"),
            Color.valueOf("457b9d"),
            Color.valueOf("ffd166")
        )
        carColors.forEach { c ->
            sedanModels.add(buildSedan(c))
            vanModels.add(buildVan(c))
            truckModels.add(buildTruck(c))
            bikeModels.add(buildBike(c))
        }
        policeModel = buildPoliceCar()

        logShortModel = buildLog(palette.logColor, 2.0f)
        logMedModel = buildLog(palette.logColor, 3.0f)
        logLongModel = buildLog(palette.logColor, 4.0f)
        lilyPadModel = buildLilyPad(cracked = false)
        crackedLilyModel = buildLilyPad(cracked = true)
        turtle2Model = buildTurtles(count = 2, warning = false)
        turtle3Model = buildTurtles(count = 3, warning = false)
        turtleWarn2Model = buildTurtles(count = 2, warning = true)
        turtleWarn3Model = buildTurtles(count = 3, warning = true)
        crocClosedModel = buildCrocodile(mouthOpen = false)
        crocOpenModel = buildCrocodile(mouthOpen = true)

        trainModel = buildTrain()
        railSignalIdleModel = buildRailSignal(lightLeft = Color.DARK_GRAY, lightRight = Color.DARK_GRAY, barrierDown = false, diamondMarker = false)
        railSignalWarnAModel = buildRailSignal(lightLeft = Color.RED, lightRight = Color.DARK_GRAY, barrierDown = true, diamondMarker = false)
        railSignalWarnBModel = buildRailSignal(lightLeft = Color.DARK_GRAY, lightRight = Color.RED, barrierDown = true, diamondMarker = false)
        railSignalColorblindModel = buildRailSignal(lightLeft = Color.YELLOW, lightRight = Color.CYAN, barrierDown = true, diamondMarker = true)
    }

    private fun buildCharacters() {
        // Common characters
        characterModels["char_chicken"] = buildVoxelCharacter(Color.WHITE, Color.valueOf("ff3b30"), Color.valueOf("ff9500"), hasComb = true)
        characterModels["char_duck"] = buildVoxelCharacter(Color.valueOf("ffe066"), Color.valueOf("2a9d8f"), Color.valueOf("ff7b00"))
        characterModels["char_frog"] = buildVoxelCharacter(Color.valueOf("4cd964"), Color.valueOf("248a3d"), Color.valueOf("ff453a"))
        characterModels["char_pig"] = buildVoxelCharacter(Color.valueOf("ffb3c6"), Color.valueOf("ff8fab"), Color.valueOf("fb6f92"))
        characterModels["char_bunny"] = buildVoxelCharacter(Color.valueOf("f5f3f4"), Color.valueOf("ffccd5"), Color.valueOf("ff8fa3"), tallEars = true)
        characterModels["char_panda"] = buildVoxelCharacter(Color.WHITE, Color.valueOf("222222"), Color.valueOf("333333"))
        characterModels["char_fox"] = buildVoxelCharacter(Color.valueOf("ff7b29"), Color.WHITE, Color.valueOf("222222"), tallEars = true)
        characterModels["char_penguin"] = buildVoxelCharacter(Color.valueOf("2b2d42"), Color.WHITE, Color.valueOf("ffb703"))
        characterModels["char_bee"] = buildVoxelCharacter(Color.valueOf("ffd60a"), Color.valueOf("1d1d1d"), Color.valueOf("bde0fe"))
        characterModels["char_cow"] = buildVoxelCharacter(Color.WHITE, Color.valueOf("3d342b"), Color.valueOf("ffb3c6"))
        characterModels["char_sheep"] = buildVoxelCharacter(Color.valueOf("f8f9fa"), Color.valueOf("adb5bd"), Color.valueOf("495057"))
        characterModels["char_cat"] = buildVoxelCharacter(Color.valueOf("f4a261"), Color.valueOf("e76f51"), Color.valueOf("ffb3c6"), tallEars = true)

        // Rare characters
        characterModels["char_shiba"] = buildVoxelCharacter(Color.valueOf("e9a84c"), Color.WHITE, Color.valueOf("d62828"), tallEars = true)
        characterModels["char_ninja"] = buildVoxelCharacter(Color.valueOf("1f2421"), Color.valueOf("e63946"), Color.valueOf("f1faee"), hasVisor = true)
        characterModels["char_knight"] = buildVoxelCharacter(Color.valueOf("adb5bd"), Color.valueOf("e63946"), Color.valueOf("ffd166"), hasComb = true)
        characterModels["char_wizard"] = buildVoxelCharacter(Color.valueOf("5a189a"), Color.valueOf("ffd60a"), Color.valueOf("9d4edd"), hasHat = true)
        characterModels["char_pirate"] = buildVoxelCharacter(Color.valueOf("3d2c2e"), Color.valueOf("d62828"), Color.valueOf("fcbf49"), hasHat = true)
        characterModels["char_slime"] = buildVoxelCharacter(Color.valueOf("00f5d4"), Color.valueOf("00bbf9"), Color.WHITE)
        characterModels["char_koala"] = buildVoxelCharacter(Color.valueOf("8d99ae"), Color.valueOf("edf2f4"), Color.valueOf("2b2d42"))
        characterModels["char_owl"] = buildVoxelCharacter(Color.valueOf("7f5539"), Color.valueOf("ede0d4"), Color.valueOf("ffb703"))

        // Epic characters (Biome Changers!)
        characterModels["char_astronaut"] = buildVoxelCharacter(Color.valueOf("f8f9fa"), Color.valueOf("4cc9f0"), Color.valueOf("f72585"), hasVisor = true)
        characterModels["char_samurai_cat"] = buildVoxelCharacter(Color.valueOf("fff1e6"), Color.valueOf("d90429"), Color.valueOf("ffd166"), hasHat = true)
        characterModels["char_cyber_bot"] = buildVoxelCharacter(Color.valueOf("2b2d42"), Color.valueOf("00f5d4"), Color.valueOf("f72585"), hasVisor = true)
        characterModels["char_pharaoh"] = buildVoxelCharacter(Color.valueOf("ffd166"), Color.valueOf("118ab2"), Color.valueOf("ef476f"), hasHat = true)

        // Legendary & Secret characters
        characterModels["char_golden_dragon"] = buildVoxelCharacter(Color.valueOf("ffbe0b"), Color.valueOf("fb5607"), Color.valueOf("ff006e"), hasComb = true)
        characterModels["char_turtle_sage"] = buildVoxelCharacter(Color.valueOf("2a9d8f"), Color.valueOf("e9c46a"), Color.valueOf("f4a261"), hasHat = true)
        characterModels["char_phoenix"] = buildVoxelCharacter(Color.valueOf("ff5400"), Color.valueOf("ffbd00"), Color.valueOf("ff0054"), hasComb = true)

        ghostModel = track(
            builder.createBox(
                0.62f, 0.72f, 0.62f,
                Material(
                    ColorAttribute.createDiffuse(Color(0.65f, 0.90f, 1.0f, 0.45f)),
                    BlendingAttribute(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA, 0.45f)
                ),
                attr
            )
        )
    }

    private fun buildCollectibles() {
        collectibleModels[CollectibleType.COIN] = buildCoin(Color.valueOf("ffd700"), 0.34f)
        collectibleModels[CollectibleType.RED_COIN] = buildCoin(Color.valueOf("ff2a55"), 0.42f)
        collectibleModels[CollectibleType.SHIELD] = track(builder.createSphere(0.55f, 0.55f, 0.55f, 10, 10, mat(Color.valueOf("48cae4")), attr))
        collectibleModels[CollectibleType.MAGNET] = buildMagnetPickup()
        collectibleModels[CollectibleType.SLOW_MO] = buildHourglassPickup()
        collectibleModels[CollectibleType.WINGS] = buildRocketPickup()
        collectibleModels[CollectibleType.SCORE_2X] = buildStarPickup()
    }

    private fun buildVfxModels() {
        shadowDiscModel = track(
            builder.createCylinder(
                0.76f, 0.02f, 0.76f, 12,
                Material(
                    ColorAttribute.createDiffuse(Color(0f, 0f, 0f, 0.28f)),
                    BlendingAttribute(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA, 0.28f)
                ),
                attr
            )
        )
        shieldBubbleModel = track(
            builder.createSphere(
                1.18f, 1.18f, 1.18f, 14, 14,
                Material(
                    ColorAttribute.createDiffuse(Color(0.35f, 0.85f, 1.0f, 0.32f)),
                    BlendingAttribute(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA, 0.32f)
                ),
                attr
            )
        )
        magnetRingModel = track(
            builder.createCylinder(
                2.2f, 0.04f, 2.2f, 18,
                Material(
                    ColorAttribute.createDiffuse(Color(1.0f, 0.30f, 0.55f, 0.20f)),
                    BlendingAttribute(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA, 0.20f)
                ),
                attr
            )
        )
        feverAuraModel = track(
            builder.createCylinder(
                1.25f, 0.06f, 1.25f, 16,
                Material(
                    ColorAttribute.createDiffuse(Color(1.0f, 0.85f, 0.15f, 0.42f)),
                    BlendingAttribute(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA, 0.42f)
                ),
                attr
            )
        )
        headlightConeModel = track(
            builder.createCone(
                0.75f, 2.2f, 0.45f, 8,
                Material(
                    ColorAttribute.createDiffuse(Color(1.0f, 0.96f, 0.70f, 0.22f)),
                    BlendingAttribute(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA, 0.22f)
                ),
                attr
            )
        )
        eagleModel = buildEagle()
        particleCubeModel = track(builder.createBox(0.14f, 0.14f, 0.14f, mat(Color.WHITE), attr))
        rippleRingModel = track(
            builder.createCylinder(
                1.0f, 0.02f, 1.0f, 12,
                Material(
                    ColorAttribute.createDiffuse(Color(1f, 1f, 1f, 0.45f)),
                    BlendingAttribute(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA, 0.45f)
                ),
                attr
            )
        )
    }

    // --- PROCEDURAL MULTI-PART VOXEL BUILDERS ---

    private fun buildStrip(color: Color, thickness: Float): Model {
        return track(builder.createBox(GameConfig.TERRAIN_COLS.toFloat(), thickness, 1.0f, mat(color), attr))
    }

    private fun buildRailStrip(bedColor: Color): Model {
        builder.begin()
        val w = GameConfig.TERRAIN_COLS.toFloat()
        partBox(mat(bedColor), 0f, -0.14f, 0f, w, 0.24f, 1.0f)
        // Two steel rails
        val steel = mat(Color.valueOf("b8c0cc"))
        partBox(steel, 0f, 0.01f, -0.26f, w, 0.06f, 0.08f)
        partBox(steel, 0f, 0.01f, 0.26f, w, 0.06f, 0.08f)
        // Wooden ties
        val tieMat = mat(Color.valueOf("5c3d28"))
        var x = -15.5f
        while (x <= 15.5f) {
            partBox(tieMat, x, -0.01f, 0f, 0.16f, 0.04f, 0.82f)
            x += 0.85f
        }
        return track(builder.end())
    }

    private fun buildTree(palette: BiomeVisualPalette, tiers: Int): Model {
        builder.begin()
        partBox(mat(palette.treeTrunk), 0f, 0.30f, 0f, 0.28f, 0.60f, 0.28f)
        val leafA = mat(palette.treeFoliageA)
        val leafB = mat(palette.treeFoliageB)
        if (tiers >= 1) partBox(leafA, 0f, 0.82f, 0f, 0.82f, 0.50f, 0.82f)
        if (tiers >= 2) partBox(leafB, 0f, 1.24f, 0f, 0.66f, 0.42f, 0.66f)
        if (tiers >= 3) partBox(leafA, 0f, 1.60f, 0f, 0.46f, 0.36f, 0.46f)
        return track(builder.end())
    }

    private fun buildRock(color: Color): Model {
        builder.begin()
        partBox(mat(color), 0f, 0.22f, 0f, 0.72f, 0.44f, 0.68f)
        partBox(mat(color.cpy().mul(0.86f)), 0.08f, 0.44f, -0.04f, 0.46f, 0.24f, 0.44f)
        return track(builder.end())
    }

    private fun buildFence(woodColor: Color): Model {
        builder.begin()
        val m = mat(woodColor)
        partBox(m, -0.32f, 0.26f, 0f, 0.14f, 0.52f, 0.14f)
        partBox(m, 0.32f, 0.26f, 0f, 0.14f, 0.52f, 0.14f)
        partBox(m, 0f, 0.36f, 0f, 0.90f, 0.10f, 0.08f)
        partBox(m, 0f, 0.18f, 0f, 0.90f, 0.10f, 0.08f)
        return track(builder.end())
    }

    private fun buildLampPost(): Model {
        builder.begin()
        val dark = mat(Color.valueOf("2f3542"))
        partBox(dark, 0f, 0.70f, 0f, 0.14f, 1.40f, 0.14f)
        partBox(dark, 0f, 1.44f, 0f, 0.34f, 0.12f, 0.34f)
        partBox(mat(Color.valueOf("fff3b0")), 0f, 1.30f, 0f, 0.26f, 0.22f, 0.26f)
        return track(builder.end())
    }

    private fun buildCheckpointArch(): Model {
        builder.begin()
        val gold = mat(Color.valueOf("ffd166"))
        val flag = mat(Color.valueOf("06d6a0"))
        partBox(gold, -4.6f, 1.1f, 0f, 0.22f, 2.2f, 0.22f)
        partBox(gold, 4.6f, 1.1f, 0f, 0.22f, 2.2f, 0.22f)
        partBox(flag, 0f, 2.05f, 0f, 9.4f, 0.28f, 0.16f)
        return track(builder.end())
    }

    private fun buildVoxelCharacter(
        bodyColor: Color,
        accentColor: Color,
        beakColor: Color,
        hasComb: Boolean = false,
        tallEars: Boolean = false,
        hasVisor: Boolean = false,
        hasHat: Boolean = false
    ): Model {
        builder.begin()
        val body = mat(bodyColor)
        val accent = mat(accentColor)
        val beak = mat(beakColor)
        val eye = mat(Color.valueOf("111111"))

        // Feet
        partBox(beak, -0.14f, 0.06f, 0f, 0.12f, 0.12f, 0.18f)
        partBox(beak, 0.14f, 0.06f, 0f, 0.12f, 0.12f, 0.18f)
        // Torso
        partBox(body, 0f, 0.42f, 0f, 0.56f, 0.62f, 0.54f)
        // Side wings / arms
        partBox(accent, -0.32f, 0.38f, 0.02f, 0.10f, 0.30f, 0.34f)
        partBox(accent, 0.32f, 0.38f, 0.02f, 0.10f, 0.30f, 0.34f)
        // Eyes facing -Z (forward)
        partBox(eye, -0.14f, 0.56f, -0.28f, 0.09f, 0.09f, 0.04f)
        partBox(eye, 0.14f, 0.56f, -0.28f, 0.09f, 0.09f, 0.04f)
        // Beak / Snout facing -Z
        partBox(beak, 0f, 0.46f, -0.32f, 0.16f, 0.10f, 0.14f)

        if (hasComb) {
            partBox(accent, 0f, 0.80f, -0.06f, 0.12f, 0.16f, 0.28f)
        }
        if (tallEars) {
            partBox(accent, -0.16f, 0.86f, 0f, 0.12f, 0.28f, 0.12f)
            partBox(accent, 0.16f, 0.86f, 0f, 0.12f, 0.28f, 0.12f)
        }
        if (hasVisor) {
            partBox(accent, 0f, 0.56f, -0.29f, 0.46f, 0.16f, 0.06f)
        }
        if (hasHat) {
            partBox(accent, 0f, 0.78f, 0f, 0.68f, 0.10f, 0.64f)
            partBox(beak, 0f, 0.92f, 0f, 0.38f, 0.20f, 0.38f)
        }
        return track(builder.end())
    }

    private fun buildBike(color: Color): Model {
        builder.begin()
        val wheel = mat(Color.valueOf("1b1b1b"))
        partBox(wheel, -0.32f, 0.16f, 0f, 0.24f, 0.32f, 0.14f)
        partBox(wheel, 0.32f, 0.16f, 0f, 0.24f, 0.32f, 0.14f)
        partBox(mat(color), 0f, 0.32f, 0f, 0.76f, 0.24f, 0.26f)
        partBox(mat(Color.valueOf("ffe5b4")), -0.05f, 0.64f, 0f, 0.28f, 0.38f, 0.28f)
        return track(builder.end())
    }

    private fun buildSedan(color: Color): Model {
        builder.begin()
        val body = mat(color)
        val glass = mat(Color.valueOf("b8e0f6"))
        val wheel = mat(Color.valueOf("1c1f24"))
        val light = mat(Color.valueOf("fff3b0"))

        partBox(body, 0f, 0.28f, 0f, 1.72f, 0.36f, 0.76f)
        partBox(body, -0.06f, 0.56f, 0f, 0.94f, 0.28f, 0.66f)
        partBox(glass, -0.06f, 0.56f, 0f, 0.98f, 0.18f, 0.68f)
        // Wheels
        partBox(wheel, -0.52f, 0.14f, -0.38f, 0.30f, 0.28f, 0.12f)
        partBox(wheel, 0.52f, 0.14f, -0.38f, 0.30f, 0.28f, 0.12f)
        partBox(wheel, -0.52f, 0.14f, 0.38f, 0.30f, 0.28f, 0.12f)
        partBox(wheel, 0.52f, 0.14f, 0.38f, 0.30f, 0.28f, 0.12f)
        // Headlights (+X front)
        partBox(light, 0.87f, 0.28f, -0.22f, 0.05f, 0.12f, 0.16f)
        partBox(light, 0.87f, 0.28f, 0.22f, 0.05f, 0.12f, 0.16f)
        return track(builder.end())
    }

    private fun buildVan(color: Color): Model {
        builder.begin()
        val body = mat(color)
        val glass = mat(Color.valueOf("b8e0f6"))
        val wheel = mat(Color.valueOf("1c1f24"))
        partBox(body, 0f, 0.42f, 0f, 2.12f, 0.62f, 0.80f)
        partBox(glass, 0.72f, 0.54f, 0f, 0.52f, 0.24f, 0.82f)
        partBox(wheel, -0.68f, 0.15f, -0.40f, 0.32f, 0.30f, 0.12f)
        partBox(wheel, 0.68f, 0.15f, -0.40f, 0.32f, 0.30f, 0.12f)
        partBox(wheel, -0.68f, 0.15f, 0.40f, 0.32f, 0.30f, 0.12f)
        partBox(wheel, 0.68f, 0.15f, 0.40f, 0.32f, 0.30f, 0.12f)
        return track(builder.end())
    }

    private fun buildTruck(cabColor: Color): Model {
        builder.begin()
        val cab = mat(cabColor)
        val cargo = mat(Color.valueOf("f1f3f5"))
        val wheel = mat(Color.valueOf("1c1f24"))
        val glass = mat(Color.valueOf("a8dadc"))
        // Cargo trailer
        partBox(cargo, -0.46f, 0.54f, 0f, 2.40f, 0.82f, 0.84f)
        // Cab front (+X)
        partBox(cab, 1.18f, 0.44f, 0f, 0.84f, 0.64f, 0.80f)
        partBox(glass, 1.44f, 0.54f, 0f, 0.34f, 0.24f, 0.82f)
        // Wheels
        for (wx in floatArrayOf(-1.2f, -0.35f, 1.2f)) {
            partBox(wheel, wx, 0.16f, -0.42f, 0.34f, 0.32f, 0.12f)
            partBox(wheel, wx, 0.16f, 0.42f, 0.34f, 0.32f, 0.12f)
        }
        return track(builder.end())
    }

    private fun buildPoliceCar(): Model {
        builder.begin()
        val white = mat(Color.WHITE)
        val navy = mat(Color.valueOf("1d3557"))
        val glass = mat(Color.valueOf("a8dadc"))
        val wheel = mat(Color.valueOf("1b1b1b"))
        partBox(navy, 0f, 0.28f, 0f, 1.92f, 0.36f, 0.78f)
        partBox(white, 0f, 0.56f, 0f, 1.02f, 0.28f, 0.68f)
        partBox(glass, 0f, 0.56f, 0f, 1.06f, 0.18f, 0.70f)
        // Red & Blue siren beacons on roof
        partBox(mat(Color.RED), 0f, 0.76f, -0.16f, 0.18f, 0.14f, 0.22f)
        partBox(mat(Color.BLUE), 0f, 0.76f, 0.16f, 0.18f, 0.14f, 0.22f)
        partBox(wheel, -0.58f, 0.14f, -0.39f, 0.30f, 0.28f, 0.12f)
        partBox(wheel, 0.58f, 0.14f, -0.39f, 0.30f, 0.28f, 0.12f)
        partBox(wheel, -0.58f, 0.14f, 0.39f, 0.30f, 0.28f, 0.12f)
        partBox(wheel, 0.58f, 0.14f, 0.39f, 0.30f, 0.28f, 0.12f)
        return track(builder.end())
    }

    private fun buildLog(color: Color, length: Float): Model {
        builder.begin()
        val bark = mat(color)
        val inner = mat(Color.valueOf("d9b382"))
        partBox(bark, 0f, 0.0f, 0f, length - 0.08f, 0.32f, 0.78f)
        partBox(inner, -(length - 0.08f) * 0.5f, 0f, 0f, 0.06f, 0.24f, 0.64f)
        partBox(inner, (length - 0.08f) * 0.5f, 0f, 0f, 0.06f, 0.24f, 0.64f)
        return track(builder.end())
    }

    private fun buildLilyPad(cracked: Boolean): Model {
        builder.begin()
        val leafColor = if (cracked) Color.valueOf("7c8c38") else Color.valueOf("38b000")
        partBox(mat(leafColor), 0f, 0.04f, 0f, 0.84f, 0.10f, 0.84f)
        if (!cracked) {
            partBox(mat(Color.valueOf("ff8fab")), 0.18f, 0.14f, -0.15f, 0.20f, 0.12f, 0.20f)
        } else {
            partBox(mat(Color.valueOf("4a3b20")), 0f, 0.10f, 0f, 0.62f, 0.03f, 0.09f)
        }
        return track(builder.end())
    }

    private fun buildTurtles(count: Int, warning: Boolean): Model {
        builder.begin()
        val shell = mat(if (warning) Color.valueOf("ff595e") else Color.valueOf("2a9d8f"))
        val head = mat(if (warning) Color.valueOf("ffca3a") else Color.valueOf("52b788"))
        val startX = -((count - 1) * 0.5f)
        for (i in 0 until count) {
            val cx = startX + i * 1.0f
            partBox(shell, cx, 0.06f, 0f, 0.72f, 0.24f, 0.72f)
            partBox(head, cx + 0.42f, 0.04f, 0f, 0.20f, 0.16f, 0.22f)
        }
        return track(builder.end())
    }

    private fun buildCrocodile(mouthOpen: Boolean): Model {
        builder.begin()
        val body = mat(Color.valueOf("2d6a4f"))
        val ridge = mat(Color.valueOf("1b4332"))
        val teeth = mat(Color.WHITE)
        val red = mat(Color.valueOf("e63946"))
        // Safe rear 2.0 tiles
        partBox(body, -0.50f, 0.04f, 0f, 1.92f, 0.30f, 0.72f)
        partBox(ridge, -0.80f, 0.22f, 0f, 1.20f, 0.10f, 0.26f)
        // Head front 1.0 tile (+X)
        if (!mouthOpen) {
            partBox(body, 0.96f, 0.04f, 0f, 0.92f, 0.28f, 0.62f)
            partBox(teeth, 1.38f, 0.04f, 0f, 0.08f, 0.08f, 0.52f)
        } else {
            partBox(body, 0.96f, -0.04f, 0f, 0.92f, 0.12f, 0.62f)
            partBox(red, 0.96f, 0.06f, 0f, 0.78f, 0.10f, 0.48f)
            partBox(body, 0.92f, 0.30f, 0f, 0.86f, 0.16f, 0.60f)
            partBox(teeth, 1.24f, 0.18f, 0f, 0.24f, 0.10f, 0.54f)
        }
        return track(builder.end())
    }

    private fun buildTrain(): Model {
        builder.begin()
        val engine = mat(Color.valueOf("d62828"))
        val stripe = mat(Color.valueOf("fcbf49"))
        val roof = mat(Color.valueOf("343a40"))
        val window = mat(Color.valueOf("caf0f8"))
        // Unit length 1.0 segment scaled along X by trainLength at render time
        partBox(engine, 0f, 0.58f, 0f, 1.0f, 0.92f, 0.88f)
        partBox(stripe, 0f, 0.34f, 0f, 1.005f, 0.14f, 0.90f)
        partBox(roof, 0f, 1.08f, 0f, 0.98f, 0.12f, 0.82f)
        partBox(window, 0f, 0.72f, 0f, 0.96f, 0.22f, 0.90f)
        return track(builder.end())
    }

    private fun buildRailSignal(
        lightLeft: Color,
        lightRight: Color,
        barrierDown: Boolean,
        diamondMarker: Boolean
    ): Model {
        builder.begin()
        val post = mat(Color.valueOf("2b2d42"))
        partBox(post, 0f, 0.65f, 0f, 0.14f, 1.30f, 0.14f)
        partBox(post, 0f, 1.15f, 0f, 0.66f, 0.26f, 0.16f)
        partBox(mat(lightLeft), -0.18f, 1.15f, 0.08f, 0.18f, 0.18f, 0.12f)
        partBox(mat(lightRight), 0.18f, 1.15f, 0.08f, 0.18f, 0.18f, 0.12f)
        if (diamondMarker) {
            partBox(mat(Color.YELLOW), 0f, 1.52f, 0f, 0.34f, 0.34f, 0.12f)
        }
        val armMat = mat(Color.valueOf("e63946"))
        if (barrierDown) {
            partBox(armMat, 0.85f, 0.45f, 0f, 1.6f, 0.09f, 0.09f)
        } else {
            partBox(armMat, 0.12f, 1.05f, 0f, 0.09f, 1.2f, 0.09f)
        }
        return track(builder.end())
    }

    private fun buildCoin(color: Color, diameter: Float): Model {
        return track(builder.createCylinder(diameter, 0.10f, diameter, 12, mat(color), attr))
    }

    private fun buildMagnetPickup(): Model {
        builder.begin()
        val red = mat(Color.valueOf("e63946"))
        val silver = mat(Color.valueOf("dee2e6"))
        partBox(red, 0f, 0.10f, 0f, 0.44f, 0.14f, 0.16f)
        partBox(red, -0.16f, 0.30f, 0f, 0.12f, 0.32f, 0.16f)
        partBox(red, 0.16f, 0.30f, 0f, 0.12f, 0.32f, 0.16f)
        partBox(silver, -0.16f, 0.48f, 0f, 0.13f, 0.10f, 0.17f)
        partBox(silver, 0.16f, 0.48f, 0f, 0.13f, 0.10f, 0.17f)
        return track(builder.end())
    }

    private fun buildHourglassPickup(): Model {
        builder.begin()
        val frame = mat(Color.valueOf("4895ef"))
        val sand = mat(Color.valueOf("ffd166"))
        partBox(frame, 0f, 0.06f, 0f, 0.42f, 0.08f, 0.42f)
        partBox(frame, 0f, 0.56f, 0f, 0.42f, 0.08f, 0.42f)
        partBox(sand, 0f, 0.31f, 0f, 0.24f, 0.42f, 0.24f)
        return track(builder.end())
    }

    private fun buildRocketPickup(): Model {
        builder.begin()
        partBox(mat(Color.WHITE), 0f, 0.34f, 0f, 0.26f, 0.52f, 0.26f)
        partBox(mat(Color.valueOf("e63946")), 0f, 0.66f, 0f, 0.20f, 0.20f, 0.20f)
        partBox(mat(Color.valueOf("ff9f1c")), 0f, 0.08f, 0f, 0.44f, 0.16f, 0.12f)
        return track(builder.end())
    }

    private fun buildStarPickup(): Model {
        builder.begin()
        val gold = mat(Color.valueOf("ffbe0b"))
        partBox(gold, 0f, 0.34f, 0f, 0.48f, 0.18f, 0.18f)
        partBox(gold, 0f, 0.34f, 0f, 0.18f, 0.48f, 0.18f)
        partBox(gold, 0f, 0.34f, 0f, 0.18f, 0.18f, 0.48f)
        return track(builder.end())
    }

    private fun buildEagle(): Model {
        builder.begin()
        val brown = mat(Color.valueOf("5c3d2e"))
        val white = mat(Color.WHITE)
        val gold = mat(Color.valueOf("ffb703"))
        partBox(brown, 0f, 0f, 0f, 0.85f, 0.45f, 1.15f)
        partBox(brown, 0f, 0.10f, 0f, 2.60f, 0.12f, 0.62f)
        partBox(white, 0f, 0.12f, -0.68f, 0.48f, 0.40f, 0.42f)
        partBox(gold, 0f, 0.04f, -0.96f, 0.22f, 0.16f, 0.24f)
        return track(builder.end())
    }

    private fun partBox(material: Material, cx: Float, cy: Float, cz: Float, w: Float, h: Float, d: Float) {
        val part: MeshPartBuilder = builder.part("p", GL20.GL_TRIANGLES, attr, material)
        part.setVertexTransform(Matrix4().setToTranslation(cx, cy, cz))
        part.box(w, h, d)
    }

    private fun mat(color: Color): Material = Material(ColorAttribute.createDiffuse(color))

    private fun track(model: Model): Model {
        ownedModels.add(model)
        return model
    }

    override fun dispose() {
        for (i in 0 until ownedModels.size) {
            ownedModels[i].dispose()
        }
        ownedModels.clear()
        customGlbCache.clear()
    }
}
