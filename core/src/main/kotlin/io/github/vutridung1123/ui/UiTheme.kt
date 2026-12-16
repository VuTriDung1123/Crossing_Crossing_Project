package io.github.vutridung1123.ui

import com.badlogic.gdx.Gdx
import com.badlogic.gdx.graphics.Color
import com.badlogic.gdx.graphics.Pixmap
import com.badlogic.gdx.graphics.Texture
import com.badlogic.gdx.graphics.g2d.BitmapFont
import com.badlogic.gdx.graphics.g2d.NinePatch
import com.badlogic.gdx.graphics.g2d.freetype.FreeTypeFontGenerator
import com.badlogic.gdx.scenes.scene2d.ui.Label
import com.badlogic.gdx.scenes.scene2d.ui.TextButton
import com.badlogic.gdx.scenes.scene2d.utils.Drawable
import com.badlogic.gdx.scenes.scene2d.utils.NinePatchDrawable
import com.badlogic.gdx.scenes.scene2d.utils.TextureRegionDrawable
import com.badlogic.gdx.utils.Disposable

class UiTheme : Disposable {
    private val textures = ArrayList<Texture>()
    private var fontGenerator: FreeTypeFontGenerator? = null
    private var bodyGenerator: FreeTypeFontGenerator? = null

    lateinit var titleFont: BitmapFont private set
    lateinit var headingFont: BitmapFont private set
    lateinit var bodyFont: BitmapFont private set
    lateinit var smallFont: BitmapFont private set

    lateinit var panelDark: Drawable private set
    lateinit var panelCard: Drawable private set
    lateinit var btnPrimary: Drawable private set
    lateinit var btnPrimaryDown: Drawable private set
    lateinit var btnSecondary: Drawable private set
    lateinit var btnSecondaryDown: Drawable private set
    lateinit var btnAccent: Drawable private set
    lateinit var btnDanger: Drawable private set
    lateinit var badgeBg: Drawable private set
    lateinit var polaroidBg: Drawable private set
    lateinit var whitePixel: Texture private set
    var logoTexture: Texture? = null
        private set

    var currentFontLocale: String = "vi"
        private set

    init {
        buildDrawables()
        loadFontsForLocale("vi")
    }

    fun loadFontsForLocale(locale: String) {
        val useJp = locale.equals("jp", ignoreCase = true) || locale.equals("ja", ignoreCase = true)
        if (this::titleFont.isInitialized && (useJp == (currentFontLocale == "jp"))) return
        disposeFonts()
        currentFontLocale = if (useJp) "jp" else locale.lowercase()

        val primaryPath = if (useJp) "fonts/KosugiMaru-Regular.ttf" else "fonts/BeVietnamPro-Bold.ttf"
        val bodyPath = if (useJp) "fonts/KosugiMaru-Regular.ttf" else "fonts/BeVietnamPro-Medium.ttf"

        val primaryFile = Gdx.files.internal(primaryPath)
        val bodyFile = Gdx.files.internal(bodyPath)
        if (primaryFile.exists() && bodyFile.exists()) {
            fontGenerator = FreeTypeFontGenerator(primaryFile)
            bodyGenerator = FreeTypeFontGenerator(bodyFile)
            titleFont = generateFont(fontGenerator!!, size = 48, borderWidth = 3f, shadow = true)
            headingFont = generateFont(fontGenerator!!, size = 28, borderWidth = 2f, shadow = true)
            bodyFont = generateFont(bodyGenerator!!, size = 20, borderWidth = 1.2f, shadow = false)
            smallFont = generateFont(bodyGenerator!!, size = 15, borderWidth = 1f, shadow = false)
        } else {
            titleFont = BitmapFont().apply { data.setScale(2.8f) }
            headingFont = BitmapFont().apply { data.setScale(1.8f) }
            bodyFont = BitmapFont().apply { data.setScale(1.3f) }
            smallFont = BitmapFont().apply { data.setScale(1.0f) }
        }
    }

    private fun generateFont(
        gen: FreeTypeFontGenerator,
        size: Int,
        borderWidth: Float,
        shadow: Boolean
    ): BitmapFont {
        val param = FreeTypeFontGenerator.FreeTypeFontParameter().apply {
            this.size = size
            this.incremental = true
            this.color = Color.WHITE
            this.borderWidth = borderWidth
            this.borderColor = Color(0.08f, 0.10f, 0.16f, 0.90f)
            if (shadow) {
                this.shadowOffsetX = 2
                this.shadowOffsetY = 3
                this.shadowColor = Color(0f, 0f, 0f, 0.45f)
            }
            this.minFilter = Texture.TextureFilter.Linear
            this.magFilter = Texture.TextureFilter.Linear
        }
        return gen.generateFont(param)
    }

