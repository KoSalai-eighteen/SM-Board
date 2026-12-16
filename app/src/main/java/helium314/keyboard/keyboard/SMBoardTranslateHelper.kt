// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.keyboard

import android.content.ClipboardManager
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.RelativeLayout
import android.widget.TextView
import android.widget.Toast
import androidx.core.content.ContextCompat
import androidx.core.content.edit
import androidx.core.graphics.ColorUtils
import helium314.keyboard.event.HapticEvent
import helium314.keyboard.keyboard.internal.keyboard_parser.floris.KeyCode
import helium314.keyboard.latin.AudioAndHapticFeedbackManager
import helium314.keyboard.latin.LatinIME
import helium314.keyboard.latin.R
import helium314.keyboard.latin.common.ColorType
import helium314.keyboard.latin.common.Colors
import helium314.keyboard.latin.settings.Defaults
import helium314.keyboard.latin.settings.Settings
import helium314.keyboard.latin.utils.prefs
import java.lang.ref.WeakReference
import java.util.WeakHashMap
import kotlin.math.min

object SMBoardTranslateHelper {
    private const val OVERLAY_TAG = "smboard_translate_bar_overlay"
    private val main = Handler(Looper.getMainLooper())
    private val savedStripHeights = WeakHashMap<ViewGroup, Int>()
    private val savedParentHeights = WeakHashMap<ViewGroup, Int>()

    private var imeRef: WeakReference<LatinIME>? = null
    private var lastResult: TranslateResult? = null
    private var pendingReplaceSrc: String? = null
    private var pendingReplaceSelected: Boolean = false
    private var autoCollapseTask: Runnable? = null

    @JvmStatic
    fun attachIme(ime: LatinIME?) {
        if (ime != null) imeRef = WeakReference(ime)
    }

    fun isTranslateBarOpen(stripView: ViewGroup): Boolean =
        stripView.findViewWithTag<View>(OVERLAY_TAG)?.visibility == View.VISIBLE

    fun closeTranslateBar(stripView: ViewGroup) {
        autoCollapseTask?.let { main.removeCallbacks(it) }
        autoCollapseTask = null
        SMBoardTranslateEngine.stopOrCancel(cancel = true)
        stripView.findViewWithTag<View>(OVERLAY_TAG)?.let { v ->
            (v.parent as? ViewGroup)?.removeView(v)
        }
        restoreHeights(stripView)
    }

    // Glass bar geometry: row1 is a 52dp pill with 5dp vertical margins
    // (62dp collapsed); the result card adds 60dp + 6dp bottom margin
    // (128dp expanded). Original heights are restored only on close.
    private fun setExpandedHeight(stripView: ViewGroup, expanded: Boolean) {
        val d = stripView.resources.displayMetrics.density
        val targetH = ((if (expanded) 128 else 62) * d).toInt()
        if (!savedStripHeights.containsKey(stripView)) {
            savedStripHeights[stripView] = stripView.layoutParams?.height ?: (44 * d).toInt()
        }
        stripView.layoutParams?.let { lp ->
            if (lp.height != targetH) {
                lp.height = targetH
                stripView.layoutParams = lp
            }
        }
        val parent = stripView.parent as? ViewGroup
        if (parent != null) {
            val plp = parent.layoutParams
            if (plp != null && plp.height > 0) {
                val saved = savedParentHeights[parent]
                if (saved != null) {
                    // Parent was grown by us before: follow the bar height,
                    // but never below its original height.
                    val parentH = maxOf(saved, targetH)
                    if (plp.height != parentH) {
                        plp.height = parentH
                        parent.layoutParams = plp
                    }
                } else if (plp.height < targetH) {
                    savedParentHeights[parent] = plp.height
                    plp.height = targetH
                    parent.layoutParams = plp
                }
            }
        }
    }

    private fun restoreHeights(stripView: ViewGroup) {
        savedStripHeights.remove(stripView)?.let { orig ->
            stripView.layoutParams?.let { lp ->
                if (lp.height != orig) {
                    lp.height = orig
                    stripView.layoutParams = lp
                }
            }
        }
        val parent = stripView.parent as? ViewGroup
        if (parent != null) {
            savedParentHeights.remove(parent)?.let { orig ->
                parent.layoutParams?.let { lp ->
                    if (lp.height != orig) {
                        lp.height = orig
                        parent.layoutParams = lp
                    }
                }
            }
        }
    }

