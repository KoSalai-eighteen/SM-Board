// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.keyboard

import android.content.Context
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.view.View
import android.widget.ImageButton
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
        val land = ctx.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
        val px = ((if (land) 36 else 44) * ctx.resources.displayMetrics.density).toInt()
        bar.layoutParams?.let { if (it.height != px) { it.height = px; bar.layoutParams = it } }
        val color = Settings.getValues().mColors.get(ColorType.KEY_TEXT)
        globe.imageTintList = ColorStateList.valueOf(color); globe.alpha = 0.85f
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
