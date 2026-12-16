// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.keyboard

import android.content.ClipData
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
import android.widget.HorizontalScrollView
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.RelativeLayout
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.core.graphics.ColorUtils
import helium314.keyboard.event.HapticEvent
import helium314.keyboard.keyboard.internal.keyboard_parser.floris.KeyCode
import helium314.keyboard.latin.AudioAndHapticFeedbackManager
import helium314.keyboard.latin.LatinIME
import helium314.keyboard.latin.R
import helium314.keyboard.latin.common.ColorType
import helium314.keyboard.latin.common.Colors
import helium314.keyboard.latin.utils.prefs
import java.lang.ref.WeakReference
import java.util.WeakHashMap
import java.util.concurrent.Executors

/** Burmese AI Rewrite / Tone: toolbar sparkle opens a glass sheet over the strip. */
object SMBoardRewriteHelper {
    private const val OVERLAY_TAG = "smboard_ai_rewrite_overlay"
    const val PREF_ENABLED = "smboard_ai_rewrite_enabled"
    private val main = Handler(Looper.getMainLooper())
    private val exec = Executors.newSingleThreadExecutor { r -> Thread(r, "smboard-rewrite").apply { isDaemon = true } }
    private val savedStripHeights = WeakHashMap<ViewGroup, Int>()
    private val savedParentHeights = WeakHashMap<ViewGroup, Int>()
    private var imeRef: WeakReference<LatinIME>? = null
    @Volatile private var generation = 0

    @JvmStatic fun attachIme(ime: LatinIME?) { if (ime != null) imeRef = WeakReference(ime) }
    fun isOpen(strip: ViewGroup) = strip.findViewWithTag<View>(OVERLAY_TAG)?.visibility == View.VISIBLE

    fun close(strip: ViewGroup) {
        generation++
        strip.findViewWithTag<View>(OVERLAY_TAG)?.let { (it.parent as? ViewGroup)?.removeView(it) }
        restoreHeights(strip)
    }

    fun toggle(strip: ViewGroup, colors: Colors) {
        if (isOpen(strip)) close(strip) else show(strip, colors)
    }

    private data class Tone(val label: String, val instruction: String)
    private val TONES = listOf(
        Tone("ယဉ်ကျေး", "Rewrite the following text in polite, respectful Burmese (ယဉ်ကျေးသော မြန်မာစာ). Keep the same meaning, names, numbers and English words. Return ONLY the rewritten text, no quotes or explanation."),
        Tone("Casual", "Rewrite the following text in casual, friendly Burmese chat style. Keep the same meaning, names, numbers and English words. Return ONLY the rewritten text, no quotes or explanation."),
        Tone("Professional", "Rewrite the following text in professional, formal Burmese suitable for work or an official message. Keep the same meaning, names, numbers and English words. Return ONLY the rewritten text, no quotes or explanation."),
        Tone("အမှားပြင်", "Fix spelling, grammar and punctuation in the following Burmese text. Do not change the meaning, tone, names, numbers or English words. Return ONLY the corrected text, no quotes or explanation."),
        Tone("တိုအောင်", "Rewrite the following text much shorter in Burmese, keeping the key meaning, names, numbers and English words. Return ONLY the shorter text, no quotes or explanation."),
    )

    private fun setHeight(strip: ViewGroup, dp: Int) {
        val d = strip.resources.displayMetrics.density
        val target = (dp * d).toInt()
        if (!savedStripHeights.containsKey(strip)) savedStripHeights[strip] = strip.layoutParams?.height ?: (44 * d).toInt()
        strip.layoutParams?.let { if (it.height != target) { it.height = target; strip.layoutParams = it } }
        val parent = strip.parent as? ViewGroup ?: return
        val plp = parent.layoutParams ?: return
        if (plp.height > 0) {
            val saved = savedParentHeights[parent]
            if (saved != null) {
                val h = maxOf(saved, target)
                if (plp.height != h) { plp.height = h; parent.layoutParams = plp }
            } else if (plp.height < target) {
                savedParentHeights[parent] = plp.height; plp.height = target; parent.layoutParams = plp
            }
        }
    }

    private fun restoreHeights(strip: ViewGroup) {
        savedStripHeights.remove(strip)?.let { orig -> strip.layoutParams?.let { if (it.height != orig) { it.height = orig; strip.layoutParams = it } } }
        val parent = strip.parent as? ViewGroup ?: return
        savedParentHeights.remove(parent)?.let { orig -> parent.layoutParams?.let { if (it.height != orig) { it.height = orig; parent.layoutParams = it } } }
    }

