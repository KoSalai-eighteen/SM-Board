// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.latin

import android.content.Context
import android.os.Build
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import android.view.View
import helium314.keyboard.event.HapticEvent
import helium314.keyboard.latin.settings.Defaults
import helium314.keyboard.latin.settings.Settings
import helium314.keyboard.latin.utils.prefs
import kotlin.math.roundToInt

object SMBoardTapticHelper {
    @Volatile private var cachedEnabled: Boolean = Defaults.PREF_IOS_TAPTIC
    @Volatile private var cachedStrength: String = Defaults.PREF_VIBRATION_STRENGTH
    @Volatile private var cachedHapticLevel: Int = Defaults.PREF_HAPTIC_LEVEL
    @Volatile private var lastSyncMs: Long = 0L

    @JvmStatic
    fun invalidateCache() {
        lastSyncMs = 0L
    }

    private fun sync(ctx: Context) {
        val now = SystemClock.uptimeMillis()
        if (lastSyncMs != 0L && now - lastSyncMs < 400L) return
        lastSyncMs = now
        val p = ctx.prefs()
        cachedEnabled = p.getBoolean(Settings.PREF_IOS_TAPTIC, Defaults.PREF_IOS_TAPTIC)
        cachedStrength = p.getString(Settings.PREF_VIBRATION_STRENGTH, Defaults.PREF_VIBRATION_STRENGTH)
            ?: Defaults.PREF_VIBRATION_STRENGTH
        cachedHapticLevel = p.getInt(Settings.PREF_HAPTIC_LEVEL, Defaults.PREF_HAPTIC_LEVEL)
    }

    @JvmStatic
    fun performIfEnabled(
        ctx: Context,
        vibrator: Vibrator?,
        view: View?,
        category: Int,
        hapticEvent: HapticEvent,
    ): Boolean {
        sync(ctx)
        // Unset level + legacy strength (incl. "system" -> level 2, mult 1.0)
        // reproduces the previous multipliers exactly.
        val level = SMBoardFeedbackHelper.effectiveHapticLevel(cachedHapticLevel, cachedStrength)
        return performWithMult(vibrator, category, SMBoardFeedbackHelper.hapticLevelMult(level))
    }

    /**
     * Settings slider audition at an explicit 0..4 [level], so the preview
     * matches real typing. Returns false when taptic is off/unsupported and
     * the caller should fall back to a one-shot preview.
     */
    fun previewLevel(ctx: Context, vibrator: Vibrator?, level: Int): Boolean {
        sync(ctx)
        return performWithMult(
            vibrator,
            SMBoardFeedbackHelper.CAT_LETTERS,
            SMBoardFeedbackHelper.hapticLevelMult(level),
        )
    }

    private fun performWithMult(vibrator: Vibrator?, category: Int, strengthMult: Float): Boolean {
        if (!cachedEnabled || vibrator == null || !vibrator.hasVibrator()) return false
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return false

        return runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                // Feel v2: CLICK everywhere (TICK felt soft even at max);
                // toolbar keeps the lighter TICK.
                val prim = when (category) {
                    SMBoardFeedbackHelper.CAT_TOOLBAR -> VibrationEffect.Composition.PRIMITIVE_TICK
                    else -> VibrationEffect.Composition.PRIMITIVE_CLICK
                }
                if (vibrator.areAllPrimitivesSupported(prim)) {
                    val baseScale = when (category) {
                        SMBoardFeedbackHelper.CAT_LETTERS -> 0.80f
                        SMBoardFeedbackHelper.CAT_TOOLBAR -> 0.65f
                        SMBoardFeedbackHelper.CAT_DELETE,
                        SMBoardFeedbackHelper.CAT_REPEAT_DELETE,
                        SMBoardFeedbackHelper.CAT_SWIPE_DELETE -> 0.95f
                        SMBoardFeedbackHelper.CAT_SPACE,
                        SMBoardFeedbackHelper.CAT_ENTER,
                        SMBoardFeedbackHelper.CAT_FUNCTION -> 1.0f
                        else -> 1.0f
                    }
                    val scale = (baseScale * strengthMult).coerceIn(0.15f, 1.0f)
                    val eff = VibrationEffect.startComposition().addPrimitive(prim, scale).compose()
                    vibrator.vibrate(eff)
                    return@runCatching true
                }
            }

            val (ms, baseAmp) = when (category) {
                SMBoardFeedbackHelper.CAT_LETTERS -> 10L to 200
                SMBoardFeedbackHelper.CAT_TOOLBAR -> 9L to 150
                SMBoardFeedbackHelper.CAT_DELETE,
                SMBoardFeedbackHelper.CAT_REPEAT_DELETE,
                SMBoardFeedbackHelper.CAT_SWIPE_DELETE -> 12L to 240
                SMBoardFeedbackHelper.CAT_SPACE,
                SMBoardFeedbackHelper.CAT_ENTER,
                SMBoardFeedbackHelper.CAT_FUNCTION -> 13L to 255
                else -> 14L to 255
            }
            val amp = (baseAmp * strengthMult).roundToInt().coerceIn(24, 255)
            val eff = if (vibrator.hasAmplitudeControl()) {
                VibrationEffect.createOneShot(ms, amp)
            } else {
                VibrationEffect.createOneShot(ms, VibrationEffect.DEFAULT_AMPLITUDE)
            }
            vibrator.vibrate(eff)
            true
        }.getOrDefault(false)
    }
}
