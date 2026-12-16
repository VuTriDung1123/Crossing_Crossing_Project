package io.github.vutridung1123.android

import android.os.Bundle
import com.badlogic.gdx.backends.android.AndroidApplication
import com.badlogic.gdx.backends.android.AndroidApplicationConfiguration
import io.github.vutridung1123.CrossyJourneyGame

/** Launches the Android application. */
class AndroidLauncher : AndroidApplication() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val bridge = AndroidPlatformBridge.create(this) {
            window?.decorView
        }
        initialize(
            CrossyJourneyGame(bridge),
            AndroidApplicationConfiguration().apply {
                useImmersiveMode = true
                numSamples = 2
            }
        )
    }
}
