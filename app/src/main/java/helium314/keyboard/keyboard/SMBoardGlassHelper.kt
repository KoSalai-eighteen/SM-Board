// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.keyboard

import helium314.keyboard.keyboard.internal.KeyPreviewView

import android.content.Context
import android.content.SharedPreferences
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.BitmapFactory
import android.graphics.Paint
import android.graphics.drawable.BitmapDrawable
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.SystemClock
import android.util.TypedValue
import android.view.View
import android.view.WindowManager
import androidx.core.content.ContextCompat
import androidx.core.graphics.ColorUtils
import helium314.keyboard.latin.LatinIME
import helium314.keyboard.latin.common.ColorType
import helium314.keyboard.latin.common.Colors
import helium314.keyboard.latin.common.DefaultColors
import helium314.keyboard.latin.settings.Defaults
import helium314.keyboard.latin.settings.Settings
import helium314.keyboard.latin.utils.prefs
import kotlin.math.min
import kotlin.math.roundToInt

object SMBoardGlassHelper {
    const val TINT_ADAPTIVE = "adaptive"
    const val TINT_OCEAN = "ocean"
    const val TINT_AURORA = "aurora"
    const val TINT_ROSE = "rose"
    const val TINT_SAGE = "sage"
    const val TINT_AMBER = "amber"

    private const val GLOW_DURATION_MS = 210L

    @Volatile private var cachedTheme: String = KeyboardTheme.THEME_IOS27_LIGHT
    @Volatile private var cachedOpacity: Float = Defaults.PREF_GLASS_OPACITY
    @Volatile private var cachedBlur: Float = Defaults.PREF_GLASS_BLUR
    @Volatile private var cachedTint: String = Defaults.PREF_GLASS_TINT
    @Volatile private var cachedSpecular: Boolean = Defaults.PREF_GLASS_SPECULAR
    @Volatile private var cachedTouchGlow: Boolean = Defaults.PREF_GLASS_TOUCH_GLOW
    @Volatile private var cachedGlassPopup: Boolean = Defaults.PREF_LIQUID_GLASS_POPUP
    @Volatile private var lastSyncMs: Long = 0L
    @Volatile private var frameGlowActive: Boolean = false

