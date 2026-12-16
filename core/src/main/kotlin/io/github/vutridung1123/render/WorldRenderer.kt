package io.github.vutridung1123.render

import com.badlogic.gdx.Gdx
import com.badlogic.gdx.graphics.Color
import com.badlogic.gdx.graphics.GL20
import com.badlogic.gdx.graphics.PerspectiveCamera
import com.badlogic.gdx.graphics.g3d.Environment
import com.badlogic.gdx.graphics.g3d.Model
import com.badlogic.gdx.graphics.g3d.ModelBatch
import com.badlogic.gdx.graphics.g3d.ModelInstance
import com.badlogic.gdx.graphics.g3d.attributes.ColorAttribute
import com.badlogic.gdx.graphics.g3d.environment.DirectionalLight
import com.badlogic.gdx.graphics.g3d.environment.PointLight
import com.badlogic.gdx.math.MathUtils
import com.badlogic.gdx.utils.Disposable
import io.github.vutridung1123.sim.model.*
import io.github.vutridung1123.sim.state.DeathCause
import io.github.vutridung1123.sim.world.GameWorld
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.sin

enum class WeatherMode {
    DAY,
    SUNSET_NIGHT,
    RAIN,
    FOG
}

/**
 * Origin-Relative 3D Isometric/Perspective Renderer.
 * - Uses per-model pooled ModelInstances (never mutates a shared instance inside ModelBatch!)
 * - Subtracts `originRow = floor(camera.focusRow)` on Z so GPU coordinates stay near 0 even at score 1,000,000+
 * - Renders directional lighting, drop shadows, squash & stretch, headlight cones, weather tinting, and ghosts
 */
