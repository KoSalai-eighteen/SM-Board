// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.keyboard

import android.animation.ObjectAnimator
import android.animation.ValueAnimator
import android.content.Context
import android.content.SharedPreferences
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.HorizontalScrollView
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.RelativeLayout
import androidx.core.content.ContextCompat
import androidx.core.content.edit
import androidx.core.graphics.ColorUtils
import helium314.keyboard.event.HapticEvent
import helium314.keyboard.keyboard.internal.keyboard_parser.floris.KeyCode
import helium314.keyboard.latin.AudioAndHapticFeedbackManager
import helium314.keyboard.latin.R
import helium314.keyboard.latin.common.ColorType
import helium314.keyboard.latin.common.Colors
import helium314.keyboard.latin.common.Constants
import helium314.keyboard.latin.settings.Defaults
import helium314.keyboard.latin.settings.Settings
import helium314.keyboard.latin.utils.ToolbarKey
import helium314.keyboard.latin.utils.onClickToolbarKey
import helium314.keyboard.latin.utils.prefs
import java.util.WeakHashMap

object SMBoardToolbarHelper {
    private const val PREF_MIGRATED_V2 = "smboard_tb_v2_ios27"
    private const val PREF_MIGRATED_V3 = "smboard_tb_v3_translate"
    private const val PREF_MIGRATED_V4 = "smboard_tb_v4_myanglish"
    private const val PREF_MIGRATED_V5 = "smboard_tb_v5_ai_rewrite"
    private const val THEME_OVERLAY_TAG = "smboard_theme_picker_overlay"

    private class EditState(
        var selected: ImageButton? = null,
        val anims: MutableList<ObjectAnimator> = mutableListOf(),
    )

    private val editStates = WeakHashMap<ViewGroup, EditState>()

    fun iconResFor(key: ToolbarKey): Int? = when (key) {
        ToolbarKey.EMOJI -> R.drawable.ic_sm_tb_emoji
        ToolbarKey.CLIPBOARD -> R.drawable.ic_sm_tb_clipboard
        ToolbarKey.SETTINGS -> R.drawable.ic_sm_tb_settings
        ToolbarKey.THEME -> R.drawable.ic_sm_tb_theme
        ToolbarKey.TRANSLATE -> R.drawable.ic_sm_tb_translate
        ToolbarKey.AI_REWRITE -> R.drawable.ic_sm_tb_ai_rewrite
        ToolbarKey.MYANGLISH -> R.drawable.ic_sm_tb_myanglish
        ToolbarKey.VOICE -> R.drawable.ic_sm_tb_voice
        ToolbarKey.UNDO -> R.drawable.ic_sm_tb_undo
        ToolbarKey.REDO -> R.drawable.ic_sm_tb_redo
        ToolbarKey.NUMPAD -> R.drawable.ic_sm_tb_numpad
        ToolbarKey.COPY -> R.drawable.ic_sm_tb_copy
        ToolbarKey.PASTE -> R.drawable.ic_sm_tb_paste
        ToolbarKey.CUT -> R.drawable.ic_sm_tb_cut
        ToolbarKey.SELECT_ALL -> R.drawable.ic_sm_tb_select_all
        ToolbarKey.SELECT_WORD -> R.drawable.ic_sm_tb_select_word
        ToolbarKey.ONE_HANDED -> R.drawable.ic_sm_tb_one_handed
        ToolbarKey.FLOATING -> R.drawable.ic_sm_tb_floating
        ToolbarKey.SPLIT -> R.drawable.ic_sm_tb_split
        ToolbarKey.INCOGNITO -> R.drawable.ic_sm_tb_incognito
        ToolbarKey.DPAD -> R.drawable.ic_sm_tb_dpad
        else -> null
    }

    fun iconDrawable(ctx: Context, key: ToolbarKey): Drawable? =
        iconResFor(key)?.let { ContextCompat.getDrawable(ctx, it)?.mutate() }

