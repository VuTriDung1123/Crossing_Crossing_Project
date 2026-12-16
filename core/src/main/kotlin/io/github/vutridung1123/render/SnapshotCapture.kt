package io.github.vutridung1123.render

import com.badlogic.gdx.Gdx
import com.badlogic.gdx.graphics.Pixmap
import com.badlogic.gdx.graphics.PixmapIO
import com.badlogic.gdx.graphics.Texture
import com.badlogic.gdx.utils.Disposable
import com.badlogic.gdx.utils.ScreenUtils

/**
 * Captures a single crisp Polaroid PNG Death Snapshot at the exact moment of impact (GDD 7.2 + Plan 3.6).
 * Zero continuous background overhead — runs once on death before Game Over UI is drawn!
 */
class SnapshotCapture : Disposable {
    var latestTexture: Texture? = null
        private set
    var latestSavedPath: String? = null
        private set

    fun captureCurrentFrame() {
        try {
            val w = Gdx.graphics.backBufferWidth
            val h = Gdx.graphics.backBufferHeight
            if (w <= 0 || h <= 0) return

            val full = ScreenUtils.getFrameBufferPixmap(0, 0, w, h)
            // Crop square-ish center region and flip vertically (OpenGL origin is bottom-left)
            val cropSize = minOf(w, h)
            val startX = (w - cropSize) / 2
            val startY = (h - cropSize) / 2
            val targetSize = 256
            val thumb = Pixmap(targetSize, targetSize, Pixmap.Format.RGBA8888)
            for (ty in 0 until targetSize) {
                val srcY = startY + ((targetSize - 1 - ty) * cropSize) / targetSize
                for (tx in 0 until targetSize) {
                    val srcX = startX + (tx * cropSize) / targetSize
                    thumb.drawPixel(tx, ty, full.getPixel(srcX, srcY))
                }
            }
            full.dispose()

            latestTexture?.dispose()
            latestTexture = Texture(thumb).apply {
                setFilter(Texture.TextureFilter.Linear, Texture.TextureFilter.Linear)
            }

            // Persist PNG locally for Share button
            val outHandle = Gdx.files.local("save/death_snapshot.png")
            outHandle.parent().mkdirs()
            PixmapIO.writePNG(outHandle, thumb)
            latestSavedPath = outHandle.file().absolutePath
            thumb.dispose()
        } catch (_: Exception) {
            // Safe fallback on headless/restricted contexts
        }
    }

    override fun dispose() {
        latestTexture?.dispose()
        latestTexture = null
    }
}
