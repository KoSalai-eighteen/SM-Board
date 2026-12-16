// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.keyboard

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.os.SystemClock
import android.view.View
import helium314.keyboard.latin.settings.Defaults
import helium314.keyboard.latin.settings.Settings
import helium314.keyboard.latin.utils.prefs
import kotlin.math.PI
import kotlin.math.roundToInt
import kotlin.math.sin

object SMBoardSnowHelper {
    private class Flake(
        var x: Float,
        var y: Float,
        val radiusDp: Float,
        val speed: Float,
        val driftAmp: Float,
        val driftFreq: Float,
        val phase: Float,
        val alpha: Int,
        val foreground: Boolean,
    )

    @Volatile private var cachedEnabled: Boolean = Defaults.PREF_XMAS_SNOWFALL
    @Volatile private var lastSyncMs: Long = 0L
    private var lastFrameMs: Long = 0L

    // Subtle snowfall: fewer, smaller, slower, fainter flakes so keys stay readable.
    private val flakes: Array<Flake> = Array(20) { i ->
        val f = (i + 1).toFloat()
        val x0 = ((i * 37 + 13) % 100) / 100f
        val y0 = ((i * 53 + 7) % 100) / 100f
        val fg = i >= 16
        Flake(
            x = x0,
            y = y0,
            radiusDp = if (fg) (1.0f + (i % 3) * 0.35f) else (1.15f + (i % 4) * 0.4f),
            speed = if (fg) (0.05f + (i % 3) * 0.014f) else (0.032f + (i % 5) * 0.011f),
            driftAmp = 0.008f + (i % 4) * 0.004f,
            driftFreq = 0.8f + (i % 3) * 0.35f,
            phase = (f * 1.17f) % (2f * PI.toFloat()),
            alpha = if (fg) (38 + (i % 3) * 13) else (66 + (i % 4) * 17),
            foreground = fg,
        )
    }

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val haloPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }

    @JvmStatic
    fun invalidateCache() {
        lastSyncMs = 0L
    }

    private fun sync(ctx: Context) {
        val now = SystemClock.uptimeMillis()
        if (lastSyncMs != 0L && now - lastSyncMs < 450L) return
        lastSyncMs = now
        cachedEnabled = ctx.prefs().getBoolean(Settings.PREF_XMAS_SNOWFALL, Defaults.PREF_XMAS_SNOWFALL)
    }

    private fun isActive(view: View): Boolean {
        if (view !is MainKeyboardView) return false
        sync(view.context)
        if (!cachedEnabled) return false
        return SMBoardGlassHelper.isChristmasTheme(SMBoardGlassHelper.getCachedTheme())
    }

    @JvmStatic
    fun drawBackgroundSnow(view: View, canvas: Canvas): Boolean {
        if (!isActive(view)) {
            lastFrameMs = 0L
            return false
        }
        val w = view.width.toFloat()
        val h = view.height.toFloat()
        if (w <= 10f || h <= 10f) return false

        val now = SystemClock.uptimeMillis()
        val dt = if (lastFrameMs == 0L) 0.016f else ((now - lastFrameMs).coerceIn(1L, 50L) / 1000f)
        lastFrameMs = now

        val d = view.resources.displayMetrics.density
        val cached = SMBoardGlassHelper.getCachedTheme()
        val isLightSnow = cached == KeyboardTheme.THEME_XMAS_SNOW_LIGHT
            || cached == KeyboardTheme.THEME_XMAS_GLASS_LIGHT
        val tSec = (now % 100000L) / 1000f

        for (fl in flakes) {
            fl.y += fl.speed * dt
            if (fl.y > 1.04f) {
                fl.y = -0.04f
                fl.x = (fl.x + 0.27f) % 1f
            }
            if (fl.foreground) continue
            val px = ((fl.x + sin((tSec * fl.driftFreq + fl.phase).toDouble()).toFloat() * fl.driftAmp + 1f) % 1f) * w
            val py = fl.y * h
            val r = fl.radiusDp * d
            if (isLightSnow) {
                haloPaint.color = Color.argb((fl.alpha * 0.38f).roundToInt(), 120, 175, 150)
                canvas.drawCircle(px, py, r * 1.45f, haloPaint)
                paint.color = Color.argb((fl.alpha + 55).coerceAtMost(210), 255, 255, 255)
                canvas.drawCircle(px, py, r, paint)
            } else {
                haloPaint.color = Color.argb((fl.alpha * 0.30f).roundToInt(), 255, 232, 236)
                canvas.drawCircle(px, py, r * 1.55f, haloPaint)
                paint.color = Color.argb(fl.alpha, 255, 255, 255)
                canvas.drawCircle(px, py, r, paint)
            }
        }
        return true
    }

    @JvmStatic
    fun drawForegroundSnow(view: View, canvas: Canvas) {
        if (!isActive(view)) return
        val w = view.width.toFloat()
        val h = view.height.toFloat()
        if (w <= 10f || h <= 10f) return
        val d = view.resources.displayMetrics.density
        val cached = SMBoardGlassHelper.getCachedTheme()
        val isLightSnow = cached == KeyboardTheme.THEME_XMAS_SNOW_LIGHT
            || cached == KeyboardTheme.THEME_XMAS_GLASS_LIGHT
        val tSec = (SystemClock.uptimeMillis() % 100000L) / 1000f

        for (fl in flakes) {
            if (!fl.foreground) continue
            val px = ((fl.x + sin((tSec * fl.driftFreq + fl.phase).toDouble()).toFloat() * fl.driftAmp + 1f) % 1f) * w
            val py = fl.y * h
            val r = fl.radiusDp * d
            if (isLightSnow) {
                paint.color = Color.argb((fl.alpha * 0.85f).roundToInt(), 150, 195, 170)
            } else {
                paint.color = Color.argb(fl.alpha, 255, 255, 255)
            }
            canvas.drawCircle(px, py, r, paint)
        }
    }
}
