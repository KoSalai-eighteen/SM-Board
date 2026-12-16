// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.keyboard

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.RelativeLayout
import android.widget.TextView
import androidx.core.content.edit
import androidx.core.graphics.ColorUtils
import helium314.keyboard.event.HapticEvent
import helium314.keyboard.keyboard.internal.keyboard_parser.floris.KeyCode
import helium314.keyboard.latin.AudioAndHapticFeedbackManager
import helium314.keyboard.latin.LatinIME
import helium314.keyboard.latin.common.ColorType
import helium314.keyboard.latin.settings.Defaults
import helium314.keyboard.latin.settings.Settings
import helium314.keyboard.latin.utils.prefs
import java.lang.ref.WeakReference
import kotlin.math.PI
import kotlin.math.pow
import kotlin.math.sin

object SMBoardVoiceBarHelper {
    private const val OVERLAY_TAG = "smboard_voice_bar_overlay"
    private val main = Handler(Looper.getMainLooper())

    private var stripRef: WeakReference<ViewGroup>? = null
    private var imeRef: WeakReference<LatinIME>? = null
    private var waveViewRef: WeakReference<FluidWaveformView>? = null
    private var statusTextRef: WeakReference<TextView>? = null
    private var previewTextRef: WeakReference<TextView>? = null
    private var autoHideTask: Runnable? = null

    private var currentInEditor: String = ""
    private val undoStack = mutableListOf<String>()

    data class TargetLang(val code: String, val label: String, val nameEn: String)

    val TARGET_LANGS = listOf(
        TargetLang("en", "English", "English"),
        TargetLang("th", "ထိုင်း", "Thai"),
        TargetLang("zh-CN", "中文", "Simplified Chinese"),
        TargetLang("ja", "日本語", "Japanese"),
        TargetLang("ko", "한국어", "Korean"),
        TargetLang("ms", "Melayu", "Malay"),
        TargetLang("id", "Indonesia", "Indonesian"),
        TargetLang("vi", "Tiếng Việt", "Vietnamese"),
        TargetLang("hi", "हिन्दी", "Hindi"),
        TargetLang("fr", "Français", "French"),
        TargetLang("de", "Deutsch", "German"),
        TargetLang("es", "Español", "Spanish"),
        TargetLang("ru", "Русский", "Russian"),
        TargetLang("ar", "العربية", "Arabic"),
        TargetLang("tl", "Filipino", "Filipino"),
        TargetLang("km", "ខ្មែរ", "Khmer"),
        TargetLang("lo", "ລາວ", "Lao"),
        TargetLang("my", "မြန်မာ", "Burmese"),
    )

    private fun langByCode(code: String?): TargetLang =
        TARGET_LANGS.firstOrNull { it.code == code } ?: TARGET_LANGS[0]

    @JvmStatic
    fun attachStripView(stripView: ViewGroup) {
        stripRef = WeakReference(stripView)
    }

    @JvmStatic
    fun dismiss() {
        main.post {
            autoHideTask?.let { main.removeCallbacks(it) }
            autoHideTask = null
            waveViewRef = null
            statusTextRef = null
            previewTextRef = null
            val strip = stripRef?.get() ?: return@post
            strip.findViewWithTag<View>(OVERLAY_TAG)?.let { v ->
                (v.parent as? ViewGroup)?.removeView(v)
            }
        }
    }

