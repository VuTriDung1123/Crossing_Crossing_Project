package io.github.vutridung1123.render

import com.badlogic.gdx.graphics.Color
import com.badlogic.gdx.graphics.g3d.Environment
import com.badlogic.gdx.graphics.g3d.ModelBatch
import com.badlogic.gdx.graphics.g3d.ModelInstance
import com.badlogic.gdx.graphics.g3d.attributes.ColorAttribute
import com.badlogic.gdx.math.MathUtils
import io.github.vutridung1123.sim.model.GameConfig

/**
 * Zero-allocation pooled 3D Voxel Particle System (300 particles + 48 water ripples + rain streaks).
 * Implements GDD 9.1 VFX: grass dust, log ripples, water crown splash, hit feathers/pixels,
 * coin sparkles, fever trail, and weather rain drops.
 */
class ParticleSystem3D(private val models: VoxelModelLibrary) {
    private class Particle(model: com.badlogic.gdx.graphics.g3d.Model) {
        val instance = ModelInstance(model)
        val colorAttr = ColorAttribute.createDiffuse(Color.WHITE)
        var x = 0f
        var y = 0f
        var row = 0f
        var vx = 0f
        var vy = 0f
        var vRow = 0f
        var gravity = 14f
        var life = 0f
        var maxLife = 0.5f
        var scale = 1f
        var active = false

        init {
            instance.materials.get(0).set(colorAttr)
        }
    }

    private class Ripple(model: com.badlogic.gdx.graphics.g3d.Model) {
        val instance = ModelInstance(model)
        var x = 0f
        var y = 0f
        var row = 0f
        var life = 0f
        var maxLife = 0.55f
        var maxScale = 2.0f
        var active = false
    }

    private var particles = Array(300) { Particle(models.particleCubeModel) }
    private var ripples = Array(48) { Ripple(models.rippleRingModel) }
    private var particleCursor = 0
    private var rippleCursor = 0
    private var rainAccumulator = 0f

    fun rebuildInstances() {
        particles = Array(300) { Particle(models.particleCubeModel) }
        ripples = Array(48) { Ripple(models.rippleRingModel) }
        particleCursor = 0
        rippleCursor = 0
    }

    fun clear() {
        for (p in particles) p.active = false
        for (r in ripples) r.active = false
    }

    fun emitGrassDust(col: Float, row: Int, trailColor: Color = Color(0.92f, 0.95f, 0.85f, 1f)) {
        repeat(5) {
            spawn(
                x = col + MathUtils.random(-0.22f, 0.22f),
                y = 0.08f,
                row = row.toFloat() + MathUtils.random(-0.2f, 0.2f),
                vx = MathUtils.random(-1.4f, 1.4f),
                vy = MathUtils.random(1.2f, 2.8f),
                vRow = MathUtils.random(-1.4f, 1.4f),
                gravity = 10f,
                life = MathUtils.random(0.22f, 0.40f),
                scale = MathUtils.random(0.6f, 1.0f),
                color = trailColor
            )
        }
    }

    fun emitLogRipple(col: Float, row: Int) {
        spawnRipple(col, GameConfig.SURFACE_RIVER_WATER_Y + 0.04f, row.toFloat(), maxScale = 2.1f, duration = 0.55f)
    }

    fun emitWaterSplash(col: Float, row: Int) {
        spawnRipple(col, GameConfig.SURFACE_RIVER_WATER_Y + 0.05f, row.toFloat(), maxScale = 3.0f, duration = 0.70f)
        spawnRipple(col, GameConfig.SURFACE_RIVER_WATER_Y + 0.06f, row.toFloat(), maxScale = 2.0f, duration = 0.45f)
        repeat(18) { i ->
            val angle = (i / 18f) * MathUtils.PI2
            val spd = MathUtils.random(1.6f, 3.2f)
            spawn(
                x = col,
                y = GameConfig.SURFACE_RIVER_WATER_Y + 0.10f,
                row = row.toFloat(),
                vx = MathUtils.cos(angle) * spd,
                vy = MathUtils.random(3.5f, 6.2f),
                vRow = MathUtils.sin(angle) * spd,
                gravity = 16f,
                life = MathUtils.random(0.45f, 0.75f),
                scale = MathUtils.random(0.8f, 1.5f),
                color = if (i % 2 == 0) Color.valueOf("90e0ef") else Color.WHITE
            )
        }
    }

