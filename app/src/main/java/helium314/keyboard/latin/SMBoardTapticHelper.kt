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
                val prim = when (category) {
                    SMBoardFeedbackHelper.CAT_SPACE,
                    SMBoardFeedbackHelper.CAT_ENTER,
                    SMBoardFeedbackHelper.CAT_FUNCTION,
                    SMBoardFeedbackHelper.CAT_LONG_PRESS,
                    SMBoardFeedbackHelper.CAT_AUTOCORRECT -> VibrationEffect.Composition.PRIMITIVE_CLICK
                    else -> VibrationEffect.Composition.PRIMITIVE_TICK
                }
                if (vibrator.areAllPrimitivesSupported(prim)) {
                    val baseScale = when (category) {
                        SMBoardFeedbackHelper.CAT_LETTERS -> 0.42f
                        SMBoardFeedbackHelper.CAT_TOOLBAR -> 0.36f
                        SMBoardFeedbackHelper.CAT_DELETE,
                        SMBoardFeedbackHelper.CAT_REPEAT_DELETE,
                        SMBoardFeedbackHelper.CAT_SWIPE_DELETE -> 0.64f
                        SMBoardFeedbackHelper.CAT_SPACE,
                        SMBoardFeedbackHelper.CAT_ENTER,
                        SMBoardFeedbackHelper.CAT_FUNCTION -> 0.72f
                        else -> 0.85f
                    }
                    val scale = (baseScale * strengthMult).coerceIn(0.15f, 1.0f)
                    val eff = VibrationEffect.startComposition().addPrimitive(prim, scale).compose()
                    vibrator.vibrate(eff)
                    return@runCatching true
                }
            }

            val (ms, baseAmp) = when (category) {
                SMBoardFeedbackHelper.CAT_LETTERS -> 9L to 72
                SMBoardFeedbackHelper.CAT_TOOLBAR -> 8L to 62
                SMBoardFeedbackHelper.CAT_DELETE,
                SMBoardFeedbackHelper.CAT_REPEAT_DELETE,
                SMBoardFeedbackHelper.CAT_SWIPE_DELETE -> 11L to 112
                SMBoardFeedbackHelper.CAT_SPACE,
                SMBoardFeedbackHelper.CAT_ENTER,
                SMBoardFeedbackHelper.CAT_FUNCTION -> 14L to 136
                else -> 17L to 168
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