    private val keyRect = RectF()
    private val sheenRect = RectF()
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }

    fun isLiquidClear(name: String): Boolean =
        name == KeyboardTheme.THEME_LIQUID_CLEAR_LIGHT || name == KeyboardTheme.THEME_LIQUID_CLEAR_DARK

    fun isLiquidTinted(name: String): Boolean =
        name == KeyboardTheme.THEME_LIQUID_TINT_LIGHT || name == KeyboardTheme.THEME_LIQUID_TINT_DARK

    fun isAnyLiquidGlass(name: String): Boolean =
        isLiquidClear(name) || isLiquidTinted(name)

    @JvmStatic
    fun isChristmasTheme(name: String): Boolean =
        name == KeyboardTheme.THEME_XMAS_SNOW_LIGHT || name == KeyboardTheme.THEME_XMAS_CRIMSON_DARK
            || name == KeyboardTheme.THEME_XMAS_GLASS_LIGHT || name == KeyboardTheme.THEME_XMAS_GLASS_DARK

    @JvmStatic
    fun getCachedTheme(): String = cachedTheme

    fun isBlurTheme(name: String): Boolean =
        isAnyLiquidGlass(name) || isChristmasTheme(name) || name == KeyboardTheme.THEME_IOS_GLASS_LIGHT || name == KeyboardTheme.THEME_IOS_GLASS_DARK
            || name == KeyboardTheme.THEME_LIQUID_GLASS_LIGHT || name == KeyboardTheme.THEME_LIQUID_GLASS_DARK
            || name == KeyboardTheme.THEME_ICE_GLASS || name == KeyboardTheme.THEME_WATER_GLASS

    /** Themes that get the iOS 27 treatment: glass pill strip, gray return key, 9dp keys. */
    fun isIosFamilyTheme(name: String): Boolean = when (name) {
        KeyboardTheme.THEME_IOS_LIGHT, KeyboardTheme.THEME_IOS_DARK,
        KeyboardTheme.THEME_IOS27_LIGHT, KeyboardTheme.THEME_IOS27_DARK,
        KeyboardTheme.THEME_IOS_GLASS_LIGHT, KeyboardTheme.THEME_IOS_GLASS_DARK,
        KeyboardTheme.THEME_LIQUID_CLEAR_LIGHT, KeyboardTheme.THEME_LIQUID_CLEAR_DARK,
        KeyboardTheme.THEME_LIQUID_TINT_LIGHT, KeyboardTheme.THEME_LIQUID_TINT_DARK,
        KeyboardTheme.THEME_LIQUID_GLASS_LIGHT, KeyboardTheme.THEME_LIQUID_GLASS_DARK,
        KeyboardTheme.THEME_IOS_CERAMIC_LIGHT, KeyboardTheme.THEME_IOS_TITANIUM_DARK,
        KeyboardTheme.THEME_XMAS_SNOW_LIGHT, KeyboardTheme.THEME_XMAS_CRIMSON_DARK,
        KeyboardTheme.THEME_XMAS_GLASS_LIGHT, KeyboardTheme.THEME_XMAS_GLASS_DARK,
        KeyboardTheme.THEME_ICE_GLASS, KeyboardTheme.THEME_WATER_GLASS -> true
        else -> false
    }

    /** Suggestion strip is flat (iOS style) in every theme; no glass pill. */
    fun usesStripPill(name: String): Boolean = false

    fun isDarkThemeName(name: String): Boolean = when (name) {
        KeyboardTheme.THEME_XMAS_CRIMSON_DARK,
        KeyboardTheme.THEME_XMAS_GLASS_DARK,
        KeyboardTheme.THEME_LIQUID_CLEAR_DARK,
        KeyboardTheme.THEME_LIQUID_TINT_DARK,
        KeyboardTheme.THEME_IOS_TITANIUM_DARK,
        KeyboardTheme.THEME_IOS27_DARK,
        KeyboardTheme.THEME_IOS_DARK,
        KeyboardTheme.THEME_IOS_GLASS_DARK,
        KeyboardTheme.THEME_LIQUID_GLASS_DARK,
        KeyboardTheme.THEME_WATER_GLASS -> true
        else -> false
    }

    fun isIos27RadiusTheme(name: String): Boolean = when (name) {
        KeyboardTheme.THEME_XMAS_SNOW_LIGHT,
        KeyboardTheme.THEME_XMAS_CRIMSON_DARK,
        KeyboardTheme.THEME_XMAS_GLASS_LIGHT,
        KeyboardTheme.THEME_XMAS_GLASS_DARK,
        KeyboardTheme.THEME_LIQUID_CLEAR_LIGHT,
        KeyboardTheme.THEME_LIQUID_CLEAR_DARK,
        KeyboardTheme.THEME_LIQUID_TINT_LIGHT,
        KeyboardTheme.THEME_LIQUID_TINT_DARK,
        KeyboardTheme.THEME_IOS_CERAMIC_LIGHT,
        KeyboardTheme.THEME_IOS_TITANIUM_DARK,
        KeyboardTheme.THEME_IOS27_LIGHT,
        KeyboardTheme.THEME_IOS27_DARK,
        KeyboardTheme.THEME_IOS_GLASS_LIGHT,
        KeyboardTheme.THEME_IOS_GLASS_DARK,
        KeyboardTheme.THEME_LIQUID_GLASS_LIGHT,
        KeyboardTheme.THEME_LIQUID_GLASS_DARK,
        KeyboardTheme.THEME_ICE_GLASS, KeyboardTheme.THEME_WATER_GLASS -> true
        else -> false
    }

    @JvmStatic
    fun isTextureTheme(name: String): Boolean =
        name == KeyboardTheme.THEME_ICE_GLASS || name == KeyboardTheme.THEME_WATER_GLASS

    fun isSpecularTheme(name: String): Boolean =
        isBlurTheme(name) || isIos27RadiusTheme(name)

    @JvmStatic
    fun invalidateCache() {
        lastSyncMs = 0L
    }

    @JvmStatic
    fun syncPrefs(ctx: Context) {
        val now = SystemClock.uptimeMillis()
        if (lastSyncMs != 0L && now - lastSyncMs < 350L) return
        lastSyncMs = now
        val p = ctx.prefs()
        cachedTheme = KeyboardTheme.resolveActiveThemeName(ctx)
        cachedOpacity = p.getFloat(Settings.PREF_GLASS_OPACITY, Defaults.PREF_GLASS_OPACITY).coerceIn(0.25f, 0.96f)
        cachedBlur = p.getFloat(Settings.PREF_GLASS_BLUR, Defaults.PREF_GLASS_BLUR).coerceIn(0f, 1f)
        cachedTint = p.getString(Settings.PREF_GLASS_TINT, Defaults.PREF_GLASS_TINT) ?: Defaults.PREF_GLASS_TINT
        cachedSpecular = p.getBoolean(Settings.PREF_GLASS_SPECULAR, Defaults.PREF_GLASS_SPECULAR)
        cachedTouchGlow = p.getBoolean(Settings.PREF_GLASS_TOUCH_GLOW, Defaults.PREF_GLASS_TOUCH_GLOW)
        cachedGlassPopup = p.getBoolean(Settings.PREF_LIQUID_GLASS_POPUP, Defaults.PREF_LIQUID_GLASS_POPUP)
    }

    fun isCrossWindowBlurSupported(ctx: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return false
        return runCatching {
            val wm = ctx.getSystemService(Context.WINDOW_SERVICE) as? WindowManager
            wm?.isCrossWindowBlurEnabled == true
        }.getOrDefault(false)
    }

    fun resolveTintAccent(ctx: Context, tintId: String, dark: Boolean): Int = when (tintId) {
        TINT_OCEAN -> if (dark) 0xFF389BFF.toInt() else 0xFF0A66E0.toInt()
        TINT_AURORA -> if (dark) 0xFFA27BFF.toInt() else 0xFF6B46E5.toInt()
        TINT_ROSE -> if (dark) 0xFFFF6B9E.toInt() else 0xFFD93B72.toInt()
        TINT_SAGE -> if (dark) 0xFF4CD997.toInt() else 0xFF1F9D68.toInt()
        TINT_AMBER -> if (dark) 0xFFFFB84D.toInt() else 0xFFD47A12.toInt()
        else -> {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                runCatching {
                    ContextCompat.getColor(
                        ctx,
                        if (dark) android.R.color.system_accent1_300 else android.R.color.system_accent1_600
                    )
                }.getOrElse { if (dark) 0xFF0A84FF.toInt() else 0xFF007AFF.toInt() }
            } else {
                if (dark) 0xFF0A84FF.toInt() else 0xFF007AFF.toInt()
            }
        }
    }

    private fun withAlpha(rgb: Int, fraction: Float): Int {
        val a = (fraction.coerceIn(0f, 1f) * 255f).roundToInt().coerceIn(0, 255)
        return ColorUtils.setAlphaComponent(rgb, a)
    }

    private val textureCache = HashMap<String, Drawable?>()

    /** Bundled photo texture for Ice/Water Glass themes (original artwork). */
    private fun themeTexture(ctx: Context, assetPath: String): Drawable? {
        if (textureCache.containsKey(assetPath)) return textureCache[assetPath]
        val drawable = runCatching {
            ctx.assets.open(assetPath).use { input ->
                BitmapFactory.decodeStream(input)?.let { BitmapDrawable(ctx.resources, it) }
            }
        }.getOrNull()
        textureCache[assetPath] = drawable
        return drawable
    }

    fun buildThemeColors(
        themeName: String,
        themeStyle: String,
        hasBorders: Boolean,
        ctx: Context,
        prefs: SharedPreferences,
        backgroundImage: Drawable?,
    ): Colors {
        val op = prefs.getFloat(Settings.PREF_GLASS_OPACITY, Defaults.PREF_GLASS_OPACITY).coerceIn(0.25f, 0.96f)
        val tintId = prefs.getString(Settings.PREF_GLASS_TINT, Defaults.PREF_GLASS_TINT) ?: Defaults.PREF_GLASS_TINT
        val blur = prefs.getFloat(Settings.PREF_GLASS_BLUR, Defaults.PREF_GLASS_BLUR).coerceIn(0f, 1f)
        val canBlur = isCrossWindowBlurSupported(ctx) && blur > 0.05f
        // Slightly lift base opacity when blur isn't active so keys remain legible
        val bgFracClear = if (canBlur) (0.34f + op * 0.44f) else (0.56f + op * 0.34f)
        val bgFracTint = (bgFracClear + 0.08f).coerceAtMost(0.94f)
        val keyFrac = (0.54f + op * 0.38f).coerceAtMost(0.95f)
        val fnFrac = (0.44f + op * 0.38f).coerceAtMost(0.90f)

        return when (themeName) {
            // Frosted Snow: warm pine-tinted snow (was cold blue), sage functional
            // keys with clearer separation, deep holly-red return key.
            KeyboardTheme.THEME_XMAS_SNOW_LIGHT -> DefaultColors(
                themeStyle, hasBorders,
                0xFFC1272D.toInt(),
                withAlpha(0xE4EFE7, (bgFracClear + 0.08f).coerceAtMost(0.93f)),
                withAlpha(0xFFFEF9, (keyFrac + 0.08f).coerceAtMost(0.97f)),
                withAlpha(0xCFE0D4, (fnFrac + 0.08f).coerceAtMost(0.93f)),
                withAlpha(0xFFFEF9, (keyFrac + 0.08f).coerceAtMost(0.97f)),
                0xFF14231C.toInt(),
                0x995A6E62.toInt(),
                suggestionText = 0xFF14231C.toInt(),
                spaceBarText = 0x995A6E62.toInt(),
                gesture = 0xFFC1272D.toInt(),
                keyboardBackground = backgroundImage, grayActionKey = false, keyRadiusDp = 9f, stripPill = true,
            )
            // Festive Crimson: keys lifted and functional keys separated from the
            // background, brighter pine-green return, warm cream strip text.
            KeyboardTheme.THEME_XMAS_CRIMSON_DARK -> DefaultColors(
                themeStyle, hasBorders,
                0xFF1E9E57.toInt(),
                withAlpha(0x4A0E1A, (bgFracClear + 0.24f).coerceAtMost(0.96f)),
                withAlpha(0x9A2A3C, (keyFrac + 0.10f).coerceAtMost(0.95f)),
                withAlpha(0x701B29, (fnFrac + 0.10f).coerceAtMost(0.93f)),
                withAlpha(0x9A2A3C, (keyFrac + 0.10f).coerceAtMost(0.95f)),
                0xFFFFF7F8.toInt(),
                0x99F0C4CC.toInt(),
                suggestionText = 0xFFFFF3E4.toInt(),
                spaceBarText = 0x99F0C4CC.toInt(),
                gesture = 0xFFD9A441.toInt(),
                keyboardBackground = backgroundImage, grayActionKey = false, keyRadiusDp = 9f, stripPill = true,
            )
            // Christmas Glass Light: mint-snow glass, warm-white keys, sage
            // functional keys, holly-red return, gold gesture trail.
            KeyboardTheme.THEME_XMAS_GLASS_LIGHT -> DefaultColors(
                themeStyle, hasBorders,
                0xFFB91C2E.toInt(),
                withAlpha(0xDCEEE2, (bgFracClear + 0.04f).coerceAtMost(0.92f)),
                withAlpha(0xFFFDF5, (keyFrac + 0.05f).coerceAtMost(0.96f)),
                withAlpha(0xC4DCCB, (fnFrac + 0.05f).coerceAtMost(0.92f)),
                withAlpha(0xFFFDF5, (keyFrac + 0.05f).coerceAtMost(0.96f)),
                0xFF10231A.toInt(),
                0x9955705F.toInt(),
                suggestionText = 0xFF10231A.toInt(),
                spaceBarText = 0x9955705F.toInt(),
                gesture = 0xFFC9972B.toInt(),
                keyboardBackground = backgroundImage, grayActionKey = false, keyRadiusDp = 9f, stripPill = true,
            )
            // Christmas Glass Dark: deep pine glass, green keys, darker functional
            // keys, holly-red return, cream text, gold gesture trail.
            KeyboardTheme.THEME_XMAS_GLASS_DARK -> DefaultColors(
                themeStyle, hasBorders,
                0xFFC1272D.toInt(),
                withAlpha(0x0B2E22, (bgFracClear + 0.24f).coerceAtMost(0.96f)),
                withAlpha(0x1B5440, (keyFrac + 0.08f).coerceAtMost(0.95f)),
                withAlpha(0x113C2D, (fnFrac + 0.08f).coerceAtMost(0.93f)),
                withAlpha(0x1B5440, (keyFrac + 0.08f).coerceAtMost(0.95f)),
                0xFFF7F3E8.toInt(),
                0x99BFD8C6.toInt(),
                suggestionText = 0xFFFFF6E0.toInt(),
                spaceBarText = 0x99BFD8C6.toInt(),
                gesture = 0xFFD9A441.toInt(),
                keyboardBackground = backgroundImage, grayActionKey = false, keyRadiusDp = 9f, stripPill = true,
            )
            KeyboardTheme.THEME_LIQUID_CLEAR_LIGHT -> DefaultColors(
                themeStyle, hasBorders,
                0xFF007AFF.toInt(),
                withAlpha(0xE6EEF8, (bgFracClear - 0.06f).coerceAtLeast(0.32f)),
                withAlpha(0xFFFFFF, (keyFrac - 0.03f).coerceAtLeast(0.68f)),
                withAlpha(0xDCE4F2, fnFrac),
                withAlpha(0xFFFFFF, (keyFrac - 0.03f).coerceAtLeast(0.68f)),
                0xFF0D111A.toInt(),
                0x99566070.toInt(),
                keyboardBackground = backgroundImage, grayActionKey = true, keyRadiusDp = 9f, stripPill = true,
            )
            KeyboardTheme.THEME_LIQUID_CLEAR_DARK -> DefaultColors(
                themeStyle, hasBorders,
                0xFF0A84FF.toInt(),
                withAlpha(0x1E1F23, (bgFracClear + 0.16f).coerceAtMost(0.95f)),
                withAlpha(0x3A3A3C, (keyFrac + 0.04f).coerceAtMost(0.94f)),
                withAlpha(0x2C2C2E, (fnFrac + 0.04f).coerceAtMost(0.92f)),
                withAlpha(0x3A3A3C, (keyFrac + 0.04f).coerceAtMost(0.94f)),
                0xFFFFFFFF.toInt(),
                0x999AA0AC.toInt(),
                keyboardBackground = backgroundImage, grayActionKey = true, keyRadiusDp = 9f, stripPill = true,
            )
            KeyboardTheme.THEME_LIQUID_TINT_LIGHT -> {
                val accent = resolveTintAccent(ctx, tintId, false)
                val bgBase = ColorUtils.blendARGB(0xFFEAF0F7.toInt(), accent, 0.16f)
                val keyBase = ColorUtils.blendARGB(0xFFFFFFFF.toInt(), accent, 0.04f)
                val fnBase = ColorUtils.blendARGB(0xFFD5DEE9.toInt(), accent, 0.18f)
                DefaultColors(
                    themeStyle, hasBorders,
                    accent,
                    withAlpha(bgBase, bgFracTint),
                    withAlpha(keyBase, (keyFrac + 0.04f).coerceAtMost(0.96f)),
                    withAlpha(fnBase, (fnFrac + 0.05f).coerceAtMost(0.92f)),
                    withAlpha(keyBase, (keyFrac + 0.04f).coerceAtMost(0.96f)),
                    0xFF10151F.toInt(),
                    0x99515C6E.toInt(),
                    keyboardBackground = backgroundImage, grayActionKey = true, keyRadiusDp = 9f, stripPill = true,
                )
            }
            KeyboardTheme.THEME_LIQUID_TINT_DARK -> {
                val accent = resolveTintAccent(ctx, tintId, true)
                val bgBase = ColorUtils.blendARGB(0xFF1C1E24.toInt(), accent, 0.18f)
                val keyBase = ColorUtils.blendARGB(0xFF3A3D42.toInt(), accent, 0.16f)
                val fnBase = ColorUtils.blendARGB(0xFF2A2C30.toInt(), accent, 0.22f)
                DefaultColors(
                    themeStyle, hasBorders,
                    accent,
                    withAlpha(bgBase, bgFracTint),
                    withAlpha(keyBase, (keyFrac + 0.04f).coerceAtMost(0.94f)),
                    withAlpha(fnBase, (fnFrac + 0.05f).coerceAtMost(0.90f)),
                    withAlpha(keyBase, (keyFrac + 0.04f).coerceAtMost(0.94f)),
                    0xFFF5F8FC.toInt(),
                    0x99A7B1C2.toInt(),
                    keyboardBackground = backgroundImage, grayActionKey = true, keyRadiusDp = 9f, stripPill = true,
                )
            }
            KeyboardTheme.THEME_LIQUID_GLASS_LIGHT -> DefaultColors(
                themeStyle, hasBorders,
                0xFF007AFF.toInt(),
                withAlpha(0xD1D3D9, (bgFracClear + 0.10f).coerceAtMost(0.92f)),
                withAlpha(0xFFFFFF, (keyFrac + 0.06f).coerceAtMost(0.94f)),
                withAlpha(0xABB0BA, (fnFrac + 0.08f).coerceAtMost(0.92f)),
                withAlpha(0xFFFFFF, (keyFrac + 0.06f).coerceAtMost(0.94f)),
                0xFF0D0E12.toInt(),
                0x996C707A.toInt(),
                keyboardBackground = backgroundImage, grayActionKey = true, keyRadiusDp = 9f, stripPill = true,
            )
            KeyboardTheme.THEME_LIQUID_GLASS_DARK -> DefaultColors(
                themeStyle, hasBorders,
                0xFF0A84FF.toInt(),
                withAlpha(0x1C1C1E, (bgFracClear + 0.14f).coerceAtMost(0.94f)),
                withAlpha(0x3A3A3C, (keyFrac + 0.06f).coerceAtMost(0.94f)),
                withAlpha(0x2C2C2E, (fnFrac + 0.06f).coerceAtMost(0.92f)),
                withAlpha(0x3A3A3C, (keyFrac + 0.06f).coerceAtMost(0.94f)),
                0xFFFFFFFF.toInt(),
                0x99AEAEB2.toInt(),
                keyboardBackground = backgroundImage, grayActionKey = true, keyRadiusDp = 9f, stripPill = true,
            )
            // Ice Glass: photo ice texture background, translucent frosted
            // keys, deep blue letters, vivid blue return.
            KeyboardTheme.THEME_ICE_GLASS -> DefaultColors(
                themeStyle, hasBorders,
                0xFF1A1AE0.toInt(),
                withAlpha(0x9FD4F5, 0.55f),
                withAlpha(0xFFFFFF, 0.16f),
                withAlpha(0xDCEFFF, 0.20f),
                withAlpha(0xFFFFFF, 0.16f),
                0xFF1414D8.toInt(),
                0xCC2A4AD8.toInt(),
                suggestionText = 0xFF1414D8.toInt(),
                spaceBarText = 0xCC2A4AD8.toInt(),
                gesture = 0xFF1A1AE0.toInt(),
                keyboardBackground = themeTexture(ctx, "smboard/ice_glass_bg.jpg") ?: backgroundImage,
                grayActionKey = false, keyRadiusDp = 11f, stripPill = true,
                actionKey = 0xD92E6BFF.toInt(),
            )
            // Water Glass: pool-water caustics texture, translucent cyan
            // glass keys, white letters, vivid blue return.
            KeyboardTheme.THEME_WATER_GLASS -> DefaultColors(
                themeStyle, hasBorders,
                0xFF35C4FF.toInt(),
                withAlpha(0x0A6D8C, 0.55f),
                withAlpha(0x1E9BD8, 0.34f),
                withAlpha(0x1288C8, 0.38f),
                withAlpha(0x1E9BD8, 0.34f),
                0xFFFFFFFF.toInt(),
                0xCCD8F4FF.toInt(),
                suggestionText = 0xFFFFFFFF.toInt(),
                spaceBarText = 0xCCD8F4FF.toInt(),
                gesture = 0xFF35C4FF.toInt(),
                keyboardBackground = themeTexture(ctx, "smboard/water_glass_bg.jpg") ?: backgroundImage,
                grayActionKey = false, keyRadiusDp = 11f, stripPill = true,
                actionKey = 0xD91E6BFF.toInt(),
            )
            KeyboardTheme.THEME_IOS_CERAMIC_LIGHT -> DefaultColors(
                themeStyle, hasBorders,
                0xFF007AFF.toInt(),
                0xFFECEAE4.toInt(),
                0xFFFFFEFB.toInt(),
                0xFFDDD9D0.toInt(),
                0xFFFFFEFB.toInt(),
                0xFF1C1B18.toInt(),
                0x99726F68.toInt(),
                keyboardBackground = backgroundImage, grayActionKey = true, keyRadiusDp = 9f, stripPill = true,
            )
            else -> DefaultColors( // THEME_IOS_TITANIUM_DARK
                themeStyle, hasBorders,
                0xFF5A5650.toInt(),
                0xFF181715.toInt(),
                0xFF373531.toInt(),
                0xFF2B2926.toInt(),
                0xFF373531.toInt(),
                0xFFF4F2EE.toInt(),
                0x999F9B94.toInt(),
                keyboardBackground = backgroundImage, grayActionKey = true, keyRadiusDp = 9f, stripPill = true,
            )
        }
    }

    fun applyWindowBlur(ctx: Context, ime: LatinIME, cornerRadiusPx: Float, isFloating: Boolean) {
        syncPrefs(ctx)
        val win = ime.window?.window ?: return
        val d = ctx.resources.displayMetrics.density
        val theme = cachedTheme
        val enableBlur = !isFloating && isBlurTheme(theme) && cachedBlur > 0.03f && isCrossWindowBlurSupported(ctx)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            runCatching {
                if (enableBlur) {
                    val blurPx = (cachedBlur * 34f * d).roundToInt().coerceIn(8, 108)
                    val maskColor = if (isDarkThemeName(theme)) 0x05000000 else 0x05FFFFFF
                    val bg = GradientDrawable().apply {
                        shape = GradientDrawable.RECTANGLE
                        setColor(maskColor)
                        if (cornerRadiusPx > 0f) {
                            cornerRadii = floatArrayOf(
                                cornerRadiusPx, cornerRadiusPx,
                                cornerRadiusPx, cornerRadiusPx,
                                0f, 0f, 0f, 0f
                            )
                        }
                    }
                    win.setBackgroundDrawable(bg)
                    win.setBackgroundBlurRadius(blurPx)
                } else {
                    win.setBackgroundBlurRadius(0)
                    win.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
                }
            }
        } else {
            runCatching { win.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT)) }
        }
    }

    @JvmStatic
    fun resetFrameGlow() {
        frameGlowActive = false
    }

    @JvmStatic
    fun consumeFrameGlow(): Boolean {
        val v = frameGlowActive
        frameGlowActive = false
        return v
    }

    @JvmStatic
    fun drawKeyGlassOverlay(view: View, key: Key, canvas: Canvas, bgWidth: Int, bgHeight: Int) {
        if (view !is MainKeyboardView || key.isSpacer || bgWidth <= 4 || bgHeight <= 4) return
        if (!Settings.getValues().mColors.hasKeyBorders) return
        val theme = cachedTheme
        val doSpec = isTextureTheme(theme) || (cachedSpecular && isSpecularTheme(theme))
        val doGlow = cachedTouchGlow
        if (!doSpec && !doGlow) return

        val d = view.resources.displayMetrics.density
        val insetH = 0.7f * d
        val insetTop = 0.7f * d
        val insetBot = 1.6f * d
        val left = insetH
        val top = insetTop
        val right = bgWidth - insetH
        val bottom = bgHeight - insetBot
        if (right <= left + 2f || bottom <= top + 2f) return

        val maxR = min(right - left, bottom - top) * 0.45f
        val r = min(9f * d, maxR)
        keyRect.set(left, top, right, bottom)
        val dark = isDarkThemeName(theme)
        val strongGlass = isBlurTheme(theme)

        if (doSpec) {
            val mult = if (isTextureTheme(theme)) 2.6f else if (strongGlass) 1.0f else 0.46f
            // 1. Subtle upper glass sheen
            val sheenAlpha = ((if (dark) 20f else 42f) * mult).roundToInt().coerceIn(0, 255)
            if (sheenAlpha > 2) {
                val shBot = top + (bottom - top) * 0.42f
                sheenRect.set(left + 0.5f * d, top + 0.5f * d, right - 0.5f * d, shBot)
                fillPaint.color = Color.argb(sheenAlpha, 255, 255, 255)
                canvas.drawRoundRect(sheenRect, r * 0.86f, r * 0.72f, fillPaint)
            }
            // 2. Crisp glass outline rim
            val rimAlpha = ((if (dark) 36f else 60f) * mult).roundToInt().coerceIn(0, 255)
            strokePaint.strokeWidth = (if (isTextureTheme(theme)) 1.25f else 0.85f) * d
            strokePaint.color = Color.argb(rimAlpha, 255, 255, 255)
            canvas.drawRoundRect(keyRect, r, r, strokePaint)

            // 3. Bright top specular edge reflection
            val edgeInset = (r * 0.65f).coerceAtMost((right - left) * 0.35f)
            val edgeAlpha = ((if (dark) 64f else 120f) * mult).roundToInt().coerceIn(0, 255)
            linePaint.strokeWidth = 0.95f * d
            linePaint.color = Color.argb(edgeAlpha, 255, 255, 255)
            canvas.drawLine(left + edgeInset, top + 0.45f * d, right - edgeInset, top + 0.45f * d, linePaint)
        }

        if (doGlow) {
            val t0 = key.mSmPressTime
            if (t0 > 0L) {
                val elapsed = SystemClock.uptimeMillis() - t0
                if (elapsed in 0L until GLOW_DURATION_MS) {
                    frameGlowActive = true
                    val p = elapsed.toFloat() / GLOW_DURATION_MS.toFloat()
                    val env = if (p < 0.16f) (p / 0.16f) else ((1f - (p - 0.16f) / 0.84f).let { it * it })
                    val flashAlpha = (env * (if (dark) 37f else 46f)).roundToInt().coerceIn(0, 255)
                    fillPaint.color = if (dark) Color.argb(flashAlpha, 255, 255, 255) else Color.argb(flashAlpha, 10, 132, 255)
                    canvas.drawRoundRect(keyRect, r, r, fillPaint)

                    val glowRim = (env * (if (dark) 84f else 75f)).roundToInt().coerceIn(0, 255)
                    strokePaint.strokeWidth = 1.35f * d
                    strokePaint.color = if (dark) Color.argb(glowRim, 255, 255, 255) else Color.argb(glowRim, 0, 122, 255)
                    canvas.drawRoundRect(keyRect, r, r, strokePaint)
                }
            }
        }
    }

    /** Real-iOS key-press popup for every theme; the Liquid Glass popup
     *  setting still turns it off (classic preview then). */
    @JvmStatic
    fun isBalloonPreviewEnabled(ctx: Context): Boolean {
        syncPrefs(ctx)
        return cachedGlassPopup
    }

    /**
     * Prepare balloon geometry before measure: magnified glyph plus padding that
     * reserves the neck area at the bottom. Returns false to keep legacy sizing.
     */
    @JvmStatic
    fun prepareBalloonPreview(view: KeyPreviewView, keyDrawWidthPx: Int, keyHeightPx: Int): Boolean {
        if (!isBalloonPreviewEnabled(view.context)) return false
        val d = view.resources.displayMetrics.density
        // Balloon popup: a wide rounded head above the key with a neck
        // narrowing down to the key width, glyph large in the head.
        // Head ~1.55x key width; total height = head + neck, the neck
        // overlapping the top of the pressed key.
        val widthPx = (keyDrawWidthPx * 1.66f).roundToInt()
            .coerceIn((56f * d).roundToInt(), (84f * d).roundToInt())
        val headHeightPx = (keyHeightPx * 1.08f).roundToInt()
            .coerceIn((48f * d).roundToInt(), (66f * d).roundToInt())
        val neckHeightPx = (keyHeightPx * 1.02f).roundToInt()
        val heightPx = headHeightPx + neckHeightPx
        if (!view.text.isNullOrEmpty()) {
            val clean = view.text.toString().trimEnd('…', '.', '·', ' ')
            if (clean.isNotEmpty() && clean != view.text.toString()) view.text = clean
            view.setTextSize(
                TypedValue.COMPLEX_UNIT_PX,
                min(view.textSize * 1.75f, headHeightPx * 0.62f)
            )
        }
        view.typeface = Typeface.create(view.typeface, Typeface.BOLD)
        view.ellipsize = null
        view.maxLines = 1
        view.includeFontPadding = false
        // bottom padding = neck, so the glyph centres in the head
        view.setPadding((2f * d).roundToInt(), (2f * d).roundToInt(), (2f * d).roundToInt(), neckHeightPx)
        view.minWidth = widthPx
        view.maxWidth = widthPx
        view.minHeight = heightPx
        view.maxHeight = heightPx
        return true
    }

    /** Popup fill/text taken from the active theme's key colours, so every
     *  theme (including future ones) gets a matching popup automatically. */
    private fun popupFillColor(): Int {
        val keyBg = Settings.getValues().mColors.get(ColorType.KEY_BACKGROUND)
        val dark = isDarkThemeName(cachedTheme)
        // slightly lifted from the key colour so the popup reads above it;
        // light themes keep their near-white key colour
        return if (dark) ColorUtils.blendARGB(keyBg, Color.WHITE, 0.04f)
        else ColorUtils.blendARGB(keyBg, Color.WHITE, 0.35f)
    }

    private fun popupTextColor(): Int =
        Settings.getValues().mColors.get(ColorType.KEY_TEXT)

    /**
     * Apply the balloon background. [tailCenterFraction] is where the parent key's
     * center sits across the (possibly edge-clamped) preview, 0..1.
     */
    @JvmStatic
    fun applyBalloonPreview(view: KeyPreviewView, tailCenterFraction: Float): Boolean {
        if (!isBalloonPreviewEnabled(view.context)) return false
        val d = view.resources.displayMetrics.density
        val dark = isDarkThemeName(cachedTheme)
        val neckHeightPx = view.paddingBottom.toFloat()
        view.background = BalloonDrawable(
            fillColor = popupFillColor(),
            strokeColor = if (dark) 0x33FFFFFF else 0x1A000000,
            strokeWidthPx = (0.8f * d).coerceAtLeast(1f),
            cornerRadiusPx = 13f * d,
            neckHeightPx = neckHeightPx,
            tailCenterFraction = tailCenterFraction.coerceIn(0.18f, 0.82f)
        )
        view.setTextColor(popupTextColor())
        view.setTextScaleX(1.0f)
        view.alpha = 1f
        view.elevation = 10f * d
        return true
    }

    /** Head + neck balloon shape, drawn as one path. The neck is centred on
     *  [tailCenterFraction] so it still points at the key when the popup is
     *  clamped at a screen edge. */
    private class BalloonDrawable(
        private val fillColor: Int,
        private val strokeColor: Int,
        private val strokeWidthPx: Float,
        private val cornerRadiusPx: Float,
        private val neckHeightPx: Float,
        private val tailCenterFraction: Float
    ) : Drawable() {
        private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = fillColor
        }
        private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            color = strokeColor
            strokeWidth = strokeWidthPx
        }

        override fun draw(canvas: Canvas) {
            val b = bounds
            val w = b.width().toFloat()
            val h = b.height().toFloat()
            val headBottom = h - neckHeightPx
            val r = cornerRadiusPx.coerceAtMost(headBottom / 2f)
            val neckHalf = w * 0.29f
            val tailCx = (w * tailCenterFraction).coerceIn(neckHalf, w - neckHalf)
            val neckLeft = tailCx - neckHalf
            val neckRight = tailCx + neckHalf
            val path = Path().apply {
                moveTo(r, 0f)
                lineTo(w - r, 0f)
                quadTo(w, 0f, w, r)
                lineTo(w, headBottom - r)
                // long concave sweep from the head's right side into the neck
                cubicTo(w, headBottom + neckHeightPx * 0.30f,
                    neckRight + (w - neckRight) * 0.35f, headBottom + neckHeightPx * 0.08f,
                    neckRight, headBottom + neckHeightPx * 0.42f)
                lineTo(neckRight, h - r * 0.55f)
                quadTo(neckRight, h, neckRight - r * 0.55f, h)
                lineTo(neckLeft + r * 0.55f, h)
                quadTo(neckLeft, h, neckLeft, h - r * 0.55f)
                lineTo(neckLeft, headBottom + neckHeightPx * 0.42f)
                cubicTo(neckLeft - neckLeft * 0.35f, headBottom + neckHeightPx * 0.08f,
                    0f, headBottom + neckHeightPx * 0.30f,
                    0f, headBottom - r)
                lineTo(0f, r)
                quadTo(0f, 0f, r, 0f)
                close()
            }
            canvas.save()
            canvas.translate(b.left.toFloat(), b.top.toFloat())
            canvas.drawPath(path, fillPaint)
            canvas.drawPath(path, strokePaint)
            canvas.restore()
        }

        override fun setAlpha(alpha: Int) {
            fillPaint.alpha = alpha
            strokePaint.alpha = alpha
        }

        override fun setColorFilter(colorFilter: android.graphics.ColorFilter?) {
            fillPaint.colorFilter = colorFilter
            strokePaint.colorFilter = colorFilter
        }

        @Deprecated("Deprecated in Java")
        override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
    }

    /** Non-iOS themes keep the previous glass rounded-rect preview. */
    @JvmStatic
    fun applyLegacyGlassPreview(view: KeyPreviewView, widthPx: Int, heightPx: Int): Boolean {
        val ctx = view.context
        syncPrefs(ctx)
        if (!cachedGlassPopup || isIosFamilyTheme(cachedTheme)) return false
        val d = ctx.resources.displayMetrics.density
        val dark = isDarkThemeName(cachedTheme)
        val gd = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = 12f * d
            setColor(if (dark) 0xFF56565A.toInt() else 0xFFFFFFFF.toInt())
            setStroke(
                (1.15f * d).roundToInt().coerceAtLeast(1),
                if (dark) 0x62FFFFFF.toInt() else 0xE6FFFFFF.toInt()
            )
            setSize(
                widthPx.coerceAtLeast((48f * d).roundToInt()),
                heightPx.coerceAtLeast((54f * d).roundToInt())
            )
        }
        view.background = gd
        view.setTextColor(if (dark) 0xFFFFFFFF.toInt() else 0xFF0D0E12.toInt())
        view.setTextScaleX(1.0f)
        view.elevation = 7f * d
        return true
    }

    /** Real-iOS long-press popup pill for every theme (glass popup pref). */
    @JvmStatic
    fun isIosPopupPillEnabled(ctx: Context): Boolean {
        syncPrefs(ctx)
        return cachedGlassPopup
    }

    private fun popupPillFillColor(): Int = popupFillColor()

    /** Glass pill background for the long-press popup panel. */
    @JvmStatic
    fun applyPopupPillBackground(view: View) {
        syncPrefs(view.context)
        val d = view.resources.displayMetrics.density
        val dark = isDarkThemeName(cachedTheme)
        view.background = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = 18f * d
            setColor(popupPillFillColor())
            setStroke(
                (0.8f * d).roundToInt().coerceAtLeast(1),
                if (dark) 0x33FFFFFF.toInt() else 0x1A000000.toInt()
            )
        }
        view.elevation = 8f * d
    }

    /** Highlight capsule behind the currently selected popup key. */
    @JvmStatic
    fun drawPopupPillSelected(canvas: Canvas, keyWidth: Int, keyHeight: Int, density: Float) {
        // cachedTheme is synced in onDrawKeyboard before keys are drawn
        val dark = isDarkThemeName(cachedTheme)
        val insetX = 2.5f * density
        val insetY = 3f * density
        val rect = RectF(insetX, insetY, keyWidth - insetX, keyHeight - insetY)
        if (rect.width() <= 2f || rect.height() <= 2f) return
        val r = 11f * density
        fillPaint.color = when {
            cachedTheme == KeyboardTheme.THEME_XMAS_CRIMSON_DARK -> 0xFFB03A4B.toInt()
            cachedTheme == KeyboardTheme.THEME_XMAS_GLASS_DARK -> 0xFF2E7D5B.toInt()
            cachedTheme == KeyboardTheme.THEME_XMAS_GLASS_LIGHT -> 0xFFCFE6D6.toInt()
            cachedTheme == KeyboardTheme.THEME_XMAS_SNOW_LIGHT -> 0xFFDCEADF.toInt()
            else -> 0xFF0A84FF.toInt() // iOS blue selection
        }
        canvas.drawRoundRect(rect, r, r, fillPaint)
    }

    /** Glyph colour on the selected long-press key (white on blue/red/green,
     *  dark on the pale Christmas-light selection). */
    @JvmStatic
    fun popupSelectedTextColor(): Int = when (cachedTheme) {
        KeyboardTheme.THEME_XMAS_GLASS_LIGHT, KeyboardTheme.THEME_XMAS_SNOW_LIGHT -> 0xFF14342A.toInt()
        else -> Color.WHITE
    }

    /** Reset balloon padding/min-size when falling back to the legacy preview. */
    @JvmStatic
    fun clearBalloonPreview(view: KeyPreviewView) {
        view.setPadding(0, 0, 0, 0)
        view.minWidth = 0
        view.maxWidth = Int.MAX_VALUE
        view.minHeight = 0
        view.maxHeight = Int.MAX_VALUE
    }

}