    fun emitCrashBurst(col: Float, row: Int, launchVelX: Float) {
        val dirSign = if (launchVelX >= 0f) 1f else -1f
        repeat(24) { i ->
            spawn(
                x = col + MathUtils.random(-0.25f, 0.25f),
                y = 0.35f + MathUtils.random(0f, 0.3f),
                row = row.toFloat() + MathUtils.random(-0.25f, 0.25f),
                vx = dirSign * MathUtils.random(2.5f, 7.5f) + MathUtils.random(-1.5f, 1.5f),
                vy = MathUtils.random(2.2f, 5.8f),
                vRow = MathUtils.random(-2.5f, 2.5f),
                gravity = 14f,
                life = MathUtils.random(0.45f, 0.85f),
                scale = MathUtils.random(0.9f, 1.6f),
                color = if (i % 3 == 0) Color.WHITE else if (i % 3 == 1) Color.valueOf("ffbe0b") else Color.valueOf("ff595e")
            )
        }
    }

    fun emitCoinSparkle(col: Float, row: Int, isRed: Boolean) {
        val c = if (isRed) Color.valueOf("ff2a55") else Color.valueOf("ffd700")
        repeat(10) {
            spawn(
                x = col,
                y = 0.45f,
                row = row.toFloat(),
                vx = MathUtils.random(-2.0f, 2.0f),
                vy = MathUtils.random(2.5f, 5.0f),
                vRow = MathUtils.random(-2.0f, 2.0f),
                gravity = 11f,
                life = MathUtils.random(0.30f, 0.55f),
                scale = MathUtils.random(0.7f, 1.2f),
                color = c
            )
        }
    }

    fun emitPowerUpBurst(col: Float, row: Int, color: Color = Color.valueOf("48cae4")) {
        repeat(16) { i ->
            val a = (i / 16f) * MathUtils.PI2
            spawn(
                x = col,
                y = 0.5f,
                row = row.toFloat(),
                vx = MathUtils.cos(a) * 3.0f,
                vy = MathUtils.random(2.5f, 4.8f),
                vRow = MathUtils.sin(a) * 3.0f,
                gravity = 9f,
                life = 0.55f,
                scale = 1.25f,
                color = color
            )
        }
    }

    fun emitRain(focusCol: Float, focusRow: Float, dt: Float) {
        rainAccumulator += dt * 75f
        val count = rainAccumulator.toInt().coerceAtMost(8)
        rainAccumulator -= count
        repeat(count) {
            spawn(
                x = focusCol + MathUtils.random(-11f, 11f),
                y = 8.5f,
                row = focusRow + MathUtils.random(-5f, 16f),
                vx = -1.8f,
                vy = -18f,
                vRow = -1.0f,
                gravity = 0f,
                life = 0.52f,
                scale = 0.55f,
                color = Color(0.76f, 0.88f, 1.0f, 1f)
            )
        }
    }

    private fun spawn(
        x: Float,
        y: Float,
        row: Float,
        vx: Float,
        vy: Float,
        vRow: Float,
        gravity: Float,
        life: Float,
        scale: Float,
        color: Color
    ) {
        val p = particles[particleCursor]
        particleCursor = (particleCursor + 1) % particles.size
        p.x = x
        p.y = y
        p.row = row
        p.vx = vx
        p.vy = vy
        p.vRow = vRow
        p.gravity = gravity
        p.life = life
        p.maxLife = life
        p.scale = scale
        p.colorAttr.color.set(color)
        p.active = true
    }

    private fun spawnRipple(x: Float, y: Float, row: Float, maxScale: Float, duration: Float) {
        val r = ripples[rippleCursor]
        rippleCursor = (rippleCursor + 1) % ripples.size
        r.x = x
        r.y = y
        r.row = row
        r.life = duration
        r.maxLife = duration
        r.maxScale = maxScale
        r.active = true
    }

    fun updateAndRender(batch: ModelBatch, env: Environment, originRow: Int, dt: Float) {
        for (i in particles.indices) {
            val p = particles[i]
            if (!p.active) continue
            p.life -= dt
            if (p.life <= 0f) {
                p.active = false
                continue
            }
            p.vy -= p.gravity * dt
            p.x += p.vx * dt
            p.y += p.vy * dt
            p.row += p.vRow * dt
            if (p.y < -0.35f) {
                p.y = -0.35f
                p.vy *= -0.2f
            }
            val frac = (p.life / p.maxLife).coerceIn(0f, 1f)
            val s = p.scale * frac
            val z = -(p.row - originRow)
            p.instance.transform.setToTranslation(p.x, p.y, z).scale(s, s, s)
            batch.render(p.instance, env)
        }

        for (i in ripples.indices) {
            val r = ripples[i]
            if (!r.active) continue
            r.life -= dt
            if (r.life <= 0f) {
                r.active = false
                continue
            }
            val progress = 1f - (r.life / r.maxLife).coerceIn(0f, 1f)
            val s = 0.4f + progress * r.maxScale
            val z = -(r.row - originRow)
            r.instance.transform.setToTranslation(r.x, r.y, z).scale(s, 1f, s)
            batch.render(r.instance, env)
        }
    }
}