    private fun pill(color: Int, stroke: Int, radius: Float, strokePx: Int) = GradientDrawable().apply {
        shape = GradientDrawable.RECTANGLE; cornerRadius = radius; setColor(color)
        if (strokePx > 0) setStroke(strokePx, stroke)
    }

    private fun cleanResult(raw: String, source: String): String? {
        var out = raw.trim()
        if (out.startsWith("```")) out = out.substringAfter('\n', out).substringBeforeLast("```", out).trim()
        if (out.length >= 2 && ((out.first() == '"' && out.last() == '"') || (out.first() == '“' && out.last() == '”'))) out = out.substring(1, out.length - 1).trim()
        if (out.isEmpty() || out == source) return null
        if (out.length > source.length * 3 + 200) return null
        if (Regex("(.{4,20})\\1\\1").containsMatchIn(out.replace(" ", ""))) return null
        return out
    }

    private fun show(strip: ViewGroup, colors: Colors) {
        val ctx = strip.context
        if (!ctx.prefs().getBoolean(PREF_ENABLED, true)) return
        SMBoardTranslateHelper.closeTranslateBar(strip)
        SMBoardToolbarHelper.closeThemePicker(strip)
        val d = ctx.resources.displayMetrics.density
        val bg = colors.get(ColorType.MAIN_BACKGROUND)
        val dark = ColorUtils.calculateLuminance(bg or -0x1000000) < 0.45
        val fg = colors.get(ColorType.KEY_TEXT)
        val sub = ColorUtils.setAlphaComponent(fg, 165)
        val accent = if (dark) 0xFF0A84FF.toInt() else 0xFF007AFF.toInt()
        val glass = if (dark) 0x26FFFFFF else 0x59FFFFFF
        val strokeC = if (dark) 0x38FFFFFF else 0x24000000
        val pillFill = if (dark) 0x1FFFFFFF else 0x14000000
        val accentFill = ColorUtils.setAlphaComponent(accent, if (dark) 52 else 34)
        val barBg = if (Color.alpha(bg) < 210) ColorUtils.setAlphaComponent(bg, 238) else bg
        val strokePx = (0.8f * d).toInt().coerceAtLeast(1)

        // Capture source: selection first, else text before cursor (last paragraph).
        val ic = imeRef?.get()?.currentInputConnection
        val selected = ic?.getSelectedText(0)?.toString()
        val isSelected = !selected.isNullOrBlank()
        val source = if (isSelected) selected!!.trim() else {
            val before = ic?.getTextBeforeCursor(800, 0)?.toString() ?: ""
            before.substringAfterLast("\n\n").trim().takeLast(600)
        }

        val root = LinearLayout(ctx).apply {
            tag = OVERLAY_TAG; orientation = LinearLayout.VERTICAL; isClickable = true
            setBackgroundColor(barBg)
            setPadding((8 * d).toInt(), (6 * d).toInt(), (8 * d).toInt(), (6 * d).toInt())
            layoutParams = RelativeLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        }
        fun haptic(v: View) = AudioAndHapticFeedbackManager.getInstance()
            .performHapticAndAudioFeedback(KeyCode.NOT_SPECIFIED, v, HapticEvent.KEY_PRESS)
        fun label(text: String, size: Float, color: Int, bold: Boolean = false) = TextView(ctx).apply {
            this.text = text; setTextColor(color); setTextSize(TypedValue.COMPLEX_UNIT_SP, size)
            if (bold) setTypeface(null, Typeface.BOLD)
        }

        val header = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        val engineName = when {
            SMBoardTranslateEngine.isGeminiAudioReady(ctx) -> "✦ Gemini"
            SMBoardLocalAiEngine.isReadyAndEnabled(ctx) -> "Offline Gemma"
            else -> "Setup လိုပါတယ်"
        }
        header.addView(label("✦ AI Rewrite", 15f, fg, true))
        header.addView(label("  ·  $engineName", 11.5f, sub))
        header.addView(View(ctx).apply { layoutParams = LinearLayout.LayoutParams(0, 1, 1f) })
        val closeBtn = ImageButton(ctx).apply {
            setImageDrawable(ContextCompat.getDrawable(ctx, R.drawable.ic_sm_tb_close)?.mutate())
            scaleType = ImageView.ScaleType.CENTER; imageTintList = ColorStateList.valueOf(sub)
            contentDescription = "Close AI Rewrite"; background = pill(pillFill, strokeC, 999f, strokePx)
            layoutParams = LinearLayout.LayoutParams((36 * d).toInt(), (36 * d).toInt())
            setOnClickListener { haptic(it); close(strip) }
        }
        header.addView(closeBtn)
        root.addView(header)

        val srcView = label(if (source.isEmpty()) "စာအရင်ရိုက်ပါ၊ ဒါမှမဟုတ် စာကို select လုပ်ပါ" else source, 12.5f, sub).apply {
            maxLines = 2; ellipsize = TextUtils.TruncateAt.END
            setPadding((10 * d).toInt(), (6 * d).toInt(), (10 * d).toInt(), (6 * d).toInt())
            background = pill(glass, strokeC, 14f * d, strokePx)
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
                .apply { topMargin = (6 * d).toInt() }
        }
        root.addView(srcView)

        val resultView = label("", 14f, fg).apply {
            maxLines = 3; ellipsize = TextUtils.TruncateAt.END; visibility = View.GONE
            setPadding((10 * d).toInt(), (8 * d).toInt(), (10 * d).toInt(), (8 * d).toInt())
            background = pill(accentFill, strokeC, 14f * d, strokePx)
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
                .apply { topMargin = (6 * d).toInt() }
        }
        root.addView(resultView)

        val status = label("", 12f, accent).apply {
            visibility = View.GONE
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
                .apply { topMargin = (4 * d).toInt() }
        }
        root.addView(status)

        var result: String? = null
        var replacedWith: String? = null

        val actions = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, (44 * d).toInt())
                .apply { topMargin = (6 * d).toInt() }
        }
        fun actionBtn(text: String, primary: Boolean, onClick: (View) -> Unit) = TextView(ctx).apply {
            this.text = text; gravity = Gravity.CENTER; maxLines = 1
            setTextColor(if (primary) Color.WHITE else fg)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f); setTypeface(null, Typeface.BOLD)
            setPadding((14 * d).toInt(), 0, (14 * d).toInt(), 0)
            background = pill(if (primary) accent else pillFill, if (primary) accent else strokeC, 999f, if (primary) 0 else strokePx)
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, (40 * d).toInt())
                .apply { marginEnd = (8 * d).toInt() }
            setOnClickListener { haptic(it); onClick(it) }
        }

        fun replaceInEditor(newText: String, oldText: String): Boolean {
            val conn = imeRef?.get()?.currentInputConnection ?: return false
            if (isSelected && replacedWith == null) { conn.commitText(newText, 1); return true }
            val before = conn.getTextBeforeCursor(oldText.length + 2, 0)?.toString() ?: ""
            if (!before.endsWith(oldText)) return false
            conn.beginBatchEdit(); conn.deleteSurroundingText(oldText.length, 0)
            conn.commitText(newText, 1); conn.endBatchEdit(); return true
        }

        lateinit var replaceBtn: TextView
        lateinit var copyBtn: TextView
        lateinit var undoBtn: TextView
        replaceBtn = actionBtn("✓ Replace", true) {
            val r = result ?: return@actionBtn
            if (replaceInEditor(r, source)) {
                replacedWith = r
                replaceBtn.visibility = View.GONE; copyBtn.visibility = View.GONE; undoBtn.visibility = View.VISIBLE
                status.visibility = View.VISIBLE; status.setTextColor(accent); status.text = "✓ ပြောင်းပြီးပါပြီ"
                main.postDelayed({ if (isOpen(strip) && replacedWith == r) close(strip) }, 9000L)
            } else {
                status.visibility = View.VISIBLE; status.setTextColor(0xFFFF453A.toInt())
                status.text = "မူရင်းစာ ပြောင်းသွားလို့ Replace မလုပ်ပါ — Copy သုံးပါ"
            }
        }
        copyBtn = actionBtn("Copy", false) {
            val r = result ?: return@actionBtn
            val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            cm?.setPrimaryClip(ClipData.newPlainText("SM-Board AI Rewrite", r))
            status.visibility = View.VISIBLE; status.setTextColor(accent); status.text = "✓ Copy လုပ်ပြီးပါပြီ"
        }
        undoBtn = actionBtn("↩ Undo", false) {
            val r = replacedWith ?: return@actionBtn
            if (replaceInEditor(source, r)) {
                replacedWith = null
                undoBtn.visibility = View.GONE; replaceBtn.visibility = View.VISIBLE; copyBtn.visibility = View.VISIBLE
                status.text = "↩ မူရင်း ပြန်ထားပြီးပါပြီ"
            }
        }
        val cancelBtn = actionBtn("Cancel", false) { close(strip) }
        replaceBtn.visibility = View.GONE; copyBtn.visibility = View.GONE; undoBtn.visibility = View.GONE
        actions.addView(replaceBtn); actions.addView(copyBtn); actions.addView(undoBtn); actions.addView(cancelBtn)
        root.addView(actions)

        // Tone chips
        val chipRow = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        val chips = mutableListOf<TextView>()
        fun runTone(tone: Tone, chip: TextView) {
            if (source.isEmpty()) return
            val gen = ++generation
            chips.forEach { it.background = pill(pillFill, strokeC, 999f, strokePx); it.setTextColor(fg) }
            chip.background = pill(accentFill, accent, 999f, strokePx); chip.setTextColor(accent)
            result = null; replacedWith = null
            replaceBtn.visibility = View.GONE; copyBtn.visibility = View.GONE; undoBtn.visibility = View.GONE
            resultView.visibility = View.GONE
            status.visibility = View.VISIBLE; status.setTextColor(accent)
            status.text = "✦ ${tone.label} ရေးနေပါတယ်..."
            val prompt = tone.instruction + "\n\n" + source
            val timeout = Runnable {
                if (gen == generation) {
                    generation++
                    status.setTextColor(0xFFFF453A.toInt()); status.text = "ကြာနေလို့ ရပ်လိုက်ပါတယ် — မူရင်းစာ မပြောင်းပါ"
                }
            }
            main.postDelayed(timeout, 30000L)
            exec.execute {
                val out = try {
                    SMBoardTranslateEngine.rewriteWithGemini(ctx, prompt)
                        ?: SMBoardLocalAiEngine.rewriteWithGemma(ctx, tone.instruction, source)
                } catch (_: Throwable) { null }
                main.post {
                    main.removeCallbacks(timeout)
                    if (gen != generation || !isOpen(strip)) return@post
                    val cleaned = out?.let { cleanResult(it, source) }
                    if (cleaned == null) {
                        status.setTextColor(0xFFFF453A.toInt())
                        status.text = if (engineName.startsWith("Setup"))
                            "Gemini API Key ထည့်ပါ၊ ဒါမှမဟုတ် Voice & Translate AI မှာ Smart model download လုပ်ပါ"
                        else "မအောင်မြင်ပါ — မူရင်းစာ မပြောင်းပါ၊ ထပ်စမ်းကြည့်ပါ"
                    } else {
                        result = cleaned
                        status.visibility = View.GONE
                        resultView.visibility = View.VISIBLE; resultView.text = cleaned
                        replaceBtn.visibility = View.VISIBLE; copyBtn.visibility = View.VISIBLE
                    }
                }
            }
        }
        for (tone in TONES) {
            val chip = TextView(ctx).apply {
                text = tone.label; gravity = Gravity.CENTER; maxLines = 1
                setTextColor(fg); setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f); setTypeface(null, Typeface.BOLD)
                setPadding((14 * d).toInt(), 0, (14 * d).toInt(), 0)
                background = pill(pillFill, strokeC, 999f, strokePx)
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, (40 * d).toInt())
                    .apply { marginEnd = (8 * d).toInt() }
                isEnabled = source.isNotEmpty(); alpha = if (source.isEmpty()) 0.45f else 1f
                setOnClickListener { haptic(it); runTone(tone, this) }
            }
            chips.add(chip); chipRow.addView(chip)
        }
        val chipScroll = HorizontalScrollView(ctx).apply {
            isHorizontalScrollBarEnabled = false
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, (46 * d).toInt())
                .apply { topMargin = (6 * d).toInt() }
            addView(chipRow)
        }
        // Chips above actions visually: move scroll before actions
        root.removeView(actions); root.addView(chipScroll); root.addView(actions)

        strip.addView(root)
        setHeight(strip, 216)
        root.alpha = 0f; root.animate().alpha(1f).setDuration(140L).start()
    }
}
