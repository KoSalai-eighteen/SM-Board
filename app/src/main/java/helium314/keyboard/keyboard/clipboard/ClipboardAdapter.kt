// SPDX-License-Identifier: GPL-3.0-only

package helium314.keyboard.keyboard.clipboard

import android.annotation.SuppressLint
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.StateListDrawable
import android.text.format.DateUtils
import android.util.TypedValue
import android.view.HapticFeedbackConstants
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.core.graphics.ColorUtils
import androidx.recyclerview.widget.RecyclerView
import helium314.keyboard.latin.ClipboardHistoryEntry
import helium314.keyboard.latin.ClipboardHistoryManager
import helium314.keyboard.latin.R
import helium314.keyboard.latin.common.ColorType
import helium314.keyboard.latin.settings.Settings

class ClipboardAdapter(
       val clipboardLayoutParams: ClipboardLayoutParams,
       val keyEventListener: OnKeyEventListener
) : RecyclerView.Adapter<ClipboardAdapter.ViewHolder>() {

    var clipboardHistoryManager: ClipboardHistoryManager? = null

    var pinnedIconResId = 0
    var itemBackgroundId = 0
    var itemTypeFace: Typeface? = null
    var itemTextColor = 0
    var itemTextSize = 0f

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val view = LayoutInflater.from(parent.context)
                .inflate(R.layout.clipboard_entry_key, parent, false)
        return ViewHolder(view)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        holder.setContent(getItem(position))
    }

    private fun getItem(position: Int) = clipboardHistoryManager?.getHistoryEntry(position)

    override fun getItemCount() = clipboardHistoryManager?.getHistorySize() ?: 0

    inner class ViewHolder(
            view: View
    ) : RecyclerView.ViewHolder(view), View.OnClickListener, View.OnTouchListener, View.OnLongClickListener {

        private val pinnedChipView: View
        private val pinnedIconView: ImageView
        private val pinnedLabelView: TextView
        private val timeView: TextView
        private val contentTextView: TextView
        private val contentImageView: ImageView
        private val normalBackground: StateListDrawable
        private val pinnedBackground: StateListDrawable

        init {
            view.apply {
                setOnClickListener(this@ViewHolder)
                setOnTouchListener(this@ViewHolder)
                setOnLongClickListener(this@ViewHolder)
                isHapticFeedbackEnabled = false
            }
            val colors = Settings.getValues().mColors
            val density = view.resources.displayMetrics.density
            // iOS-like card: rounded corners, hairline border; pinned cards get
            // an accent border so they stand out at a glance. Pressed state is
            // the same card blended toward the text color.
            fun cardBackground(pinned: Boolean): StateListDrawable {
                val fill = colors.get(ColorType.KEY_BACKGROUND)
                val pressedFill = ColorUtils.blendARGB(fill, colors.get(ColorType.KEY_TEXT), 0.12f)
                val strokeColor = if (pinned) colors.get(ColorType.CLIPBOARD_PIN)
                    else ColorUtils.setAlphaComponent(colors.get(ColorType.KEY_TEXT), 38)
                val strokeWidth = ((if (pinned) 1.5f else 0.75f) * density).toInt().coerceAtLeast(1)
                fun card(color: Int) = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = 14f * density
                    setColor(color)
                    setStroke(strokeWidth, strokeColor)
                }
                return StateListDrawable().apply {
                    addState(intArrayOf(android.R.attr.state_pressed), card(pressedFill))
                    addState(intArrayOf(), card(fill))
                }
            }
            normalBackground = cardBackground(false)
            pinnedBackground = cardBackground(true)
            view.background = normalBackground

            pinnedChipView = view.findViewById(R.id.clipboard_entry_pinned_chip)
            // soft accent pill behind pin icon + label
            val accent = colors.get(ColorType.CLIPBOARD_PIN)
            pinnedChipView.background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = 50f * density
                setColor(ColorUtils.setAlphaComponent(accent, 38))
            }
            pinnedIconView = view.findViewById<ImageView>(R.id.clipboard_entry_pinned_icon).apply {
                setImageResource(pinnedIconResId)
            }
            colors.setColor(pinnedIconView, ColorType.CLIPBOARD_PIN)
            pinnedLabelView = view.findViewById<TextView>(R.id.clipboard_entry_pinned_label).apply {
                typeface = itemTypeFace
                setTextColor(accent)
            }
            timeView = view.findViewById<TextView>(R.id.clipboard_entry_time).apply {
                typeface = itemTypeFace
                setTextColor(ColorUtils.setAlphaComponent(itemTextColor, 140))
            }
            contentTextView = view.findViewById<TextView>(R.id.clipboard_entry_text_content).apply {
                typeface = itemTypeFace
                setTextColor(itemTextColor)
                setTextSize(TypedValue.COMPLEX_UNIT_PX, itemTextSize)
            }
            contentImageView = view.findViewById(R.id.clipboard_entry_image_content)
            clipboardLayoutParams.setItemProperties(view)
        }

        fun setContent(historyEntry: ClipboardHistoryEntry?) {
            if (historyEntry == null) return
            itemView.tag = historyEntry.id
            if (historyEntry.filename != null) {
                historyEntry.setImageAndDescription(contentImageView, contentTextView)
            } else {
                contentTextView.text = historyEntry.text?.take(1000) // truncate displayed text for performance reasons
            }
            pinnedChipView.visibility = if (historyEntry.isPinned) View.VISIBLE else View.GONE
            itemView.background = if (historyEntry.isPinned) pinnedBackground else normalBackground
            timeView.text = DateUtils.getRelativeTimeSpanString(
                historyEntry.timeStamp, System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS,
                DateUtils.FORMAT_ABBREV_RELATIVE)
            itemView.contentDescription = contentTextView.text
            contentImageView.visibility = if (historyEntry.filename != null) View.VISIBLE else View.GONE
            contentTextView.visibility = if (contentTextView.text.isNullOrEmpty()) View.GONE else View.VISIBLE
        }

        @SuppressLint("ClickableViewAccessibility")
        override fun onTouch(view: View, event: MotionEvent): Boolean {
            if (event.actionMasked == MotionEvent.ACTION_DOWN) {
                keyEventListener.onKeyDown(view.tag as Long)
            }
            return false
        }

        override fun onClick(view: View) {
            keyEventListener.onKeyUp(view.tag as Long)
        }

        override fun onLongClick(view: View): Boolean {
            view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
            clipboardHistoryManager?.toggleClipPinned(view.tag as Long)
            return true
        }
    }
}
