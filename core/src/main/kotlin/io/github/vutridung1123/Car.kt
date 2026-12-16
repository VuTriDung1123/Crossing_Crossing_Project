package io.github.vutridung1123

import com.badlogic.gdx.graphics.Color
import com.badlogic.gdx.graphics.g3d.Environment
import com.badlogic.gdx.graphics.g3d.Model
import com.badlogic.gdx.graphics.g3d.ModelBatch
import com.badlogic.gdx.graphics.g3d.ModelInstance
import com.badlogic.gdx.graphics.g3d.attributes.ColorAttribute
import com.badlogic.gdx.math.Vector3
import com.badlogic.gdx.math.collision.BoundingBox

class Car(model: Model, x: Float, z: Float, var speed: Float) {
    private val instance: ModelInstance = ModelInstance(model)
    val position = Vector3(x, 0.5f, z)
    private val bounds = BoundingBox()

    init {
        instance.transform.setToTranslation(position)
    }

    fun init(x: Float, z: Float, s: Float) {
        speed = s
        position.set(x, 0.5f, z)
        instance.transform.setToTranslation(position)
    }

    // --- SỬA HÀM UPDATE: CẦN BIẾT VỊ TRÍ NGƯỜI CHƠI ---
    fun update(delta: Float, playerX: Float) {
        position.x += speed * delta

        // Logic Vô Tận:
        // Nếu xe chạy quá xa người chơi (vượt quá tầm nhìn 30m),
        // cho nó "dịch chuyển tức thời" về phía bên kia để chạy lại.
        // Tạo cảm giác xe cộ luôn đông đúc quanh bạn dù bạn đi tới đâu.
        if (speed > 0) {
            if (position.x > playerX + 35f) position.x = playerX - 35f
        } else {
            if (position.x < playerX - 35f) position.x = playerX + 35f
        }

        instance.transform.setToTranslation(position)
    }

    fun checkCollision(playerBounds: BoundingBox): Boolean {
        instance.calculateBoundingBox(bounds)
        bounds.mul(instance.transform)
        
        // Bỏ qua trục Y
        bounds.min.y = -10f
        bounds.max.y = 10f
        
        return bounds.intersects(playerBounds)
    }

    fun setColor(color: Color) {
        instance.materials.get(0).set(ColorAttribute.createDiffuse(color))
    }

    fun render(batch: ModelBatch, env: Environment) {
        batch.render(instance, env)
    }
}