    fun ensureThemeKeyMigrated(prefs: SharedPreferences) {
        if (prefs.getBoolean(PREF_MIGRATED_V2, false)) {
            ensureTranslateKeyMigrated(prefs)
            return
        }
        if (prefs.contains(Settings.PREF_TOOLBAR_KEYS)) {
            val raw = prefs.getString(Settings.PREF_TOOLBAR_KEYS, null)
            if (!raw.isNullOrEmpty()) {
                val sepE = Constants.Separators.ENTRY
                val sepK = Constants.Separators.KV
                val list = raw.split(sepE).toMutableList()
                val hasEnabled = list.any { it == "${ToolbarKey.THEME.name}${sepK}true" }
                if (!hasEnabled) {
                    list.removeAll { it.startsWith("${ToolbarKey.THEME.name}$sepK") }
                    val settingsIdx = list.indexOfFirst { it.startsWith("${ToolbarKey.SETTINGS.name}$sepK") }
                    val insertAt = if (settingsIdx >= 0) settingsIdx + 1 else list.size.coerceAtMost(3)
                    list.add(insertAt, "${ToolbarKey.THEME.name}${sepK}true")
                    prefs.edit { putString(Settings.PREF_TOOLBAR_KEYS, list.joinToString(sepE)) }
                }
            }
        }
        prefs.edit { putBoolean(PREF_MIGRATED_V2, true) }
        ensureTranslateKeyMigrated(prefs)
    }

    private fun ensureTranslateKeyMigrated(prefs: SharedPreferences) {
        if (prefs.getBoolean(PREF_MIGRATED_V3, false)) {
            ensureMyanglishKeyMigrated(prefs)
            return
        }
        if (prefs.contains(Settings.PREF_TOOLBAR_KEYS)) {
            val raw = prefs.getString(Settings.PREF_TOOLBAR_KEYS, null)
            if (!raw.isNullOrEmpty()) {
                val sepE = Constants.Separators.ENTRY
                val sepK = Constants.Separators.KV
                val list = raw.split(sepE).toMutableList()
                val hasEnabled = list.any { it == "${ToolbarKey.TRANSLATE.name}${sepK}true" }
                if (!hasEnabled) {
                    list.removeAll { it.startsWith("${ToolbarKey.TRANSLATE.name}$sepK") }
                    val clipIdx = list.indexOfFirst { it.startsWith("${ToolbarKey.CLIPBOARD.name}$sepK") }
                    val insertAt = if (clipIdx >= 0) clipIdx + 1 else list.size.coerceAtMost(2)
                    list.add(insertAt, "${ToolbarKey.TRANSLATE.name}${sepK}true")
                    prefs.edit { putString(Settings.PREF_TOOLBAR_KEYS, list.joinToString(sepE)) }
                }
            }
        }
        prefs.edit { putBoolean(PREF_MIGRATED_V3, true) }
        ensureMyanglishKeyMigrated(prefs)
    }

    private fun ensureMyanglishKeyMigrated(prefs: SharedPreferences) {
        if (prefs.getBoolean(PREF_MIGRATED_V4, false)) { ensureAiRewriteKeyMigrated(prefs); return }
        if (prefs.contains(Settings.PREF_TOOLBAR_KEYS)) {
            val raw = prefs.getString(Settings.PREF_TOOLBAR_KEYS, null)
            if (!raw.isNullOrEmpty()) {
                val sepE = Constants.Separators.ENTRY
                val sepK = Constants.Separators.KV
                val list = raw.split(sepE).toMutableList()
                val hasEnabled = list.any { it == "${ToolbarKey.MYANGLISH.name}${sepK}true" }
                if (!hasEnabled) {
                    list.removeAll { it.startsWith("${ToolbarKey.MYANGLISH.name}$sepK") }
                    val trIdx = list.indexOfFirst { it.startsWith("${ToolbarKey.TRANSLATE.name}$sepK") }
                    val insertAt = if (trIdx >= 0) trIdx + 1 else list.size.coerceAtMost(3)
                    list.add(insertAt, "${ToolbarKey.MYANGLISH.name}${sepK}true")
                    prefs.edit { putString(Settings.PREF_TOOLBAR_KEYS, list.joinToString(sepE)) }
                }
            }
        }
        prefs.edit { putBoolean(PREF_MIGRATED_V4, true) }
        ensureAiRewriteKeyMigrated(prefs)
    }

