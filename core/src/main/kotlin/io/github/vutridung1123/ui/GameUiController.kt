package io.github.vutridung1123.ui

import com.badlogic.gdx.graphics.Color
import com.badlogic.gdx.graphics.Texture
import com.badlogic.gdx.scenes.scene2d.Actor
import com.badlogic.gdx.scenes.scene2d.InputEvent
import com.badlogic.gdx.scenes.scene2d.Stage
import com.badlogic.gdx.scenes.scene2d.Touchable
import com.badlogic.gdx.scenes.scene2d.ui.*
import com.badlogic.gdx.scenes.scene2d.utils.ClickListener
import com.badlogic.gdx.scenes.scene2d.utils.TextureRegionDrawable
import com.badlogic.gdx.utils.Align
import io.github.vutridung1123.meta.economy.CharacterCatalog
import io.github.vutridung1123.meta.economy.GachaAndShopService
import io.github.vutridung1123.meta.economy.GachaSpinResult
import io.github.vutridung1123.meta.modes.DailyChallengeProvider
import io.github.vutridung1123.meta.progression.RetentionEngine
import io.github.vutridung1123.meta.save.SaveData
import io.github.vutridung1123.platform.PlatformBridge
import io.github.vutridung1123.render.WeatherMode
import io.github.vutridung1123.sim.state.GameMode
import io.github.vutridung1123.sim.state.GamePhase
import io.github.vutridung1123.sim.world.GameWorld
import kotlin.math.ceil

enum class MenuModal {
    NONE,
    ROSTER,
    GACHA,
    SHOP,
    QUESTS,
    MODES,
    SETTINGS
}

interface UiCallbacks {
    fun onPlayClicked(mode: GameMode)
    fun onPauseClicked()
    fun onResumeClicked()
    fun onGoHomeClicked()
    fun onRetryClicked()
    fun onReviveViaAd()
    fun onReviveViaGems()
    fun onSkipRevive()
    fun onDoubleCoinsViaAd()
    fun onShareSnapshot()
    fun onSelectCharacter(charId: String)
    fun onBuyCharacterTokens(charId: String)
    fun onBuyCharacterGems(charId: String)
    fun onSpinGacha(premium: Boolean)
    fun onWatchAdBonusCoins()
    fun onUpgradePowerUp(key: String)
    fun onClaimFreeGift(viaAd: Boolean)
    fun onPurchaseIap(skuId: String)
    fun onClaimDailyLogin()
    fun onClaimQuest(questId: String)
    fun onRerollDailyQuest(index: Int, viaAd: Boolean)
    fun onClaimSeasonTier(tier: Int, premium: Boolean)
    fun onSettingsChanged()
    fun onLanguageChanged(lang: String)
    fun onCloudSyncClicked()
    fun onReplayFtueClicked()
    fun onUiClickSound()
}

/**
 * Complete Scene2D Commercial UI/UX Controller (GDD Section 7):
 * - Responsive ExtendViewport + Safe Area insets + 35% Thumb Zone bottom bar
 * - Zero-Friction Instant-Play Menu (center area passes clicks straight to gameplay)
 * - Polaroid Death Snapshot, Fog/SlowMo overlays, Police Siren alert, 6 scrollable Meta Modals
 */
