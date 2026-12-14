\
    // SPDX-License-Identifier: GPL-3.0-only
    package helium314.keyboard.keyboard

    import android.content.Context
    import android.graphics.Canvas
    import android.graphics.Color
    import android.graphics.Paint
    import android.graphics.RectF
    import android.graphics.Typeface
    import android.graphics.drawable.GradientDrawable
    import android.os.Handler
    import android.os.Looper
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
    import kotlin.math.max
    import kotlin.math.min

    object SMBoardVoiceBarHelper {
        private const val OVERLAY_TAG = "smboard_voice_bar_overlay"
        private val main = Handler(Looper.getMainLooper())

        private var stripRef: WeakReference<ViewGroup>? = null
        private var imeRef: WeakReference<LatinIME>? = null
        private var waveViewRef: WeakReference<LiveWaveformView>? = null
        private var previewTextRef: WeakReference<TextView>? = null
        private var doneBtnRef: WeakReference<TextView>? = null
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
                previewTextRef = null
                doneBtnRef = null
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
            val barBg = if (Color.alpha(bgColor) < 220) ColorUtils.setAlphaComponent(bgColor, 238) else bgColor
            val d = ctx.resources.displayMetrics.density

            val root = LinearLayout(ctx).apply {
                tag = OVERLAY_TAG
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                isClickable = true
                isFocusable = false
                setBackgroundColor(barBg)
                setPadding((8 * d).toInt(), (4 * d).toInt(), (8 * d).toInt(), (4 * d).toInt())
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
                val pillFill = if (isDark) 0x26FFFFFF else 0x16000000
                val pillStroke = if (isDark) 0x33FFFFFF else 0x1F000000
                val strokePx = (0.8f * d).toInt().coerceAtLeast(1)

                val cancelBtn = TextView(ctx).apply {
                    text = "✕"
                    gravity = Gravity.CENTER
                    setTextColor(fg)
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
                    background = pillBg(pillFill, pillStroke, 999f, strokePx)
                    layoutParams = LinearLayout.LayoutParams((32 * d).toInt(), (32 * d).toInt()).apply {
                        marginEnd = (8 * d).toInt()
                    }
                    setOnClickListener { v ->
                        haptic(v)
                        MyanmarVoiceController.cancelRecording()
                    }
                }

                val wave = LiveWaveformView(ctx, 0xFFFF3B30.toInt()).apply {
                    layoutParams = LinearLayout.LayoutParams((56 * d).toInt(), (28 * d).toInt()).apply {
                        marginEnd = (8 * d).toInt()
                    }
                }
                waveViewRef = WeakReference(wave)

                val preview = TextView(ctx).apply {
                    text = "နားထောင်နေပါတယ်..."
                    setTextColor(ColorUtils.setAlphaComponent(fg, 220))
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f)
                    maxLines = 1
                    ellipsize = TextUtils.TruncateAt.START
                    gravity = Gravity.CENTER_VERTICAL
                    layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f)
                }
                previewTextRef = WeakReference(preview)

                val doneBtn = TextView(ctx).apply {
                    text = "✓"
                    gravity = Gravity.CENTER
                    setTextColor(Color.WHITE)
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
                    setTypeface(null, Typeface.BOLD)
                    background = pillBg(0xFFFF3B30.toInt(), 0xFFFF3B30.toInt(), 999f, 0)
                    layoutParams = LinearLayout.LayoutParams((34 * d).toInt(), (34 * d).toInt()).apply {
                        marginStart = (8 * d).toInt()
                    }
                    setOnClickListener { v ->
                        haptic(v)
                        MyanmarVoiceController.finishNow()
                    }
                }
                doneBtnRef = WeakReference(doneBtn)

                root.addView(cancelBtn)
                root.addView(wave)
                root.addView(preview)
                root.addView(doneBtn)
            }
        }

        @JvmStatic
        fun updateWaveform(rms: Float) {
            main.post {
                waveViewRef?.get()?.pushAmplitude(rms)
            }
        }

        @JvmStatic
        fun updatePreviewText(text: String) {
            main.post {
                previewTextRef?.get()?.text = text
            }
        }

        @JvmStatic
        fun showWorkingBar(label: String) {
            main.post {
                val tv = previewTextRef?.get()
                if (tv != null) {
                    tv.text = label
                    waveViewRef?.get()?.setIdlePulse(true)
                    doneBtnRef?.get()?.visibility = View.GONE
                    return@post
                }
                val strip = stripRef?.get() ?: return@post
                val (root, isDark, fgPair) = createOverlayBase(strip)
                val ctx = strip.context
                val accent = if (isDark) 0xFF0A84FF.toInt() else 0xFF007AFF.toInt()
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
                previewTextRef = WeakReference(tvNew)
                root.addView(tvNew)
            }
        }

        @JvmStatic
        fun showPostVoiceBar(ime: LatinIME, rawText: String, cleanedText: String) {
            imeRef = WeakReference(ime)
            currentInEditor = cleanedText
            undoStack.clear()
            undoStack.add("") // final undo deletes voice text
            if (rawText.isNotEmpty() && rawText != cleanedText) {
                undoStack.add(rawText) // first undo reverts cleanup back to raw
            }

            main.post {
                renderPostVoiceBar()
            }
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

            var targetLang = langByCode(prefs.getString(Settings.PREF_VOICE_POST_LANG, Defaults.PREF_VOICE_POST_LANG))

            // 1. Undo Pill Button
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

            // 2. Translate Pill (Left = 1-tap translate, Right chevron = 18-language picker)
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

            // 3. TTS Speak Button (shown after translating)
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

            // 4. Close Button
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

        private class LiveWaveformView(ctx: Context, private val barColor: Int) : View(ctx) {
            private val bars = FloatArray(12) { 0.16f }
            private val targets = FloatArray(12) { 0.16f }
            private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = barColor
                style = Paint.Style.FILL
            }
            private val rect = RectF()
            private var idlePulse = false
            private var phase = 0f

            fun pushAmplitude(rms: Float) {
                idlePulse = false
                val norm = ((rms - 0.004f) * 14f).coerceIn(0.14f, 1f)
                for (i in 0 until targets.size - 1) {
                    targets[i] = targets[i + 1]
                }
                targets[targets.lastIndex] = norm
                postInvalidateOnAnimation()
            }

            fun setIdlePulse(enabled: Boolean) {
                idlePulse = enabled
                postInvalidateOnAnimation()
            }

            override fun onDraw(canvas: Canvas) {
                val w = width.toFloat()
                val h = height.toFloat()
                if (w <= 4f || h <= 4f) return
                val count = bars.size
                val gap = w / (count * 2f)
                val barW = max(2f, gap)
                val cy = h * 0.5f
                var anyMoving = idlePulse
                phase += 0.18f

                for (i in 0 until count) {
                    val tgt = if (idlePulse) {
                        0.25f + 0.35f * kotlin.math.abs(kotlin.math.sin((phase + i * 0.5f).toDouble())).toFloat()
                    } else {
                        targets[i]
                    }
                    val diff = tgt - bars[i]
                    if (kotlin.math.abs(diff) > 0.01f) anyMoving = true
                    bars[i] += diff * 0.35f
                    val bh = max(barW, h * min(0.92f, bars[i]))
                    val x = i * (w / count) + (w / count - barW) * 0.5f
                    rect.set(x, cy - bh * 0.5f, x + barW, cy + bh * 0.5f)
                    canvas.drawRoundRect(rect, barW * 0.5f, barW * 0.5f, paint)
                }
                if (anyMoving) postInvalidateOnAnimation()
            }
        }
    }