    private fun ensureAiRewriteKeyMigrated(prefs: SharedPreferences) {
        if (prefs.getBoolean(PREF_MIGRATED_V5, false)) return
        if (prefs.contains(Settings.PREF_TOOLBAR_KEYS)) {
            val raw = prefs.getString(Settings.PREF_TOOLBAR_KEYS, null)
            if (!raw.isNullOrEmpty()) {
                val sepE = Constants.Separators.ENTRY
                val sepK = Constants.Separators.KV
                val list = raw.split(sepE).toMutableList()
                val hasEnabled = list.any { it == "${ToolbarKey.AI_REWRITE.name}${sepK}true" }
                if (!hasEnabled) {
                    list.removeAll { it.startsWith("${ToolbarKey.AI_REWRITE.name}$sepK") }
                    val trIdx = list.indexOfFirst { it.startsWith("${ToolbarKey.TRANSLATE.name}$sepK") }
                    val insertAt = if (trIdx >= 0) trIdx + 1 else list.size.coerceAtMost(3)
                    list.add(insertAt, "${ToolbarKey.AI_REWRITE.name}${sepK}true")
                    prefs.edit { putString(Settings.PREF_TOOLBAR_KEYS, list.joinToString(sepE)) }
                }
            }
        }
        prefs.edit { putBoolean(PREF_MIGRATED_V5, true) }
    }

    private fun isDarkBg(colors: Colors): Boolean {
        val bg = colors.get(ColorType.MAIN_BACKGROUND)
        return ColorUtils.calculateLuminance(bg or -0x1000000) < 0.45
    }

    private fun iosBlue(colors: Colors): Int =
        if (isDarkBg(colors)) 0xFF0A84FF.toInt() else 0xFF007AFF.toInt()

    fun isEditing(toolbar: ViewGroup): Boolean = editStates.containsKey(toolbar)

    fun bindToolbarButton(
        stripView: ViewGroup,
        toolbar: ViewGroup,
        moreBtn: ImageButton,
        button: ImageButton,
        colors: Colors,
        onCode: (Int) -> Unit,
    ) {
        if (button.tag == ToolbarKey.MYANGLISH) {
            helium314.keyboard.latin.suggestions.SMBoardMyanglishHelper.bindToolbarButton(button, colors)
        }
        button.setOnClickListener { v ->
            val btn = v as ImageButton
            if (isEditing(toolbar)) {
                onEditTap(toolbar, btn, colors)
                return@setOnClickListener
            }
            if (btn.tag == ToolbarKey.THEME) {
                AudioAndHapticFeedbackManager.getInstance()
                    .performHapticAndAudioFeedback(KeyCode.NOT_SPECIFIED, btn, HapticEvent.KEY_PRESS)
                SMBoardTranslateHelper.closeTranslateBar(stripView)
                SMBoardRewriteHelper.close(stripView)
                toggleThemePicker(stripView, colors)
                return@setOnClickListener
            }
            if (btn.tag == ToolbarKey.AI_REWRITE) {
                AudioAndHapticFeedbackManager.getInstance()
                    .performHapticAndAudioFeedback(KeyCode.NOT_SPECIFIED, btn, HapticEvent.KEY_PRESS)
                closeThemePicker(stripView)
                SMBoardRewriteHelper.toggle(stripView, colors)
                return@setOnClickListener
            }
            if (btn.tag == ToolbarKey.TRANSLATE) {
                AudioAndHapticFeedbackManager.getInstance()
                    .performHapticAndAudioFeedback(KeyCode.NOT_SPECIFIED, btn, HapticEvent.KEY_PRESS)
                closeThemePicker(stripView)
                SMBoardRewriteHelper.close(stripView)
                SMBoardTranslateHelper.toggleTranslateBar(stripView, colors)
                return@setOnClickListener
            }
            if (btn.tag == ToolbarKey.MYANGLISH) {
                AudioAndHapticFeedbackManager.getInstance()
                    .performHapticAndAudioFeedback(KeyCode.NOT_SPECIFIED, btn, HapticEvent.KEY_PRESS)
                helium314.keyboard.latin.suggestions.SMBoardMyanglishHelper.toggleFromToolbar(stripView, btn, colors)
                return@setOnClickListener
            }
            onClickToolbarKey(btn, onCode)
        }
        button.setOnLongClickListener { v ->
            val btn = v as ImageButton
            AudioAndHapticFeedbackManager.getInstance()
                .performHapticAndAudioFeedback(KeyCode.NOT_SPECIFIED, btn, HapticEvent.KEY_LONG_PRESS)
            if (isEditing(toolbar)) {
                exitEditMode(toolbar, moreBtn, colors)
            } else {
                closeThemePicker(stripView)
                SMBoardTranslateHelper.closeTranslateBar(stripView)
                enterEditMode(toolbar, moreBtn, btn, colors)
            }
            true
        }
    }