class GameUiController(
    private val stage: Stage,
    private val theme: UiTheme,
    private val i18n: Localization,
    private val platform: PlatformBridge,
    private val shopService: GachaAndShopService,
    private val retention: RetentionEngine,
    private val callbacks: UiCallbacks
) {
    var activeModal: MenuModal = MenuModal.NONE
        private set

    var lastGachaResult: GachaSpinResult? = null
    var statusBannerText: String? = null
    var reviveErrorText: String? = null
    var doubleCoinsOfferAvailable: Boolean = false
    var doubleCoinsClaimed: Boolean = false
    var secretUnlockedBanner: String? = null
    var hasSavedGhostReplay: Boolean = false

    // Dynamic HUD actors updated per-frame
    private var scoreLabel: Label? = null
    private var coinLabel: Label? = null
    private var zoneLabel: Label? = null
    private var timerLabel: Label? = null
    private var streakLabel: Label? = null
    private var powerUpLabel: Label? = null
    private var sirenLabel: Label? = null
    private var ftueBanner: Label? = null
    private var fogVeil: Image? = null
    private var slowMoTint: Image? = null
    private var countdownLabel: Label? = null
    private var reviveTimerLabel: Label? = null

    fun openModal(modal: MenuModal, world: GameWorld, save: SaveData, snapshotTex: Texture?) {
        callbacks.onUiClickSound()
        activeModal = modal
        statusBannerText = null
        rebuild(world, save, snapshotTex)
    }

    fun closeModal(world: GameWorld, save: SaveData, snapshotTex: Texture?) {
        if (activeModal != MenuModal.NONE) {
            callbacks.onUiClickSound()
            activeModal = MenuModal.NONE
            rebuild(world, save, snapshotTex)
        }
    }

    fun rebuild(world: GameWorld, save: SaveData, snapshotTex: Texture?) {
        stage.clear()
        clearDynamicRefs()

        val safe = platform.safeArea.getInsets()
        val topPad = 14f + safe.top * 0.45f
        val bottomPad = 18f + safe.bottom * 0.45f
        val sidePad = 14f + maxOf(safe.left, safe.right) * 0.45f

        // Screen-wide weather & Slow-Mo visual overlays during gameplay
        if (world.phase == GamePhase.PLAYING || world.phase == GamePhase.DYING) {
            buildGameplayOverlays()
        }

        val root = Table().apply {
            setFillParent(true)
            pad(topPad, sidePad, bottomPad, sidePad)
        }

        if (world.phase == GamePhase.MENU && activeModal != MenuModal.NONE) {
            buildModalOverlay(root, world, save, snapshotTex)
            stage.addActor(root)
            return
        }

        when (world.phase) {
            GamePhase.MENU -> buildMainMenu(root, world, save, snapshotTex)
            GamePhase.PLAYING, GamePhase.DYING -> buildGameplayHud(root, world, save)
            GamePhase.PAUSED -> buildPauseOverlay(root)
            GamePhase.RESUMING -> buildResumeCountdown(root)
            GamePhase.REVIVE_PROMPT -> buildRevivePrompt(root, save)
            GamePhase.GAME_OVER -> buildGameOver(root, world, save, snapshotTex)
        }

        stage.addActor(root)
    }

    fun updateDynamicHud(world: GameWorld, weather: WeatherMode, isFtueActive: Boolean) {
        scoreLabel?.setText(world.player.score.toString())
        coinLabel?.setText("+${world.player.runCoins}")
        zoneLabel?.setText("Z${world.player.currentZone}")

        if (world.gameMode == GameMode.TIME_ATTACK) {
            timerLabel?.isVisible = true
            timerLabel?.setText(String.format("%.1fs", world.timeAttackRemaining))
            timerLabel?.color = if (world.timeAttackRemaining <= 10f) Color.valueOf("ff595e") else Color.valueOf("80ed99")
        } else {
            timerLabel?.isVisible = false
        }

        // Streak / Fever HUD
        streakLabel?.let { lbl ->
            if (world.player.isFeverActive) {
                lbl.isVisible = true
                lbl.setText("${i18n.t("hud.fever")} ${String.format("%.1fs", world.player.feverTimer)}")
                lbl.color = Color.valueOf("ffbe0b")
            } else if (world.player.streakCount >= 3) {
                lbl.isVisible = true
                lbl.setText("${i18n.t("hud.streak")} ${world.player.streakCount}/15")
                lbl.color = Color.valueOf("90e0ef")
            } else {
                lbl.isVisible = false
            }
        }

        // Active Power-up timer pill
        powerUpLabel?.let { lbl ->
            val sb = StringBuilder()
            val p = world.player
            if (p.hasShield) sb.append("SHIELD ${ceil(p.shieldTimer).toInt()}s  ")
            if (p.isMagnetActive) sb.append("MAGNET ${ceil(p.magnetTimer).toInt()}s  ")
            if (p.isSlowMoActive) sb.append("SLOW ${ceil(p.slowMoTimer).toInt()}s  ")
            if (p.isScore2xActive) sb.append("2X ${ceil(p.score2xTimer).toInt()}s  ")
            if (p.wingsRemainingRows > 0) sb.append("WINGS ${p.wingsRemainingRows}  ")
            lbl.isVisible = sb.isNotEmpty()
            lbl.setText(sb.toString().trim())
        }

        // Emergency Police Siren alert
        val sirenActive = world.activeLanes.any { it.sirenActiveTimer > 0f }
        sirenLabel?.isVisible = sirenActive

        // FTUE Tutorial banner (Zone 0 rows 0..15)
        ftueBanner?.isVisible = isFtueActive && world.player.row <= 15

        // Fog Veil & Slow-Mo vignette
        fogVeil?.isVisible = weather == WeatherMode.FOG
        slowMoTint?.isVisible = world.player.isSlowMoActive

        if (world.phase == GamePhase.RESUMING) {
            countdownLabel?.setText(ceil(world.resumeCountdown).toInt().coerceAtLeast(1).toString())
        }
        if (world.phase == GamePhase.REVIVE_PROMPT) {
            reviveTimerLabel?.setText("${i18n.t("revive.title")} (${ceil(world.revivePromptTimer).toInt().coerceAtLeast(1)}s)")
        }
    }

    private fun buildGameplayOverlays() {
        val stageW = this.stage.width
        val stageH = this.stage.height

        // Soft Fog Veil covering top ~22% of screen in Zone 4+ Fog weather (GDD 3.3)
        fogVeil = Image(theme.tintDrawable(Color(0.84f, 0.89f, 0.94f, 0.42f))).apply {
            touchable = Touchable.disabled
            isVisible = false
            setSize(stageW, stageH * 0.22f)
            setPosition(0f, stageH * 0.78f)
        }
        this.stage.addActor(fogVeil)

        // Subtle cool blue tint during Hourglass Slow-Mo (GDD 5.1)
        slowMoTint = Image(theme.tintDrawable(Color(0.10f, 0.42f, 0.88f, 0.14f))).apply {
            touchable = Touchable.disabled
            isVisible = false
            setFillParent(true)
        }
        this.stage.addActor(slowMoTint)
    }

    private fun buildMainMenu(root: Table, world: GameWorld, save: SaveData, snapshotTex: Texture?) {
        // Top currency & retention bar
        val topBar = Table()
        val currPill = Table().apply {
            background = theme.badgeBg
            pad(6f, 12f, 6f, 12f)
            add(Label("${save.currencies.coins} C", theme.labelStyle(theme.smallFont, Color.valueOf("ffd166")))).padRight(12f)
            add(Label("${save.currencies.gems} G", theme.labelStyle(theme.smallFont, Color.valueOf("4cc9f0")))).padRight(12f)
            add(Label("${save.currencies.tokens} T", theme.labelStyle(theme.smallFont, Color.valueOf("c77dff"))))
        }
        topBar.add(currPill).left()
        topBar.add().expandX()

        if (retention.canClaimDailyLogin(save)) {
            val loginBtn = mkBtn(i18n.t("menu.login"), theme.btnAccent, theme.smallFont) {
                callbacks.onClaimDailyLogin()
            }
            topBar.add(loginBtn).height(40f).padRight(8f)
        }

        val giftRemainMs = shopService.freeGiftRemainingMs(save)
        val giftText = if (giftRemainMs <= 0L) i18n.t("menu.gift") else "${(giftRemainMs / 60000L) + 1}m"
        val giftBtn = mkBtn(giftText, if (giftRemainMs <= 0L) theme.btnPrimary else theme.btnSecondary, theme.smallFont) {
            if (giftRemainMs <= 0L) callbacks.onClaimFreeGift(false)
            else openModal(MenuModal.SHOP, world, save, snapshotTex)
        }
        topBar.add(giftBtn).height(40f).right()

        val title = Label(i18n.t("app.title"), theme.labelStyle(theme.titleFont, Color.valueOf("ffd166"))).apply {
            touchable = Touchable.disabled
        }
        val activeChar = CharacterCatalog.byId(save.inventory.selectedCharacterId)
        val bestSub = Label(
            "${i18n.t("menu.best")}: ${save.stats.highScore}  •  ${activeChar.displayName}",
            theme.labelStyle(theme.bodyFont, Color.WHITE)
        ).apply {
            touchable = Touchable.disabled
        }
        val hint = Label(
            if (platform.isMobile) i18n.t("menu.hint_mobile") else i18n.t("menu.hint_desktop"),
            theme.labelStyle(theme.smallFont, Color.valueOf("e0fbfc"))
        ).apply {
            setAlignment(Align.center)
            wrap = true
            touchable = Touchable.disabled
        }

        // Center touch-through spacer so Instant-Play tap works directly on the live 3D world!
        val playBtn = mkBtn(i18n.t("menu.play"), theme.btnPrimary, theme.headingFont) {
            callbacks.onPlayClicked(GameMode.CLASSIC)
        }

        val navRow1 = Table()
        navRow1.add(mkBtn(i18n.t("menu.chars"), theme.btnSecondary, theme.smallFont) {
            openModal(MenuModal.ROSTER, world, save, snapshotTex)
        }).growX().height(48f).pad(4f)
        navRow1.add(mkBtn(i18n.t("menu.gacha"), theme.btnAccent, theme.smallFont) {
            openModal(MenuModal.GACHA, world, save, snapshotTex)
        }).growX().height(48f).pad(4f)
        navRow1.add(mkBtn(i18n.t("menu.shop"), theme.btnSecondary, theme.smallFont) {
            openModal(MenuModal.SHOP, world, save, snapshotTex)
        }).growX().height(48f).pad(4f)

        val navRow2 = Table()
        navRow2.add(mkBtn(i18n.t("menu.quests"), theme.btnSecondary, theme.smallFont) {
            openModal(MenuModal.QUESTS, world, save, snapshotTex)
        }).growX().height(48f).pad(4f)
        navRow2.add(mkBtn(i18n.t("menu.modes"), theme.btnSecondary, theme.smallFont) {
            openModal(MenuModal.MODES, world, save, snapshotTex)
        }).growX().height(48f).pad(4f)
        navRow2.add(mkBtn(i18n.t("menu.settings"), theme.btnSecondary, theme.smallFont) {
            openModal(MenuModal.SETTINGS, world, save, snapshotTex)
        }).growX().height(48f).pad(4f)

        root.top()
        root.add(topBar).growX().row()
        val logoTex = theme.logoTexture
        if (logoTex != null) {
            val logoImg = Image(TextureRegionDrawable(logoTex)).apply {
                touchable = Touchable.disabled
            }
            root.add(logoImg).size(185f, 185f).padTop(10f).row()
        } else {
            root.add(title).padTop(18f).row()
        }
        root.add(bestSub).padTop(4f).row()
        if (!statusBannerText.isNullOrBlank()) {
            val toast = Table().apply {
                background = theme.badgeBg
                pad(6f, 14f, 6f, 14f)
                add(Label(statusBannerText, theme.labelStyle(theme.smallFont, Color.valueOf("80ed99"))))
            }
            root.add(toast).padTop(8f).row()
        }
        // Empty middle area has touchable = disabled so clicks fall through to CrossyInputController!
        val spacer = Actor().apply { touchable = Touchable.disabled }
        root.add(spacer).expandY().fill().row()

        // Bottom 35% Thumb Zone (GDD 7.2)
        root.add(hint).width(440f).padBottom(8f).row()
        root.add(playBtn).width(300f).height(66f).padBottom(10f).row()
        root.add(navRow1).width(460f).row()
        root.add(navRow2).width(460f).padBottom(6f)
    }

    private fun buildGameplayHud(root: Table, world: GameWorld, @Suppress("UNUSED_PARAMETER") save: SaveData) {
        val topRow = Table()
        val pauseBtn = mkBtn("||", theme.btnSecondary, theme.headingFont) { callbacks.onPauseClicked() }
        scoreLabel = Label(world.player.score.toString(), theme.labelStyle(theme.titleFont, Color.WHITE))
        val rightCol = Table()
        coinLabel = Label("+${world.player.runCoins}", theme.labelStyle(theme.bodyFont, Color.valueOf("ffd166")))
        zoneLabel = Label("Z${world.player.currentZone}", theme.labelStyle(theme.smallFont, Color.valueOf("a8dadc")))
        timerLabel = Label("60.0s", theme.labelStyle(theme.headingFont, Color.valueOf("80ed99"))).apply {
            isVisible = world.gameMode == GameMode.TIME_ATTACK
        }
        rightCol.add(coinLabel).right().row()
        rightCol.add(zoneLabel).right().row()
        rightCol.add(timerLabel).right()

        topRow.add(pauseBtn).size(52f, 52f).left().top()
        topRow.add(scoreLabel).expandX().center().top()
        topRow.add(rightCol).right().top()

        streakLabel = Label("", theme.labelStyle(theme.bodyFont, Color.valueOf("ffbe0b"))).apply { isVisible = false }
        powerUpLabel = Label("", theme.labelStyle(theme.smallFont, Color.valueOf("80ffdb"))).apply { isVisible = false }
        sirenLabel = Label(i18n.t("hud.siren"), theme.labelStyle(theme.headingFont, Color.valueOf("ff4d6d"))).apply {
            isVisible = false
        }
        ftueBanner = Label(i18n.t("hud.ftue_hint"), theme.labelStyle(theme.smallFont, Color.valueOf("fff3b0"))).apply {
            setAlignment(Align.center)
            wrap = true
            isVisible = false
        }

        root.top()
        root.add(topRow).growX().row()
        root.add(streakLabel).padTop(4f).row()
        root.add(powerUpLabel).padTop(2f).row()
        root.add(sirenLabel).padTop(8f).row()
        root.add().expandY().row()
        root.add(ftueBanner).width(460f).padBottom(16f)
    }

    private fun buildPauseOverlay(root: Table) {
        val card = Table().apply {
            background = theme.panelDark
            pad(26f)
        }
        card.add(Label(i18n.t("pause.title"), theme.labelStyle(theme.titleFont, Color.valueOf("ffd166")))).padBottom(20f).row()
        card.add(mkBtn(i18n.t("pause.resume"), theme.btnPrimary, theme.headingFont) { callbacks.onResumeClicked() })
            .width(280f).height(62f).padBottom(12f).row()
        card.add(mkBtn(i18n.t("pause.home"), theme.btnSecondary, theme.bodyFont) { callbacks.onGoHomeClicked() })
            .width(280f).height(52f)
        root.center().add(card)
    }

    private fun buildResumeCountdown(root: Table) {
        countdownLabel = Label("3", theme.labelStyle(theme.titleFont, Color.valueOf("ffd166"))).apply {
            setFontScale(1.8f)
        }
        root.center().add(countdownLabel)
    }

    private fun buildRevivePrompt(root: Table, save: SaveData) {
        val card = Table().apply {
            background = theme.panelDark
            pad(24f)
        }
        reviveTimerLabel = Label("${i18n.t("revive.title")} (5s)", theme.labelStyle(theme.headingFont, Color.valueOf("ffd166")))
        card.add(reviveTimerLabel).padBottom(14f).row()

        if (!reviveErrorText.isNullOrBlank()) {
            val err = Label(reviveErrorText, theme.labelStyle(theme.smallFont, Color.valueOf("ff6b6b"))).apply {
                wrap = true
                setAlignment(Align.center)
            }
            card.add(err).width(320f).padBottom(10f).row()
        }

        card.add(mkBtn(i18n.t("revive.ad"), theme.btnPrimary, theme.bodyFont) { callbacks.onReviveViaAd() })
            .width(320f).height(58f).padBottom(10f).row()

        val canGem = save.currencies.gems >= 5
        card.add(
            mkBtn(
                "${i18n.t("revive.gem")} (${save.currencies.gems})",
                if (canGem) theme.btnAccent else theme.btnSecondary,
                theme.bodyFont
            ) { if (canGem) callbacks.onReviveViaGems() }
        ).width(320f).height(52f).padBottom(10f).row()

        card.add(mkBtn(i18n.t("revive.skip"), theme.btnSecondary, theme.smallFont) { callbacks.onSkipRevive() })
            .width(180f).height(44f)
        root.center().add(card)
    }

    private fun buildGameOver(root: Table, world: GameWorld, save: SaveData, snapshotTex: Texture?) {
        val card = Table().apply {
            background = theme.panelDark
            pad(20f)
        }
        card.add(Label(i18n.t("gameover.title"), theme.labelStyle(theme.titleFont, Color.valueOf("ff6b6b")))).padBottom(6f).row()
        card.add(
            Label(
                "${i18n.t("gameover.score")}: ${world.player.score}   |   ${i18n.t("gameover.best")}: ${save.stats.highScore}",
                theme.labelStyle(theme.headingFont, Color.WHITE)
            )
        ).padBottom(4f).row()
        card.add(Label("+${world.player.runCoins} Coins  •  Total: ${save.currencies.coins}", theme.labelStyle(theme.bodyFont, Color.valueOf("ffd166"))))
            .padBottom(10f).row()

        if (!secretUnlockedBanner.isNullOrBlank()) {
            card.add(Label(secretUnlockedBanner, theme.labelStyle(theme.smallFont, Color.valueOf("80ffdb")))).padBottom(8f).row()
        }

        // Polaroid Death Snapshot (GDD 7.2)
        if (snapshotTex != null) {
            val polaroid = Table().apply {
                background = theme.polaroidBg
                pad(8f, 8f, 18f, 8f)
                add(Image(TextureRegionDrawable(snapshotTex))).size(170f, 170f).row()
                add(Label("#CrossyJourney • ${world.player.score}", theme.labelStyle(theme.smallFont, Color.DARK_GRAY))).padTop(4f)
            }
            card.add(polaroid).padBottom(10f).row()
            card.add(mkBtn(i18n.t("gameover.share"), theme.btnSecondary, theme.smallFont) { callbacks.onShareSnapshot() })
                .width(240f).height(42f).padBottom(10f).row()
        }

        if (doubleCoinsOfferAvailable && !doubleCoinsClaimed) {
            card.add(mkBtn("${i18n.t("gameover.x2coins")} (+${world.player.runCoins})", theme.btnAccent, theme.smallFont) {
                callbacks.onDoubleCoinsViaAd()
            }).width(320f).height(48f).padBottom(10f).row()
        }

        val btnRow = Table()
        btnRow.add(mkBtn(i18n.t("gameover.retry"), theme.btnPrimary, theme.headingFont) { callbacks.onRetryClicked() })
            .width(200f).height(62f).padRight(10f)
        btnRow.add(mkBtn(i18n.t("gameover.home"), theme.btnSecondary, theme.bodyFont) { callbacks.onGoHomeClicked() })
            .width(150f).height(62f)
        card.add(btnRow)

        root.center().add(card)
    }

    // --- MODAL SCREENS (ROSTER, GACHA, SHOP, QUESTS, MODES, SETTINGS) ---

    private fun buildModalOverlay(root: Table, world: GameWorld, save: SaveData, snapshotTex: Texture?) {
        val card = Table().apply {
            background = theme.panelDark
            pad(16f)
        }
        val titleKey = when (activeModal) {
            MenuModal.ROSTER -> "menu.chars"
            MenuModal.GACHA -> "gacha.title"
            MenuModal.SHOP -> "shop.title"
            MenuModal.QUESTS -> "quests.title"
            MenuModal.MODES -> "modes.title"
            MenuModal.SETTINGS -> "settings.title"
            MenuModal.NONE -> "app.title"
        }

        val header = Table()
        header.add(Label(i18n.t(titleKey), theme.labelStyle(theme.headingFont, Color.valueOf("ffd166")))).left().expandX()
        header.add(mkBtn("X", theme.btnDanger, theme.bodyFont) { closeModal(world, save, snapshotTex) }).size(46f, 46f).right()
        card.add(header).growX().padBottom(8f).row()

        // Currency strip inside modals
        card.add(
            Label(
                "${save.currencies.coins} Coins  •  ${save.currencies.gems} Gems  •  ${save.currencies.tokens} Tokens",
                theme.labelStyle(theme.smallFont, Color.valueOf("e0fbfc"))
            )
        ).padBottom(8f).row()

        if (!statusBannerText.isNullOrBlank()) {
            card.add(Label(statusBannerText, theme.labelStyle(theme.smallFont, Color.valueOf("80ed99")))).padBottom(8f).row()
        }

        val content = Table().apply { top().left() }
        when (activeModal) {
            MenuModal.ROSTER -> fillRosterModal(content, save)
            MenuModal.GACHA -> fillGachaModal(content, save)
            MenuModal.SHOP -> fillShopModal(content, save)
            MenuModal.QUESTS -> fillQuestsModal(content, save)
            MenuModal.MODES -> fillModesModal(content, save)
            MenuModal.SETTINGS -> fillSettingsModal(content, save)
            MenuModal.NONE -> Unit
        }

        val scroll = ScrollPane(content).apply {
            setFadeScrollBars(false)
            setScrollingDisabled(true, false)
        }
        card.add(scroll).grow().row()

        root.add(card).grow().maxWidth(520f)
    }

    private fun fillRosterModal(content: Table, save: SaveData) {
        val unlockedCount = save.inventory.unlockedCharacters.size
        content.add(Label("$unlockedCount / ${CharacterCatalog.ALL.size}", theme.labelStyle(theme.bodyFont, Color.WHITE))).padBottom(8f).row()

        for (def in CharacterCatalog.ALL) {
            val owned = def.id in save.inventory.unlockedCharacters
            val equipped = def.id == save.inventory.selectedCharacterId
            val row = Table().apply {
                background = theme.panelCard
                pad(8f)
            }
            val info = Table().apply { left() }
            info.add(Label(def.displayName, theme.labelStyle(theme.bodyFont, Color.valueOf(def.rarity.colorHex)))).left().row()
            val sub = buildString {
                append(def.rarity.name)
                if (def.biomeId != "classic_meadow") append(" • Biome: ${def.biomeId}")
                if (def.secretHint != null && !owned) append("\n${def.secretHint}")
            }
            info.add(Label(sub, theme.labelStyle(theme.smallFont, Color.LIGHT_GRAY))).left()
            row.add(info).expandX().left()

            when {
                equipped -> row.add(Label(i18n.t("common.equipped"), theme.labelStyle(theme.smallFont, Color.valueOf("80ed99")))).right()
                owned -> row.add(mkBtn(i18n.t("common.equip"), theme.btnPrimary, theme.smallFont) {
                    callbacks.onSelectCharacter(def.id)
                }).width(96f).height(40f).right()
                def.isSecretOnly -> row.add(Label("SECRET", theme.labelStyle(theme.smallFont, Color.valueOf("ffbe0b")))).right()
                else -> {
                    val buyBox = Table()
                    buyBox.add(mkBtn("${def.rarity.directTokenCost}T", theme.btnSecondary, theme.smallFont) {
                        callbacks.onBuyCharacterTokens(def.id)
                    }).height(36f).padRight(4f)
                    buyBox.add(mkBtn("${def.rarity.directGemCost}G", theme.btnAccent, theme.smallFont) {
                        callbacks.onBuyCharacterGems(def.id)
                    }).height(36f)
                    row.add(buyBox).right()
                }
            }
            content.add(row).growX().padBottom(6f).row()
        }
    }

    private fun fillGachaModal(content: Table, save: SaveData) {
        val pityInfo = Label(
            "Pity Rare+: ${save.gacha.pityRareCounter}/10   •   Pity Epic+: ${save.gacha.pityEpicCounter}/30\nDrop: Common 60% • Rare 25% • Epic 12% • Legendary 3%",
            theme.labelStyle(theme.smallFont, Color.valueOf("e0fbfc"))
        ).apply {
            setAlignment(Align.center)
            wrap = true
        }
        content.add(pityInfo).growX().padBottom(12f).row()

        lastGachaResult?.let { res ->
            val resCard = Table().apply {
                background = theme.panelCard
                pad(14f)
            }
            if (res.success && res.character != null) {
                val c = res.character
                val tag = if (res.isDuplicate) "${i18n.t("gacha.dup")} +${res.refundedTokens}T" else i18n.t("gacha.new")
                resCard.add(Label(tag, theme.labelStyle(theme.smallFont, Color.valueOf("ffd166")))).row()
                resCard.add(Label("${c.displayName} (${c.rarity.name})", theme.labelStyle(theme.headingFont, Color.valueOf(c.rarity.colorHex)))).padTop(4f).row()
                if (res.pityTriggered) {
                    resCard.add(Label("PITY BONUS!", theme.labelStyle(theme.smallFont, Color.valueOf("80ffdb")))).padTop(2f)
                }
            } else {
                resCard.add(Label(res.errorKey ?: "Not enough currency", theme.labelStyle(theme.bodyFont, Color.valueOf("ff6b6b"))))
            }
            content.add(resCard).growX().padBottom(14f).row()
        }

        content.add(mkBtn(i18n.t("gacha.standard"), theme.btnPrimary, theme.bodyFont) { callbacks.onSpinGacha(false) })
            .growX().height(58f).padBottom(10f).row()
        content.add(mkBtn(i18n.t("gacha.premium"), theme.btnAccent, theme.bodyFont) { callbacks.onSpinGacha(true) })
            .growX().height(58f).padBottom(10f).row()
        content.add(mkBtn(i18n.t("gacha.free50"), theme.btnSecondary, theme.smallFont) { callbacks.onWatchAdBonusCoins() })
            .growX().height(48f)
    }

    private fun fillShopModal(content: Table, save: SaveData) {
        // 4h Free Gift section
        val giftRemainMs = shopService.freeGiftRemainingMs(save)
        val giftRow = Table().apply {
            background = theme.panelCard
            pad(10f)
        }
        val giftDesc = if (giftRemainMs <= 0L) "4h Free Gift Ready (50-90 Coins)!" else "Next Gift in ${(giftRemainMs / 60000L) + 1} min"
        giftRow.add(Label(giftDesc, theme.labelStyle(theme.smallFont, Color.WHITE))).expandX().left()
        giftRow.add(
            mkBtn(if (giftRemainMs <= 0L) i18n.t("common.claim") else "AD SKIP", theme.btnPrimary, theme.smallFont) {
                callbacks.onClaimFreeGift(giftRemainMs > 0L)
            }
        ).width(105f).height(40f)
        content.add(giftRow).growX().padBottom(12f).row()

        // Power-Up Upgrades Lv.1 -> Lv.5
        content.add(Label(i18n.t("shop.powerups"), theme.labelStyle(theme.bodyFont, Color.valueOf("ffd166")))).left().padBottom(6f).row()
        val lv = save.inventory.powerUpLevels
        val upgrades = listOf(
            Triple("shield", "Bubble Shield", lv.shield),
            Triple("magnet", "Coin Magnet", lv.magnet),
            Triple("slowmo", "Hourglass Slow-Mo", lv.slowmo),
            Triple("wings", "Rocket / Wings", lv.wings),
            Triple("score2x", "2x Score Star", lv.score2x)
        )
        for ((key, title, curLv) in upgrades) {
            val row = Table().apply { background = theme.panelCard; pad(8f) }
            row.add(Label("$title  (Lv.$curLv/5)", theme.labelStyle(theme.smallFont, Color.WHITE))).expandX().left()
            val cost = shopService.upgradeCostForLevel(curLv)
            if (cost == null) {
                row.add(Label(i18n.t("common.max"), theme.labelStyle(theme.smallFont, Color.valueOf("80ed99"))))
            } else {
                row.add(mkBtn("$cost C", theme.btnPrimary, theme.smallFont) { callbacks.onUpgradePowerUp(key) })
                    .width(96f).height(38f)
            }
            content.add(row).growX().padBottom(6f).row()
        }

        // IAP Storefront Catalog
        content.add(Label(i18n.t("shop.iap"), theme.labelStyle(theme.bodyFont, Color.valueOf("4cc9f0")))).left().padTop(8f).padBottom(6f).row()
        for (p in platform.iap.getCatalog()) {
            val owned = (p.skuId == "starter_pack" && save.inventory.starterPackOwned) ||
                (p.skuId == "remove_ads" && save.inventory.removeAdsOwned) ||
                (p.skuId == "season_pass" && save.inventory.seasonPassPremium)
            val row = Table().apply { background = theme.panelCard; pad(8f) }
            row.add(Label(i18n.t(p.titleKey), theme.labelStyle(theme.smallFont, Color.WHITE)).apply { wrap = true })
                .expandX().fillX().left().padRight(8f)
            if (owned) {
                row.add(Label(i18n.t("common.claimed"), theme.labelStyle(theme.smallFont, Color.valueOf("80ed99"))))
            } else {
                row.add(mkBtn(p.priceUsd, theme.btnAccent, theme.smallFont) { callbacks.onPurchaseIap(p.skuId) })
                    .width(90f).height(38f)
            }
            content.add(row).growX().padBottom(6f).row()
        }
    }

    private fun fillQuestsModal(content: Table, save: SaveData) {
        // Daily Login Calendar summary
        val loginCard = Table().apply { background = theme.panelCard; pad(10f) }
        loginCard.add(
            Label(
                "${i18n.t("menu.login")}: Day ${save.retention.dailyLoginDay}/28 (D7 Rare • D28 Epic)",
                theme.labelStyle(theme.smallFont, Color.valueOf("ffd166"))
            )
        ).expandX().left()
        if (retention.canClaimDailyLogin(save)) {
            loginCard.add(mkBtn(i18n.t("common.claim"), theme.btnPrimary, theme.smallFont) { callbacks.onClaimDailyLogin() })
                .width(90f).height(38f)
        } else {
            loginCard.add(Label(i18n.t("common.claimed"), theme.labelStyle(theme.smallFont, Color.GRAY)))
        }
        content.add(loginCard).growX().padBottom(10f).row()

        // Daily Quests
        content.add(Label(i18n.t("quests.daily"), theme.labelStyle(theme.bodyFont, Color.valueOf("80ffdb")))).left().padBottom(6f).row()
        save.retention.dailyQuests.forEachIndexed { idx, q ->
            val row = Table().apply { background = theme.panelCard; pad(8f) }
            val txt = Label("${i18n.questTitle(q)}  (${q.progress}/${q.target})\n+${q.rewardCoins}C  +${q.rewardExp} EXP", theme.labelStyle(theme.smallFont, Color.WHITE)).apply {
                wrap = true
            }
            row.add(txt).expandX().fillX().left().padRight(6f)
            when {
                q.claimed -> row.add(Label(i18n.t("common.claimed"), theme.labelStyle(theme.smallFont, Color.GRAY)))
                q.isCompleted -> row.add(mkBtn(i18n.t("common.claim"), theme.btnPrimary, theme.smallFont) {
                    callbacks.onClaimQuest(q.id)
                }).width(84f).height(38f)
                else -> {
                    val rerollLbl = if (!save.retention.dailyRerollUsed) i18n.t("quests.reroll") else "AD"
                    row.add(mkBtn(rerollLbl, theme.btnSecondary, theme.smallFont) {
                        callbacks.onRerollDailyQuest(idx, save.retention.dailyRerollUsed)
                    }).width(74f).height(36f)
                }
            }
            content.add(row).growX().padBottom(6f).row()
        }

        // Weekly Quests
        content.add(Label(i18n.t("quests.weekly"), theme.labelStyle(theme.bodyFont, Color.valueOf("c77dff")))).left().padTop(8f).padBottom(6f).row()
        for (q in save.retention.weeklyQuests) {
            val row = Table().apply { background = theme.panelCard; pad(8f) }
            val txt = Label("${i18n.questTitle(q)}  (${q.progress}/${q.target})\n+${q.rewardCoins}C +5G", theme.labelStyle(theme.smallFont, Color.WHITE)).apply {
                wrap = true
            }
            row.add(txt).expandX().fillX().left().padRight(6f)
            when {
                q.claimed -> row.add(Label(i18n.t("common.claimed"), theme.labelStyle(theme.smallFont, Color.GRAY)))
                q.isCompleted -> row.add(mkBtn(i18n.t("common.claim"), theme.btnPrimary, theme.smallFont) {
                    callbacks.onClaimQuest(q.id)
                }).width(84f).height(38f)
                else -> row.add(Label("${(q.progress * 100 / q.target.coerceAtLeast(1))}%", theme.labelStyle(theme.smallFont, Color.LIGHT_GRAY)))
            }
            content.add(row).growX().padBottom(6f).row()
        }

        // Season Pass 30 Tiers
        val curTier = retention.seasonTier(save)
        content.add(
            Label(
                "${i18n.t("quests.pass")} — Tier $curTier/30 (${save.retention.seasonExp} EXP)",
                theme.labelStyle(theme.bodyFont, Color.valueOf("ffd166"))
            )
        ).left().padTop(10f).padBottom(6f).row()

        val displayUpTo = (curTier + 3).coerceIn(5, RetentionEngine.MAX_SEASON_TIERS)
        for (tier in 1..displayUpTo) {
            val row = Table().apply { background = theme.panelCard; pad(6f) }
            val unlocked = curTier >= tier
            row.add(Label("Tier $tier", theme.labelStyle(theme.smallFont, if (unlocked) Color.WHITE else Color.GRAY))).width(70f).left()

            val freeClaimed = tier in save.retention.claimedFreeTiers
            val premClaimed = tier in save.retention.claimedPremiumTiers
            row.add(
                mkBtn(if (freeClaimed) "OK" else "FREE", if (unlocked && !freeClaimed) theme.btnPrimary else theme.btnSecondary, theme.smallFont) {
                    if (unlocked && !freeClaimed) callbacks.onClaimSeasonTier(tier, false)
                }
            ).width(84f).height(34f).padRight(6f)
            row.add(
                mkBtn(
                    if (premClaimed) "OK" else if (save.inventory.seasonPassPremium) "PRO" else "LOCK",
                    if (unlocked && save.inventory.seasonPassPremium && !premClaimed) theme.btnAccent else theme.btnSecondary,
                    theme.smallFont
                ) {
                    if (unlocked && save.inventory.seasonPassPremium && !premClaimed) callbacks.onClaimSeasonTier(tier, true)
                }
            ).width(84f).height(34f)
            content.add(row).growX().padBottom(4f).row()
        }
    }

    private fun fillModesModal(content: Table, save: SaveData) {
        val dailyInfo = DailyChallengeProvider.today()

        content.add(mkBtn(i18n.t("modes.classic"), theme.btnPrimary, theme.bodyFont) {
            callbacks.onPlayClicked(GameMode.CLASSIC)
        }).growX().height(54f).padBottom(8f).row()

        val dailyBtnText = "${i18n.t("modes.daily")} (${dailyInfo.dateKey})\n${i18n.modifierLabel(dailyInfo.modifier)}"
        content.add(mkBtn(dailyBtnText, theme.btnAccent, theme.smallFont) {
            callbacks.onPlayClicked(GameMode.DAILY_CHALLENGE)
        }).growX().height(64f).padBottom(8f).row()

        content.add(mkBtn("${i18n.t("modes.time_attack")}  (Best: ${save.stats.timeAttackBest})", theme.btnSecondary, theme.bodyFont) {
            callbacks.onPlayClicked(GameMode.TIME_ATTACK)
        }).growX().height(54f).padBottom(8f).row()

        val ghostLbl = if (hasSavedGhostReplay) i18n.t("modes.ghost") else "${i18n.t("modes.ghost")} (Chơi Classic trước)"
        content.add(mkBtn(ghostLbl, if (hasSavedGhostReplay) theme.btnPrimary else theme.btnSecondary, theme.smallFont) {
            if (hasSavedGhostReplay) callbacks.onPlayClicked(GameMode.GHOST_RACE)
        }).growX().height(52f).padBottom(14f).row()

        // Weekly League 30-player Bracket
        val tierName = RetentionEngine.LEAGUE_TIERS[save.retention.leagueTierIndex.coerceIn(0, RetentionEngine.LEAGUE_TIERS.lastIndex)]
        content.add(Label("${i18n.t("modes.league")} — $tierName", theme.labelStyle(theme.bodyFont, Color.valueOf("ffd166")))).left().padBottom(6f).row()

        val bracket = retention.buildWeeklyLeagueBracket(save)
        for (member in bracket.take(15)) {
            val row = Table().apply {
                background = if (member.isPlayer) theme.badgeBg else theme.panelCard
                pad(5f, 10f, 5f, 10f)
            }
            val rankColor = when {
                member.isPlayer -> Color.valueOf("80ffdb")
                member.rank <= 5 -> Color.valueOf("ffd166")
                else -> Color.WHITE
            }
            row.add(Label("#${member.rank}", theme.labelStyle(theme.smallFont, rankColor))).width(42f).left()
            row.add(Label(member.name, theme.labelStyle(theme.smallFont, rankColor))).expandX().left()
            row.add(Label("${member.score}", theme.labelStyle(theme.smallFont, rankColor))).right()
            content.add(row).growX().padBottom(3f).row()
        }
    }

    private fun fillSettingsModal(content: Table, save: SaveData) {
        val s = save.settings
        addSettingRow(content, i18n.t("settings.bgm"), "${(s.bgmVolume * 100).toInt()}%") {
            s.bgmVolume = when {
                s.bgmVolume < 0.1f -> 0.5f
                s.bgmVolume < 0.7f -> 0.8f
                s.bgmVolume < 0.95f -> 1.0f
                else -> 0.0f
            }
            callbacks.onSettingsChanged()
        }
        addSettingRow(content, i18n.t("settings.sfx"), "${(s.sfxVolume * 100).toInt()}%") {
            s.sfxVolume = when {
                s.sfxVolume < 0.1f -> 0.5f
                s.sfxVolume < 0.95f -> 1.0f
                else -> 0.0f
            }
            callbacks.onSettingsChanged()
        }
        addSettingRow(content, i18n.t("settings.haptics"), if (s.haptics) "ON" else "OFF") {
            s.haptics = !s.haptics
            callbacks.onSettingsChanged()
        }
        addSettingRow(content, i18n.t("settings.weather"), if (s.weatherEnabled) "ON" else "OFF") {
            s.weatherEnabled = !s.weatherEnabled
            callbacks.onSettingsChanged()
        }
        addSettingRow(content, i18n.t("settings.reduced"), if (s.reducedMotion) "ON" else "OFF") {
            s.reducedMotion = !s.reducedMotion
            callbacks.onSettingsChanged()
        }
        addSettingRow(content, i18n.t("settings.colorblind"), if (s.colorblindMode) "ON" else "OFF") {
            s.colorblindMode = !s.colorblindMode
            callbacks.onSettingsChanged()
        }

        // Language selector (VI / EN / JP)
        val langRow = Table().apply { background = theme.panelCard; pad(8f) }
        langRow.add(Label(i18n.t("settings.lang"), theme.labelStyle(theme.smallFont, Color.WHITE))).expandX().left()
        for (code in arrayOf("vi", "en", "jp")) {
            val active = s.language.equals(code, ignoreCase = true)
            langRow.add(mkBtn(code.uppercase(), if (active) theme.btnPrimary else theme.btnSecondary, theme.smallFont) {
                callbacks.onLanguageChanged(code)
            }).width(56f).height(36f).padLeft(4f)
        }
        content.add(langRow).growX().padBottom(10f).row()

        content.add(mkBtn(i18n.t("settings.cloud"), theme.btnSecondary, theme.smallFont) { callbacks.onCloudSyncClicked() })
            .growX().height(46f).padBottom(8f).row()
        content.add(mkBtn(i18n.t("settings.ftue"), theme.btnSecondary, theme.smallFont) { callbacks.onReplayFtueClicked() })
            .growX().height(46f)
    }

    private fun addSettingRow(content: Table, label: String, valueText: String, onToggle: () -> Unit) {
        val row = Table().apply { background = theme.panelCard; pad(8f) }
        row.add(Label(label, theme.labelStyle(theme.smallFont, Color.WHITE))).expandX().left()
        row.add(mkBtn(valueText, theme.btnPrimary, theme.smallFont, onToggle)).width(92f).height(36f)
        content.add(row).growX().padBottom(6f).row()
    }

    private fun mkBtn(
        text: String,
        bg: com.badlogic.gdx.scenes.scene2d.utils.Drawable,
        font: com.badlogic.gdx.graphics.g2d.BitmapFont,
        onClick: () -> Unit
    ): TextButton {
        val down = if (bg === theme.btnPrimary) theme.btnPrimaryDown else theme.btnSecondaryDown
        val btn = TextButton(text, theme.buttonStyle(bg, down, font))
        btn.addListener(object : ClickListener() {
            override fun clicked(event: InputEvent?, x: Float, y: Float) {
                callbacks.onUiClickSound()
                onClick()
            }
        })
        return btn
    }

    private fun clearDynamicRefs() {
        scoreLabel = null
        coinLabel = null
        zoneLabel = null
        timerLabel = null
        streakLabel = null
        powerUpLabel = null
        sirenLabel = null
        ftueBanner = null
        fogVeil = null
        slowMoTint = null
        countdownLabel = null
        reviveTimerLabel = null
    }
}
