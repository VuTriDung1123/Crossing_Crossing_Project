package io.github.vutridung1123

import com.badlogic.gdx.ApplicationAdapter
import com.badlogic.gdx.Gdx
import com.badlogic.gdx.Input
import com.badlogic.gdx.InputMultiplexer
import com.badlogic.gdx.graphics.Color
import com.badlogic.gdx.scenes.scene2d.Stage
import com.badlogic.gdx.utils.viewport.ExtendViewport
import io.github.vutridung1123.meta.economy.CharacterCatalog
import io.github.vutridung1123.meta.economy.GachaAndShopService
import io.github.vutridung1123.meta.modes.DailyChallengeProvider
import io.github.vutridung1123.meta.monetization.AdPacingPolicy
import io.github.vutridung1123.meta.progression.RetentionEngine
import io.github.vutridung1123.meta.replay.GhostPlayer
import io.github.vutridung1123.meta.replay.InputRecorder
import io.github.vutridung1123.meta.replay.ReplayRecord
import io.github.vutridung1123.meta.save.SaveData
import io.github.vutridung1123.meta.save.SaveManager
import io.github.vutridung1123.platform.*
import io.github.vutridung1123.render.AudioManager
import io.github.vutridung1123.render.ParticleSystem3D
import io.github.vutridung1123.render.SnapshotCapture
import io.github.vutridung1123.render.WeatherMode
import io.github.vutridung1123.render.WorldRenderer
import io.github.vutridung1123.sim.engine.FixedStepLoop
import io.github.vutridung1123.sim.engine.GameEventType
import io.github.vutridung1123.sim.model.LaneType
import io.github.vutridung1123.sim.state.*
import io.github.vutridung1123.sim.world.GameWorld
import io.github.vutridung1123.ui.*

/**
 * Complete Crossy Journey Application orchestrating all 6 layers:
 * - sim/ (60Hz Pure Kotlin GameWorld + ChunkGenerator + SolvabilityValidator)
 * - render/ (Origin-Relative 3D Voxel Renderer + ParticleSystem3D + Weather + Snapshot + Adaptive Audio)
 * - meta/ (AES-256/HMAC-SHA256 SaveManager, Gacha/Pity, 27 Characters/Biomes, Quests/SeasonPass/League, Ghost Replay, AdPacing)
 * - ui/ (Instant-Play Menu, Polaroid GameOver, 6 Modal Screens, VI/EN/JP FreeType Localization, Safe Area)
 * - platform/ (Android & Desktop Hardware/Ads/IAP/Cloud/Analytics Services)
 */
