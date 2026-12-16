@file:JvmName("Lwjgl3Launcher")

package io.github.vutridung1123.lwjgl3

import com.badlogic.gdx.backends.lwjgl3.Lwjgl3Application
import com.badlogic.gdx.backends.lwjgl3.Lwjgl3ApplicationConfiguration
import io.github.vutridung1123.CrossyJourneyGame
import io.github.vutridung1123.platform.DefaultPlatformBridge

/** Launches the desktop (LWJGL3) application. */
fun main() {
    if (StartupHelper.startNewJvmIfRequired()) return
    Lwjgl3Application(
        CrossyJourneyGame(DefaultPlatformBridge.createDesktop()),
        Lwjgl3ApplicationConfiguration().apply {
            setTitle("Crossy Journey")
            useVsync(true)
            setForegroundFPS(Lwjgl3ApplicationConfiguration.getDisplayMode().refreshRate + 1)
            setWindowedMode(1280, 720)
            setWindowIcon(*(arrayOf(128, 64, 32, 16).map { "libgdx$it.png" }.toTypedArray()))
            setOpenGLEmulation(Lwjgl3ApplicationConfiguration.GLEmulation.ANGLE_GLES20, 0, 0)
        }
    )
}
