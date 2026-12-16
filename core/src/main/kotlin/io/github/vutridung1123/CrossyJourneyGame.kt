package io.github.vutridung1123

import com.badlogic.gdx.ApplicationAdapter
import com.badlogic.gdx.Gdx
import com.badlogic.gdx.Input
import com.badlogic.gdx.InputMultiplexer
import com.badlogic.gdx.graphics.Color
import com.badlogic.gdx.scenes.scene2d.InputEvent
import com.badlogic.gdx.scenes.scene2d.Stage
import com.badlogic.gdx.scenes.scene2d.ui.Label
import com.badlogic.gdx.scenes.scene2d.ui.Table
import com.badlogic.gdx.scenes.scene2d.ui.TextButton
import com.badlogic.gdx.scenes.scene2d.utils.ClickListener
import com.badlogic.gdx.utils.Align
import com.badlogic.gdx.utils.viewport.ExtendViewport
import io.github.vutridung1123.platform.DefaultPlatformBridge
import io.github.vutridung1123.platform.HapticPattern
import io.github.vutridung1123.platform.PlatformBridge
import io.github.vutridung1123.render.AudioManager
import io.github.vutridung1123.render.ParticleSystem3D
import io.github.vutridung1123.render.WeatherMode
import io.github.vutridung1123.render.WorldRenderer
import io.github.vutridung1123.sim.engine.FixedStepLoop
import io.github.vutridung1123.sim.engine.GameEventType
import io.github.vutridung1123.sim.model.LaneType
import io.github.vutridung1123.sim.state.DeathCause
import io.github.vutridung1123.sim.state.GamePhase
import io.github.vutridung1123.sim.state.MoveDir
import io.github.vutridung1123.sim.world.GameWorld
import io.github.vutridung1123.ui.CrossyInputController
import io.github.vutridung1123.ui.UiTheme
import kotlin.math.ceil

/**
 * Main Crossy Journey application entry point.
 * Phase 1 baseline — expanded cleanly across Phases 2..5 with procedural ChunkGenerator,
 * Audio/Particles, Power-ups/Modes, Meta-Game/Gacha/Quests/Save Security, and Localization.
 */