    private fun buildDrawables() {
        whitePixel = makeSolidTex(Color.WHITE)
        panelDark = makeRoundedDrawable(Color(0.06f, 0.08f, 0.14f, 0.86f), Color(0.24f, 0.30f, 0.44f, 0.9f))
        panelCard = makeRoundedDrawable(Color(0.11f, 0.15f, 0.24f, 0.92f), Color(0.32f, 0.40f, 0.56f, 0.9f))
        btnPrimary = makeRoundedDrawable(Color.valueOf("2ec4b6"), Color.valueOf("1b8a7f"))
        btnPrimaryDown = makeRoundedDrawable(Color.valueOf("1b8a7f"), Color.valueOf("13645c"))
        btnSecondary = makeRoundedDrawable(Color.valueOf("3a506b"), Color.valueOf("243447"))
        btnSecondaryDown = makeRoundedDrawable(Color.valueOf("243447"), Color.valueOf("16202c"))
        btnAccent = makeRoundedDrawable(Color.valueOf("ff9f1c"), Color.valueOf("c97400"))
        btnDanger = makeRoundedDrawable(Color.valueOf("e63946"), Color.valueOf("a61c28"))
        badgeBg = makeRoundedDrawable(Color(0.08f, 0.10f, 0.18f, 0.72f), Color(1f, 1f, 1f, 0.25f))
        polaroidBg = makeRoundedDrawable(Color.valueOf("f8f9fa"), Color.valueOf("ced4da"))

        val logoFile = Gdx.files.internal("logo.png")
        if (logoFile.exists()) {
            val tex = Texture(logoFile)
            tex.setFilter(Texture.TextureFilter.Linear, Texture.TextureFilter.Linear)
            textures.add(tex)
            logoTexture = tex
        }
    }

    private fun makeSolidTex(color: Color): Texture {
        val pm = Pixmap(2, 2, Pixmap.Format.RGBA8888)
        pm.setColor(color)
        pm.fill()
        val t = Texture(pm)
        pm.dispose()
        textures.add(t)
        return t
    }

    private fun makeRoundedDrawable(fill: Color, border: Color): Drawable {
        val size = 32
        val pm = Pixmap(size, size, Pixmap.Format.RGBA8888)
        pm.setColor(0f, 0f, 0f, 0f)
        pm.fill()

        val radius = 7
        drawRoundedRect(pm, 0, 0, size, size, radius, border)
        drawRoundedRect(pm, 2, 2, size - 4, size - 6, (radius - 1).coerceAtLeast(2), fill)

        val tex = Texture(pm)
        pm.dispose()
        tex.setFilter(Texture.TextureFilter.Linear, Texture.TextureFilter.Linear)
        textures.add(tex)
        return NinePatchDrawable(NinePatch(tex, 10, 10, 10, 12))
    }

    private fun drawRoundedRect(pm: Pixmap, x: Int, y: Int, w: Int, h: Int, r: Int, color: Color) {
        pm.setColor(color)
        pm.fillRectangle(x + r, y, w - 2 * r, h)
        pm.fillRectangle(x, y + r, w, h - 2 * r)
        pm.fillCircle(x + r, y + r, r)
        pm.fillCircle(x + w - r - 1, y + r, r)
        pm.fillCircle(x + r, y + h - r - 1, r)
        pm.fillCircle(x + w - r - 1, y + h - r - 1, r)
    }

    fun labelStyle(font: BitmapFont = bodyFont, color: Color = Color.WHITE): Label.LabelStyle =
        Label.LabelStyle(font, color)

    fun buttonStyle(
        up: Drawable = btnPrimary,
        down: Drawable = btnPrimaryDown,
        font: BitmapFont = bodyFont,
        fontColor: Color = Color.WHITE
    ): TextButton.TextButtonStyle = TextButton.TextButtonStyle().apply {
        this.up = up
        this.down = down
        this.font = font
        this.fontColor = fontColor
    }

    fun tintDrawable(color: Color): Drawable = TextureRegionDrawable(whitePixel).tint(color)

    private fun disposeFonts() {
        if (this::titleFont.isInitialized) titleFont.dispose()
        if (this::headingFont.isInitialized) headingFont.dispose()
        if (this::bodyFont.isInitialized) bodyFont.dispose()
        if (this::smallFont.isInitialized) smallFont.dispose()
        fontGenerator?.dispose()
        bodyGenerator?.dispose()
        fontGenerator = null
        bodyGenerator = null
    }

    override fun dispose() {
        disposeFonts()
        for (i in 0 until textures.size) {
            textures[i].dispose()
        }
        textures.clear()
    }
}
