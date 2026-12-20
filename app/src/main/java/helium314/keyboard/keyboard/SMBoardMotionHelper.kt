// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.keyboard

import android.animation.LayoutTransition
import android.content.Context
import android.graphics.Canvas
import android.os.SystemClock
import android.view.View
import android.view.ViewGroup
import android.view.ViewTreeObserver
import android.view.animation.DecelerateInterpolator
import android.view.animation.OvershootInterpolator
import helium314.keyboard.latin.settings.Defaults
import helium314.keyboard.latin.settings.Settings
import helium314.keyboard.latin.utils.prefs
import java.util.WeakHashMap
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.sin

object SMBoardMotionHelper {
    const val NONE = "none"
    const val SHAKE = "shake"
    const val TILT = "tilt"
    const val BOUNCE = "bounce"
    const val POP = "pop"
    const val SQUISH = "squish"
    const val JELLY = "jelly"
    const val SPIN = "spin"
    const val SINK = "sink"

    @Volatile private var cachedMode: String = Defaults.PREF_KEY_PRESS_MOTION
    @Volatile private var cachedShortcutAnim: Boolean = Defaults.PREF_SHORTCUT_BAR_ANIM
    @Volatile private var cachedPanelAnim: Boolean = Defaults.PREF_PANEL_ANIM
    @Volatile private var cachedPressedFirmer: Boolean = Defaults.PREF_PRESSED_FIRMER
    @Volatile private var lastSyncMs: Long = 0L

    private val tmp = FloatArray(5) // tx, ty, sx, sy, rot
    private val decel = DecelerateInterpolator(1.6f)
    private val overshoot = OvershootInterpolator(1.25f)
    private val springOvershoot = OvershootInterpolator(1.1f)
    private val savedTransitions = WeakHashMap<ViewGroup, LayoutTransition>()
    private val attachedRoots = WeakHashMap<View, Boolean>()

    @JvmStatic
    fun syncPrefs(ctx: Context) {
        val now = SystemClock.uptimeMillis()
        if (lastSyncMs != 0L && now - lastSyncMs < 400L) return
        lastSyncMs = now
        val p = ctx.prefs()
        cachedMode = p.getString(Settings.PREF_KEY_PRESS_MOTION, Defaults.PREF_KEY_PRESS_MOTION) ?: NONE
        cachedShortcutAnim = p.getBoolean(Settings.PREF_SHORTCUT_BAR_ANIM, Defaults.PREF_SHORTCUT_BAR_ANIM)
        cachedPanelAnim = p.getBoolean(Settings.PREF_PANEL_ANIM, Defaults.PREF_PANEL_ANIM)
        cachedPressedFirmer = p.getBoolean(Settings.PREF_PRESSED_FIRMER, Defaults.PREF_PRESSED_FIRMER)
    }

    /** Firmer pressed-key look (opt-in); prefs are synced in onDrawKeyboard. */
    @JvmStatic
    fun isPressedFirmer(): Boolean = cachedPressedFirmer

    fun setPressedFirmer(enabled: Boolean) {
        cachedPressedFirmer = enabled
        lastSyncMs = SystemClock.uptimeMillis()
    }

    fun setMode(mode: String) {
        cachedMode = mode
        lastSyncMs = SystemClock.uptimeMillis()
    }

    fun setShortcutBarAnim(enabled: Boolean) {
        cachedShortcutAnim = enabled
        lastSyncMs = SystemClock.uptimeMillis()
    }

    fun setPanelAnim(enabled: Boolean) {
        cachedPanelAnim = enabled
        lastSyncMs = SystemClock.uptimeMillis()
    }

    fun isShortcutBarAnimEnabled(ctx: Context): Boolean {
        syncPrefs(ctx)
        return cachedShortcutAnim
    }

    fun durationMs(mode: String): Long = when (mode) {
        SHAKE -> 240L
        TILT -> 240L
        BOUNCE -> 280L
        POP -> 220L
        SQUISH -> 230L
        JELLY -> 320L
        SPIN -> 340L
        SINK -> 220L
        else -> 0L
    }

