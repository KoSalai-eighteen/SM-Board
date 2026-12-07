// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.keyboard

import android.content.Context
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.view.isVisible
import helium314.keyboard.event.HapticEvent
import helium314.keyboard.keyboard.internal.keyboard_parser.floris.KeyCode
import helium314.keyboard.latin.AudioAndHapticFeedbackManager
import helium314.keyboard.latin.LatinIME
import helium314.keyboard.latin.common.ColorType
import helium314.keyboard.latin.settings.Defaults
import helium314.keyboard.latin.settings.Settings
import helium314.keyboard.latin.utils.prefs

object SMBoardBottomBarHelper {
    fun setup(ctx: Context, ime: LatinIME, bar: View, globe: ImageButton, mic: ImageButton, status: TextView) {
        val d = ctx.resources.displayMetrics.density
        val land = ctx.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
        val barH = ((if (land) 40 else 48) * d).toInt()
        bar.layoutParams?.let { if (it.height != barH) { it.height = barH; bar.layoutParams = it } }
        bar.setPadding((14 * d).toInt(), 0, (14 * d).toInt(), 0)
        (bar as? ViewGroup)?.clipChildren = false

        val btnW = ((if (land) 46 else 52) * d).toInt()
        globe.layoutParams?.let { if (it.width != btnW) { it.width = btnW; globe.layoutParams = it } }
        mic.layoutParams?.let { if (it.width != btnW) { it.width = btnW; mic.layoutParams = it } }
        val gPadV = ((if (land) 7 else 8) * d).toInt()
        val gPadH = (10 * d).toInt()
        globe.setPadding(gPadH, gPadV, gPadH, gPadV)
        val mPadV = ((if (land) 5 else 6) * d).toInt()
        val mPadH = (8 * d).toInt()
        mic.setPadding(mPadH, mPadV, mPadH, mPadV)

        (status.layoutParams as? LinearLayout.LayoutParams)?.let { lp ->
            lp.height = ((if (land) 26 else 30) * d).toInt()
            lp.marginStart = (8 * d).toInt(); lp.marginEnd = (8 * d).toInt()
            lp.gravity = Gravity.CENTER_VERTICAL
            status.layoutParams = lp
        }
        status.gravity = Gravity.CENTER
        status.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)

        val color = Settings.getValues().mColors.get(ColorType.KEY_TEXT)
        globe.imageTintList = ColorStateList.valueOf(color); globe.alpha = 0.86f
        MyanmarVoiceController.attachViews(mic, status, color)
        globe.setOnClickListener { v ->
            AudioAndHapticFeedbackManager.getInstance().performHapticAndAudioFeedback(KeyCode.NOT_SPECIFIED, v, HapticEvent.KEY_PRESS)
            ime.switchToNextSubtype()
        }
        globe.setOnLongClickListener { v ->
            AudioAndHapticFeedbackManager.getInstance().performHapticAndAudioFeedback(KeyCode.NOT_SPECIFIED, v, HapticEvent.KEY_LONG_PRESS)
            ime.mKeyboardActionListener.onCustomRequest(KeyboardActionListener.CustomAction.SHOW_INPUT_METHOD_PICKER)
            true
        }
        mic.setOnClickListener { v ->
            AudioAndHapticFeedbackManager.getInstance().performHapticAndAudioFeedback(KeyCode.NOT_SPECIFIED, v, HapticEvent.KEY_PRESS)
            MyanmarVoiceController.toggle(ime)
        }
        mic.setOnLongClickListener { v ->
            AudioAndHapticFeedbackManager.getInstance().performHapticAndAudioFeedback(KeyCode.NOT_SPECIFIED, v, HapticEvent.KEY_LONG_PRESS)
            ime.switchToExternalVoiceIme()
            true
        }
        status.setOnClickListener { if (MyanmarVoiceController.isRecording()) MyanmarVoiceController.toggle(ime) }
        updateVisibility(ctx, ime, bar, Settings.getValues().mIsFloatingKeyboard)
    }

    fun updateVisibility(ctx: Context, ime: LatinIME, bar: View, isFloating: Boolean) {
        val on = ctx.prefs().getBoolean(Settings.PREF_IPHONE_BOTTOM_BAR, Defaults.PREF_IPHONE_BOTTOM_BAR)
        bar.isVisible = on && !isFloating && !ime.isEmojiSearch
    }
}
