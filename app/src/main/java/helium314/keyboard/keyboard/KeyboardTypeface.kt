// SPDX-License-Identifier: GPL-3.0-only

package helium314.keyboard.keyboard

import android.content.Context
import android.graphics.Typeface
import android.widget.TextView
import androidx.compose.ui.text.font.FontFamily
import androidx.core.content.res.ResourcesCompat
import helium314.keyboard.latin.R
import helium314.keyboard.latin.common.isEmoji
import helium314.keyboard.latin.settings.Settings

object KeyboardTypeface {
    private val lock = Any()

    private var cachedCustomTypeface: Typeface? = null
    private var cachedCustomFontFamily: FontFamily? = null
    @Volatile
    private var customTypefaceLoaded = false

    private var cachedEmojiTypeface: Typeface? = null
    @Volatile
    private var emojiTypefaceLoaded = false

    private fun loadCustomTypeface(context: Context): Typeface? {
        return runCatching {
            Typeface.createFromFile(Settings.getCustomFontFile(context))
        }.getOrNull()
    }

    private fun loadCustomEmojiTypeface(context: Context): Typeface? {
        return runCatching {
            Typeface.createFromFile(Settings.getCustomEmojiFontFile(context))
        }.getOrNull()
    }

    @JvmStatic
    fun customTypeface(): Typeface? {
        if (customTypefaceLoaded) return cachedCustomTypeface
        val context = Settings.getCurrentContext() ?: return null
        synchronized(lock) {
            if (!customTypefaceLoaded) {
                cachedCustomTypeface = loadCustomTypeface(context)
                cachedCustomFontFamily = cachedCustomTypeface?.let(::FontFamily)
                customTypefaceLoaded = true
            }
            return cachedCustomTypeface
        }
    }

    @JvmStatic
    fun emojiTypeface(): Typeface? {
        if (emojiTypefaceLoaded) return cachedEmojiTypeface
        val context = Settings.getCurrentContext() ?: return null
        synchronized(lock) {
            if (!emojiTypefaceLoaded) {
                cachedEmojiTypeface = loadCustomEmojiTypeface(context)
                emojiTypefaceLoaded = true
            }
            return cachedEmojiTypeface
        }
    }

    @JvmStatic
    fun customFontFamily(): FontFamily? {
        if (!customTypefaceLoaded) customTypeface()
        return cachedCustomFontFamily
    }

    private var cachedInterRegular: Typeface? = null
    private var cachedInterSemiBold: Typeface? = null
    @Volatile
    private var interLoaded = false

    /** Bundled Inter (OFL, Latin subset) for iOS-family themes. */
    private fun interTypeface(bold: Boolean): Typeface? {
        if (!interLoaded) {
            val context = Settings.getCurrentContext() ?: return null
            synchronized(lock) {
                if (!interLoaded) {
                    cachedInterRegular = runCatching {
                        ResourcesCompat.getFont(context, R.font.inter_regular)
                    }.getOrNull()
                    cachedInterSemiBold = runCatching {
                        ResourcesCompat.getFont(context, R.font.inter_semibold)
                    }.getOrNull()
                    interLoaded = true
                }
            }
        }
        return if (bold) cachedInterSemiBold ?: cachedInterRegular else cachedInterRegular
    }

    private fun hasMyanmar(text: CharSequence?): Boolean {
        if (text == null) return false
        for (c in text) if (c.code in 0x1000..0x109F) return true
        return false
    }

    @JvmStatic
    fun resolve(
        text: CharSequence?,
        defaultTypeface: Typeface = Typeface.DEFAULT,
    ): Typeface {
        val emojiTypeface = emojiTypeface()
        if (emojiTypeface != null && text != null && isEmoji(text)) return emojiTypeface
        customTypeface()?.let { return it }
        // iOS-family themes: Inter for Latin labels. Myanmar text keeps the system
        // font so shaping/fallback is untouched; mixed text also stays system.
        val context = Settings.getCurrentContext()
        if (context != null && !hasMyanmar(text)) {
            SMBoardGlassHelper.syncPrefs(context) // throttled; keeps cached theme fresh
            if (SMBoardGlassHelper.isIosFamilyTheme(SMBoardGlassHelper.getCachedTheme())) {
                interTypeface(defaultTypeface.isBold)?.let { return it }
            }
        }
        return defaultTypeface
    }

    @JvmStatic
    fun applyToTextView(textView: TextView) {
        applyToTextView(textView, textView.text, Typeface.DEFAULT)
    }

    @JvmStatic
    fun applyToTextView(textView: TextView, text: CharSequence?, defaultTypeface: Typeface) {
        textView.typeface = resolve(text, defaultTypeface = defaultTypeface)
    }

    @JvmStatic
    fun clearCache() {
        synchronized(lock) {
            cachedCustomTypeface = null
            cachedCustomFontFamily = null
            customTypefaceLoaded = false
            cachedEmojiTypeface = null
            emojiTypefaceLoaded = false
        }
    }
}