    /** Fills out = [tx, ty, sx, sy, rotationDeg] for progress in [0f, 1f]. */
    fun compute(mode: String, progress: Float, density: Float, isWide: Boolean, out: FloatArray) {
        var tx = 0f
        var ty = 0f
        var sx = 1f
        var sy = 1f
        var rot = 0f
        val t = progress.coerceIn(0f, 1f).toDouble()
        when (mode) {
            SHAKE -> {
                val damp = (1.0 - t).pow(1.4)
                tx = (sin(t * 4.0 * PI) * damp * 4.5 * density).toFloat()
            }
            TILT -> {
                val damp = (1.0 - t).pow(1.3)
                val maxDeg = if (isWide) 3.5 else 13.5
                rot = (-sin(t * 2.0 * PI) * damp * maxDeg).toFloat()
            }
            BOUNCE -> {
                ty = when {
                    t < 0.55 -> {
                        val u = t / 0.55
                        (-sin(u * PI) * 7.5 * density).toFloat()
                    }
                    t < 0.80 -> {
                        val u = (t - 0.55) / 0.25
                        (sin(u * PI) * 1.6 * density).toFloat()
                    }
                    else -> {
                        val u = (t - 0.80) / 0.20
                        (-sin(u * PI) * 2.2 * density).toFloat()
                    }
                }
            }
            POP -> {
                val peak = if (t < 0.34) {
                    sin((t / 0.34) * (PI * 0.5))
                } else {
                    val u = (t - 0.34) / 0.66
                    cos(u * (PI * 0.5)) * (1.0 + 0.14 * sin(u * PI))
                }
                val amp = if (isWide) 0.08 else 0.24
                val s = (1.0 + peak * amp).toFloat()
                sx = s
                sy = s
            }
            SQUISH -> {
                val wave = sin(t * PI) * (1.0 - 0.25 * t)
                val ax = if (isWide) 0.07 else 0.22
                sx = (1.0 + wave * ax).toFloat()
                sy = (1.0 - wave * 0.24).toFloat()
                ty = (wave * 1.5 * density).toFloat()
            }
            JELLY -> {
                val w = sin(t * 3.0 * PI) * exp(-t * 3.1)
                val ax = if (isWide) 0.10 else 0.30
                sx = (1.0 + w * ax).toFloat()
                sy = (1.0 - w * 0.26).toFloat()
            }
            SPIN -> {
                val ease = 1.0 - (1.0 - t).pow(3.0)
                if (isWide) {
                    sy = abs(cos(ease * PI)).toFloat().coerceAtLeast(0.18f)
                } else {
                    rot = (ease * 360.0).toFloat()
                }
            }
            SINK -> {
                val press = if (t < 0.30) {
                    sin((t / 0.30) * (PI * 0.5))
                } else {
                    cos(((t - 0.30) / 0.70) * (PI * 0.5))
                }
                val amp = if (isWide) 0.06 else 0.15
                val s = (1.0 - press * amp).toFloat()
                sx = s
                sy = s
                ty = (press * 2.8 * density).toFloat()
            }
        }
        out[0] = tx; out[1] = ty; out[2] = sx; out[3] = sy; out[4] = rot
    }

    @JvmStatic
    fun isAnimating(view: View, key: Key): Boolean {
        if (view !is MainKeyboardView || key.isSpacer) return false
        val mode = cachedMode
        if (mode == NONE) return false
        val t0 = key.mSmPressTime
        if (t0 <= 0L) return false
        val elapsed = SystemClock.uptimeMillis() - t0
        return elapsed in 0L until durationMs(mode)
    }

