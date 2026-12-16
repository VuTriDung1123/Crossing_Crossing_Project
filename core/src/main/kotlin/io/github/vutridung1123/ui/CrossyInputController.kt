package io.github.vutridung1123.ui

import com.badlogic.gdx.Gdx
import com.badlogic.gdx.Input
import com.badlogic.gdx.InputAdapter
import io.github.vutridung1123.sim.state.MoveDir
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.sqrt

/**
 * Unified Desktop + Mobile Input Controller (GDD 2.1):
 * - Keyboard: W/Up/Space, S/Down, A/Left, D/Right, Hold-to-Charge, ESC/P Pause, F9 Aspect Toggle (Desktop)
 * - Touch: Single-pointer lock (blocks multi-touch glitches), 24dp or 4% screen-width deadzone,
 *   Hold-to-Charge on touchDown, instant Swipe when crossing threshold or Tap=UP on release.
 */
class CrossyInputController(
    private val onMove: (MoveDir) -> Unit,
    private val onHoldStart: () -> Unit,
    private val onHoldCancel: () -> Unit,
    private val onPausePressed: () -> Unit,
    private val onToggleDesktopPortrait: () -> Unit = {}
) : InputAdapter() {

    private var activePointer = -1
    private var downX = 0f
    private var downY = 0f
    private var swipeConsumed = false
    private var heldKeyCode = -1

    private fun swipeDeadzonePx(): Float {
        val dp24 = 24f * Gdx.graphics.density.coerceAtLeast(1f)
        val pct4 = Gdx.graphics.width * 0.04f
        return max(dp24, pct4)
    }

    override fun keyDown(keycode: Int): Boolean {
        when (keycode) {
            Input.Keys.ESCAPE, Input.Keys.P, Input.Keys.BACK -> {
                onPausePressed()
                return true
            }
            Input.Keys.F9 -> {
                onToggleDesktopPortrait()
                return true
            }
            Input.Keys.W, Input.Keys.UP, Input.Keys.SPACE,
            Input.Keys.S, Input.Keys.DOWN,
            Input.Keys.A, Input.Keys.LEFT,
            Input.Keys.D, Input.Keys.RIGHT -> {
                // Single active direction key prevents accidental diagonal spam
                if (heldKeyCode == -1) {
                    heldKeyCode = keycode
                    onHoldStart()
                }
                return true
            }
        }
        return false
    }

    override fun keyUp(keycode: Int): Boolean {
        val dir = keyToDir(keycode) ?: return false
        if (heldKeyCode == keycode) {
            heldKeyCode = -1
        }
        onMove(dir)
        return true
    }

    private fun keyToDir(keycode: Int): MoveDir? = when (keycode) {
        Input.Keys.W, Input.Keys.UP, Input.Keys.SPACE -> MoveDir.UP
        Input.Keys.S, Input.Keys.DOWN -> MoveDir.DOWN
        Input.Keys.A, Input.Keys.LEFT -> MoveDir.LEFT
        Input.Keys.D, Input.Keys.RIGHT -> MoveDir.RIGHT
        else -> null
    }

    override fun touchDown(screenX: Int, screenY: Int, pointer: Int, button: Int): Boolean {
        // Ignore secondary fingers (QA Edge Case #3: multi-touch protection)
        if (activePointer != -1) return true
        activePointer = pointer
        downX = screenX.toFloat()
        downY = screenY.toFloat()
        swipeConsumed = false
        onHoldStart()
        return true
    }

    override fun touchDragged(screenX: Int, screenY: Int, pointer: Int): Boolean {
        if (pointer != activePointer || swipeConsumed) return false
        val dx = screenX - downX
        val dy = screenY - downY
        val dist = sqrt(dx * dx + dy * dy)
        if (dist >= swipeDeadzonePx()) {
            swipeConsumed = true
            val dir = if (abs(dx) > abs(dy)) {
                if (dx > 0f) MoveDir.RIGHT else MoveDir.LEFT
            } else {
                // Screen Y grows downward: negative dy = swipe up!
                if (dy < 0f) MoveDir.UP else MoveDir.DOWN
            }
            onMove(dir)
        }
        return true
    }

    override fun touchUp(screenX: Int, screenY: Int, pointer: Int, button: Int): Boolean {
        if (pointer != activePointer) return false
        activePointer = -1
        if (!swipeConsumed) {
            // Short tap anywhere => Jump Forward (GDD 2.1)
            onMove(MoveDir.UP)
        }
        swipeConsumed = false
        return true
    }

    override fun touchCancelled(screenX: Int, screenY: Int, pointer: Int, button: Int): Boolean {
        if (pointer != activePointer) return false
        activePointer = -1
        swipeConsumed = false
        onHoldCancel()
        return true
    }

    fun resetState() {
        activePointer = -1
        swipeConsumed = false
        heldKeyCode = -1
    }
}
