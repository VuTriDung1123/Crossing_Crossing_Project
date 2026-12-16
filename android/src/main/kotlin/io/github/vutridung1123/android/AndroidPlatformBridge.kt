package io.github.vutridung1123.android

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.view.View
import io.github.vutridung1123.platform.*
import java.io.File

class AndroidHapticService(private val context: Context) : HapticService {
    override var enabled: Boolean = true

    @Suppress("DEPRECATION")
    private fun getVibrator(): Vibrator? {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val vm = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
            vm?.defaultVibrator
        } else {
            context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
    }

    @Suppress("DEPRECATION")
    override fun trigger(pattern: HapticPattern) {
        if (!enabled) return
        val vibrator = getVibrator() ?: return
        if (!vibrator.hasVibrator()) return
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                when (pattern) {
                    HapticPattern.LIGHT_HOP -> vibrator.vibrate(VibrationEffect.createOneShot(10L, 90))
                    HapticPattern.MEDIUM_IMPACT -> vibrator.vibrate(VibrationEffect.createOneShot(20L, 160))
                    HapticPattern.TRAIN_WARNING -> vibrator.vibrate(
                        VibrationEffect.createWaveform(longArrayOf(0L, 25L, 60L, 25L), intArrayOf(0, 180, 0, 180), -1)
                    )
                    HapticPattern.HEAVY_DEATH -> vibrator.vibrate(VibrationEffect.createOneShot(60L, 255))
                }
            } else {
                when (pattern) {
                    HapticPattern.LIGHT_HOP -> vibrator.vibrate(10L)
                    HapticPattern.MEDIUM_IMPACT -> vibrator.vibrate(20L)
                    HapticPattern.TRAIN_WARNING -> vibrator.vibrate(longArrayOf(0L, 25L, 60L, 25L), -1)
                    HapticPattern.HEAVY_DEATH -> vibrator.vibrate(60L)
                }
            }
        } catch (_: SecurityException) {
            // Permission may be restricted on some custom ROMs
        }
    }
}

class AndroidSafeAreaProvider(private val rootViewProvider: () -> View?) : SafeAreaProvider {
    override fun getInsets(): SafeAreaInsets {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return SafeAreaInsets()
        val view = rootViewProvider() ?: return SafeAreaInsets()
        val cutout = view.rootWindowInsets?.displayCutout ?: return SafeAreaInsets()
        return SafeAreaInsets(
            top = cutout.safeInsetTop.toFloat(),
            bottom = cutout.safeInsetBottom.toFloat(),
            left = cutout.safeInsetLeft.toFloat(),
            right = cutout.safeInsetRight.toFloat()
        )
    }
}

class AndroidShareService(private val context: Context) : ShareService {
    override fun shareSnapshot(imagePath: String, caption: String): Boolean {
        return try {
            val file = File(imagePath)
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = if (file.exists()) "image/png" else "text/plain"
                putExtra(Intent.EXTRA_TEXT, caption)
                if (file.exists()) {
                    putExtra(Intent.EXTRA_STREAM, Uri.fromFile(file))
                }
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(Intent.createChooser(intent, "Share Crossy Journey"))
            true
        } catch (_: Exception) {
            false
        }
    }
}

object AndroidPlatformBridge {
    fun create(context: Context, rootViewProvider: () -> View?): PlatformBridge = PlatformBridge(
        haptics = AndroidHapticService(context),
        safeArea = AndroidSafeAreaProvider(rootViewProvider),
        storage = GdxLocalStorageService(),
        ads = SimulatedAdsService(),
        iap = SimulatedIapService(),
        analytics = ConsoleAnalyticsService(),
        leaderboard = LocalLeaderboardService(),
        cloudSave = LocalCloudSaveService(),
        share = AndroidShareService(context),
        isMobile = true
    )
}
