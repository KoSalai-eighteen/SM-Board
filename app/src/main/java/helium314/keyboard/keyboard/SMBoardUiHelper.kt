// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.keyboard

import android.content.Context
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.Outline
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
import android.util.TypedValue
import android.view.View
import android.view.ViewGroup
import android.view.ViewOutlineProvider
import android.widget.HorizontalScrollView
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.graphics.ColorUtils
import androidx.core.view.isVisible
import helium314.keyboard.latin.LatinIME
import helium314.keyboard.latin.common.ColorType
import helium314.keyboard.latin.common.Colors
import helium314.keyboard.latin.settings.Defaults
import helium314.keyboard.latin.settings.Settings
import helium314.keyboard.latin.utils.ToolbarMode
import helium314.keyboard.latin.utils.prefs
import kotlin.math.min

object SMBoardUiHelper {
    fun applyRoundedFrame(ctx: Context, ime: LatinIME, frame: View, stripContainer: View, isFloating: Boolean) {
        val d = ctx.resources.displayMetrics.density
        val land = ctx.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
        if (!land && stripContainer.isVisible) {
            val minStrip = (44 * d).toInt()
            stripContainer.layoutParams?.let { lp ->
                if (lp.height in 1 until minStrip) { lp.height = minStrip; stripContainer.layoutParams = lp }
            }
        }
        applyStripPill(ctx, stripContainer)
        val rounded = ctx.prefs().getBoolean(Settings.PREF_ROUNDED_CORNERS, Defaults.PREF_ROUNDED_CORNERS)
        if (!rounded) {
            frame.clipToOutline = false
            frame.outlineProvider = ViewOutlineProvider.BACKGROUND
            frame.foreground = null
            SMBoardGlassHelper.applyWindowBlur(ctx, ime, 0f, isFloating)
            return
        }
        val activeTheme = KeyboardTheme.resolveActiveThemeName(ctx)
        val isIos27 = SMBoardGlassHelper.isIos27RadiusTheme(activeTheme)
        val isGlass = SMBoardGlassHelper.isBlurTheme(activeTheme)
        val rDp = when { isFloating -> 22f; stripContainer.isVisible && isIos27 -> 26f; stripContainer.isVisible -> 22f; else -> 16f }
        val r = (rDp * d).toInt()
        SMBoardGlassHelper.applyWindowBlur(ctx, ime, r.toFloat(), isFloating)
        frame.outlineProvider = object : ViewOutlineProvider() {
            override fun getOutline(v: View, outline: Outline) {
                if (v.width <= 0 || v.height <= 0) return
                val bottom = if (isFloating) v.height else v.height + r
                outline.setRoundRect(0, 0, v.width, bottom, r.toFloat())
            }
        }
        frame.clipToOutline = true
        val bg = Settings.getValues().mColors.get(ColorType.MAIN_BACKGROUND)
        val isDark = ColorUtils.calculateLuminance(bg or -0x1000000) < 0.45
        val strokePx = (1f * d).toInt().coerceAtLeast(1)
        val strokeColor = when {
            isGlass && isDark -> 0x4EFFFFFF
            isGlass -> 0x8AFFFFFF.toInt()
            isDark -> if (isIos27) 0x34FFFFFF else 0x26FFFFFF
            else -> if (isIos27) 0x20000000 else 0x18000000
        }
        val rf = r.toFloat()
        val gd = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            setColor(Color.TRANSPARENT)
            cornerRadii = if (isFloating) floatArrayOf(rf, rf, rf, rf, rf, rf, rf, rf)
                else floatArrayOf(rf, rf, rf, rf, 0f, 0f, 0f, 0f)
            setStroke(strokePx, strokeColor)
        }
        val layer = LayerDrawable(arrayOf(gd))
        if (!isFloating) layer.setLayerInset(0, -strokePx, 0, -strokePx, -strokePx)
        frame.foreground = layer
    }

    /** iOS 27: suggestion strip + toolbar float inside one glass pill. */
    private fun applyStripPill(ctx: Context, stripContainer: View) {
        val d = ctx.resources.displayMetrics.density
        val pill = SMBoardGlassHelper.isIosFamilyTheme(KeyboardTheme.resolveActiveThemeName(ctx))
        (stripContainer.layoutParams as? ViewGroup.MarginLayoutParams)?.let { lp ->
            val h = if (pill) (8 * d).toInt() else 0
            val top = if (pill) (4 * d).toInt() else 0
            val bottom = if (pill) (2 * d).toInt() else 0
            if (lp.leftMargin != h || lp.rightMargin != h || lp.topMargin != top || lp.bottomMargin != bottom) {
                lp.setMargins(h, top, h, bottom)
                stripContainer.layoutParams = lp
            }
        }
        if (!pill) {
            stripContainer.background = null
            stripContainer.clipToOutline = false
            return
        }
        val colors = Settings.getValues().mColors
        val bg = colors.get(ColorType.MAIN_BACKGROUND)
        val isDark = ColorUtils.calculateLuminance(bg or -0x1000000) < 0.45
        // Christmas themes: denser pill fill so suggestion text stays readable
        // over the festive background and falling snow.
        val themeName = KeyboardTheme.resolveActiveThemeName(ctx)
        val pillAlpha = if (SMBoardGlassHelper.isChristmasTheme(themeName)) 184 else 153
        val fill = if (isDark)
            ColorUtils.setAlphaComponent(colors.get(ColorType.KEY_BACKGROUND) or -0x1000000, pillAlpha)
        else
            ColorUtils.setAlphaComponent(Color.WHITE, pillAlpha)
        val stroke = if (themeName == KeyboardTheme.THEME_XMAS_GLASS_DARK)
            ColorUtils.setAlphaComponent(0xFFD9A441.toInt(), 89)
        else
            ColorUtils.setAlphaComponent(Color.WHITE, 46)
        val radius = 22f * d
        stripContainer.background = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = radius
            setColor(fill)
            setStroke((0.5f * d).toInt().coerceAtLeast(1), stroke)
        }
        stripContainer.outlineProvider = object : ViewOutlineProvider() {
            override fun getOutline(v: View, outline: Outline) {
                if (v.width > 0 && v.height > 0)
                    outline.setRoundRect(0, 0, v.width, v.height, radius)
            }
        }
        stripContainer.clipToOutline = true
        // child strips must not paint their own opaque rectangle over the pill;
        // suggestion words keep their pressed-state background from Colors
        (stripContainer as? ViewGroup)?.let { group ->
            for (i in 0 until group.childCount) group.getChildAt(i).background = null
        }
    }

    fun styleToolbarKey(btn: ImageButton, colors: Colors) {
        val tv = TypedValue()
        if (btn.context.theme.resolveAttribute(android.R.attr.selectableItemBackgroundBorderless, tv, true)) {
            btn.setBackgroundResource(tv.resourceId)
        }
        btn.colorFilter = null
        btn.imageTintList = ColorStateList.valueOf(colors.get(ColorType.KEY_TEXT))
        btn.scaleType = ImageView.ScaleType.CENTER
        btn.alpha = 0.88f
    }

    fun styleToolbarExpandKey(btn: ImageButton, colors: Colors, active: Boolean) {
        val d = btn.resources.displayMetrics.density
        btn.layoutParams?.let { lp ->
            val w = (46 * d).toInt()
            val needW = lp.width <= 0
            if (needW || lp.height != ViewGroup.LayoutParams.MATCH_PARENT) {
                if (needW) lp.width = w
                lp.height = ViewGroup.LayoutParams.MATCH_PARENT
                btn.layoutParams = lp
            }
        }
        btn.colorFilter = null
        val isDark = ColorUtils.calculateLuminance(colors.get(ColorType.MAIN_BACKGROUND) or -0x1000000) < 0.45
        val activeC = if (isDark) 0xFF0A84FF.toInt() else 0xFF007AFF.toInt()
        val c = if (active) activeC else colors.get(ColorType.KEY_TEXT)
        btn.imageTintList = ColorStateList.valueOf(c)
        btn.scaleType = ImageView.ScaleType.CENTER
        btn.alpha = if (active) 1f else 0.88f
    }

    fun attachToolbarLayout(container: View, toolbar: ViewGroup) {
        var lastW = -1
        container.addOnLayoutChangeListener { v, left, _, right, _, _, _, _, _ ->
            val w = right - left
            if (w <= 0 || w == lastW) return@addOnLayoutChangeListener
            lastW = w
            val count = toolbar.childCount
            if (count == 0) return@addOnLayoutChangeListener
            val slotW = w / min(count, 5)
            (v.parent as? ViewGroup)?.findViewById<View>(helium314.keyboard.latin.R.id.suggestions_strip_toolbar_key)?.let { mb ->
                val pw = (v.parent as View).width - (v.parent as View).paddingStart - (v.parent as View).paddingEnd
                if (pw > 0) {
                    val mw = pw / 6
                    val mlp = mb.layoutParams
                    if (mlp != null && kotlin.math.abs(mlp.width - mw) > 2) { mlp.width = mw; mb.layoutParams = mlp }
                }
            }
            toolbar.minimumWidth = w
            for (i in 0 until count) {
                val child = toolbar.getChildAt(i)
                val lp = child.layoutParams ?: LinearLayout.LayoutParams(slotW, ViewGroup.LayoutParams.MATCH_PARENT)
                if (lp.width != slotW) { lp.width = slotW; child.layoutParams = lp }
            }
            v.post { toolbar.requestLayout() }
        }
    }

    fun shouldAutoShowToolbar(ctx: Context): Boolean =
        ctx.prefs().getBoolean(Settings.PREF_AUTO_SHOW_TOOLBAR, Defaults.PREF_AUTO_SHOW_TOOLBAR)

    fun onSuggestionsUpdated(
        ctx: Context, moreBtn: ImageButton, colors: Colors,
        isEmpty: Boolean, isExternal: Boolean, isOpen: Boolean,
        setVisible: (Boolean) -> Unit
    ) {
        var open = isOpen
        val sv = Settings.getValues()
        val autoTb = shouldAutoShowToolbar(ctx)
        val isExpandable = sv.mToolbarMode == ToolbarMode.EXPANDABLE
        if (isExpandable && !isExternal) {
            if (isEmpty && autoTb) {
                if (!open) setVisible(true); open = true
            } else if (!isEmpty && (sv.mAutoHideToolbar || autoTb)) {
                if (open) setVisible(false); open = false
            }
        }
        styleToolbarExpandKey(moreBtn, colors, isExpandable && open && !isEmpty)
    }

    fun onClickMoreKey(
        container: View, toolbar: ViewGroup, moreBtn: ImageButton,
        hasSuggestions: Boolean, colors: Colors, setVisible: (Boolean) -> Unit
    ) {
        if (SMBoardToolbarHelper.isEditing(toolbar)) {
            SMBoardToolbarHelper.exitEditMode(toolbar, moreBtn, colors)
            return
        }
        (moreBtn.parent?.parent as? ViewGroup)?.let { sv ->
            if (SMBoardToolbarHelper.isThemePickerOpen(sv)) {
                SMBoardToolbarHelper.closeThemePicker(sv)
                return
            }
            if (SMBoardTranslateHelper.isTranslateBarOpen(sv)) {
                SMBoardTranslateHelper.closeTranslateBar(sv)
                return
            }
        }
        if (container.visibility != View.VISIBLE) {
            setVisible(true)
            (container as? HorizontalScrollView)?.scrollTo(0, 0)
            return
        }
        val hsv = container as? HorizontalScrollView
        val maxScroll = if (hsv != null) (toolbar.width - hsv.width).coerceAtLeast(0) else 0
        if (!hasSuggestions && hsv != null && maxScroll > 16) {
            val goRight = hsv.scrollX < maxScroll / 2
            val tx = if (goRight) maxScroll else 0
            if (SMBoardMotionHelper.isShortcutBarAnimEnabled(container.context)) hsv.smoothScrollTo(tx, 0) else hsv.scrollTo(tx, 0)
            styleToolbarExpandKey(moreBtn, colors, goRight)
        } else {
            setVisible(false)
        }
    }

    fun applyVoicePill(tv: TextView, state: Int, baseColor: Int, msg: String) {
        tv.text = msg
        if (msg.isEmpty()) { tv.alpha = 0f; tv.background = null; return }
        val d = tv.resources.displayMetrics.density
        val bg = when (state) { 1 -> 0x22FF3B30; 2 -> 0x220A84FF; else -> 0x1A808080 }
        val tc = when (state) { 1 -> 0xFFFF3B30.toInt(); 2 -> 0xFF0A84FF.toInt(); else -> baseColor }
        tv.background = GradientDrawable().apply { shape = GradientDrawable.RECTANGLE; cornerRadius = 999f; setColor(bg) }
        tv.setTextColor(tc)
        tv.setPadding((14 * d).toInt(), 0, (14 * d).toInt(), 0)
        tv.alpha = 0.96f
    }

    fun showQuickBadge(anchor: View, msg: String) {
        if (MyanmarVoiceController.isRecording()) return
        val root = anchor.rootView ?: return
        val tv = root.findViewById<TextView>(helium314.keyboard.latin.R.id.voice_status_text) ?: return
        val bar = tv.parent as? View
        if (bar != null && bar.visibility != View.VISIBLE) return
        val base = Settings.getValues().mColors.get(ColorType.KEY_TEXT)
        tv.animate().cancel()
        applyVoicePill(tv, 0, base, msg)
        tv.alpha = 0f
        tv.animate().alpha(0.95f).setDuration(120L).withEndAction {
            tv.postDelayed({
                if (!MyanmarVoiceController.isRecording() && tv.text.toString() == msg) {
                    tv.animate().alpha(0f).setDuration(220L).withEndAction {
                        if (!MyanmarVoiceController.isRecording() && tv.text.toString() == msg) {
                            tv.text = ""; tv.background = null
                        }
                    }.start()
                }
            }, 950L)
        }.start()
    }

    /**
     * iOS emoji category bar: floating glass pill at the panel bottom
     * (recents first, search last; tabs are built by EmojiPalettesView).
     * Fill/stroke mirror the suggestion-strip pill so both read as one
     * material; non-iOS themes get the same pill shape in theme colors.
     */
    fun applyEmojiCategoryBar(ctx: Context, bar: View) {
        val d = ctx.resources.displayMetrics.density
        val colors = Settings.getValues().mColors
        val bg = colors.get(ColorType.MAIN_BACKGROUND)
        val isDark = ColorUtils.calculateLuminance(bg or -0x1000000) < 0.45
        val fill = if (isDark)
            ColorUtils.setAlphaComponent(colors.get(ColorType.KEY_BACKGROUND) or -0x1000000, 170)
        else
            ColorUtils.setAlphaComponent(Color.WHITE, 170)
        bar.background = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = 999f
            setColor(fill)
            setStroke(
                (0.5f * d).toInt().coerceAtLeast(1),
                if (isDark) 0x40FFFFFF else 0x1F000000
            )
        }
        bar.clipToOutline = false
    }

    /** Selected category gets an iOS-style gray capsule; others dim. */
    fun styleEmojiCategoryTab(tab: ImageView, selected: Boolean) {
        val d = tab.resources.displayMetrics.density
        if (selected) {
            val keyText = Settings.getValues().mColors.get(ColorType.KEY_TEXT)
            val capsule = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = 999f
                setColor(ColorUtils.setAlphaComponent(keyText or -0x1000000, 36))
            }
            val vInset = (3 * d).toInt()
            val hInset = (1 * d).toInt()
            tab.background = LayerDrawable(arrayOf(capsule)).apply {
                setLayerInset(0, hInset, vInset, hInset, vInset)
            }
            tab.alpha = 1f
        } else {
            tab.background = null
            tab.alpha = 0.55f
        }
        val tv = TypedValue()
        if (tab.context.theme.resolveAttribute(android.R.attr.selectableItemBackgroundBorderless, tv, true)) {
            tab.foreground = androidx.core.content.ContextCompat.getDrawable(tab.context, tv.resourceId)
        }
    }

    /**
     * iOS-family emoji/clipboard panel: translucent glass sheet with 26dp top
     * corners and a subtle top stroke, matching the keyboard frame. The category
     * tab strip already floats in the glass pill (applyStripPill). Non-iOS themes
     * keep the transparent panel over the frame background.
     */
    fun applyPanelGlass(ctx: Context, panel: View) {
        val theme = KeyboardTheme.resolveActiveThemeName(ctx)
        if (!SMBoardGlassHelper.isIosFamilyTheme(theme)) {
            panel.background = null
            panel.clipToOutline = false
            return
        }
        val d = ctx.resources.displayMetrics.density
        val colors = Settings.getValues().mColors
        val bg = colors.get(ColorType.MAIN_BACKGROUND)
        val isDark = ColorUtils.calculateLuminance(bg or -0x1000000) < 0.45
        // slightly lifted translucent fill so the sheet reads as glass over the frame
        val base = if (isDark)
            ColorUtils.blendARGB(bg or -0x1000000, Color.WHITE, 0.06f)
        else
            ColorUtils.blendARGB(bg or -0x1000000, Color.WHITE, 0.35f)
        val fill = ColorUtils.setAlphaComponent(base, if (isDark) 242 else 238)
        val r = 26f * d
        panel.background = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadii = floatArrayOf(r, r, r, r, 0f, 0f, 0f, 0f)
            setColor(fill)
            setStroke(
                (0.5f * d).toInt().coerceAtLeast(1),
                if (isDark) 0x40FFFFFF else 0x66FFFFFF
            )
        }
        panel.outlineProvider = object : ViewOutlineProvider() {
            override fun getOutline(v: View, outline: Outline) {
                if (v.width > 0 && v.height > 0)
                    outline.setRoundRect(0, 0, v.width, v.height + r.toInt(), r)
            }
        }
        panel.clipToOutline = true
    }
}