class WorldRenderer(
    val models: VoxelModelLibrary = VoxelModelLibrary()
) : Disposable {
    val camera = PerspectiveCamera(42f, Gdx.graphics.width.toFloat(), Gdx.graphics.height.toFloat())
    private val modelBatch = ModelBatch()
    private val environment = Environment()
    private val ambientAttr = ColorAttribute(ColorAttribute.AmbientLight, 0.58f, 0.60f, 0.65f, 1f)
    private val sunLight = DirectionalLight().set(0.95f, 0.92f, 0.85f, -0.45f, -0.85f, -0.35f)
    private val playerLantern = PointLight().set(1.0f, 0.88f, 0.62f, 0f, 1.5f, 0f, 0f)

    // Per-Model reusable ModelInstance pools to avoid allocating during render()
    private val instancePools = HashMap<Model, ArrayList<ModelInstance>>()
    private val instanceCursor = HashMap<Model, Int>()

    private var elapsedTime = 0f
    private val currentSky = Color(BiomePalettes.CLASSIC_MEADOW.skyColor)
    private val targetSky = Color(BiomePalettes.CLASSIC_MEADOW.skyColor)
    private val tmpAmbient = Color()
    private val tmpSun = Color()

    var selectedCharacterId: String = "char_chicken"
    var weatherEffectsEnabled: Boolean = true
    var colorblindMode: Boolean = false
    var currentWeather: WeatherMode = WeatherMode.DAY
        private set

    // Optional Ghost Replay position supplied by GhostPlayer in Phase 3
    var ghostVisible: Boolean = false
    var ghostCol: Float = 0f
    var ghostRow: Float = 0f
    var ghostElevation: Float = 0f

    // Hook for 3D particle renderer added in Phase 2
    var onRenderExtra3D: ((ModelBatch, Environment, Int, Float) -> Unit)? = null

    init {
        camera.near = 0.5f
        camera.far = 120f
        environment.set(ambientAttr)
        environment.add(sunLight)
        environment.add(playerLantern)
    }

    fun resize(width: Int, height: Int) {
        camera.viewportWidth = width.toFloat().coerceAtLeast(1f)
        camera.viewportHeight = height.toFloat().coerceAtLeast(1f)
        // Slightly wider FOV on Portrait mobile so all 9 playable columns + borders frame cleanly
        val aspect = camera.viewportWidth / camera.viewportHeight
        camera.fieldOfView = if (aspect < 0.85f) 48f else 38f
        camera.update()
    }

    fun setBiome(biomeId: String): Boolean {
        val palette = BiomePalettes.byId(biomeId)
        if (palette.id != models.currentPalette.id) {
            instancePools.clear()
            instanceCursor.clear()
            models.rebuildForBiome(palette)
            return true
        }
        return false
    }

    fun clearPoolsAfterRebuild() {
        instancePools.clear()
        instanceCursor.clear()
    }

    private fun obtainInstance(model: Model): ModelInstance {
        val list = instancePools.getOrPut(model) { ArrayList(16) }
        val idx = instanceCursor[model] ?: 0
        instanceCursor[model] = idx + 1
        return if (idx < list.size) {
            list[idx]
        } else {
            val created = ModelInstance(model)
            list.add(created)
            created
        }
    }

    private fun resetFramePools() {
        val iter = instanceCursor.entries.iterator()
        while (iter.hasNext()) {
            iter.next().setValue(0)
        }
    }

    fun render(world: GameWorld, delta: Float) {
        elapsedTime += delta
        resetFramePools()

        // 1. Dynamic Day / Night / Rain / Fog cycle every 100 points (GDD 3.3)
        updateWeatherAndLighting(world, delta)

        Gdx.gl.glViewport(0, 0, Gdx.graphics.width, Gdx.graphics.height)
        Gdx.gl.glClearColor(currentSky.r, currentSky.g, currentSky.b, 1f)
        Gdx.gl.glClear(GL20.GL_COLOR_BUFFER_BIT or GL20.GL_DEPTH_BUFFER_BIT)

        // 2. Origin-Relative Camera (eliminates 32-bit float precision jitter at Score > 10,000!)
        val originRow = floor(world.camera.focusRow).toInt()
        val relCamZ = -(world.camera.focusRow - originRow)
        val camX = world.camera.focusCol + world.camera.shakeX
        val camY = world.camera.shakeY
        val camZ = relCamZ + world.camera.shakeZ

        // Classic isometric-like 3/4 Crossy Road camera angle
        camera.position.set(camX + 4.8f, 11.8f + camY, camZ + 8.6f)
        camera.lookAt(camX, 0f, camZ - 1.2f)
        camera.up.set(0f, 1f, 0f)
        camera.update()

        // Position lantern around player during Night mode
        val pRelZ = -(world.player.renderRow - originRow)
        playerLantern.position.set(world.player.col, world.player.surfaceY + world.player.elevation + 1.4f, pRelZ)

        modelBatch.begin(camera)

        // 3. Render visible lanes (Viewport Culling)
        val minVisRow = originRow - 7
        val maxVisRow = originRow + 22
        val lanes = world.activeLanes
        for (i in 0 until lanes.size) {
            val lane = lanes[i]
            if (lane.row < minVisRow || lane.row > maxVisRow) continue
            renderLane(lane, originRow)
        }

        // 4. Render Ghost Replay racer if active
        if (ghostVisible) {
            val gInst = obtainInstance(models.ghostModel)
            val gZ = -(ghostRow - originRow)
            gInst.transform.setToTranslation(ghostCol, 0.36f + ghostElevation, gZ)
            modelBatch.render(gInst, environment)
        }

        // 5. Render Player, Drop Shadow, Aura/Shield/Magnet & Eagle
        renderPlayer(world, originRow)

        // 6. Extra 3D VFX (ParticleSystem3D & Weather rain/fog sheets)
        onRenderExtra3D?.invoke(modelBatch, environment, originRow, delta)

        modelBatch.end()
    }

    private fun updateWeatherAndLighting(world: GameWorld, delta: Float) {
        val palette = models.currentPalette
        val cycleIdx = if (!weatherEffectsEnabled) 0 else (world.player.score / 100) % 4
        currentWeather = when (cycleIdx) {
            1 -> WeatherMode.SUNSET_NIGHT
            2 -> WeatherMode.RAIN
            3 -> if (world.player.currentZone >= 4) WeatherMode.FOG else WeatherMode.DAY
            else -> WeatherMode.DAY
        }

        targetSky.set(palette.skyColor)
        tmpAmbient.set(palette.ambientColor)
        tmpSun.set(palette.sunColor)
        var lanternIntensity = 0f

        when (currentWeather) {
            WeatherMode.DAY -> Unit
            WeatherMode.SUNSET_NIGHT -> {
                targetSky.lerp(Color(0.06f, 0.09f, 0.22f, 1f), 0.78f)
                tmpAmbient.mul(0.45f, 0.48f, 0.70f, 1f)
                tmpSun.mul(0.38f, 0.42f, 0.65f, 1f)
                lanternIntensity = 6.5f
            }
            WeatherMode.RAIN -> {
                targetSky.lerp(Color(0.28f, 0.36f, 0.46f, 1f), 0.65f)
                tmpAmbient.mul(0.76f, 0.80f, 0.88f, 1f)
                tmpSun.mul(0.68f, 0.72f, 0.80f, 1f)
            }
            WeatherMode.FOG -> {
                targetSky.lerp(Color(0.72f, 0.78f, 0.84f, 1f), 0.72f)
                tmpAmbient.mul(0.85f, 0.88f, 0.92f, 1f)
            }
        }

        // Slow-Mo cool blue tint (GDD 5.1)
        if (world.player.isSlowMoActive) {
            targetSky.lerp(Color(0.18f, 0.48f, 0.85f, 1f), 0.35f)
        }

        val lerpRate = (delta * 2.0f).coerceIn(0f, 1f)
        currentSky.lerp(targetSky, lerpRate)
        ambientAttr.color.lerp(tmpAmbient, lerpRate)
        sunLight.color.lerp(tmpSun, lerpRate)
        playerLantern.intensity = MathUtils.lerp(playerLantern.intensity, lanternIntensity, lerpRate)
    }

    private fun renderLane(lane: LaneData, originRow: Int) {
        val z = -(lane.row - originRow).toFloat()

        // 1. Terrain Strip
        val stripModel = when (lane.type) {
            LaneType.SAFE -> if ((lane.row and 1) == 0) models.grassLightStrip else models.grassDarkStrip
            LaneType.ROAD -> models.roadStrip
            LaneType.EXPRESSWAY -> models.expresswayStrip
            LaneType.RIVER -> models.waterStrip
            LaneType.RAILROAD -> models.railStrip
            LaneType.ICE -> models.iceStrip
            LaneType.MUD -> models.mudStrip
        }
        val stripY = when (lane.type) {
            LaneType.RIVER -> GameConfig.SURFACE_RIVER_WATER_Y - 0.07f
            LaneType.RAILROAD -> 0f
            else -> lane.surfaceY() - 0.15f
        }
        val stripInst = obtainInstance(stripModel)
        stripInst.transform.setToTranslation(0f, stripY, z)
        modelBatch.render(stripInst, environment)

        // Road markings (dashed lines / curbs / median)
        if (lane.hasDashedLineBottom) {
            var dx = -12f
            while (dx <= 12f) {
                val dash = obtainInstance(models.roadDashModel)
                dash.transform.setToTranslation(dx, lane.surfaceY() + 0.01f, z + 0.50f)
                modelBatch.render(dash, environment)
                dx += 1.5f
            }
        }
        if (lane.hasCurbBottom) {
            val curb = obtainInstance(models.roadCurbModel)
            curb.transform.setToTranslation(0f, lane.surfaceY() + 0.03f, z + 0.48f)
            modelBatch.render(curb, environment)
        }
        if (lane.hasCurbTop) {
            val curb = obtainInstance(models.roadCurbModel)
            curb.transform.setToTranslation(0f, lane.surfaceY() + 0.03f, z - 0.48f)
            modelBatch.render(curb, environment)
        }
        if (lane.hasMedianBarrier) {
            val barrier = obtainInstance(models.medianBarrierModel)
            barrier.transform.setToTranslation(0f, lane.surfaceY() + 0.12f, z + 0.48f)
            modelBatch.render(barrier, environment)
        }

        // Time Attack Checkpoint Gate
        if (lane.isCheckpoint) {
            val arch = obtainInstance(models.checkpointArchModel)
            arch.transform.setToTranslation(0f, lane.surfaceY(), z)
            modelBatch.render(arch, environment)
        }

        // 2. Static Blockers (Trees, Rocks, Fences, Lamps)
        if (lane.type == LaneType.SAFE || lane.type == LaneType.ICE || lane.type == LaneType.MUD) {
            for (c in GameConfig.TERRAIN_MIN_COL..GameConfig.TERRAIN_MAX_COL) {
                val blocker = lane.getBlocker(c)
                if (blocker == StaticBlockerType.NONE) continue
                val bm = when (blocker) {
                    StaticBlockerType.TREE_1 -> models.tree1Model
                    StaticBlockerType.TREE_2 -> models.tree2Model
                    StaticBlockerType.TREE_3 -> models.tree3Model
                    StaticBlockerType.ROCK -> models.rockModel
                    StaticBlockerType.FENCE -> models.fenceModel
                    StaticBlockerType.LAMP_POST -> models.lampModel
                    StaticBlockerType.NONE -> continue
                }
                val inst = obtainInstance(bm)
                inst.transform.setToTranslation(c.toFloat(), lane.surfaceY(), z)
                modelBatch.render(inst, environment)
            }
        }

        // 3. Moving Entities (Vehicles, Logs, Turtles, Crocodiles, Lily Pads)
        val isNight = currentWeather == WeatherMode.SUNSET_NIGHT
        for (i in 0 until lane.entities.size) {
            val e = lane.entities[i]
            if (!e.active) continue
            if (e.kind == EntityKind.CRACKED_LILY && e.crackedSunk) continue
            if ((e.kind == EntityKind.TURTLE_2 || e.kind == EntityKind.TURTLE_3) && e.turtlePhase == TurtlePhase.SUBMERGED) {
                continue
            }

            val cx = e.centerX
            if (cx < -16f || cx > 16f) continue

            val entityModel = resolveEntityModel(e)
            val inst = obtainInstance(entityModel)

            var ey = if (e.kind.isPlatform) GameConfig.SURFACE_LOG_Y - 0.12f - e.buoyancyDip else lane.surfaceY()
            // Shaking cue for cracked lily pad or diving warning turtles
            var shakeOffsetX = 0f
            if (e.kind == EntityKind.CRACKED_LILY && e.crackedStanding) {
                shakeOffsetX = sin(elapsedTime * 42f) * 0.06f
                ey -= (e.crackedTimer / GameConfig.CRACKED_LILY_DURATION) * 0.14f
            } else if ((e.kind == EntityKind.TURTLE_2 || e.kind == EntityKind.TURTLE_3) && e.turtlePhase == TurtlePhase.WARNING) {
                ey -= abs(sin(elapsedTime * 16f)) * 0.12f
            } else if ((e.kind == EntityKind.TURTLE_2 || e.kind == EntityKind.TURTLE_3) && e.turtlePhase == TurtlePhase.SURFACING) {
                ey -= 0.15f
            }

            val rotY = if (e.dir < 0) 180f else 0f
            inst.transform.setToTranslation(cx + shakeOffsetX, ey, z).rotate(0f, 1f, 0f, rotY)
            modelBatch.render(inst, environment)

            // Drop shadow under vehicles
            if (e.kind.isVehicle) {
                val shadow = obtainInstance(models.shadowDiscModel)
                shadow.transform.setToTranslation(cx, lane.surfaceY() + 0.015f, z).scale(e.width * 1.15f, 1f, 1.05f)
                modelBatch.render(shadow, environment)

                // Nighttime 3D Headlight Cone (GDD 3.3)
                if (isNight) {
                    val cone = obtainInstance(models.headlightConeModel)
                    val frontX = if (e.dir > 0) e.x + e.width + 0.95f else e.x - 0.95f
                    val coneRotZ = if (e.dir > 0) 90f else -90f
                    cone.transform.setToTranslation(frontX, lane.surfaceY() + 0.25f, z).rotate(0f, 0f, 1f, coneRotZ)
                    modelBatch.render(cone, environment)
                }
            }
        }

        // 4. Railroad Signals & Passing Train
        if (lane.type == LaneType.RAILROAD) {
            val blinkA = ((elapsedTime * 8f).toInt() and 1) == 0
            val signalModel = when {
                lane.trainState == TrainState.IDLE || lane.trainState == TrainState.COOLDOWN -> models.railSignalIdleModel
                colorblindMode -> models.railSignalColorblindModel
                blinkA -> models.railSignalWarnAModel
                else -> models.railSignalWarnBModel
            }
            val leftSig = obtainInstance(signalModel)
            leftSig.transform.setToTranslation(GameConfig.PLAYABLE_MIN_COL - 0.8f, 0f, z + 0.42f)
            modelBatch.render(leftSig, environment)

            val rightSig = obtainInstance(signalModel)
            rightSig.transform.setToTranslation(GameConfig.PLAYABLE_MAX_COL + 0.8f, 0f, z + 0.42f)
            modelBatch.render(rightSig, environment)

            if (lane.trainState == TrainState.PASSING) {
                val trainInst = obtainInstance(models.trainModel)
                val trainCenter = lane.trainX + lane.trainLength * 0.5f
                trainInst.transform.setToTranslation(trainCenter, 0f, z).scale(lane.trainLength, 1f, 1f)
                modelBatch.render(trainInst, environment)
            }
        }

        // 5. Collectibles (spinning & bobbing)
        for (i in 0 until lane.collectibles.size) {
            val item = lane.collectibles[i]
            if (!item.active || item.collected) continue
            val cm = models.collectibleModels[item.type] ?: continue
            val inst = obtainInstance(cm)
            val bobY = 0.28f + sin(item.bobPhase) * 0.10f
            val baseY = if (lane.type == LaneType.RIVER) GameConfig.SURFACE_LOG_Y else lane.surfaceY()
            val rotDeg = (elapsedTime * 110f + item.row * 35f) % 360f
            inst.transform.setToTranslation(item.col, baseY + bobY, z)
                .rotate(0f, 1f, 0f, rotDeg)
                .rotate(1f, 0f, 0f, if (item.type == CollectibleType.COIN || item.type == CollectibleType.RED_COIN) 90f else 0f)
            modelBatch.render(inst, environment)
        }
    }

    private fun resolveEntityModel(e: LaneEntity): Model = when (e.kind) {
        EntityKind.BIKE, EntityKind.SEDAN, EntityKind.VAN, EntityKind.TRUCK, EntityKind.POLICE ->
            models.getVehicleModel(e.kind, e.colorVariant)
        EntityKind.LOG_SHORT -> models.logShortModel
        EntityKind.LOG_MEDIUM -> models.logMedModel
        EntityKind.LOG_LONG -> models.logLongModel
        EntityKind.LILY_PAD -> models.lilyPadModel
        EntityKind.CRACKED_LILY -> models.crackedLilyModel
        EntityKind.TURTLE_2 -> if (e.turtlePhase == TurtlePhase.WARNING) models.turtleWarn2Model else models.turtle2Model
        EntityKind.TURTLE_3 -> if (e.turtlePhase == TurtlePhase.WARNING) models.turtleWarn3Model else models.turtle3Model
        EntityKind.CROCODILE -> if (e.crocMouthOpen) models.crocOpenModel else models.crocClosedModel
        EntityKind.TRAIN -> models.trainModel
    }

    private fun renderPlayer(world: GameWorld, originRow: Int) {
        val p = world.player
        // Invincibility blink feedback (skip every other brief frame slice)
        val blinkSkip = p.invincibleTimer > 0f && ((elapsedTime * 18f).toInt() and 1) == 0

        val bumpScale = if (p.bumpTimer > 0f) sin((p.bumpTimer / GameConfig.BUMP_ANIM_DURATION) * MathUtils.PI) else 0f
        val px = p.col + p.bumpDirCol * bumpScale
        val pz = -(p.renderRow + p.bumpDirRow * bumpScale - originRow)
        val py = p.surfaceY + p.elevation

        // Drop Shadow directly underneath player on ground surface (GDD 9.1: scale = 1 - 0.35 * (z / H_max))
        if (p.deathCause != DeathCause.WATER && p.deathCause != DeathCause.OUT_OF_BOUNDS) {
            val shadowScale = (1f - 0.35f * (p.elevation / GameConfig.HOP_MAX_HEIGHT).coerceIn(0f, 1.5f)).coerceAtLeast(0.42f)
            val shadow = obtainInstance(models.shadowDiscModel)
            shadow.transform.setToTranslation(px, p.surfaceY + 0.02f, pz).scale(shadowScale, 1f, shadowScale)
            modelBatch.render(shadow, environment)
        }

        if (!blinkSkip) {
            val charModel = models.getCharacterModel(selectedCharacterId)
            val pInst = obtainInstance(charModel)
            pInst.transform.setToTranslation(px, py, pz)
                .rotate(0f, 1f, 0f, p.facing.yawDeg)
                .scale(p.scaleX, p.scaleY, p.scaleZ)
            modelBatch.render(pInst, environment)
        }

        // Active Bubble Shield sphere
        if (p.hasShield) {
            val shield = obtainInstance(models.shieldBubbleModel)
            val pulse = 1.0f + sin(elapsedTime * 6f) * 0.05f
            shield.transform.setToTranslation(px, py + 0.42f, pz).scale(pulse, pulse, pulse)
            modelBatch.render(shield, environment)
        }

        // Active Coin Magnet magnetic field ring
        if (p.isMagnetActive) {
            val ring = obtainInstance(models.magnetRingModel)
            val rScale = (p.magnetRadius / 2.2f) * (0.94f + sin(elapsedTime * 7f) * 0.06f)
            ring.transform.setToTranslation(px, p.surfaceY + 0.05f, pz).scale(rScale, 1f, rScale)
            modelBatch.render(ring, environment)
        }

        // Active Fever golden halo
        if (p.isFeverActive) {
            val aura = obtainInstance(models.feverAuraModel)
            val fScale = 1.0f + sin(elapsedTime * 12f) * 0.10f
            aura.transform.setToTranslation(px, p.surfaceY + 0.07f, pz).scale(fScale, 1f, fScale)
            modelBatch.render(aura, environment)
        }

        // Eagle swooping down on timeout / bottom-edge death
        if ((p.deathCause == DeathCause.EAGLE_CAMERA || p.deathCause == DeathCause.EAGLE_IDLE) && world.eagleProgress > 0f) {
            val t = world.eagleProgress
            val eagleZ = pz - 12f * (1f - t) + 12f * (t - 0.5f).coerceAtLeast(0f) * 1.4f
            val eagleY = 1.2f + abs(t - 0.48f) * 14f
            val eagle = obtainInstance(models.eagleModel)
            eagle.transform.setToTranslation(px, eagleY, eagleZ)
            modelBatch.render(eagle, environment)
        }
    }

    override fun dispose() {
        modelBatch.dispose()
        models.dispose()
    }
}