class CrossyJourneyGame(
    private val platform: PlatformBridge = DefaultPlatformBridge.createDesktop()
) : ApplicationAdapter(), UiCallbacks {

    private lateinit var world: GameWorld
    private lateinit var renderer: WorldRenderer
    private lateinit var particles: ParticleSystem3D
    private lateinit var audio: AudioManager
    private lateinit var snapshot: SnapshotCapture
    private lateinit var fixedLoop: FixedStepLoop

    private lateinit var saveManager: SaveManager
    private lateinit var saveData: SaveData
    private lateinit var shopService: GachaAndShopService
    private lateinit var retention: RetentionEngine
    private lateinit var adPacing: AdPacingPolicy
    private lateinit var inputRecorder: InputRecorder
    private lateinit var ghostPlayer: GhostPlayer

    private lateinit var theme: UiTheme
    private lateinit var i18n: Localization
    private lateinit var stage: Stage
    private lateinit var ui: GameUiController
    private lateinit var inputController: CrossyInputController

    private var lastPhase: GamePhase = GamePhase.MENU
    private var desktopPortraitMode: Boolean = false
    private var sessionPlaySeconds: Float = 0f
    private var runFeverTriggers: Int = 0
    private var currentRunMode: GameMode = GameMode.CLASSIC
    private var currentRunModifier: DailyModifier = DailyModifier.NONE
    private var currentRunFtue: Boolean = false
    private var pendingDeathSnapshot: Boolean = false

    companion object {
        private const val GHOST_STORAGE_KEY = "pb_ghost_replay_v1"
    }

    override fun create() {
        Gdx.input.setCatchKey(Input.Keys.BACK, true)

        saveManager = SaveManager(platform.storage)
        saveData = saveManager.load()
        shopService = GachaAndShopService()
        retention = RetentionEngine()
        retention.refreshQuestsIfNeeded(saveData)
        adPacing = AdPacingPolicy()
        inputRecorder = InputRecorder()
        ghostPlayer = GhostPlayer()

        world = GameWorld()
        world.onAcceptedMove = { tick, dir -> inputRecorder.record(tick, dir) }

        renderer = WorldRenderer()
        particles = ParticleSystem3D(renderer.models)
        audio = AudioManager()
        snapshot = SnapshotCapture()
        fixedLoop = FixedStepLoop()

        theme = UiTheme()
        i18n = Localization(saveData.settings.language)
        theme.loadFontsForLocale(saveData.settings.language)
        stage = Stage(ExtendViewport(540f, 960f))
        ui = GameUiController(stage, theme, i18n, platform, shopService, retention, this)
        ui.hasSavedGhostReplay = platform.storage.readString(GHOST_STORAGE_KEY) != null

        applySettingsAndSelectedCharacter()

        renderer.onRenderExtra3D = { batch, env, originRow, dt ->
            if (renderer.currentWeather == WeatherMode.RAIN && renderer.weatherEffectsEnabled) {
                particles.emitRain(world.camera.focusCol, world.camera.focusRow, dt)
            }
            particles.updateAndRender(batch, env, originRow, dt)
        }

        inputController = CrossyInputController(
            onMove = { dir -> handleDirectionalInput(dir) },
            onHoldStart = { if (world.phase == GamePhase.PLAYING) world.onHoldStart() },
            onHoldCancel = { world.onHoldCancel() },
            onPausePressed = { handleBackOrPause() },
            onToggleDesktopPortrait = { toggleDesktopAspect() }
        )

        Gdx.input.inputProcessor = InputMultiplexer(stage, inputController)

        setupMenuWorld()
        ui.rebuild(world, saveData, snapshot.latestTexture)
    }

    private fun applySettingsAndSelectedCharacter() {
        val s = saveData.settings
        audio.bgmVolume = s.bgmVolume
        audio.sfxVolume = s.sfxVolume
        platform.haptics.enabled = s.haptics
        world.camera.reducedMotion = s.reducedMotion
        renderer.weatherEffectsEnabled = s.weatherEnabled
        renderer.colorblindMode = s.colorblindMode
        platform.ads.setInterstitialDisabled(saveData.inventory.removeAdsOwned)

        val charDef = CharacterCatalog.byId(saveData.inventory.selectedCharacterId)
        renderer.selectedCharacterId = charDef.id
        if (renderer.setBiome(charDef.biomeId)) {
            particles.rebuildInstances()
        }
    }

    private fun setupMenuWorld() {
        ghostPlayer.stop()
        renderer.ghostVisible = false
        particles.clear()
        val charDef = CharacterCatalog.byId(saveData.inventory.selectedCharacterId)
        val wantFtue = !saveData.stats.ftueCompleted
        currentRunFtue = wantFtue
        world.setupMenuWorld(
            seed = System.currentTimeMillis(),
            biomeId = charDef.biomeId,
            enableFtue = wantFtue
        )
    }

    private fun launchRun(mode: GameMode, fromInstantTapDir: MoveDir? = null) {
        ui.closeModal(world, saveData, snapshot.latestTexture)
        ui.reviveErrorText = null
        ui.secretUnlockedBanner = null
        ui.doubleCoinsOfferAvailable = false
        ui.doubleCoinsClaimed = false
        runFeverTriggers = 0
        currentRunMode = mode
        adPacing.onRunStarted()
        particles.clear()

        val charDef = CharacterCatalog.byId(saveData.inventory.selectedCharacterId)
        val levels = saveData.inventory.powerUpLevels.toSimLevels()

        when (mode) {
            GameMode.CLASSIC -> {
                currentRunModifier = DailyModifier.NONE
                currentRunFtue = !saveData.stats.ftueCompleted
                if (fromInstantTapDir != null && world.phase == GamePhase.MENU) {
                    inputRecorder.startRecording(world.currentSeed, charDef.id)
                    world.beginFromMenu(
                        mode = GameMode.CLASSIC,
                        modifier = DailyModifier.NONE,
                        levels = levels,
                        highScore = saveData.stats.highScore,
                        firstDir = fromInstantTapDir
                    )
                } else {
                    val seed = System.currentTimeMillis()
                    inputRecorder.startRecording(seed, charDef.id)
                    world.startNewRun(
                        seed = seed,
                        mode = GameMode.CLASSIC,
                        modifier = DailyModifier.NONE,
                        levels = levels,
                        highScore = saveData.stats.highScore,
                        enableFtue = currentRunFtue,
                        biomeId = charDef.biomeId
                    )
                }
                ghostPlayer.stop()
                renderer.ghostVisible = false
            }
            GameMode.DAILY_CHALLENGE -> {
                val daily = DailyChallengeProvider.today()
                currentRunModifier = daily.modifier
                currentRunFtue = false
                inputRecorder.startRecording(daily.seed, charDef.id)
                world.startNewRun(
                    seed = daily.seed,
                    mode = GameMode.DAILY_CHALLENGE,
                    modifier = daily.modifier,
                    levels = levels,
                    highScore = saveData.stats.dailyBestScore,
                    enableFtue = false,
                    biomeId = charDef.biomeId
                )
                ghostPlayer.stop()
                renderer.ghostVisible = false
            }
            GameMode.TIME_ATTACK -> {
                currentRunModifier = DailyModifier.NONE
                currentRunFtue = false
                val seed = System.currentTimeMillis()
                inputRecorder.startRecording(seed, charDef.id)
                world.startNewRun(
                    seed = seed,
                    mode = GameMode.TIME_ATTACK,
                    modifier = DailyModifier.NONE,
                    levels = levels,
                    highScore = saveData.stats.timeAttackBest,
                    enableFtue = false,
                    biomeId = charDef.biomeId
                )
                ghostPlayer.stop()
                renderer.ghostVisible = false
            }
            GameMode.GHOST_RACE -> {
                val savedReplay = ReplayRecord.deserialize(platform.storage.readString(GHOST_STORAGE_KEY))
                if (savedReplay == null) {
                    launchRun(GameMode.CLASSIC)
                    return
                }
                currentRunModifier = DailyModifier.NONE
                currentRunFtue = false
                inputRecorder.startRecording(savedReplay.seed, charDef.id)
                world.startNewRun(
                    seed = savedReplay.seed,
                    mode = GameMode.GHOST_RACE,
                    modifier = DailyModifier.NONE,
                    levels = levels,
                    highScore = saveData.stats.highScore,
                    enableFtue = false,
                    biomeId = charDef.biomeId
                )
                ghostPlayer.start(savedReplay, levels = levels, enableFtue = false)
                renderer.ghostVisible = true
            }
        }

        platform.analytics.logEvent(
            "run_start",
            mapOf(
                "mode" to mode.id,
                "character_id" to charDef.id,
                "biome_id" to charDef.biomeId
            )
        )
        lastPhase = world.phase
        ui.rebuild(world, saveData, snapshot.latestTexture)
    }

    private fun handleDirectionalInput(dir: MoveDir) {
        if (world.phase == GamePhase.MENU && ui.activeModal == MenuModal.NONE) {
            // Instant-Play Zero-Friction (GDD 7.2)
            launchRun(GameMode.CLASSIC, fromInstantTapDir = dir)
        } else if (world.phase == GamePhase.PLAYING) {
            world.onMoveInput(dir)
        }
    }

    private fun handleBackOrPause() {
        if (world.phase == GamePhase.MENU && ui.activeModal != MenuModal.NONE) {
            ui.closeModal(world, saveData, snapshot.latestTexture)
            return
        }
        when (world.phase) {
            GamePhase.PLAYING -> {
                world.pauseGame()
                lastPhase = world.phase
                ui.rebuild(world, saveData, snapshot.latestTexture)
            }
            GamePhase.PAUSED -> {
                world.requestResumeWithCountdown()
                lastPhase = world.phase
                ui.rebuild(world, saveData, snapshot.latestTexture)
            }
            else -> Unit
        }
    }

    private fun toggleDesktopAspect() {
        if (platform.isMobile) return
        desktopPortraitMode = !desktopPortraitMode
        if (desktopPortraitMode) Gdx.graphics.setWindowedMode(450, 800)
        else Gdx.graphics.setWindowedMode(1280, 720)
    }

    override fun render() {
        val rawDelta = Gdx.graphics.deltaTime
        sessionPlaySeconds += rawDelta.coerceAtMost(0.1f)

        fixedLoop.advance(rawDelta) { dt ->
            world.stepFixed(dt)
            if (ghostPlayer.active && world.phase == GamePhase.PLAYING) {
                ghostPlayer.stepToTick(world.simTick)
                renderer.ghostVisible = ghostPlayer.active
                renderer.ghostCol = ghostPlayer.col
                renderer.ghostRow = ghostPlayer.renderRow
                renderer.ghostElevation = ghostPlayer.elevation
            }
            processSimEvents()
        }

        val clampedDelta = rawDelta.coerceAtMost(0.05f)
        audio.updateBgm(
            dt = clampedDelta,
            zone = world.player.currentZone,
            isFever = world.player.isFeverActive,
            isSlowMo = world.player.isSlowMoActive,
            isPlaying = world.phase == GamePhase.PLAYING
        )

        // Render 3D scene FIRST (so Polaroid snapshot captures the clean 3D impact frame!)
        renderer.render(world, clampedDelta)

        if (pendingDeathSnapshot) {
            pendingDeathSnapshot = false
            snapshot.captureCurrentFrame()
        }

        if (world.phase != lastPhase) {
            val newPhase = world.phase
            lastPhase = newPhase
            if (newPhase == GamePhase.GAME_OVER) {
                finalizeRunAndSave()
            }
            ui.rebuild(world, saveData, snapshot.latestTexture)
        }

        ui.updateDynamicHud(world, renderer.currentWeather, currentRunFtue)

        stage.act(clampedDelta)
        stage.draw()
    }

    private fun processSimEvents() {
        val charDef = CharacterCatalog.byId(saveData.inventory.selectedCharacterId)
        val trailColor = charDef.trailColorHex?.let { Color.valueOf(it) } ?: Color(0.92f, 0.95f, 0.85f, 1f)

        world.events.drain { ev ->
            when (ev.type) {
                GameEventType.HOP_START -> {
                    platform.haptics.trigger(HapticPattern.LIGHT_HOP)
                    audio.playHop(ev.floatArg)
                    if (ev.laneType == LaneType.SAFE || ev.laneType == LaneType.MUD || charDef.trailColorHex != null) {
                        particles.emitGrassDust(ev.col, ev.row, trailColor)
                    }
                }
                GameEventType.HOP_LAND -> {
                    if (ev.boolArg) {
                        particles.emitLogRipple(ev.col, ev.row)
                        audio.playSfx("land_log", 0.65f)
                    }
                    if (ev.intArg == 1) platform.haptics.trigger(HapticPattern.MEDIUM_IMPACT)
                    if (currentRunFtue && ev.row == 15 && !saveData.stats.ftueCompleted) {
                        saveData.stats.ftueCompleted = true
                        platform.analytics.logEvent("ftue_step", mapOf("step_id" to "completed", "time_elapsed" to world.player.runDuration))
                        saveManager.save(saveData)
                    }
                }
                GameEventType.BUMP_BLOCKER -> audio.playSfx("bump", 0.70f)
                GameEventType.COIN_COLLECTED -> {
                    audio.playCoin(ev.boolArg)
                    particles.emitCoinSparkle(ev.col, ev.row, ev.boolArg)
                }
                GameEventType.POWERUP_COLLECTED -> {
                    platform.haptics.trigger(HapticPattern.MEDIUM_IMPACT)
                    audio.playSfx("powerup", 0.90f)
                    particles.emitPowerUpBurst(ev.col, ev.row)
                }
                GameEventType.SHIELD_TRIGGERED -> {
                    platform.haptics.trigger(HapticPattern.MEDIUM_IMPACT)
                    audio.playSfx("shield_break", 0.90f)
                    particles.emitPowerUpBurst(ev.col, ev.row, Color.CYAN)
                }
                GameEventType.FEVER_STARTED -> {
                    runFeverTriggers++
                    audio.playSfx("fever", 0.95f)
                    particles.emitPowerUpBurst(ev.col, ev.row, Color.GOLD)
                }
                GameEventType.TRAIN_WARNING -> {
                    platform.haptics.trigger(HapticPattern.TRAIN_WARNING)
                    audio.playSpatial("train_bell", 0f, ev.row, world.player.col, world.player.row, 0.85f)
                }
                GameEventType.TRAIN_PASSING -> {
                    audio.playSpatial("train_pass", 0f, ev.row, world.player.col, world.player.row, 0.95f)
                }
                GameEventType.EMERGENCY_SIREN -> {
                    val sirenX = if (ev.intArg > 0) -6f else 6f
                    audio.playSpatial("police_siren", sirenX, ev.row, world.player.col, world.player.row, 0.75f)
                }
                GameEventType.CHECKPOINT_REACHED -> audio.playSfx("checkpoint", 0.90f)
                GameEventType.PLAYER_DIED -> {
                    pendingDeathSnapshot = true
                    platform.haptics.trigger(HapticPattern.HEAVY_DEATH)
                    when (ev.deathCause) {
                        DeathCause.WATER, DeathCause.OUT_OF_BOUNDS -> {
                            audio.playSfx("splash", 0.95f)
                            particles.emitWaterSplash(ev.col, ev.row)
                        }
                        else -> {
                            audio.playSfx("crash", 0.95f)
                            particles.emitCrashBurst(ev.col, ev.row, ev.floatArg)
                        }
                    }
                }
                else -> Unit
            }
        }
    }

    private fun finalizeRunAndSave() {
        val p = world.player
        saveData.stats.totalRuns++
        saveData.stats.totalJumps += p.totalJumps
        saveData.stats.totalPlaySeconds += p.runDuration
        saveData.currencies.coins += p.runCoins
        if (p.maxReachedRow >= 15) saveData.stats.ftueCompleted = true

        when (p.deathCause) {
            DeathCause.WATER, DeathCause.OUT_OF_BOUNDS -> saveData.stats.deathsByWater++
            DeathCause.CAR -> saveData.stats.deathsByCar++
            DeathCause.TRAIN -> saveData.stats.deathsByTrain++
            else -> Unit
        }

        val replayRecord = inputRecorder.buildRecord(p.score)
        val replayHash = replayRecord.computeReplayHash()

        when (currentRunMode) {
            GameMode.CLASSIC, GameMode.GHOST_RACE -> {
                if (p.score > saveData.stats.highScore) {
                    saveData.stats.highScore = p.score
                    // Persist new PB replay for Ghost Race!
                    if (currentRunMode == GameMode.CLASSIC && p.score >= 5) {
                        platform.storage.writeString(GHOST_STORAGE_KEY, replayRecord.serialize())
                        ui.hasSavedGhostReplay = true
                    }
                }
            }
            GameMode.DAILY_CHALLENGE -> {
                if (p.score > saveData.stats.dailyBestScore) saveData.stats.dailyBestScore = p.score
            }
            GameMode.TIME_ATTACK -> {
                if (p.score > saveData.stats.timeAttackBest) saveData.stats.timeAttackBest = p.score
            }
        }

        // Submit validated score to Leaderboard (TDD 8.5)
        platform.leaderboard.submitScore(
            LeaderboardSubmission(
                mode = currentRunMode.id,
                score = p.score,
                durationSeconds = p.runDuration,
                jumpsCount = p.totalJumps,
                seed = world.currentSeed,
                replayHash = replayHash
            )
        )

        // Update Quests, Season Pass, Weekly League & Secret Character Unlocks
        retention.recordRunProgress(
            save = saveData,
            score = p.score,
            coinsCollected = p.runCoins,
            jumps = p.totalJumps,
            turtlesStoodOn = p.turtlesStoodOn,
            feverTriggeredCount = runFeverTriggers
        )
        val unlockedSecrets = shopService.checkSecretUnlocks(saveData, p.score, p.turtlesStoodOn)
        if (unlockedSecrets.isNotEmpty()) {
            ui.secretUnlockedBanner = "SECRET UNLOCKED: ${unlockedSecrets.joinToString { it.displayName }}!"
            audio.playSfx("gacha_open", 0.95f)
        }

        ui.doubleCoinsOfferAvailable = adPacing.shouldOfferDoubleCoins(p.runCoins)
        ui.doubleCoinsClaimed = false

        platform.analytics.logEvent(
            "run_end",
            mapOf(
                "score" to p.score,
                "duration" to p.runDuration,
                "death_cause" to p.deathCause.name,
                "zone" to p.currentZone,
                "coins_earned" to p.runCoins,
                "revived" to p.revivedThisRun
            )
        )

        saveManager.save(saveData)

        // Controlled Interstitial Ad pacing (GDD 6.4)
        if (adPacing.shouldShowInterstitialOnGameOver(saveData, sessionPlaySeconds)) {
            platform.ads.showInterstitial("game_over") {
                platform.analytics.logEvent("ad_event", mapOf("ad_type" to "interstitial", "placement" to "game_over", "status" to "shown"))
            }
        }
    }

    // --- UI CALLBACKS ---

    override fun onPlayClicked(mode: GameMode) = launchRun(mode)
    override fun onPauseClicked() = handleBackOrPause()
    override fun onResumeClicked() {
        world.requestResumeWithCountdown()
        lastPhase = world.phase
        ui.rebuild(world, saveData, snapshot.latestTexture)
    }

    override fun onGoHomeClicked() {
        setupMenuWorld()
        lastPhase = world.phase
        ui.rebuild(world, saveData, snapshot.latestTexture)
    }

    override fun onRetryClicked() = launchRun(currentRunMode)

    override fun onReviveViaAd() {
        platform.ads.showRewarded("revive") { result ->
            platform.analytics.logEvent("ad_event", mapOf("ad_type" to "rewarded", "placement" to "revive", "status" to result.name))
            when (result) {
                AdResult.COMPLETED -> {
                    adPacing.onRewardedCompleted()
                    ui.reviveErrorText = null
                    world.performRevive()
                    lastPhase = world.phase
                    ui.rebuild(world, saveData, snapshot.latestTexture)
                }
                AdResult.FAILED_NETWORK, AdResult.UNAVAILABLE -> {
                    // QA Edge Case #5: never deduct attempt or lose coins; show clear retry/skip message!
                    ui.reviveErrorText = i18n.t("revive.net_err")
                    ui.rebuild(world, saveData, snapshot.latestTexture)
                }
                AdResult.DISMISSED -> Unit
            }
        }
    }

    override fun onReviveViaGems() {
        if (saveData.currencies.gems < 5) return
        saveData.currencies.gems -= 5
        platform.analytics.logEvent("economy_sink", mapOf("currency" to "gems", "amount" to 5, "reason" to "revive"))
        saveManager.save(saveData)
        world.performRevive()
        lastPhase = world.phase
        ui.rebuild(world, saveData, snapshot.latestTexture)
    }

    override fun onSkipRevive() {
        world.skipRevivePrompt()
    }

    override fun onDoubleCoinsViaAd() {
        if (ui.doubleCoinsClaimed) return
        platform.ads.showRewarded("x2_coins") { res ->
            if (res == AdResult.COMPLETED) {
                adPacing.onRewardedCompleted()
                val bonus = world.player.runCoins
                saveData.currencies.coins += bonus
                ui.doubleCoinsClaimed = true
                audio.playCoin(true)
                platform.analytics.logEvent("economy_source", mapOf("currency" to "coins", "amount" to bonus, "reason" to "x2_ad"))
                saveManager.save(saveData)
                ui.rebuild(world, saveData, snapshot.latestTexture)
            }
        }
    }

    override fun onShareSnapshot() {
        val path = snapshot.latestSavedPath ?: return
        platform.share.shareSnapshot(path, "Crossy Journey Score: ${world.player.score}!")
    }

    override fun onSelectCharacter(charId: String) {
        if (charId !in saveData.inventory.unlockedCharacters) return
        saveData.inventory.selectedCharacterId = charId
        applySettingsAndSelectedCharacter()
        saveManager.save(saveData)
        ui.rebuild(world, saveData, snapshot.latestTexture)
    }

    override fun onBuyCharacterTokens(charId: String) {
        if (shopService.buyCharacterWithTokens(saveData, charId)) {
            audio.playSfx("gacha_open", 0.9f)
            saveData.inventory.selectedCharacterId = charId
            applySettingsAndSelectedCharacter()
            saveManager.save(saveData)
            ui.statusBannerText = "Unlocked ${CharacterCatalog.byId(charId).displayName}!"
            ui.rebuild(world, saveData, snapshot.latestTexture)
        }
    }

    override fun onBuyCharacterGems(charId: String) {
        if (shopService.buyCharacterWithGems(saveData, charId)) {
            audio.playSfx("gacha_open", 0.9f)
            saveData.inventory.selectedCharacterId = charId
            applySettingsAndSelectedCharacter()
            saveManager.save(saveData)
            ui.statusBannerText = "Unlocked ${CharacterCatalog.byId(charId).displayName}!"
            ui.rebuild(world, saveData, snapshot.latestTexture)
        }
    }

    override fun onSpinGacha(premium: Boolean) {
        val res = if (premium) shopService.spinPremium(saveData) else shopService.spinStandard(saveData)
        ui.lastGachaResult = res
        if (res.success) {
            audio.playSfx("gacha_open", 0.95f)
            platform.analytics.logEvent(
                "economy_sink",
                mapOf("currency" to if (premium) "gems" else "coins", "amount" to if (premium) 20 else 100, "reason" to "gacha")
            )
            saveManager.save(saveData)
        }
        ui.rebuild(world, saveData, snapshot.latestTexture)
    }

    override fun onWatchAdBonusCoins() {
        platform.ads.showRewarded("gacha_coins") { res ->
            if (res == AdResult.COMPLETED) {
                adPacing.onRewardedCompleted()
                saveData.currencies.coins += 50
                audio.playCoin(true)
                ui.statusBannerText = "+50 Coins!"
                saveManager.save(saveData)
                ui.rebuild(world, saveData, snapshot.latestTexture)
            }
        }
    }

    override fun onUpgradePowerUp(key: String) {
        if (shopService.upgradePowerUp(saveData, key)) {
            audio.playSfx("powerup", 0.85f)
            ui.statusBannerText = "Upgraded $key!"
            saveManager.save(saveData)
            ui.rebuild(world, saveData, snapshot.latestTexture)
        }
    }

    override fun onClaimFreeGift(viaAd: Boolean) {
        if (viaAd) {
            platform.ads.showRewarded("free_gift") { res ->
                if (res == AdResult.COMPLETED) {
                    val reward = shopService.claimFreeGift(saveData, bypassCooldownViaAd = true)
                    if (reward > 0) {
                        audio.playCoin(true)
                        ui.statusBannerText = "+$reward Coins!"
                        saveManager.save(saveData)
                        ui.rebuild(world, saveData, snapshot.latestTexture)
                    }
                }
            }
        } else {
            val reward = shopService.claimFreeGift(saveData)
            if (reward > 0) {
                audio.playCoin(true)
                ui.statusBannerText = "+$reward Coins!"
                saveManager.save(saveData)
                ui.rebuild(world, saveData, snapshot.latestTexture)
            }
        }
    }

    override fun onPurchaseIap(skuId: String) {
        val product = platform.iap.getCatalog().firstOrNull { it.skuId == skuId } ?: return
        platform.iap.purchase(skuId) { success, msg ->
            if (success) {
                saveData.currencies.coins += product.coinsReward
                saveData.currencies.gems += product.gemsReward
                if (product.removesInterstitialAds) {
                    saveData.inventory.removeAdsOwned = true
                    platform.ads.setInterstitialDisabled(true)
                }
                if (skuId == "starter_pack") saveData.inventory.starterPackOwned = true
                if (product.unlocksSeasonPass) saveData.inventory.seasonPassPremium = true
                product.unlocksCharacterId?.let { cid ->
                    if (cid !in saveData.inventory.unlockedCharacters) {
                        saveData.inventory.unlockedCharacters.add(cid)
                    }
                }
                val isFirst = !saveData.stats.firstPurchaseDone
                saveData.stats.firstPurchaseDone = true
                platform.analytics.logEvent("iap_purchase", mapOf("sku_id" to skuId, "price_usd" to product.priceUsd, "first_purchase" to isFirst))
                audio.playSfx("gacha_open", 0.95f)
                ui.statusBannerText = msg
                saveManager.save(saveData)
                ui.rebuild(world, saveData, snapshot.latestTexture)
            }
        }
    }

    override fun onClaimDailyLogin() {
        val res = retention.claimDailyLogin(saveData) ?: return
        audio.playSfx("powerup", 0.9f)
        val charMsg = res.unlockedCharacterId?.let { " + ${CharacterCatalog.byId(it).displayName}!" } ?: ""
        ui.statusBannerText = "Day ${res.dayNumber}: +${res.coins}C +${res.gems}G$charMsg"
        saveManager.save(saveData)
        ui.rebuild(world, saveData, snapshot.latestTexture)
    }

    override fun onClaimQuest(questId: String) {
        val q = (saveData.retention.dailyQuests + saveData.retention.weeklyQuests).firstOrNull { it.id == questId } ?: return
        if (retention.claimQuest(saveData, q)) {
            audio.playCoin(true)
            saveManager.save(saveData)
            ui.rebuild(world, saveData, snapshot.latestTexture)
        }
    }

    override fun onRerollDailyQuest(index: Int, viaAd: Boolean) {
        if (viaAd) {
            platform.ads.showRewarded("quest_reroll") { res ->
                if (res == AdResult.COMPLETED && retention.rerollDailyQuest(saveData, index, viaAd = true)) {
                    saveManager.save(saveData)
                    ui.rebuild(world, saveData, snapshot.latestTexture)
                }
            }
        } else if (retention.rerollDailyQuest(saveData, index, viaAd = false)) {
            saveManager.save(saveData)
            ui.rebuild(world, saveData, snapshot.latestTexture)
        }
    }

    override fun onClaimSeasonTier(tier: Int, premium: Boolean) {
        if (retention.claimSeasonReward(saveData, tier, premium)) {
            audio.playCoin(true)
            saveManager.save(saveData)
            ui.rebuild(world, saveData, snapshot.latestTexture)
        }
    }

    override fun onSettingsChanged() {
        applySettingsAndSelectedCharacter()
        saveManager.save(saveData)
        ui.rebuild(world, saveData, snapshot.latestTexture)
    }

    override fun onLanguageChanged(lang: String) {
        saveData.settings.language = lang
        i18n.setLanguage(lang)
        theme.loadFontsForLocale(lang)
        saveManager.save(saveData)
        ui.rebuild(world, saveData, snapshot.latestTexture)
    }

    override fun onCloudSyncClicked() {
        val localPlain = saveManager.exportPlainJson(saveData)
        platform.cloudSave.sync(localPlain) { mergedPlain ->
            val parsed = saveManager.importPlainJson(mergedPlain)
            if (parsed != null) {
                val merged = saveManager.mergeCloudSave(saveData, parsed)
                saveData = merged.merged
                saveManager.save(saveData)
                applySettingsAndSelectedCharacter()
                ui.statusBannerText = "Cloud Save Synced!"
                ui.rebuild(world, saveData, snapshot.latestTexture)
            }
        }
    }

    override fun onReplayFtueClicked() {
        saveData.stats.ftueCompleted = false
        saveManager.save(saveData)
        launchRun(GameMode.CLASSIC)
    }

    override fun onUiClickSound() {
        audio.playSfx("ui_click", 0.55f)
    }

    override fun pause() {
        if (world.phase == GamePhase.PLAYING) {
            world.pauseGame()
            ui.rebuild(world, saveData, snapshot.latestTexture)
        }
        saveManager.save(saveData)
        audio.pauseAll()
        inputController.resetState()
    }

    override fun resume() {
        audio.resumeAll()
    }

    override fun resize(width: Int, height: Int) {
        stage.viewport.update(width, height, true)
        renderer.resize(width, height)
        ui.rebuild(world, saveData, snapshot.latestTexture)
    }

    override fun dispose() {
        saveManager.save(saveData)
        snapshot.dispose()
        audio.dispose()
        renderer.dispose()
        stage.dispose()
        theme.dispose()
    }
}