    private fun pillBg(color: Int, strokeColor: Int, radiusPx: Float, strokePx: Int): GradientDrawable =
        GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = radiusPx
            setColor(color)
            if (strokePx > 0) setStroke(strokePx, strokeColor)
        }

    private fun haptic(v: View) {
        AudioAndHapticFeedbackManager.getInstance()
            .performHapticAndAudioFeedback(KeyCode.NOT_SPECIFIED, v, HapticEvent.KEY_PRESS)
    }

    private fun createOverlayBase(strip: ViewGroup): Triple<LinearLayout, Boolean, Pair<Int, Int>> {
        SMBoardTranslateHelper.closeTranslateBar(strip)
        SMBoardToolbarHelper.closeThemePicker(strip)
        strip.findViewWithTag<View>(OVERLAY_TAG)?.let { (it.parent as? ViewGroup)?.removeView(it) }
        autoHideTask?.let { main.removeCallbacks(it) }
        autoHideTask = null

        val ctx = strip.context
        val colors = Settings.getValues().mColors
        val bgColor = colors.get(ColorType.MAIN_BACKGROUND)
        val fg = colors.get(ColorType.KEY_TEXT)
        val isDark = ColorUtils.calculateLuminance(bgColor or -0x1000000) < 0.45
        // Fully opaque bar background so underlying toolbar icons never bleed through
        val barBg = bgColor or -0x1000000
        val d = ctx.resources.displayMetrics.density

        val root = LinearLayout(ctx).apply {
            tag = OVERLAY_TAG
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            isClickable = true
            isFocusable = false
            setBackgroundColor(barBg)
            setPadding((10 * d).toInt(), (4 * d).toInt(), (10 * d).toInt(), (4 * d).toInt())
            layoutParams = RelativeLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        }
        strip.addView(root)
        root.bringToFront()
        return Triple(root, isDark, fg to bgColor)
    }

    @JvmStatic
    fun showListeningBar(ime: LatinIME) {
        imeRef = WeakReference(ime)
        main.post {
            val strip = stripRef?.get() ?: return@post
            val (root, isDark, fgPair) = createOverlayBase(strip)
            val ctx = strip.context
            val d = ctx.resources.displayMetrics.density
            val fg = fgPair.first

            val cancelBtn = TextView(ctx).apply {
                text = "✕"
                gravity = Gravity.CENTER
                setTextColor(ColorUtils.setAlphaComponent(fg, 220))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
                contentDescription = "Cancel voice typing"
                layoutParams = LinearLayout.LayoutParams((44 * d).toInt(), (44 * d).toInt()).apply {
                    marginEnd = (6 * d).toInt()
                }
                setOnClickListener { v ->
                    haptic(v)
                    MyanmarVoiceController.cancelRecording()
                }
            }

            // Center column: partial transcript preview (appears as segments
            // complete) above the waveform. Preview starts hidden so the
            // waveform keeps the full height until there is text to show.
            val preview = TextView(ctx).apply {
                gravity = Gravity.CENTER
                setTextColor(ColorUtils.setAlphaComponent(fg, 200))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.START
                visibility = View.GONE
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                )
            }
            previewTextRef = WeakReference(preview)

            val wave = FluidWaveformView(ctx, isDark).apply {
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f
                )
            }
            waveViewRef = WeakReference(wave)
            statusTextRef = null

            val center = LinearLayout(ctx).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f).apply {
                    marginStart = (4 * d).toInt()
                    marginEnd = (8 * d).toInt()
                }
                val prefs = ctx.prefs()
                val gemini = SMBoardTranslateEngine.isGeminiAudioReady(ctx)
                val smart = prefs.getBoolean(Settings.PREF_VOICE_SMART_CLEANUP, Defaults.PREF_VOICE_SMART_CLEANUP)
                val basic = prefs.getBoolean(Settings.PREF_VOICE_CLEANUP, Defaults.PREF_VOICE_CLEANUP)
                val chip = TextView(ctx).apply {
                    text = (if (gemini) "✦ Gemini" else "Offline") + " · " + when { smart -> "Smart ✦"; basic -> "Basic"; else -> "Raw" } + "  0:00"
                    gravity = Gravity.CENTER
                    setTextColor(ColorUtils.setAlphaComponent(fg, 170))
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
                    contentDescription = text
                }
                val startMs = SystemClock.elapsedRealtime()
                val tick = object : Runnable {
                    override fun run() {
                        if (chip.parent == null) return
                        val sec = ((SystemClock.elapsedRealtime() - startMs) / 1000).toInt()
                        chip.text = chip.text.toString().replace(Regex("\\d+:\\d{2}$"), "%d:%02d".format(sec / 60, sec % 60))
                        main.postDelayed(this, 500)
                    }
                }
                main.postDelayed(tick, 500)
                addView(chip)
                addView(preview)
                addView(wave)
            }

            val doneBtn = TextView(ctx).apply {
                text = "✓"
                gravity = Gravity.CENTER
                setTextColor(Color.WHITE)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
                setTypeface(null, Typeface.BOLD)
                background = pillBg(0xFF0A84FF.toInt(), 0xFF0A84FF.toInt(), 999f, 0)
                contentDescription = "Done voice typing"
                layoutParams = LinearLayout.LayoutParams((44 * d).toInt(), (44 * d).toInt())
                setOnClickListener { v ->
                    haptic(v)
                    MyanmarVoiceController.finishNow()
                }
            }

            root.addView(cancelBtn)
            root.addView(center)
            root.addView(doneBtn)
        }
    }

    @JvmStatic
    fun updateWaveform(rms: Float) {
        main.post {
            waveViewRef?.get()?.pushAmplitude(rms)
        }
    }

    /** Shows the accumulated partial transcript in the listening bar. */
    @JvmStatic
    fun updatePreviewText(text: String) {
        main.post {
            val tv = previewTextRef?.get() ?: return@post
            if (text.isBlank()) {
                tv.visibility = View.GONE
            } else {
                tv.text = text
                tv.visibility = View.VISIBLE
            }
        }
    }

    @JvmStatic
    fun showWorkingBar(label: String) {
        main.post {
            val strip = stripRef?.get() ?: return@post
            val (root, isDark, fgPair) = createOverlayBase(strip)
            val ctx = strip.context
            val accent = if (isDark) 0xFFFF6961.toInt() else 0xFFE02424.toInt()
            waveViewRef = null
            previewTextRef = null
            val tvNew = TextView(ctx).apply {
                text = label
                setTextColor(accent)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f)
                setTypeface(null, Typeface.BOLD)
                gravity = Gravity.CENTER
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
                )
            }
            statusTextRef = WeakReference(tvNew)
            root.addView(tvNew)
        }
    }

    @JvmStatic
    fun showPostVoiceBar(ime: LatinIME, rawText: String, cleanedText: String) {
        imeRef = WeakReference(ime)
        currentInEditor = cleanedText
        undoStack.clear()
        undoStack.add("")
        if (rawText.isNotEmpty() && rawText != cleanedText) {
            undoStack.add(rawText)
        }
        main.post { renderPostVoiceBar() }
    }

    /**
     * Replaces text we inserted earlier with the async smart-cleanup result.
     * Must be called on the main thread. Guarded: only replaces when the
     * editor still ends with exactly [oldText] (ignoring trailing spaces the
     * IME may have added); if the user typed/moved since, does nothing and
     * returns false. On success the post-voice bar (when enabled) offers
     * Undo back to [oldText], then [rawText], then empty.
     */
    @JvmStatic
    fun applySmartReplacement(
        ime: LatinIME,
        oldText: String,
        newText: String,
        rawText: String,
        showBar: Boolean,
    ): Boolean {
        if (oldText.isEmpty() || newText.isEmpty() || oldText == newText) return false
        imeRef = WeakReference(ime)
        val ic = ime.currentInputConnection ?: return false
        val before = ic.getTextBeforeCursor(oldText.length + 6, 0)?.toString() ?: return false
        val trimmedBefore = before.trimEnd()
        val trailingSpaces = before.length - trimmedBefore.length
        val deleteLen = when {
            before.endsWith(oldText) -> oldText.length
            trimmedBefore.endsWith(oldText) -> oldText.length + trailingSpaces
            else -> return false
        }
        ic.beginBatchEdit()
        ic.deleteSurroundingText(deleteLen, 0)
        ic.commitText(newText, 1)
        ic.endBatchEdit()
        currentInEditor = newText
        undoStack.clear()
        undoStack.add("")
        if (rawText.isNotEmpty() && rawText != oldText && rawText != newText) {
            undoStack.add(rawText)
        }
        undoStack.add(oldText)
        if (showBar) renderPostVoiceBar()
        return true
    }

    private fun scheduleAutoHide(delayMs: Long = 22000L) {
        autoHideTask?.let { main.removeCallbacks(it) }
        val r = Runnable { dismiss() }
        autoHideTask = r
        main.postDelayed(r, delayMs)
    }

    private fun replaceInEditor(oldText: String, newText: String): Boolean {
        val ime = imeRef?.get() ?: return false
        val ic = ime.currentInputConnection ?: return false
        if (oldText.isEmpty()) {
            if (newText.isNotEmpty()) ime.onTextInput(newText)
            return true
        }
        val before = ic.getTextBeforeCursor(oldText.length + 6, 0)?.toString() ?: ""
        val trimmedBefore = before.trimEnd()
        ic.beginBatchEdit()
        val trailingSpaces = before.length - trimmedBefore.length
        val replaced = when {
            before.endsWith(oldText) -> {
                ic.deleteSurroundingText(oldText.length, 0)
                if (newText.isNotEmpty()) ic.commitText(newText, 1)
                true
            }
            trimmedBefore.endsWith(oldText) -> {
                ic.deleteSurroundingText(oldText.length + trailingSpaces, 0)
                if (newText.isNotEmpty()) ic.commitText(newText, 1)
                true
            }
            else -> {
                if (newText.isNotEmpty()) ic.commitText(newText, 1)
                false
            }
        }
        ic.endBatchEdit()
        return replaced
    }

    private fun renderPostVoiceBar(showSpeakLang: String? = null, statusOverride: String? = null) {
        val strip = stripRef?.get() ?: return
        val (root, isDark, fgPair) = createOverlayBase(strip)
        val ctx = strip.context
        val prefs = ctx.prefs()
        val d = ctx.resources.displayMetrics.density
        val fg = fgPair.first
        val accent = if (isDark) 0xFF0A84FF.toInt() else 0xFF007AFF.toInt()
        val pillFill = if (isDark) 0xFF2C2E36.toInt() else 0xFFFFFFFF.toInt()
        val pillStroke = if (isDark) 0x44FFFFFF else 0x22000000
        val strokePx = (0.9f * d).toInt().coerceAtLeast(1)

        val targetLang = langByCode(prefs.getString(Settings.PREF_VOICE_POST_LANG, Defaults.PREF_VOICE_POST_LANG))

        val undoBtn = TextView(ctx).apply {
            text = "↺ Undo"
            gravity = Gravity.CENTER
            setTextColor(fg)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            setTypeface(null, Typeface.BOLD)
            setPadding((11 * d).toInt(), 0, (11 * d).toInt(), 0)
            background = pillBg(pillFill, pillStroke, 999f, strokePx)
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                (32 * d).toInt()
            ).apply { marginEnd = (6 * d).toInt() }
            setOnClickListener { v ->
                haptic(v)
                if (undoStack.isEmpty()) {
                    dismiss()
                    return@setOnClickListener
                }
                val prev = undoStack.removeAt(undoStack.lastIndex)
                replaceInEditor(currentInEditor, prev)
                currentInEditor = prev
                if (undoStack.isEmpty() || currentInEditor.isEmpty()) {
                    dismiss()
                } else {
                    renderPostVoiceBar(showSpeakLang = null)
                }
            }
        }

        val transContainer = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = pillBg(pillFill, pillStroke, 999f, strokePx)
            layoutParams = LinearLayout.LayoutParams(
                0,
                (32 * d).toInt(),
                1f
            ).apply { marginEnd = (6 * d).toInt() }
        }

        val transAction = TextView(ctx).apply {
            text = statusOverride ?: "文A → ${targetLang.label}"
            gravity = Gravity.CENTER
            setTextColor(if (statusOverride != null) accent else fg)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            setTypeface(null, Typeface.BOLD)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            setPadding((10 * d).toInt(), 0, (4 * d).toInt(), 0)
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f)
            setOnClickListener { v ->
                haptic(v)
                if (currentInEditor.isBlank()) return@setOnClickListener
                val isMy = SMBoardTranslateEngine.isMyanmarText(currentInEditor)
                val srcCode = if (isMy) "my" else "auto"
                val srcName = if (isMy) "Burmese" else "Auto-detected"
                val tgt = if (isMy && targetLang.code == "my") langByCode("en") else targetLang
                renderPostVoiceBar(statusOverride = "文A Translating...")
                SMBoardTranslateEngine.translateTextAsync(
                    ctx = ctx,
                    text = currentInEditor,
                    srcCode = srcCode,
                    tgtCode = tgt.code,
                    srcNameEn = srcName,
                    tgtNameEn = tgt.nameEn,
                    onSuccess = { res ->
                        undoStack.add(currentInEditor)
                        replaceInEditor(currentInEditor, res.translatedText)
                        currentInEditor = res.translatedText
                        renderPostVoiceBar(showSpeakLang = tgt.code)
                    },
                    onError = { err ->
                        renderPostVoiceBar(statusOverride = err.take(28))
                    }
                )
            }
        }

        val langDrop = TextView(ctx).apply {
            text = "⌄"
            gravity = Gravity.CENTER
            setTextColor(ColorUtils.setAlphaComponent(fg, 190))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            setPadding((8 * d).toInt(), 0, (10 * d).toInt(), (3 * d).toInt())
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
            setOnClickListener { v ->
                haptic(v)
                renderLanguagePickerBar()
            }
        }
        transContainer.addView(transAction)
        transContainer.addView(langDrop)

        root.addView(undoBtn)
        root.addView(transContainer)

        if (showSpeakLang != null && currentInEditor.isNotBlank()) {
            val speakBtn = TextView(ctx).apply {
                text = "🔊"
                gravity = Gravity.CENTER
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
                background = pillBg(pillFill, pillStroke, 999f, strokePx)
                layoutParams = LinearLayout.LayoutParams((34 * d).toInt(), (32 * d).toInt()).apply {
                    marginEnd = (6 * d).toInt()
                }
                setOnClickListener { v ->
                    haptic(v)
                    SMBoardTranslateEngine.speak(ctx, currentInEditor, showSpeakLang)
                    scheduleAutoHide()
                }
            }
            root.addView(speakBtn)
        }

        val closeBtn = TextView(ctx).apply {
            text = "✕"
            gravity = Gravity.CENTER
            setTextColor(ColorUtils.setAlphaComponent(fg, 190))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            background = pillBg(if (isDark) 0x22FFFFFF else 0x12000000, pillStroke, 999f, strokePx)
            layoutParams = LinearLayout.LayoutParams((30 * d).toInt(), (30 * d).toInt())
            setOnClickListener { v ->
                haptic(v)
                dismiss()
            }
        }
        root.addView(closeBtn)
        scheduleAutoHide()
    }

    private fun renderLanguagePickerBar() {
        val strip = stripRef?.get() ?: return
        val (root, isDark, fgPair) = createOverlayBase(strip)
        val ctx = strip.context
        val prefs = ctx.prefs()
        val d = ctx.resources.displayMetrics.density
        val fg = fgPair.first
        val accent = if (isDark) 0xFF0A84FF.toInt() else 0xFF007AFF.toInt()
        val pillFill = if (isDark) 0xFF2C2E36.toInt() else 0xFFFFFFFF.toInt()
        val pillStroke = if (isDark) 0x44FFFFFF else 0x22000000
        val strokePx = (0.9f * d).toInt().coerceAtLeast(1)
        val activeCode = prefs.getString(Settings.PREF_VOICE_POST_LANG, Defaults.PREF_VOICE_POST_LANG)

        val backBtn = TextView(ctx).apply {
            text = "‹"
            gravity = Gravity.CENTER
            setTextColor(fg)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f)
            setTypeface(null, Typeface.BOLD)
            background = pillBg(pillFill, pillStroke, 999f, strokePx)
            layoutParams = LinearLayout.LayoutParams((30 * d).toInt(), (30 * d).toInt()).apply {
                marginEnd = (6 * d).toInt()
            }
            setOnClickListener { v ->
                haptic(v)
                renderPostVoiceBar()
            }
        }

        val hsv = HorizontalScrollView(ctx).apply {
            isHorizontalScrollBarEnabled = false
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f)
        }
        val row = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        for (lang in TARGET_LANGS) {
            val sel = lang.code == activeCode
            val chip = TextView(ctx).apply {
                text = lang.label
                gravity = Gravity.CENTER
                setTextColor(if (sel) Color.WHITE else fg)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                setTypeface(null, if (sel) Typeface.BOLD else Typeface.NORMAL)
                setPadding((10 * d).toInt(), 0, (10 * d).toInt(), 0)
                background = pillBg(if (sel) accent else pillFill, pillStroke, 999f, if (sel) 0 else strokePx)
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    (30 * d).toInt()
                ).apply { marginEnd = (5 * d).toInt() }
                setOnClickListener { v ->
                    haptic(v)
                    prefs.edit { putString(Settings.PREF_VOICE_POST_LANG, lang.code) }
                    renderPostVoiceBar()
                }
            }
            row.addView(chip)
        }
        hsv.addView(row)
        root.addView(backBtn)
        root.addView(hsv)
        scheduleAutoHide(26000L)
    }

    /**
     * TTKeyboard-style smooth, full-width layered glowing liquid sine waveform.
     */
    private class FluidWaveformView(ctx: Context, private val isDark: Boolean) : View(ctx) {
        private val d = ctx.resources.displayMetrics.density
        private val path1 = Path()
        private val path2 = Path()
        private val path3 = Path()

        private val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
            strokeWidth = 7.5f * d
        }
        private val midPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
            strokeWidth = 2.6f * d
        }
        private val corePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
            strokeWidth = 1.6f * d
        }

        private var targetAmp = 0.22f
        private var smoothAmp = 0.22f
        private var phase = 0f
        private var lastMs = 0L
        private var lastW = 0

        fun pushAmplitude(rms: Float) {
            val norm = ((rms - 0.004f) * 16f).coerceIn(0.18f, 1.0f)
            targetAmp = if (norm > targetAmp) norm else (targetAmp * 0.72f + norm * 0.28f)
        }

        private fun updateShaders(w: Float) {
            // Neutral white/gray waveform (TTKeyboard / Siri style) so it
            // sits quietly on the Liquid Glass pill; red stays only on the
            // mic and the Done check, which carry the "recording" signal.
            val glowCols = if (isDark) {
                intArrayOf(0x00FFFFFF, 0x2EFFFFFF, 0x47FFFFFF, 0x2EFFFFFF, 0x00FFFFFF)
            } else {
                intArrayOf(0x003C3C43, 0x263C3C43, 0x3D3C3C43, 0x263C3C43, 0x003C3C43)
            }
            val midCols = if (isDark) {
                intArrayOf(0x00D1D1D6, 0x8CD1D1D6.toInt(), 0xC7E5E5EA.toInt(), 0x8CD1D1D6.toInt(), 0x00D1D1D6)
            } else {
                intArrayOf(0x0048484A, 0x9948484A.toInt(), 0xCC2C2C2E.toInt(), 0x9948484A.toInt(), 0x0048484A)
            }
            val coreCols = if (isDark) {
                intArrayOf(0x00FFFFFF, 0xB3FFFFFF.toInt(), 0xFFFFFFFF.toInt(), 0xB3FFFFFF.toInt(), 0x00FFFFFF)
            } else {
                intArrayOf(0x001C1C1E, 0xCC1C1C1E.toInt(), 0xFF000000.toInt(), 0xCC1C1C1E.toInt(), 0x001C1C1E)
            }
            val pos = floatArrayOf(0f, 0.22f, 0.50f, 0.78f, 1f)
            glowPaint.shader = LinearGradient(0f, 0f, w, 0f, glowCols, pos, Shader.TileMode.CLAMP)
            midPaint.shader = LinearGradient(0f, 0f, w, 0f, midCols, pos, Shader.TileMode.CLAMP)
            corePaint.shader = LinearGradient(0f, 0f, w, 0f, coreCols, pos, Shader.TileMode.CLAMP)
        }

        private fun buildWave(
            path: Path,
            w: Float,
            cy: Float,
            maxAmp: Float,
            freq: Float,
            phaseOffset: Float,
            scale: Float
        ) {
            path.reset()
            val steps = 64
            for (i in 0..steps) {
                val u = i.toFloat() / steps.toFloat()
                val x = u * w
                val env = sin(PI * u).pow(1.65).toFloat()
                val s1 = sin((u * freq * 2.0 * PI) - phaseOffset)
                val s2 = sin((u * (freq * 0.58) * 2.0 * PI) + phaseOffset * 0.7) * 0.45
                val y = cy + ((s1 + s2).toFloat() * 0.68f) * maxAmp * env * scale
                if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
        }

        override fun onDraw(canvas: Canvas) {
            val w = width.toFloat()
            val h = height.toFloat()
            if (w <= 8f || h <= 8f) return
            if (width != lastW) {
                lastW = width
                updateShaders(w)
            }

            val now = SystemClock.uptimeMillis()
            val dt = if (lastMs == 0L) 0.016f else ((now - lastMs).coerceIn(1L, 48L) / 1000f)
            lastMs = now

            // Smooth breathing idle & responsive speech amplitude
            val idleBreath = 0.16f + 0.05f * sin((now / 360.0)).toFloat()
            val desired = if (targetAmp > idleBreath) targetAmp else idleBreath
            smoothAmp += (desired - smoothAmp) * (dt * 12f).coerceAtMost(0.45f)
            targetAmp = (targetAmp - dt * 1.1f).coerceAtLeast(idleBreath)

            phase += dt * (4.6f + smoothAmp * 3.8f)

            val cy = h * 0.5f
            val maxAmp = h * 0.40f * smoothAmp

            buildWave(path1, w, cy, maxAmp, 2.35f, phase, 1.0f)
            buildWave(path2, w, cy, maxAmp, 1.75f, phase * 1.28f + 1.4f, 0.72f)
            buildWave(path3, w, cy, maxAmp, 3.10f, phase * 0.85f + 2.7f, 0.52f)

            // Layered glowing ribbon effect
            canvas.drawPath(path1, glowPaint)
            canvas.drawPath(path2, midPaint)
            canvas.drawPath(path3, midPaint)
            canvas.drawPath(path1, corePaint)

            postInvalidateOnAnimation()
        }
    }
}