    @JvmStatic
    fun applyKeyTransform(view: View, key: Key, canvas: Canvas) {
        if (view !is MainKeyboardView || key.isSpacer) return
        val mode = cachedMode
        if (mode == NONE) return
        val t0 = key.mSmPressTime
        if (t0 <= 0L) return
        val dur = durationMs(mode)
        val elapsed = SystemClock.uptimeMillis() - t0
        if (elapsed < 0L || elapsed >= dur) return
        val w = key.drawWidth.toFloat()
        val h = key.height.toFloat()
        if (w <= 0f || h <= 0f) return
        val progress = elapsed.toFloat() / dur.toFloat()
        val d = view.resources.displayMetrics.density
        compute(mode, progress, d, w > h * 2.4f, tmp)
        val cx = w * 0.5f
        val cy = h * 0.5f
        canvas.translate(tmp[0], tmp[1])
        if (tmp[4] != 0f) canvas.rotate(tmp[4], cx, cy)
        if (tmp[2] != 1f || tmp[3] != 1f) canvas.scale(tmp[2], tmp[3], cx, cy)
    }

    fun animateShortcutBar(
        ctx: Context,
        wrapper: ViewGroup?,
        toolbarContainer: View,
        toolbar: ViewGroup,
        suggestionsStrip: View,
        toolbarVisible: Boolean,
        wasVisible: Boolean,
    ) {
        syncPrefs(ctx)
        val enabled = cachedShortcutAnim
                              if (wrapper != null && wrapper.layoutTransition != null) {
                          savedTransitions[wrapper] = wrapper.layoutTransition
                          wrapper.layoutTransition = null
                      }
        toolbarContainer.animate().cancel()
        suggestionsStrip.animate().cancel()
        for (i in 0 until toolbar.childCount) {
            toolbar.getChildAt(i).animate().cancel()
        }
        if (!enabled || toolbarVisible == wasVisible || (toolbarContainer.width == 0 && suggestionsStrip.width == 0)) {
            toolbarContainer.alpha = 1f
            suggestionsStrip.alpha = 1f
            suggestionsStrip.translationY = 0f
            for (i in 0 until toolbar.childCount) {
                val c = toolbar.getChildAt(i)
                c.alpha = 0.88f; c.scaleX = 1f; c.scaleY = 1f; c.translationY = 0f
            }
            return
        }
        val d = ctx.resources.displayMetrics.density
        if (toolbarVisible) {
            toolbarContainer.alpha = 0f
            toolbarContainer.animate().alpha(1f).setDuration(150L).setInterpolator(decel).start()
            val limit = toolbar.childCount.coerceAtMost(8)
            for (i in 0 until toolbar.childCount) {
                val c = toolbar.getChildAt(i)
                if (i < limit) {
                    c.alpha = 0f
                    c.scaleX = 0.84f
                    c.scaleY = 0.84f
                    c.translationY = 4f * d
                    c.animate()
                        .alpha(0.88f)
                        .scaleX(1f)
                        .scaleY(1f)
                        .translationY(0f)
                        .setStartDelay(i * 15L)
                        .setDuration(175L)
                        .setInterpolator(overshoot)
                        .start()
                } else {
                    c.alpha = 0.88f; c.scaleX = 1f; c.scaleY = 1f; c.translationY = 0f
                }
            }
                              } else if (suggestionsStrip.isShown && suggestionsStrip.width > 0) {
                          suggestionsStrip.alpha = 0.25f
                          suggestionsStrip.translationY = -2f * d
                          suggestionsStrip.animate()
                              .alpha(1f)
                              .translationY(0f)
                              .setDuration(130L)
                              .setInterpolator(decel)
                              .withEndAction {
                                  suggestionsStrip.alpha = 1f
                                  suggestionsStrip.translationY = 0f
                              }
                              .start()
                      } else {
                          suggestionsStrip.alpha = 1f
                          suggestionsStrip.translationY = 0f
                      }
    }

    private fun kbGroup(kb: Keyboard): Int = kb.hashCode()

    private fun isIosFamily(ctx: Context): Boolean {
        SMBoardGlassHelper.syncPrefs(ctx)
        return SMBoardGlassHelper.isIosFamilyTheme(SMBoardGlassHelper.getCachedTheme())
    }