    fun bindMoreLongClick(moreBtn: ImageButton, onOpenSettings: () -> Unit) {
        moreBtn.setOnLongClickListener { v ->
            AudioAndHapticFeedbackManager.getInstance()
                .performHapticAndAudioFeedback(KeyCode.NOT_SPECIFIED, v, HapticEvent.KEY_LONG_PRESS)
            runCatching { helium314.keyboard.settings.SettingsDestination.navigateTo(helium314.keyboard.settings.SettingsDestination.Toolbar) }
            onOpenSettings()
            true
        }
    }

    fun enterEditMode(toolbar: ViewGroup, moreBtn: ImageButton, selected: ImageButton, colors: Colors) {
        exitEditMode(toolbar, moreBtn, colors)
        val state = EditState(selected = selected)
        editStates[toolbar] = state
        val blue = iosBlue(colors)
        moreBtn.setImageDrawable(ContextCompat.getDrawable(moreBtn.context, R.drawable.ic_sm_tb_done)?.mutate())
        moreBtn.imageTintList = ColorStateList.valueOf(blue)
        moreBtn.alpha = 1f

        for (i in 0 until toolbar.childCount) {
            val ch = toolbar.getChildAt(i) as? ImageButton ?: continue
            val phase = if (i % 2 == 0) 1f else -1f
            val anim = ObjectAnimator.ofFloat(ch, View.ROTATION, -3.2f * phase, 3.2f * phase).apply {
                duration = 135L
                repeatMode = ValueAnimator.REVERSE
                repeatCount = ValueAnimator.INFINITE
                start()
            }
            state.anims.add(anim)
        }
        applyEditHighlight(toolbar, selected, colors)

        toolbar.addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(v: View) {}
            override fun onViewDetachedFromWindow(v: View) {
                v.removeOnAttachStateChangeListener(this)
                exitEditMode(toolbar, moreBtn, colors)
            }
        })
        SMBoardUiHelper.showQuickBadge(toolbar, "Edit: တခြား icon နှိပ်ပြီး နေရာလဲပါ · ✓ နှိပ်သိမ်း")
    }

    private fun applyEditHighlight(toolbar: ViewGroup, selected: ImageButton?, colors: Colors) {
        val d = toolbar.resources.displayMetrics.density
        val blue = iosBlue(colors)
        val keyText = colors.get(ColorType.KEY_TEXT)
        for (i in 0 until toolbar.childCount) {
            val ch = toolbar.getChildAt(i) as? ImageButton ?: continue
            if (ch === selected) {
                val gd = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = 11f * d
                    setColor((blue and 0x00FFFFFF) or 0x26000000)
                    setStroke((1.5f * d).toInt().coerceAtLeast(1), blue)
                }
                val inset = (6 * d).toInt()
                val layer = LayerDrawable(arrayOf(gd)).apply { setLayerInset(0, inset, inset, inset, inset) }
                ch.background = layer
                ch.imageTintList = ColorStateList.valueOf(blue)
                ch.alpha = 1f
                ch.scaleX = 1.08f
                ch.scaleY = 1.08f
            } else {
                SMBoardUiHelper.styleToolbarKey(ch, colors)
                ch.imageTintList = ColorStateList.valueOf(keyText)
                ch.alpha = 0.72f
                ch.scaleX = 0.94f
                ch.scaleY = 0.94f
            }
        }
    }

    private fun onEditTap(toolbar: ViewGroup, clicked: ImageButton, colors: Colors) {
        val state = editStates[toolbar] ?: return
        val first = state.selected
        AudioAndHapticFeedbackManager.getInstance()
            .performHapticAndAudioFeedback(KeyCode.NOT_SPECIFIED, clicked, HapticEvent.KEY_PRESS)
        if (first == null) {
            state.selected = clicked
            applyEditHighlight(toolbar, clicked, colors)
            return
        }
        if (first === clicked) {
            state.selected = null
            applyEditHighlight(toolbar, null, colors)
            return
        }
        val idxA = toolbar.indexOfChild(first)
        val idxB = toolbar.indexOfChild(clicked)
        if (idxA >= 0 && idxB >= 0 && idxA != idxB) {
            val low = minOf(idxA, idxB)
            val high = maxOf(idxA, idxB)
            val vLow = toolbar.getChildAt(low)
            val vHigh = toolbar.getChildAt(high)
            toolbar.removeViewAt(high)
            toolbar.removeViewAt(low)
            toolbar.addView(vHigh, low)
            toolbar.addView(vLow, high)
            saveCurrentOrder(toolbar)
            first.scaleX = 1.18f; first.scaleY = 1.18f
            first.animate().scaleX(1f).scaleY(1f).setDuration(140L).start()
            clicked.scaleX = 1.18f; clicked.scaleY = 1.18f
            clicked.animate().scaleX(1f).scaleY(1f).setDuration(140L).start()
            SMBoardUiHelper.showQuickBadge(toolbar, "✓ နေရာချိန်းပြီးပါပြီ")
        }
        state.selected = null
        applyEditHighlight(toolbar, null, colors)
    }

    fun exitEditMode(toolbar: ViewGroup, moreBtn: ImageButton, colors: Colors) {
        val state = editStates.remove(toolbar) ?: return
        for (a in state.anims) a.cancel()
        state.anims.clear()
        for (i in 0 until toolbar.childCount) {
            val ch = toolbar.getChildAt(i) as? ImageButton ?: continue
            ch.rotation = 0f
            ch.scaleX = 1f
            ch.scaleY = 1f
            SMBoardUiHelper.styleToolbarKey(ch, colors)
        }
        moreBtn.setImageDrawable(ContextCompat.getDrawable(moreBtn.context, R.drawable.ic_smboard_toolbar_more)?.mutate())
        SMBoardUiHelper.styleToolbarExpandKey(moreBtn, colors, false)
    }

    private fun saveCurrentOrder(toolbar: ViewGroup) {
        val ordered = mutableListOf<ToolbarKey>()
        for (i in 0 until toolbar.childCount) {
            val k = toolbar.getChildAt(i).tag as? ToolbarKey
            if (k != null && k !in ordered) ordered.add(k)
        }
        if (ordered.isEmpty()) return
        val sepE = Constants.Separators.ENTRY
        val sepK = Constants.Separators.KV
        val rest = ToolbarKey.entries.filterNot { it in ordered || it == ToolbarKey.CLOSE_HISTORY }
        val value = buildString {
            append(ordered.joinToString(sepE) { "${it.name}${sepK}true" })
            if (rest.isNotEmpty()) {
                append(sepE)
                append(rest.joinToString(sepE) { "${it.name}${sepK}false" })
            }
        }
        toolbar.context.prefs().edit { putString(Settings.PREF_TOOLBAR_KEYS, value) }
    }

    private data class Swatch(val id: String, val outer: Int, val inner: Int, val label: String)

    private val SWATCHES = listOf(
        Swatch(KeyboardTheme.THEME_XMAS_SNOW_LIGHT, 0xFFE4EFE7.toInt(), 0xFFC1272D.toInt(), "Frosted Snow"),
        Swatch(KeyboardTheme.THEME_XMAS_CRIMSON_DARK, 0xFF4A0E1A.toInt(), 0xFF1E9E57.toInt(), "Festive Crimson"),
        Swatch(KeyboardTheme.THEME_XMAS_GLASS_LIGHT, 0xFFDCEEE2.toInt(), 0xFFB91C2E.toInt(), "Christmas Glass Light"),
        Swatch(KeyboardTheme.THEME_XMAS_GLASS_DARK, 0xFF0B2E22.toInt(), 0xFFD9A441.toInt(), "Christmas Glass Dark"),
        Swatch(KeyboardTheme.THEME_LIQUID_CLEAR_LIGHT, 0xFFDCEBFF.toInt(), 0xFFFFFFFF.toInt(), "Ultra-Clear Glass"),
        Swatch(KeyboardTheme.THEME_LIQUID_CLEAR_DARK, 0xFF090A0D.toInt(), 0xFF2D3038.toInt(), "Ultra Obsidian"),
        Swatch(KeyboardTheme.THEME_LIQUID_TINT_LIGHT, 0xFFC5DCFF.toInt(), 0xFF007AFF.toInt(), "Liquid Tinted Light"),
        Swatch(KeyboardTheme.THEME_LIQUID_TINT_DARK, 0xFF16243D.toInt(), 0xFF389BFF.toInt(), "Liquid Tinted Dark"),
        Swatch(KeyboardTheme.THEME_IOS_CERAMIC_LIGHT, 0xFFECEAE4.toInt(), 0xFFFFFEFB.toInt(), "Ceramic Pearl"),
        Swatch(KeyboardTheme.THEME_IOS_TITANIUM_DARK, 0xFF181715.toInt(), 0xFF5A5650.toInt(), "Titanium Dark"),
        Swatch(KeyboardTheme.THEME_IOS27_LIGHT, 0xFFE5E7EC.toInt(), 0xFFFFFFFF.toInt(), "iOS 27 Light Glass"),
        Swatch(KeyboardTheme.THEME_IOS27_DARK, 0xFF1E1F23.toInt(), 0xFF4B4D54.toInt(), "iOS 27 Dark Glass"),
        Swatch(KeyboardTheme.THEME_IOS_LIGHT, 0xFFD1D3D9.toInt(), 0xFF007AFF.toInt(), "iOS Light"),
        Swatch(KeyboardTheme.THEME_IOS_DARK, 0xFF1C1C1E.toInt(), 0xFF0A84FF.toInt(), "iOS Dark"),
        Swatch(KeyboardTheme.THEME_IOS_GLASS_LIGHT, 0xFFBBD9FF.toInt(), 0xFFF2F6FC.toInt(), "Glass Light"),
        Swatch(KeyboardTheme.THEME_IOS_GLASS_DARK, 0xFF1D3557.toInt(), 0xFF2C303A.toInt(), "Glass Dark"),
    )

    fun isThemePickerOpen(stripView: ViewGroup): Boolean =
        stripView.findViewWithTag<View>(THEME_OVERLAY_TAG)?.visibility == View.VISIBLE

    fun closeThemePicker(stripView: ViewGroup) {
        stripView.findViewWithTag<View>(THEME_OVERLAY_TAG)?.let { v ->
            v.animate().cancel()
            v.visibility = View.GONE
        }
    }

    fun toggleThemePicker(stripView: ViewGroup, colors: Colors) {
        if (isThemePickerOpen(stripView)) {
            closeThemePicker(stripView)
            return
        }
        val ctx = stripView.context
        val d = ctx.resources.displayMetrics.density
        val prefs = ctx.prefs()
        val dark = isDarkBg(colors)
        val blue = iosBlue(colors)
        val auto = prefs.getBoolean(Settings.PREF_THEME_DAY_NIGHT, Defaults.PREF_THEME_DAY_NIGHT)
        val current = if (auto && dark) {
            prefs.getString(Settings.PREF_THEME_COLORS_NIGHT, Defaults.PREF_THEME_COLORS_NIGHT)
        } else {
            prefs.getString(Settings.PREF_THEME_COLORS, Defaults.PREF_THEME_COLORS)
        }

        val old = stripView.findViewWithTag<View>(THEME_OVERLAY_TAG)
        if (old != null) stripView.removeView(old)

        val row = LinearLayout(ctx).apply {
            tag = THEME_OVERLAY_TAG
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundColor(colors.get(ColorType.STRIP_BACKGROUND))
            setPadding((10 * d).toInt(), 0, (6 * d).toInt(), 0)
            isClickable = true
            isFocusable = true
        }

        val hsv = HorizontalScrollView(ctx).apply {
            isHorizontalScrollBarEnabled = false
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f)
        }
        val swatchRow = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.MATCH_PARENT)
        }
        hsv.addView(swatchRow)
        row.addView(hsv)
        for (sw in SWATCHES) {
            val active = sw.id == current
            val slot = LinearLayout(ctx).apply {
                gravity = Gravity.CENTER
                layoutParams = LinearLayout.LayoutParams((42 * d).toInt(), ViewGroup.LayoutParams.MATCH_PARENT)
                contentDescription = sw.label
                setOnClickListener { v ->
                    AudioAndHapticFeedbackManager.getInstance()
                        .performHapticAndAudioFeedback(KeyCode.NOT_SPECIFIED, v, HapticEvent.KEY_PRESS)
                    prefs.edit {
                        putString(Settings.PREF_THEME_STYLE, KeyboardTheme.STYLE_ROUNDED)
                        putBoolean(Settings.PREF_THEME_DAY_NIGHT, false)
                        putString(Settings.PREF_THEME_COLORS, sw.id)
                    }
                    closeThemePicker(stripView)
                    KeyboardSwitcher.getInstance().setThemeNeedsReload()
                }
            }
            val outerD = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(sw.outer)
                setStroke(
                    ((if (active) 2.4f else 1.1f) * d).toInt().coerceAtLeast(1),
                    if (active) blue else if (dark) 0x55FFFFFF else 0x33000000
                )
            }
            val innerD = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(sw.inner)
            }
            val inset = (6 * d).toInt()
            val circle = View(ctx).apply {
                val sz = (25 * d).toInt()
                layoutParams = LinearLayout.LayoutParams(sz, sz)
                background = LayerDrawable(arrayOf(outerD, innerD)).apply {
                    setLayerInset(1, inset, inset, inset, inset)
                }
            }
            slot.addView(circle)
            swatchRow.addView(slot)
        }

        val closeBtn = ImageButton(ctx).apply {
            layoutParams = LinearLayout.LayoutParams((42 * d).toInt(), ViewGroup.LayoutParams.MATCH_PARENT)
            background = null
            scaleType = ImageView.ScaleType.CENTER_INSIDE
            setPadding((11 * d).toInt(), (11 * d).toInt(), (11 * d).toInt(), (11 * d).toInt())
            setImageDrawable(ContextCompat.getDrawable(ctx, R.drawable.ic_close_rounded)?.mutate())
            imageTintList = ColorStateList.valueOf(colors.get(ColorType.KEY_TEXT))
            alpha = 0.72f
            setOnClickListener { closeThemePicker(stripView) }
        }
        row.addView(closeBtn)

        val lp = RelativeLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        row.alpha = 0f
        stripView.addView(row, lp)
        row.animate().alpha(1f).setDuration(140L).start()
    }
}