class CrossyJourneyGame(
    private val platform: PlatformBridge = DefaultPlatformBridge.createDesktop()
) : ApplicationAdapter() {

    private lateinit var world: GameWorld
    private lateinit var renderer: WorldRenderer
    private lateinit var particles: ParticleSystem3D
    private lateinit var audio: AudioManager
    private lateinit var fixedLoop: FixedStepLoop
    private lateinit var theme: UiTheme
    private lateinit var stage: Stage
    private lateinit var inputController: CrossyInputController

    private var lastPhase: GamePhase = GamePhase.MENU
    private var bestScore: Int = 0
    private var desktopPortraitMode: Boolean = false

    // Live HUD labels
    private var scoreLabel: Label? = null
    private var coinLabel: Label? = null
    private var countdownLabel: Label? = null
    private var reviveTimerLabel: Label? = null

    override fun create() {
        Gdx.input.setCatchKey(Input.Keys.BACK, true)
        world = GameWorld()
        renderer = WorldRenderer()
        particles = ParticleSystem3D(renderer.models)
        audio = AudioManager()
        renderer.onRenderExtra3D = { batch, env, originRow, dt ->
            if (renderer.currentWeather == WeatherMode.RAIN && renderer.weatherEffectsEnabled) {
                particles.emitRain(world.camera.focusCol, world.camera.focusRow, dt)
            }
            particles.updateAndRender(batch, env, originRow, dt)
        }
        fixedLoop = FixedStepLoop()
        theme = UiTheme()
        stage = Stage(ExtendViewport(540f, 960f))

        bestScore = platform.storage.readString("best_score_v1")?.toIntOrNull() ?: 0

        inputController = CrossyInputController(
            onMove = { dir -> handleDirectionalInput(dir) },
            onHoldStart = {
                if (world.phase == GamePhase.PLAYING) world.onHoldStart()
            },
            onHoldCancel = { world.onHoldCancel() },
            onPausePressed = { handlePauseToggle() },
            onToggleDesktopPortrait = { toggleDesktopAspect() }
        )

        val mux = InputMultiplexer(stage, inputController)
        Gdx.input.inputProcessor = mux

        world.setupMenuWorld(seed = System.currentTimeMillis())
        rebuildUiForPhase(GamePhase.MENU)
    }

    private fun handleDirectionalInput(dir: MoveDir) {
        when (world.phase) {
            GamePhase.MENU -> {
                // Instant-Play Zero-Friction (GDD 7.2): tap/move immediately launches run!
                world.beginFromMenu(highScore = bestScore, firstDir = dir)
                rebuildUiForPhase(GamePhase.PLAYING)
            }
            GamePhase.PLAYING -> world.onMoveInput(dir)
            else -> Unit
        }
    }

    private fun handlePauseToggle() {
        when (world.phase) {
            GamePhase.PLAYING -> {
                world.pauseGame()
                rebuildUiForPhase(GamePhase.PAUSED)
            }
            GamePhase.PAUSED -> {
                world.requestResumeWithCountdown()
                rebuildUiForPhase(GamePhase.RESUMING)
            }
            else -> Unit
        }
    }

    private fun toggleDesktopAspect() {
        if (platform.isMobile) return
        desktopPortraitMode = !desktopPortraitMode
        if (desktopPortraitMode) {
            Gdx.graphics.setWindowedMode(450, 800)
        } else {
            Gdx.graphics.setWindowedMode(1280, 720)
        }
    }

    override fun render() {
        val rawDelta = Gdx.graphics.deltaTime

        fixedLoop.advance(rawDelta) { dt ->
            world.stepFixed(dt)
            processSimEvents()
        }

        if (world.phase != lastPhase) {
            if (world.phase == GamePhase.GAME_OVER && world.player.score > bestScore) {
                bestScore = world.player.score
                platform.storage.writeString("best_score_v1", bestScore.toString())
            }
            rebuildUiForPhase(world.phase)
        }

        updateDynamicHud()

        val clampedDelta = rawDelta.coerceAtMost(0.05f)
        audio.updateBgm(
            dt = clampedDelta,
            zone = world.player.currentZone,
            isFever = world.player.isFeverActive,
            isSlowMo = world.player.isSlowMoActive,
            isPlaying = world.phase == GamePhase.PLAYING
        )

        renderer.render(world, clampedDelta)

        stage.act(clampedDelta)
        stage.draw()
    }

    private fun processSimEvents() {
        world.events.drain { ev ->
            when (ev.type) {
                GameEventType.HOP_START -> {
                    platform.haptics.trigger(HapticPattern.LIGHT_HOP)
                    audio.playHop(ev.floatArg)
                    if (ev.laneType == LaneType.SAFE || ev.laneType == LaneType.MUD) {
                        particles.emitGrassDust(ev.col, ev.row)
                    }
                }
                GameEventType.HOP_LAND -> {
                    if (ev.boolArg) {
                        particles.emitLogRipple(ev.col, ev.row)
                        audio.playSfx("land_log", 0.65f)
                    }
                    if (ev.intArg == 1) platform.haptics.trigger(HapticPattern.MEDIUM_IMPACT)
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

    private fun updateDynamicHud() {
        scoreLabel?.setText(world.player.score.toString())
        coinLabel?.setText("${world.player.runCoins} xu")
        if (world.phase == GamePhase.RESUMING) {
            val sec = ceil(world.resumeCountdown).toInt().coerceAtLeast(1)
            countdownLabel?.setText(sec.toString())
        }
        if (world.phase == GamePhase.REVIVE_PROMPT) {
            val sec = ceil(world.revivePromptTimer).toInt().coerceAtLeast(1)
            reviveTimerLabel?.setText("Hồi sinh (${sec}s)")
        }
    }

    private fun rebuildUiForPhase(phase: GamePhase) {
        lastPhase = phase
        stage.clear()
        scoreLabel = null
        coinLabel = null
        countdownLabel = null
        reviveTimerLabel = null

        val safe = platform.safeArea.getInsets()
        val topPad = 18f + safe.top * 0.5f
        val bottomPad = 24f + safe.bottom * 0.5f

        val root = Table().apply {
            setFillParent(true)
            pad(topPad, 18f + safe.left * 0.5f, bottomPad, 18f + safe.right * 0.5f)
        }

        when (phase) {
            GamePhase.MENU -> {
                val title = Label("CROSSY JOURNEY", theme.labelStyle(theme.titleFont, Color.valueOf("ffd166")))
                val best = Label("KỶ LỤC: $bestScore", theme.labelStyle(theme.headingFont, Color.WHITE))
                val hint = Label(
                    if (platform.isMobile) "Chạm màn hình hoặc vuốt để nhảy ngay!"
                    else "Bấm W / ↑ / Space hoặc chạm để chơi ngay! (F9 đổi 9:16)",
                    theme.labelStyle(theme.smallFont, Color.valueOf("e0fbfc"))
                )
                hint.setAlignment(Align.center)
                hint.wrap = true

                val playBtn = TextButton("CHƠI NGAY", theme.buttonStyle(theme.btnPrimary, theme.btnPrimaryDown, theme.headingFont))
                playBtn.addListener(object : ClickListener() {
                    override fun clicked(event: InputEvent?, x: Float, y: Float) {
                        world.beginFromMenu(highScore = bestScore, firstDir = MoveDir.UP)
                        rebuildUiForPhase(GamePhase.PLAYING)
                    }
                })

                root.top()
                root.add(title).padTop(36f).row()
                root.add(best).padTop(8f).row()
                root.add().expandY().row()
                root.add(hint).width(440f).padBottom(14f).row()
                root.add(playBtn).width(280f).height(76f).padBottom(24f)
            }
            GamePhase.PLAYING, GamePhase.DYING -> {
                val topRow = Table()
                val pauseBtn = TextButton("||", theme.buttonStyle(theme.btnSecondary, theme.btnSecondaryDown, theme.headingFont))
                pauseBtn.addListener(object : ClickListener() {
                    override fun clicked(event: InputEvent?, x: Float, y: Float) {
                        handlePauseToggle()
                    }
                })
                scoreLabel = Label(world.player.score.toString(), theme.labelStyle(theme.titleFont, Color.WHITE))
                coinLabel = Label("${world.player.runCoins} xu", theme.labelStyle(theme.bodyFont, Color.valueOf("ffd166")))

                topRow.add(pauseBtn).size(56f, 56f).left()
                topRow.add(scoreLabel).expandX().center()
                topRow.add(coinLabel).right()

                root.top().add(topRow).growX()
            }
            GamePhase.PAUSED -> {
                val card = Table().apply {
                    background = theme.panelDark
                    pad(28f)
                }
                card.add(Label("TẠM DỪNG", theme.labelStyle(theme.titleFont, Color.valueOf("ffd166")))).padBottom(24f).row()
                val resumeBtn = TextButton("TIẾP TỤC", theme.buttonStyle(theme.btnPrimary, theme.btnPrimaryDown, theme.headingFont))
                resumeBtn.addListener(object : ClickListener() {
                    override fun clicked(event: InputEvent?, x: Float, y: Float) {
                        world.requestResumeWithCountdown()
                        rebuildUiForPhase(GamePhase.RESUMING)
                    }
                })
                val menuBtn = TextButton("TRANG CHỦ", theme.buttonStyle(theme.btnSecondary, theme.btnSecondaryDown, theme.bodyFont))
                menuBtn.addListener(object : ClickListener() {
                    override fun clicked(event: InputEvent?, x: Float, y: Float) {
                        world.setupMenuWorld(seed = System.currentTimeMillis())
                        rebuildUiForPhase(GamePhase.MENU)
                    }
                })
                card.add(resumeBtn).width(260f).height(64f).padBottom(14f).row()
                card.add(menuBtn).width(260f).height(56f)
                root.center().add(card)
            }
            GamePhase.RESUMING -> {
                countdownLabel = Label("3", theme.labelStyle(theme.titleFont, Color.valueOf("ffd166")))
                countdownLabel?.setFontScale(1.8f)
                root.center().add(countdownLabel)
            }
            GamePhase.REVIVE_PROMPT -> {
                val card = Table().apply {
                    background = theme.panelDark
                    pad(28f)
                }
                reviveTimerLabel = Label("Hồi sinh (5s)", theme.labelStyle(theme.headingFont, Color.valueOf("ffd166")))
                val reviveBtn = TextButton("HỒI SINH NGAY", theme.buttonStyle(theme.btnAccent, theme.btnPrimaryDown, theme.headingFont))
                reviveBtn.addListener(object : ClickListener() {
                    override fun clicked(event: InputEvent?, x: Float, y: Float) {
                        world.performRevive()
                        rebuildUiForPhase(GamePhase.PLAYING)
                    }
                })
                val skipBtn = TextButton("Bỏ qua", theme.buttonStyle(theme.btnSecondary, theme.btnSecondaryDown, theme.bodyFont))
                skipBtn.addListener(object : ClickListener() {
                    override fun clicked(event: InputEvent?, x: Float, y: Float) {
                        world.skipRevivePrompt()
                        rebuildUiForPhase(GamePhase.GAME_OVER)
                    }
                })
                card.add(reviveTimerLabel).padBottom(20f).row()
                card.add(reviveBtn).width(280f).height(68f).padBottom(12f).row()
                card.add(skipBtn).width(200f).height(48f)
                root.center().add(card)
            }
            GamePhase.GAME_OVER -> {
                val card = Table().apply {
                    background = theme.panelDark
                    pad(28f)
                }
                card.add(Label("KẾT THÚC!", theme.labelStyle(theme.titleFont, Color.valueOf("ff6b6b")))).padBottom(12f).row()
                card.add(Label("ĐIỂM: ${world.player.score}", theme.labelStyle(theme.headingFont, Color.WHITE))).padBottom(6f).row()
                card.add(Label("KỶ LỤC: $bestScore  •  +${world.player.runCoins} xu", theme.labelStyle(theme.bodyFont, Color.valueOf("ffd166")))).padBottom(24f).row()

                val retryBtn = TextButton("CHƠI LẠI", theme.buttonStyle(theme.btnPrimary, theme.btnPrimaryDown, theme.headingFont))
                retryBtn.addListener(object : ClickListener() {
                    override fun clicked(event: InputEvent?, x: Float, y: Float) {
                        world.startNewRun(seed = System.currentTimeMillis(), highScore = bestScore)
                        rebuildUiForPhase(GamePhase.PLAYING)
                    }
                })
                val homeBtn = TextButton("TRANG CHỦ", theme.buttonStyle(theme.btnSecondary, theme.btnSecondaryDown, theme.bodyFont))
                homeBtn.addListener(object : ClickListener() {
                    override fun clicked(event: InputEvent?, x: Float, y: Float) {
                        world.setupMenuWorld(seed = System.currentTimeMillis())
                        rebuildUiForPhase(GamePhase.MENU)
                    }
                })
                card.add(retryBtn).width(260f).height(68f).padBottom(12f).row()
                card.add(homeBtn).width(260f).height(54f)
                root.bottom().add(card).padBottom(36f)
            }
        }

        stage.addActor(root)
    }

    override fun pause() {
        // QA Edge Case #4: auto-pause cleanly on incoming call / backgrounding / screen lock!
        if (world.phase == GamePhase.PLAYING) {
            world.pauseGame()
            rebuildUiForPhase(GamePhase.PAUSED)
        }
        audio.pauseAll()
        inputController.resetState()
    }

    override fun resume() {
        audio.resumeAll()
    }

    override fun resize(width: Int, height: Int) {
        stage.viewport.update(width, height, true)
        renderer.resize(width, height)
    }

    override fun dispose() {
        audio.dispose()
        renderer.dispose()
        stage.dispose()
        theme.dispose()
    }
}