    /**
     * Spring keyboard-show: slide up a short distance with a slight overshoot.
     * Called from the existing onWindowShown hook; the system still owns the
     * window show/hide itself, so hiding only resets the transform (below)
     * instead of delaying the hide. iOS-family themes + panel-anim pref only.
     */
    @JvmStatic
    fun onKeyboardWindowShown(root: View?) {
        if (root == null) return
        root.animate().cancel()
        root.alpha = 1f
        root.translationY = 0f
        syncPrefs(root.context)
        if (!cachedPanelAnim || !isIosFamily(root.context)) return
        val d = root.resources.displayMetrics.density
        val travel = if (root.height > 0) minOf(48f * d, root.height * 0.08f) else 32f * d
        if (travel <= 0f) return
        root.alpha = 0.6f
        root.translationY = travel
        root.animate()
            .alpha(1f)
            .translationY(0f)
            .setDuration(320L)
            .setInterpolator(springOvershoot)
            .withEndAction {
                root.alpha = 1f
                root.translationY = 0f
            }
            .start()
    }

    /** Hide hook: cancel any spring and restore identity so the next show is clean. */
    @JvmStatic
    fun onKeyboardWindowHidden(root: View?) {
        if (root == null) return
        root.animate().cancel()
        root.alpha = 1f
        root.translationY = 0f
        root.scaleX = 1f
        root.scaleY = 1f
    }

    @JvmStatic
    fun onKeyboardSwitched(view: View, oldKb: Keyboard?, newKb: Keyboard?) {
        if (view !is MainKeyboardView || oldKb == null || newKb == null || !view.isShown) return
        syncPrefs(view.context)
        if (!cachedPanelAnim) {
            view.animate().cancel()
            view.alpha = 1f; view.scaleX = 1f; view.scaleY = 1f
            return
        }
        if (kbGroup(oldKb) == kbGroup(newKb)) return
        view.animate().cancel()
        view.alpha = 0.25f
        view.scaleX = 0.985f
        view.scaleY = 0.985f
        view.animate()
            .alpha(1f)
            .scaleX(1f)
            .scaleY(1f)
            .setDuration(if (isIosFamily(view.context)) 190L else 140L)
            .setInterpolator(if (isIosFamily(view.context)) springOvershoot else decel)
            .start()
    }

    fun attachPanelAnimator(ctx: Context, frame: View) {
        val root = (frame.parent as? ViewGroup) ?: (frame as? ViewGroup) ?: return
        if (attachedRoots[root] == true) return
        attachedRoots[root] = true
        val prevShown = WeakHashMap<View, Boolean>()
        val candidates = ArrayList<View>(6)

        fun collect(vg: ViewGroup, depth: Int) {
            if (depth > 3) return
            for (i in 0 until vg.childCount) {
                val ch = vg.getChildAt(i)
                val n = ch.javaClass.simpleName
                if (n.contains("EmojiPalettes") || n.contains("ClipboardHistory") || ch is MainKeyboardView) {
                    candidates.add(ch)
                } else if (ch is ViewGroup) {
                    collect(ch, depth + 1)
                }
            }
        }

        val listener = ViewTreeObserver.OnPreDrawListener {
            candidates.clear()
            collect(root, 0)
            var anyHiddenNow = false
            var newlyShown: View? = null
            for (v in candidates) {
                val now = v.isShown
                val prev = prevShown[v]
                if (prev != null) {
                    if (prev && !now) anyHiddenNow = true
                    if (!prev && now) newlyShown = v
                }
                prevShown[v] = now
            }
            val target = newlyShown
            if (target != null && anyHiddenNow) {
                syncPrefs(ctx)
                if (cachedPanelAnim) {
                    val d = ctx.resources.displayMetrics.density
                    target.animate().cancel()
                    target.alpha = 0f
                    target.translationY = 10f * d
                    target.animate()
                        .alpha(1f)
                        .translationY(0f)
                        .setDuration(170L)
                        .setInterpolator(decel)
                        .start()
                }
            }
            true
        }
        root.viewTreeObserver.addOnPreDrawListener(listener)
    }
}
