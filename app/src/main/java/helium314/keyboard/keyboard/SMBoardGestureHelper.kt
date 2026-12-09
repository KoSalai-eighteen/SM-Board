// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.keyboard

import android.content.Context
import android.os.SystemClock
import android.view.MotionEvent
import helium314.keyboard.event.HapticEvent
import helium314.keyboard.keyboard.internal.keyboard_parser.floris.KeyCode
import helium314.keyboard.latin.AudioAndHapticFeedbackManager
import helium314.keyboard.latin.common.Constants
import helium314.keyboard.latin.settings.Defaults
import helium314.keyboard.latin.settings.Settings
import helium314.keyboard.latin.utils.prefs
import kotlin.math.abs

object SMBoardGestureHelper {
    const val ACT_SELECT_ALL = "select_all"
    const val ACT_COPY_ALL = "copy_all"
    const val ACT_COPY = "copy"
    const val ACT_PASTE = "paste"
    const val ACT_CUT = "cut"
    const val ACT_UNDO = "undo"
    const val ACT_REDO = "redo"
    const val ACT_HIDE = "hide"
    const val ACT_NONE = "none"

    @Volatile private var upAction: String = Defaults.PREF_TWO_FINGER_SWIPE_UP
    @Volatile private var downAction: String = Defaults.PREF_TWO_FINGER_SWIPE_DOWN
    @Volatile private var lastSyncMs: Long = 0L

    private var tracking = false
    private var triggered = false
    private var triggeredAtMs = 0L
    private var aborted = false
    private var id0 = -1
    private var id1 = -1
    private var sx0 = 0f
    private var sy0 = 0f
    private var sx1 = 0f
    private var sy1 = 0f

    @JvmStatic
    fun resetState() {
        tracking = false
        triggered = false
        triggeredAtMs = 0L
        aborted = false
        id0 = -1
        id1 = -1
    }

    fun syncPrefs(ctx: Context) {
        val now = SystemClock.uptimeMillis()
        if (lastSyncMs != 0L && now - lastSyncMs < 400L) return
        lastSyncMs = now
        val p = ctx.prefs()
        upAction = p.getString(Settings.PREF_TWO_FINGER_SWIPE_UP, Defaults.PREF_TWO_FINGER_SWIPE_UP) ?: ACT_SELECT_ALL
        downAction = p.getString(Settings.PREF_TWO_FINGER_SWIPE_DOWN, Defaults.PREF_TWO_FINGER_SWIPE_DOWN) ?: ACT_COPY_ALL
    }

    fun setUpAction(action: String) {
        upAction = action
        lastSyncMs = SystemClock.uptimeMillis()
    }

    fun setDownAction(action: String) {
        downAction = action
        lastSyncMs = SystemClock.uptimeMillis()
    }

    fun labelFor(action: String): String = when (action) {
        ACT_SELECT_ALL -> "Select all"
        ACT_COPY_ALL -> "Copy all"
        ACT_COPY -> "Copy"
        ACT_PASTE -> "Paste"
        ACT_CUT -> "Cut"
        ACT_UNDO -> "Undo"
        ACT_REDO -> "Redo"
        ACT_HIDE -> "Hide keyboard"
        else -> "Off"
    }

    private fun keyCodeFor(action: String): Int = when (action) {
        ACT_SELECT_ALL -> KeyCode.CLIPBOARD_SELECT_ALL
        ACT_COPY_ALL -> KeyCode.CLIPBOARD_COPY_ALL
        ACT_COPY -> KeyCode.CLIPBOARD_COPY
        ACT_PASTE -> KeyCode.CLIPBOARD_PASTE
        ACT_CUT -> KeyCode.CLIPBOARD_CUT
        ACT_UNDO -> KeyCode.UNDO
        ACT_REDO -> KeyCode.REDO
        ACT_HIDE -> KeyCode.IME_HIDE_UI
        else -> KeyCode.UNSPECIFIED
    }

    @JvmStatic
    fun onTouchEvent(view: MainKeyboardView, event: MotionEvent, listener: KeyboardActionListener): Boolean {
        syncPrefs(view.context)
        if (upAction == ACT_NONE && downAction == ACT_NONE) {
            if (triggered || tracking) resetState()
            return false
        }
        if (triggered && SystemClock.uptimeMillis() - triggeredAtMs > 2500L) {
            resetState()
        }

        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                resetState()
                return false
            }
            MotionEvent.ACTION_POINTER_DOWN -> {
                if (triggered) return true
                if (event.pointerCount == 2 && !aborted) {
                    id0 = event.getPointerId(0); id1 = event.getPointerId(1)
                    sx0 = event.getX(0); sy0 = event.getY(0)
                    sx1 = event.getX(1); sy1 = event.getY(1)
                    tracking = true
                } else if (event.pointerCount >= 3) {
                    tracking = false
                    aborted = true
                }
                return false
            }
            MotionEvent.ACTION_MOVE -> {
                if (triggered) return true
                if (!tracking || event.pointerCount != 2) return false
                val i0 = event.findPointerIndex(id0)
                val i1 = event.findPointerIndex(id1)
                if (i0 < 0 || i1 < 0) { tracking = false; return false }
                val dx0 = event.getX(i0) - sx0
                val dy0 = event.getY(i0) - sy0
                val dx1 = event.getX(i1) - sx1
                val dy1 = event.getY(i1) - sy1
                val d = view.resources.displayMetrics.density
                val minDist = 36f * d
                val eachMin = minDist * 0.62f
                val avgDx = (dx0 + dx1) * 0.5f
                val avgDy = (dy0 + dy1) * 0.5f
                val isUp = dy0 < -eachMin && dy1 < -eachMin && avgDy <= -minDist
                val isDown = dy0 > eachMin && dy1 > eachMin && avgDy >= minDist
                if ((isUp || isDown) && abs(avgDy) > abs(avgDx) * 1.35f) {
                    val act = if (isUp) upAction else downAction
                    val code = keyCodeFor(act)
                    if (code == KeyCode.UNSPECIFIED) {
                        tracking = false
                        return false
                    }
                    triggered = true
                    triggeredAtMs = SystemClock.uptimeMillis()
                    tracking = false
                    view.cancelAllOngoingEvents()
                    runCatching { PointerTracker.forceResetGestureAndTrackers() }
                    AudioAndHapticFeedbackManager.getInstance()
                        .performHapticAndAudioFeedback(KeyCode.NOT_SPECIFIED, view, HapticEvent.KEY_LONG_PRESS)
                    view.post {
                        runCatching {
                            listener.onCodeInput(code, Constants.NOT_A_COORDINATE, Constants.NOT_A_COORDINATE, false)
                        }
                    }
                    SMBoardUiHelper.showQuickBadge(view, "✓ ${labelFor(act)}")
                    return true
                }
                return false
            }
            MotionEvent.ACTION_POINTER_UP -> {
                tracking = false
                return triggered
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                val was = triggered
                resetState()
                if (was) {
                    runCatching { PointerTracker.forceResetGestureAndTrackers() }
                }
                return was
            }
        }
        return false
    }
}
