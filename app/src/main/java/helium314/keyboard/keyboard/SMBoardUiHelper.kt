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
        val rounded = ctx.prefs().getBoolean(Settings.PREF_ROUNDED_CORNERS, Defaults.PREF_ROUNDED_CORNERS)
        if (!rounded) {
            frame.clipToOutline = false
            frame.outlineProvider = ViewOutlineProvider.BACKGROUND
            frame.foreground = null
            return
        }
        runCatching { ime.window?.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT)) }
        val rDp = when { isFloating -> 20f; stripContainer.isVisible -> 22f; else -> 14f }
        val r = (rDp * d).toInt()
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
        val strokeColor = if (isDark) 0x26FFFFFF else 0x18000000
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

    fun styleToolbarKey(btn: ImageButton, colors: Colors) {
        val tv = TypedValue()
        if (btn.context.theme.resolveAttribute(android.R.attr.selectableItemBackgroundBorderless, tv, true)) {
            btn.setBackgroundResource(tv.resourceId)
        }
        btn.colorFilter = null
        btn.imageTintList = ColorStateList.valueOf(colors.get(ColorType.KEY_TEXT))
        btn.scaleType = ImageView.ScaleType.CENTER
        btn.alpha = 0.78f
    }

    fun styleToolbarExpandKey(btn: ImageButton, colors: Colors, active: Boolean) {
        val d = btn.resources.displayMetrics.density
        btn.layoutParams?.let { lp ->
            val w = (46 * d).toInt()
            if (lp.width != w || lp.height != ViewGroup.LayoutParams.MATCH_PARENT) {
                lp.width = w; lp.height = ViewGroup.LayoutParams.MATCH_PARENT; btn.layoutParams = lp
            }
        }
        btn.colorFilter = null
        val c = if (active) colors.get(ColorType.ACTION_KEY_BACKGROUND) else colors.get(ColorType.KEY_TEXT)
        btn.imageTintList = ColorStateList.valueOf(c)
        btn.scaleType = ImageView.ScaleType.CENTER
        btn.alpha = if (active) 1f else 0.78f
    }

    fun attachToolbarLayout(container: View, toolbar: ViewGroup) {
        var lastW = -1
        container.addOnLayoutChangeListener { v, left, _, right, _, _, _, _, _ ->
            val w = right - left
            if (w <= 0 || w == lastW) return@addOnLayoutChangeListener
            lastW = w
            val count = toolbar.childCount
            if (count == 0) return@addOnLayoutChangeListener
            val slotW = w / min(count, 6)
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
        if (Settings.getValues().mToolbarMode == ToolbarMode.EXPANDABLE && !isExternal) {
            if (isEmpty && shouldAutoShowToolbar(ctx)) {
                if (!open) setVisible(true); open = true
            } else if (!isEmpty && Settings.getValues().mAutoHideToolbar) {
                if (open) setVisible(false); open = false
            }
        }
        styleToolbarExpandKey(moreBtn, colors, open && !isEmpty)
    }

    fun onClickMoreKey(
        container: View, toolbar: ViewGroup, moreBtn: ImageButton,
        hasSuggestions: Boolean, colors: Colors, setVisible: (Boolean) -> Unit
    ) {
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
}