    fun toggleTranslateBar(stripView: ViewGroup, colors: Colors) {
        if (isTranslateBarOpen(stripView)) {
            closeTranslateBar(stripView)
            return
        }
        showTranslateBar(stripView, colors)
    }

    private fun pillBg(color: Int, strokeColor: Int, radiusPx: Float, strokePx: Int): GradientDrawable =
        GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = radiusPx
            setColor(color)
            if (strokePx > 0) setStroke(strokePx, strokeColor)
        }

    private fun showTranslateBar(stripView: ViewGroup, colors: Colors) {
        val ctx = stripView.context
        val prefs = ctx.prefs()
        // First-use cloud disclosure: Fast Translate is not offline, it sends
        // the text to Google Translate / MyMemory. Shown once, then never again.
        if (!prefs.getBoolean("smboard_translate_cloud_disclosed", false)) {
            prefs.edit { putBoolean("smboard_translate_cloud_disclosed", true) }
            Toast.makeText(
                ctx,
                "Fast Translate က စာသားကို Google/MyMemory cloud သို့ ပို့ပါတယ်။ " +
                    "Fast Translate sends your text to Google/MyMemory (cloud).",
                Toast.LENGTH_LONG,
            ).show()
        }
        val d = ctx.resources.displayMetrics.density
        val bgColor = colors.get(ColorType.MAIN_BACKGROUND)
        val isDark = ColorUtils.calculateLuminance(bgColor or -0x1000000) < 0.45
        val fg = colors.get(ColorType.KEY_TEXT)
        val subFg = ColorUtils.setAlphaComponent(fg, 165)
        val accent = if (isDark) 0xFF0A84FF.toInt() else 0xFF007AFF.toInt()
        // iOS Liquid Glass: translucent container, hairline stroke, and
        // subtler fills for the controls sitting inside it.
        val glassFill = if (isDark) 0x26FFFFFF else 0x59FFFFFF
        val glassStroke = if (isDark) 0x38FFFFFF else 0x24000000
        val pillFill = if (isDark) 0x1FFFFFFF else 0x14000000
        val pillStroke = if (isDark) 0x2EFFFFFF else 0x1A000000
        val accentFill = ColorUtils.setAlphaComponent(accent, if (isDark) 52 else 34)
        val cardFill = if (isDark) 0x24FFFFFF else 0x4DFFFFFF
        val barBg = if (Color.alpha(bgColor) < 210) ColorUtils.setAlphaComponent(bgColor, 232) else bgColor
        val strokePx = (0.8f * d).toInt().coerceAtLeast(1)

        var activePair = SMBoardTranslateEngine.pairById(
            prefs.getString(Settings.PREF_TRANS_PAIR, Defaults.PREF_TRANS_PAIR)
        )
        var outputMode = prefs.getString(Settings.PREF_TRANS_OUTPUT_MODE, Defaults.PREF_TRANS_OUTPUT_MODE)
            ?: Defaults.PREF_TRANS_OUTPUT_MODE

        val root = LinearLayout(ctx).apply {
            tag = OVERLAY_TAG
            orientation = LinearLayout.VERTICAL
            isClickable = true
            isFocusable = false
            setBackgroundColor(barBg)
            layoutParams = RelativeLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        }

        // --- ROW 1: single glass pill container (52dp, radius 22dp) ---
        // Controls inside are all 40dp tall and spread evenly by weighted
        // spacers between groups, so nothing looks like uneven loose pills.
        val row1 = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding((5 * d).toInt(), 0, (5 * d).toInt(), 0)
            background = pillBg(glassFill, glassStroke, 22f * d, strokePx)
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                (52 * d).toInt()
            ).apply {
                setMargins((8 * d).toInt(), (5 * d).toInt(), (8 * d).toInt(), (5 * d).toInt())
            }
        }

        // --- ROW 2: Status / Preview Result Card (60dp, initially GONE) ---
        val row2 = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            visibility = View.GONE
            setPadding((12 * d).toInt(), (4 * d).toInt(), (8 * d).toInt(), (4 * d).toInt())
            background = pillBg(cardFill, glassStroke, 16f * d, strokePx)
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                (60 * d).toInt()
            ).apply {
                setMargins((8 * d).toInt(), 0, (8 * d).toInt(), (6 * d).toInt())
            }
        }

        val textCol = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f)
        }
        val srcLine = TextView(ctx).apply {
            setTextColor(subFg)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        }
        val outLine = TextView(ctx).apply {
            setTextColor(fg)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            setTypeface(null, Typeface.BOLD)
            maxLines = 2
            ellipsize = TextUtils.TruncateAt.END
        }
        textCol.addView(srcLine)
        textCol.addView(outLine)

        val speakBtn = ImageButton(ctx).apply {
            setImageDrawable(ContextCompat.getDrawable(ctx, R.drawable.ic_sm_tb_speaker)?.mutate())
            scaleType = ImageView.ScaleType.CENTER
            imageTintList = ColorStateList.valueOf(fg)
            contentDescription = "Speak result"
            background = pillBg(pillFill, pillStroke, 999f, strokePx)
            layoutParams = LinearLayout.LayoutParams((40 * d).toInt(), (40 * d).toInt()).apply {
                marginStart = (8 * d).toInt()
            }
            visibility = View.GONE
        }
        val insertBtn = TextView(ctx).apply {
            text = "✓ Insert"
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            setTypeface(null, Typeface.BOLD)
            maxLines = 1
            setPadding((14 * d).toInt(), 0, (14 * d).toInt(), 0)
            background = pillBg(accent, accent, 999f, 0)
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                (40 * d).toInt()
            ).apply {
                marginStart = (8 * d).toInt()
            }
            visibility = View.GONE
        }
        row2.addView(textCol)
        row2.addView(speakBtn)
        row2.addView(insertBtn)

        fun haptic(v: View) {
            AudioAndHapticFeedbackManager.getInstance()
                .performHapticAndAudioFeedback(KeyCode.NOT_SPECIFIED, v, HapticEvent.KEY_PRESS)
        }

        fun collapseResult() {
            autoCollapseTask?.let { main.removeCallbacks(it) }
            autoCollapseTask = null
            row2.visibility = View.GONE
            setExpandedHeight(stripView, false)
        }

        fun showStatus(msg: String, isError: Boolean = false) {
            autoCollapseTask?.let { main.removeCallbacks(it) }
            autoCollapseTask = null
            row2.visibility = View.VISIBLE
            setExpandedHeight(stripView, true)
            srcLine.visibility = View.GONE
            outLine.text = msg
            outLine.setTextColor(if (isError) 0xFFFF453A.toInt() else accent)
            speakBtn.visibility = View.GONE
            insertBtn.visibility = View.GONE
            if (isError) {
                val r = Runnable { collapseResult() }
                autoCollapseTask = r
                main.postDelayed(r, 2600L)
            }
        }

        fun commitResult(res: TranslateResult, replaceSource: Boolean) {
            val ime = imeRef?.get() ?: return
            val ic = ime.currentInputConnection
            if (replaceSource && ic != null) {
                if (pendingReplaceSelected) {
                    ic.commitText(res.translatedText, 1)
                } else {
                    val src = pendingReplaceSrc
                    if (!src.isNullOrEmpty()) {
                        val before = ic.getTextBeforeCursor(src.length + 2, 0)?.toString() ?: ""
                        if (before.endsWith(src)) {
                            ic.beginBatchEdit()
                            ic.deleteSurroundingText(src.length, 0)
                            ic.commitText(res.translatedText, 1)
                            ic.endBatchEdit()
                        } else {
                            ime.onTextInput(res.translatedText)
                        }
                    } else {
                        ime.onTextInput(res.translatedText)
                    }
                }
            } else {
                ime.onTextInput(res.translatedText)
            }
            pendingReplaceSrc = null
            pendingReplaceSelected = false
        }

        fun showResult(res: TranslateResult, allowAutoInsert: Boolean, replaceSource: Boolean) {
            autoCollapseTask?.let { main.removeCallbacks(it) }
            autoCollapseTask = null
            lastResult = res
            val isAuto = allowAutoInsert && outputMode == SMBoardTranslateEngine.MODE_AUTO
            val autoSpeak = prefs.getBoolean(Settings.PREF_TRANS_AUTO_SPEAK, Defaults.PREF_TRANS_AUTO_SPEAK)
            if (autoSpeak && res.targetLang != "my") {
                SMBoardTranslateEngine.speak(ctx, res.translatedText, res.targetLang)
            }

            row2.visibility = View.VISIBLE
            setExpandedHeight(stripView, true)
            srcLine.visibility = View.VISIBLE
            val badge = if (res.engineTag == "AI") "✦ AI" else "⚡ Fast"
            srcLine.text = "$badge · ${res.sourceText}"
            outLine.setTextColor(fg)
            outLine.text = res.translatedText
            speakBtn.visibility = View.VISIBLE
            speakBtn.setOnClickListener { v ->
                haptic(v)
                SMBoardTranslateEngine.speak(ctx, res.translatedText, res.targetLang)
            }

            if (isAuto) {
                commitResult(res, replaceSource)
                insertBtn.visibility = View.GONE
                srcLine.text = "✓ ထည့်ပြီး ($badge) · ${res.sourceText}"
                val r = Runnable { collapseResult() }
                autoCollapseTask = r
                main.postDelayed(r, 3800L)
            } else {
                insertBtn.visibility = View.VISIBLE
                insertBtn.text = "✓ Insert"
                val doInsert: (View) -> Unit = { v ->
                    haptic(v)
                    commitResult(res, replaceSource)
                    collapseResult()
                }
                insertBtn.setOnClickListener(doInsert)
                textCol.setOnClickListener(doInsert)
            }
        }

        // 1. Language pair + swap, as one segmented accent-tinted pill:
        // pair label tap cycles, long-press reverses (as before), and the
        // ⇄ button reverses explicitly. Compact label (no spaces around
        // the arrow) plus a width cap keep the widest pair
        // ("abc→မြန်မာ") from pushing the other controls off a narrow phone.
        fun langLabel(): String = activePair.shortLabel.replace(" → ", "→") + " ▾"
        val langBtn = TextView(ctx).apply {
            text = langLabel()
            gravity = Gravity.CENTER
            setTextColor(fg)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            setTypeface(null, Typeface.BOLD)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            maxWidth = (96 * d).toInt()
            contentDescription = "Language pair. Tap to change, long press to swap"
            setPadding((10 * d).toInt(), 0, (2 * d).toInt(), 0)
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                (40 * d).toInt()
            )
            setOnClickListener { v ->
                haptic(v)
                activePair = SMBoardTranslateEngine.nextPair(activePair.id)
                prefs.edit { putString(Settings.PREF_TRANS_PAIR, activePair.id) }
                text = langLabel()
            }
            setOnLongClickListener { v ->
                haptic(v)
                activePair = SMBoardTranslateEngine.reversePair(activePair.id)
                prefs.edit { putString(Settings.PREF_TRANS_PAIR, activePair.id) }
                text = langLabel()
                true
            }
        }
        val swapBtn = ImageButton(ctx).apply {
            setImageDrawable(ContextCompat.getDrawable(ctx, R.drawable.ic_sm_tb_swap)?.mutate())
            scaleType = ImageView.ScaleType.CENTER
            imageTintList = ColorStateList.valueOf(accent)
            contentDescription = "Swap languages"
            background = null
            layoutParams = LinearLayout.LayoutParams((34 * d).toInt(), (40 * d).toInt())
            setOnClickListener { v ->
                haptic(v)
                activePair = SMBoardTranslateEngine.reversePair(activePair.id)
                prefs.edit { putString(Settings.PREF_TRANS_PAIR, activePair.id) }
                langBtn.text = langLabel()
            }
        }
        val langGroup = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = pillBg(accentFill, pillStroke, 999f, strokePx)
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                (40 * d).toInt()
            )
            addView(langBtn)
            addView(View(ctx).apply {
                setBackgroundColor(pillStroke)
                layoutParams = LinearLayout.LayoutParams(
                    strokePx,
                    (18 * d).toInt()
                ).apply { gravity = Gravity.CENTER_VERTICAL }
            })
            addView(swapBtn)
        }

        // 2. Voice translate: subtle glass circle, foreground-tinted icon;
        // solid red only while recording.
        val micBtn = ImageButton(ctx).apply {
            setImageDrawable(ContextCompat.getDrawable(ctx, R.drawable.ic_sm_tb_voice)?.mutate())
            scaleType = ImageView.ScaleType.CENTER
            imageTintList = ColorStateList.valueOf(fg)
            contentDescription = "Voice translate"
            background = pillBg(pillFill, pillStroke, 999f, strokePx)
            layoutParams = LinearLayout.LayoutParams((40 * d).toInt(), (40 * d).toInt())
        }
        fun resetMicVisual() {
            micBtn.background = pillBg(pillFill, pillStroke, 999f, strokePx)
            micBtn.imageTintList = ColorStateList.valueOf(fg)
            micBtn.scaleX = 1f
            micBtn.scaleY = 1f
        }
        micBtn.setOnClickListener { v ->
            haptic(v)
            if (SMBoardTranslateEngine.isRecording()) {
                SMBoardTranslateEngine.stopOrCancel(cancel = false)
                return@setOnClickListener
            }
            pendingReplaceSrc = null
            pendingReplaceSelected = false
            SMBoardTranslateEngine.startVoiceTranslate(
                ctx = ctx,
                pair = activePair,
                onState = { st, msg ->
                    if (st == 1) {
                        micBtn.background = pillBg(0xFFFF3B30.toInt(), 0xFFFF3B30.toInt(), 999f, 0)
                        micBtn.imageTintList = ColorStateList.valueOf(Color.WHITE)
                    } else {
                        resetMicVisual()
                    }
                    showStatus(msg, isError = false)
                },
                onRms = { rms ->
                    val s = 1f + min(0.18f, rms * 2.0f)
                    micBtn.scaleX = s
                    micBtn.scaleY = s
                },
                onResult = { res ->
                    resetMicVisual()
                    showResult(res, allowAutoInsert = true, replaceSource = false)
                },
                onError = { err ->
                    resetMicVisual()
                    showStatus(err, isError = true)
                },
            )
        }

        // 3. Text translate (translates text currently in input field):
        // SF translate glyph in a glass circle instead of cryptic "Aa→文".
        val textTransBtn = ImageButton(ctx).apply {
            setImageDrawable(ContextCompat.getDrawable(ctx, R.drawable.ic_sm_tb_translate)?.mutate())
            scaleType = ImageView.ScaleType.CENTER
            imageTintList = ColorStateList.valueOf(fg)
            contentDescription = "Translate typed text"
            background = pillBg(pillFill, pillStroke, 999f, strokePx)
            layoutParams = LinearLayout.LayoutParams((40 * d).toInt(), (40 * d).toInt())
            setOnClickListener { v ->
                haptic(v)
                val ic = imeRef?.get()?.currentInputConnection
                if (ic == null) {
                    showStatus("စာရိုက်ကွက် မတွေ့ပါ", isError = true)
                    return@setOnClickListener
                }
                val sel = ic.getSelectedText(0)?.toString()?.trim()
                val srcText: String
                if (!sel.isNullOrEmpty()) {
                    srcText = sel
                    pendingReplaceSelected = true
                    pendingReplaceSrc = sel
                } else {
                    val before = ic.getTextBeforeCursor(400, 0)?.toString() ?: ""
                    val line = before.substringAfterLast('\n').trim()
                    if (line.isEmpty()) {
                        showStatus("စာရိုက်ကွက်ထဲ စာအရင်ရိုက်ပါ", isError = true)
                        return@setOnClickListener
                    }
                    srcText = line
                    pendingReplaceSelected = false
                    pendingReplaceSrc = line
                }
                showStatus("ဘာသာပြန်နေပါတယ်...")
                SMBoardTranslateEngine.translateTextAsync(
                    ctx, srcText, activePair.srcCode, activePair.tgtCode,
                    activePair.srcNameEn, activePair.tgtNameEn,
                    onSuccess = { res -> showResult(res, allowAutoInsert = true, replaceSource = true) },
                    onError = { err -> showStatus(err, isError = true) },
                )
            }
        }

        // 4. Clipboard quick translate
        val clipBtn = ImageButton(ctx).apply {
            setImageDrawable(ContextCompat.getDrawable(ctx, R.drawable.ic_sm_tb_clipboard)?.mutate())
            scaleType = ImageView.ScaleType.CENTER
            imageTintList = ColorStateList.valueOf(fg)
            contentDescription = "Translate clipboard"
            background = pillBg(pillFill, pillStroke, 999f, strokePx)
            layoutParams = LinearLayout.LayoutParams((40 * d).toInt(), (40 * d).toInt())
            setOnClickListener { v ->
                haptic(v)
                val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                val clipText = cm?.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(ctx)?.toString()?.trim()
                if (clipText.isNullOrEmpty()) {
                    showStatus("Clipboard ထဲ စာမရှိပါ", isError = true)
                    return@setOnClickListener
                }
                pendingReplaceSrc = null
                pendingReplaceSelected = false
                // Myanglish pairs: clipboard text is romanized, so the
                // Myanmar-script detection below would misroute it to
                // auto → MY. Use the selected pair as-is instead.
                val isMyanglishPair = activePair.srcCode == "my-Latn"
                val isMy = SMBoardTranslateEngine.isMyanmarText(clipText)
                val sl = if (isMyanglishPair) activePair.srcCode else if (isMy) "my" else "auto"
                val tl = if (isMyanglishPair) activePair.tgtCode
                    else if (isMy) (if (activePair.tgtCode == "my") "th" else activePair.tgtCode) else "my"
                val sn = if (isMyanglishPair) activePair.srcNameEn else if (isMy) "Burmese" else "Auto-detected"
                val tn = when (tl) {
                    "th" -> "Thai"
                    "en" -> "English"
                    "ko" -> "Korean"
                    "ja" -> "Japanese"
                    "zh-CN" -> "Simplified Chinese"
                    else -> "Burmese"
                }
                showStatus("Clipboard ဘာသာပြန်နေပါတယ်...")
                SMBoardTranslateEngine.translateTextAsync(
                    ctx, clipText, sl, tl, sn, tn,
                    onSuccess = { res -> showResult(res, allowAutoInsert = false, replaceSource = false) },
                    onError = { err -> showStatus(err, isError = true) },
                )
            }
        }

        // 5. Auto / Preview quick toggle pill (accent-tinted when Auto)
        fun modeBg(auto: Boolean): GradientDrawable =
            pillBg(if (auto) accentFill else pillFill, pillStroke, 999f, strokePx)
        val modeBtn = TextView(ctx).apply {
            text = if (outputMode == SMBoardTranslateEngine.MODE_AUTO) "Auto" else "Prev"
            gravity = Gravity.CENTER
            setTextColor(if (outputMode == SMBoardTranslateEngine.MODE_AUTO) accent else subFg)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
            setTypeface(null, Typeface.BOLD)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            maxWidth = (56 * d).toInt()
            contentDescription = "Auto insert or preview result"
            setPadding((10 * d).toInt(), 0, (10 * d).toInt(), 0)
            background = modeBg(outputMode == SMBoardTranslateEngine.MODE_AUTO)
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                (40 * d).toInt()
            )
            setOnClickListener { v ->
                haptic(v)
                outputMode = if (outputMode == SMBoardTranslateEngine.MODE_AUTO) {
                    SMBoardTranslateEngine.MODE_PREVIEW
                } else {
                    SMBoardTranslateEngine.MODE_AUTO
                }
                prefs.edit { putString(Settings.PREF_TRANS_OUTPUT_MODE, outputMode) }
                text = if (outputMode == SMBoardTranslateEngine.MODE_AUTO) "Auto" else "Prev"
                setTextColor(if (outputMode == SMBoardTranslateEngine.MODE_AUTO) accent else subFg)
                background = modeBg(outputMode == SMBoardTranslateEngine.MODE_AUTO)
            }
        }

        // 6. Close, in a subtle glass circle
        val closeBtn = ImageButton(ctx).apply {
            setImageDrawable(ContextCompat.getDrawable(ctx, R.drawable.ic_sm_tb_close)?.mutate())
            scaleType = ImageView.ScaleType.CENTER
            imageTintList = ColorStateList.valueOf(subFg)
            contentDescription = "Close translate bar"
            background = pillBg(pillFill, pillStroke, 999f, strokePx)
            layoutParams = LinearLayout.LayoutParams((40 * d).toInt(), (40 * d).toInt())
            setOnClickListener { v ->
                haptic(v)
                closeTranslateBar(stripView)
            }
        }

        // Weighted spacers spread the groups evenly across the pill and
        // shrink to nothing on narrow screens instead of clipping.
        fun spacer(): View = View(ctx).apply {
            layoutParams = LinearLayout.LayoutParams(0, 1, 1f)
        }
        row1.addView(langGroup)
        row1.addView(spacer())
        row1.addView(micBtn)
        row1.addView(spacer())
        row1.addView(textTransBtn)
        row1.addView(spacer())
        row1.addView(clipBtn)
        row1.addView(spacer())
        row1.addView(modeBtn)
        row1.addView(spacer())
        row1.addView(closeBtn)

        root.addView(row1)
        root.addView(row2)
        stripView.addView(root)
        // Size the strip for the collapsed glass bar (62dp); the result
        // card expands it to 128dp, and close restores the original.
        setExpandedHeight(stripView, false)
    }
}
