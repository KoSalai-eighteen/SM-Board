package helium314.keyboard.latin.suggestions

import android.content.Context
import android.graphics.drawable.GradientDrawable
import android.text.InputType
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.widget.ImageButton
import android.widget.Toast
import androidx.core.content.edit
import androidx.core.graphics.ColorUtils
import helium314.keyboard.keyboard.Keyboard
import helium314.keyboard.keyboard.MainKeyboardView
import helium314.keyboard.latin.InputStyle
import helium314.keyboard.latin.RichInputMethodSubtype
import helium314.keyboard.latin.WordComposer
import helium314.keyboard.latin.common.ColorType
import helium314.keyboard.latin.common.Colors
import helium314.keyboard.latin.common.Constants
import helium314.keyboard.latin.dictionary.Dictionary
import helium314.keyboard.latin.settings.Defaults
import helium314.keyboard.latin.settings.Settings
import helium314.keyboard.latin.utils.ToolbarKey
import helium314.keyboard.latin.utils.prefs
import java.lang.ref.WeakReference
import java.util.Locale

object SMBoardMyanglishHelper {

    data class UndoResult(val deleteChars: Int, val restoreText: String)

    private data class UndoState(
        val rawAscii: String,
        val committedBurmese: String,
        val trailingSep: String,
        val timestampMs: Long
    )

    @Volatile private var isSuppressedField: Boolean = false
    @Volatile private var lastToggleEnabled: Boolean = false
    @Volatile private var dedicatedPaused: Boolean = false
    @Volatile private var currentSubtypeRef: RichInputMethodSubtype? = null
    @Volatile private var lastUndo: UndoState? = null
    @Volatile private var suppressedAsciiOnce: String? = null

    // Backspace-undo window after an auto-conversion.
    private const val UNDO_WINDOW_MS = 30000L
    private var toolbarBtnRef: WeakReference<ImageButton>? = null
    private var lastColors: Colors? = null

    @JvmStatic
    fun isDedicatedMyanglishSubtype(subtype: RichInputMethodSubtype?): Boolean {
        if (subtype == null) return false
        val loc = subtype.locale
        if (loc.language == "my" && (loc.script.equals("Latn", ignoreCase = true) || loc.country.equals("ZZ", ignoreCase = true))) {
            return true
        }
        val extra = subtype.rawSubtype.extraValue ?: ""
        return extra.contains("MAIN:myanglish")
    }

    @JvmStatic
    fun isDedicatedMyanglishKeyboard(keyboard: Keyboard?): Boolean {
        if (keyboard == null) return false
        val loc = keyboard.mId.locale
        if (loc.language == "my" && (loc.script.equals("Latn", ignoreCase = true) || loc.country.equals("ZZ", ignoreCase = true))) {
            return true
        }
        return isDedicatedMyanglishSubtype(currentSubtypeRef)
    }

    private fun isStandardBurmeseKeyboard(subtype: RichInputMethodSubtype?): Boolean {
        if (subtype == null) return false
        return subtype.locale.language == "my" && !isDedicatedMyanglishSubtype(subtype)
    }

    @JvmStatic
    fun isToggleEnabled(context: Context): Boolean {
        val enabled = context.prefs().getBoolean(Settings.PREF_MYANGLISH_ENABLED, Defaults.PREF_MYANGLISH_ENABLED)
        lastToggleEnabled = enabled
        return enabled
    }

    @JvmStatic
    fun isActiveNoContext(keyboard: Keyboard?): Boolean {
        if (isSuppressedField || keyboard == null) return false
        if (isDedicatedMyanglishKeyboard(keyboard)) return !dedicatedPaused
        if (keyboard.mId.locale.language == "my") return false
        return lastToggleEnabled
    }

    @JvmStatic
    fun isSpaceConvertEnabled(context: Context): Boolean =
        context.prefs().getBoolean(Settings.PREF_MYANGLISH_SPACE_CONVERT, Defaults.PREF_MYANGLISH_SPACE_CONVERT)

    @JvmStatic
    fun isActiveForSubtype(context: Context, subtype: RichInputMethodSubtype?): Boolean {
        if (isSuppressedField || subtype == null) return false
        if (isDedicatedMyanglishSubtype(subtype)) return !dedicatedPaused
        if (isStandardBurmeseKeyboard(subtype)) return false
        return isToggleEnabled(context)
    }

    @JvmStatic
    fun isActive(context: Context, keyboard: Keyboard?): Boolean {
        if (isSuppressedField || keyboard == null) return false
        if (isDedicatedMyanglishKeyboard(keyboard)) return !dedicatedPaused
        val loc = keyboard.mId.locale
        if (loc.language == "my") return false
        return isToggleEnabled(context)
    }

    @JvmStatic
    fun onStartInput(context: Context, editorInfo: EditorInfo?, subtype: RichInputMethodSubtype?) {
        currentSubtypeRef = subtype
        isSuppressedField = shouldSuppressForEditor(editorInfo)
        isToggleEnabled(context)
        lastUndo = null
        suppressedAsciiOnce = null
        if (isActiveForSubtype(context, subtype)) {
            SMBoardMyanglishEngine.ensureLoaded(context)
        }
        refreshToolbarButton()
    }

    @JvmStatic
    fun onSubtypeChanged(context: Context, subtype: RichInputMethodSubtype?) {
        currentSubtypeRef = subtype
        lastUndo = null
        suppressedAsciiOnce = null
        if (isDedicatedMyanglishSubtype(subtype)) {
            dedicatedPaused = false
            SMBoardMyanglishEngine.ensureLoaded(context)
        }
        refreshToolbarButton()
    }

    private fun shouldSuppressForEditor(editorInfo: EditorInfo?): Boolean {
        if (editorInfo == null) return false
        return shouldSuppressInputType(editorInfo.inputType)
    }

    @JvmStatic
    fun shouldSuppressInputType(inputType: Int): Boolean {
        val cls = inputType and InputType.TYPE_MASK_CLASS
        if (cls == InputType.TYPE_CLASS_NUMBER || cls == InputType.TYPE_CLASS_PHONE || cls == InputType.TYPE_CLASS_DATETIME) {
            return true
        }
        if (cls == InputType.TYPE_CLASS_TEXT) {
            val variation = inputType and InputType.TYPE_MASK_VARIATION
            if (variation == InputType.TYPE_TEXT_VARIATION_PASSWORD ||
                variation == InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD ||
                variation == InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD ||
                variation == InputType.TYPE_TEXT_VARIATION_URI ||
                variation == InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS ||
                variation == InputType.TYPE_TEXT_VARIATION_WEB_EMAIL_ADDRESS
            ) {
                return true
            }
        }
        return false
    }

    @JvmStatic
    fun isActiveLive(): Boolean {
        if (isSuppressedField) return false
        val sub = currentSubtypeRef
        if (isDedicatedMyanglishSubtype(sub)) return !dedicatedPaused
        if (isStandardBurmeseKeyboard(sub)) return false
        return lastToggleEnabled
    }

    @JvmStatic
    fun shouldForceSuggestions(context: Context, inputType: Int, locale: Locale?, extraValue: String?): Boolean {
        if (shouldSuppressInputType(inputType)) return false
        val isDedicated = (locale != null && locale.language == "my" &&
            (locale.script.equals("Latn", ignoreCase = true) || locale.country.equals("ZZ", ignoreCase = true))) ||
            (extraValue != null && extraValue.contains("MAIN:myanglish"))
        if (isDedicated) return !dedicatedPaused
        if (locale != null && locale.language == "my") return false
        return isToggleEnabled(context)
    }

    @JvmStatic
    fun shouldForceSuggestionsLive(inputType: Int, locale: Locale?): Boolean {
        if (shouldSuppressInputType(inputType)) return false
        if (locale != null && locale.language == "my") {
            val isDedicated = locale.script.equals("Latn", ignoreCase = true) ||
                locale.country.equals("ZZ", ignoreCase = true) ||
                isDedicatedMyanglishSubtype(currentSubtypeRef)
            return if (isDedicated) !dedicatedPaused else false
        }
        return lastToggleEnabled
    }

    @JvmStatic
    fun getSpacebarLabel(context: Context, subtype: RichInputMethodSubtype?): String? {
        if (subtype == null) return null
        if (isDedicatedMyanglishSubtype(subtype)) {
            return when {
                isSuppressedField -> "Myanglish (EN)"
                dedicatedPaused -> "Myanglish · EN"
                else -> "Myanglish (abc→မြန်မာ)"
            }
        }
        if (isStandardBurmeseKeyboard(subtype)) return null
        if (!isSuppressedField && isToggleEnabled(context)) {
            return "EN · Myanglish"
        }
        return null
    }

    fun bindToolbarButton(button: ImageButton, colors: Colors) {
        toolbarBtnRef = WeakReference(button)
        lastColors = colors
        applyButtonStyle(button, colors)
    }

    fun toggleFromToolbar(stripView: ViewGroup, button: ImageButton, colors: Colors) {
        val ctx = stripView.context
        toolbarBtnRef = WeakReference(button)
        lastColors = colors

        val sub = currentSubtypeRef
        if (isStandardBurmeseKeyboard(sub)) {
            Toast.makeText(ctx, "English သို့မဟုတ် Myanglish layout မှာ ဖွင့်သုံးပါ", Toast.LENGTH_SHORT).show()
            applyButtonStyle(button, colors)
            return
        }
        if (isSuppressedField) {
            Toast.makeText(ctx, "Password / Link ကွက်မှာ Myanglish ပိတ်ထားပါသည်", Toast.LENGTH_SHORT).show()
            applyButtonStyle(button, colors)
            return
        }

        if (isDedicatedMyanglishSubtype(sub)) {
            dedicatedPaused = !dedicatedPaused
            if (!dedicatedPaused) SMBoardMyanglishEngine.ensureLoaded(ctx)
            val msg = if (dedicatedPaused) "Myanglish ခဏပိတ်ထားသည် (EN)" else "Myanglish ပြန်ဖွင့်ပြီး"
            Toast.makeText(ctx, msg, Toast.LENGTH_SHORT).show()
        } else {
            val next = !isToggleEnabled(ctx)
            ctx.prefs().edit { putBoolean(Settings.PREF_MYANGLISH_ENABLED, next) }
            if (next) SMBoardMyanglishEngine.ensureLoaded(ctx)
            val msg = if (next) "Myanglish ဖွင့်ပြီး (abc→မြန်မာ)" else "Myanglish ပိတ်ပြီး (English)"
            Toast.makeText(ctx, msg, Toast.LENGTH_SHORT).show()
        }

        applyButtonStyle(button, colors)
        invalidateKeyboardViews(stripView.rootView)
    }

    private fun refreshToolbarButton() {
        val btn = toolbarBtnRef?.get() ?: return
        val colors = lastColors ?: return
        btn.post { applyButtonStyle(btn, colors) }
    }

    private fun applyButtonStyle(button: ImageButton, colors: Colors) {
        if (button.tag != ToolbarKey.MYANGLISH) return
        val ctx = button.context
        val active = isActiveForSubtype(ctx, currentSubtypeRef)
        val bg = colors.get(ColorType.MAIN_BACKGROUND)
        val isDark = ColorUtils.calculateLuminance(bg or -0x1000000) < 0.45
        val iosBlue = if (isDark) 0xFF0A84FF.toInt() else 0xFF007AFF.toInt()
        val idleTint = if (isDark) 0xFFE5E5EA.toInt() else 0xFF3A3A3C.toInt()
        if (active) {
            button.drawable?.mutate()?.setTint(iosBlue)
            val pill = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = 10f * ctx.resources.displayMetrics.density
                setColor(ColorUtils.setAlphaComponent(iosBlue, if (isDark) 52 else 34))
            }
            button.background = pill
        } else {
            button.drawable?.mutate()?.setTint(idleTint)
            button.background = null
        }
    }

    private fun invalidateKeyboardViews(root: View?) {
        if (root == null) return
        if (root is MainKeyboardView) {
            root.invalidateAllKeys()
            root.invalidate()
            return
        }
        if (root is ViewGroup) {
            for (i in 0 until root.childCount) {
                invalidateKeyboardViews(root.getChildAt(i))
            }
        }
    }

    @JvmStatic
    fun buildMyanglishSuggestions(
        context: Context,
        wordComposer: WordComposer,
        keyboard: Keyboard,
        textBeforeCursor: CharSequence?
    ): List<SuggestedWordInfo> {
        if (!isActive(context, keyboard)) return emptyList()
        val isComposing = wordComposer.isComposingWord
        val typedWord = wordComposer.typedWord
        val asciiToken = when {
            isComposing && isPureAsciiLetters(typedWord) -> typedWord
            !textBeforeCursor.isNullOrEmpty() -> extractTrailingAsciiWord(textBeforeCursor)
            else -> null
        } ?: return emptyList()

        // Clear undo once user starts typing new letters
        if (asciiToken != suppressedAsciiOnce) {
            suppressedAsciiOnce = null
        }

        val prevBurmese = extractPrevBurmeseWord(textBeforeCursor, asciiToken.length)
        val suggested = SMBoardMyanglishEngine.suggest(context, asciiToken, prevBurmese, maxResults = 6)
        if (suggested.isEmpty()) return emptyList()
        // The exact auto-convert candidate (what space would commit) goes first,
        // so the highlighted strip item always matches space-convert behavior.
        val autoCandidate = SMBoardMyanglishEngine.autoConvertCandidate(
            context, asciiToken, prevBurmese,
            SMBoardMyanglishEngine.isSentenceStartBefore(textBeforeCursor, asciiToken)
        )
        val results = if (autoCandidate != null && autoCandidate in suggested && suggested.first() != autoCandidate) {
            listOf(autoCandidate) + suggested.filter { it != autoCandidate }
        } else {
            suggested
        }

        val out = ArrayList<SuggestedWordInfo>(results.size)
        val replaceTarget = if (isComposing && typedWord == asciiToken) null else asciiToken
        for (i in results.indices) {
            val info = SuggestedWordInfo(
                results[i],
                "",
                SuggestedWordInfo.MAX_SCORE - 5 - i,
                SuggestedWordInfo.KIND_COMPLETION,
                Dictionary.DICTIONARY_HARDCODED,
                SuggestedWordInfo.NOT_AN_INDEX,
                SuggestedWordInfo.NOT_A_CONFIDENCE
            )
            info.wordToReplace = replaceTarget
            out.add(info)
        }
        return out
    }

    /**
     * Builds Burmese Next-Word Predictions in BOTH Dedicated Myanglish & English Toggle Mode.
     */
    @JvmStatic
    fun buildNextWordSuggestions(context: Context, textBeforeCursor: CharSequence?): List<SuggestedWordInfo> {
        val nextWords = SMBoardMyanglishEngine.suggestBurmeseNextWords(context, textBeforeCursor, maxResults = 5)
        if (nextWords.isEmpty()) return emptyList()
        val out = ArrayList<SuggestedWordInfo>(nextWords.size)
        for (i in nextWords.indices) {
            out.add(
                SuggestedWordInfo(
                    nextWords[i],
                    "",
                    SuggestedWordInfo.MAX_SCORE - 15 - i,
                    SuggestedWordInfo.KIND_PREDICTION,
                    Dictionary.DICTIONARY_HARDCODED,
                    SuggestedWordInfo.NOT_AN_INDEX,
                    SuggestedWordInfo.NOT_A_CONFIDENCE
                )
            )
        }
        return out
    }

    /**
     * Converts Swipe/Glide Latin candidates into Myanglish Burmese suggestions.
     */
    @JvmStatic
    fun augmentBatchSuggestions(
        context: Context,
        base: SuggestedWords,
        keyboard: Keyboard,
        textBeforeCursor: CharSequence?,
        inputStyle: InputStyle,
        sequenceNumber: Int
    ): SuggestedWords {
        if (!isActive(context, keyboard) || base.isEmpty()) return base
        val prevBurmese = extractPrevBurmeseWord(textBeforeCursor, 0)
        val mmMatches = LinkedHashSet<String>(6)
        val baseList = base.suggestedWordInfoList
        val scanCount = minOf(3, baseList.size)
        for (i in 0 until scanCount) {
            val latin = baseList[i].word
            if (!isPureAsciiLetters(latin)) continue
            val cands = SMBoardMyanglishEngine.suggest(context, latin, prevBurmese, maxResults = 3)
            for (c in cands) {
                mmMatches.add(c)
                if (mmMatches.size >= 5) break
            }
            if (mmMatches.size >= 5) break
        }
        if (mmMatches.isEmpty()) return base

        val merged = ArrayList<SuggestedWordInfo>(mmMatches.size + 3)
        var idx = 0
        for (w in mmMatches) {
            merged.add(
                SuggestedWordInfo(
                    w,
                    "",
                    SuggestedWordInfo.MAX_SCORE - 5 - idx,
                    SuggestedWordInfo.KIND_COMPLETION,
                    Dictionary.DICTIONARY_HARDCODED,
                    SuggestedWordInfo.NOT_AN_INDEX,
                    SuggestedWordInfo.NOT_A_CONFIDENCE
                )
            )
            idx++
        }
        // Keep top 2 original Latin swiped candidates so user can still choose English
        for (i in 0 until minOf(2, baseList.size)) {
            merged.add(baseList[i])
        }
        return SuggestedWords(
            merged,
            base.rawSuggestions,
            merged[0],
            true,
            false,
            false,
            inputStyle,
            sequenceNumber
        )
    }

    @JvmStatic
    fun isAutoConvertSeparator(codePoint: Int): Boolean {
        return codePoint == Constants.CODE_SPACE ||
            codePoint == ','.code ||
            codePoint == '.'.code ||
            codePoint == '?'.code ||
            codePoint == '!'.code ||
            codePoint == ':'.code ||
            codePoint == ';'.code ||
            codePoint == 0x104A || // ၊
            codePoint == 0x104B    // ။
    }

    /**
     * Space/punctuation auto-convert is exact-only: the typed word must have a
     * custom/learned/context/curated exact match (see
     * [SMBoardMyanglishEngine.autoConvertCandidate]) and the top strip
     * suggestion must be that exact candidate. Prefix/phonetic guesses and
     * common English words (to/me/go/so/we/be/...) never auto-convert; they
     * remain available as tappable strip suggestions.
     */
    @JvmStatic
    fun shouldCommitOnSeparator(
        context: Context,
        codePoint: Int,
        typedWord: String?,
        textBeforeCursor: CharSequence?,
        suggestedWords: SuggestedWords?
    ): Boolean {
        if (!isSpaceConvertEnabled(context)) return false
        if (!isAutoConvertSeparator(codePoint)) return false
        if (!isActiveForSubtype(context, currentSubtypeRef)) return false
        val currentAscii = when {
            !typedWord.isNullOrEmpty() && isPureAsciiLetters(typedWord) -> typedWord
            else -> extractTrailingAsciiWord(textBeforeCursor)
        } ?: return false
        // If user just pressed Backspace Undo to recover this exact English word, let Space keep English!
        if (currentAscii == suppressedAsciiOnce) {
            suppressedAsciiOnce = null
            return false
        }
        val top = getTopMyanglishSuggestion(suggestedWords) ?: return false
        // The strip must be showing suggestions for this exact typed word,
        // not stale suggestions for a previous word.
        val replaceTarget = top.wordToReplace
        if (!replaceTarget.isNullOrEmpty() && !replaceTarget.equals(currentAscii, ignoreCase = true)) {
            return false
        }
        val prevBurmese = extractPrevBurmeseWord(textBeforeCursor, currentAscii.length)
        val candidate = SMBoardMyanglishEngine.autoConvertCandidate(
            context, currentAscii, prevBurmese,
            SMBoardMyanglishEngine.isSentenceStartBefore(textBeforeCursor, currentAscii)
        ) ?: return false
        return top.word == candidate
    }

    /**
     * Whether pressing space right now would auto-convert [typedWord] to
     * [topWord]. Used to highlight the top strip candidate (auto-correction
     * styling) only when space will really commit it.
     */
    @JvmStatic
    fun willAutoConvertOnSpace(
        context: Context,
        typedWord: String?,
        textBeforeCursor: CharSequence?,
        topWord: String?
    ): Boolean {
        if (typedWord.isNullOrEmpty() || topWord.isNullOrEmpty()) return false
        if (!isPureAsciiLetters(typedWord)) return false
        if (!isSpaceConvertEnabled(context)) return false
        if (typedWord == suppressedAsciiOnce) return false
        val prevBurmese = extractPrevBurmeseWord(textBeforeCursor, typedWord.length)
        val candidate = SMBoardMyanglishEngine.autoConvertCandidate(
            context, typedWord, prevBurmese,
            SMBoardMyanglishEngine.isSentenceStartBefore(textBeforeCursor, typedWord)
        )
        return candidate != null && candidate == topWord
    }

    @JvmStatic
    fun shouldCommitOnSpace(context: Context, suggestedWords: SuggestedWords?): Boolean {
        return shouldCommitOnSeparator(context, Constants.CODE_SPACE, null, null, suggestedWords)
    }

    @JvmStatic
    fun getTopMyanglishSuggestion(suggestedWords: SuggestedWords?): SuggestedWordInfo? {
        if (suggestedWords == null || suggestedWords.isEmpty()) return null
        val list = suggestedWords.suggestedWordInfoList
        for (i in list.indices) {
            val info = list[i]
            if (info.isKindOf(SuggestedWordInfo.KIND_TYPED)) continue
            if (info.isKindOf(SuggestedWordInfo.KIND_PREDICTION)) continue
            if (MBoardSuggestionHelper.containsBurmese(info.word)) {
                return info
            }
        }
        return null
    }

    @JvmStatic
    fun recordAutoConvertUndo(
        typedWord: String?,
        textBeforeCursor: CharSequence?,
        suggestionInfo: SuggestedWordInfo?,
        trailingSep: String
    ) {
        if (suggestionInfo == null) return
        val rawAscii = when {
            !typedWord.isNullOrEmpty() && isPureAsciiLetters(typedWord) -> typedWord
            !suggestionInfo.wordToReplace.isNullOrEmpty() && isPureAsciiLetters(suggestionInfo.wordToReplace!!) -> suggestionInfo.wordToReplace!!
            else -> extractTrailingAsciiWord(textBeforeCursor)
        } ?: return
        lastUndo = UndoState(
            rawAscii = rawAscii,
            committedBurmese = suggestionInfo.word,
            trailingSep = trailingSep,
            timestampMs = System.currentTimeMillis()
        )
    }

    @JvmStatic
    fun consumeUndoIfMatching(context: Context, textBeforeCursor: CharSequence?): UndoResult? {
        val u = lastUndo ?: return null
        if (System.currentTimeMillis() - u.timestampMs > UNDO_WINDOW_MS) {
            lastUndo = null
            return null
        }
        if (textBeforeCursor.isNullOrEmpty()) return null
        val full = u.committedBurmese + u.trailingSep
        if (full.isEmpty() || textBeforeCursor.length < full.length) return null
        val actual = textBeforeCursor.subSequence(textBeforeCursor.length - full.length, textBeforeCursor.length).toString()
        // Keep the undo state on mismatch (cursor moved, other text deleted):
        // it stays available until it matches again or the window expires.
        if (actual != full) return null
        lastUndo = null
        // Auto-convert no longer records learning, so there is nothing to roll
        // back here; just suppress re-converting this word once.
        suppressedAsciiOnce = u.rawAscii
        return UndoResult(deleteChars = full.length, restoreText = u.rawAscii + u.trailingSep)
    }

    @JvmStatic
    fun onPickSuggestion(
        context: Context,
        typedWord: String?,
        textBeforeCursor: CharSequence?,
        suggestionInfo: SuggestedWordInfo?
    ) {
        // Learning happens ONLY here, on an explicit suggestion pick.
        // Auto-convert on space/punctuation must not call this (it would
        // self-learn its own guesses), and next-word predictions are not
        // conversions of the typed word.
        if (suggestionInfo == null) return
        if (suggestionInfo.isKindOf(SuggestedWordInfo.KIND_PREDICTION)) return
        val chosen = suggestionInfo.word
        if (!MBoardSuggestionHelper.containsBurmese(chosen)) return
        val ascii = when {
            !typedWord.isNullOrEmpty() && isPureAsciiLetters(typedWord) -> typedWord
            !suggestionInfo.wordToReplace.isNullOrEmpty() && isPureAsciiLetters(suggestionInfo.wordToReplace!!) -> suggestionInfo.wordToReplace!!
            else -> extractTrailingAsciiWord(textBeforeCursor)
        }
        if (ascii != null) {
            val prevBurmese = extractPrevBurmeseWord(textBeforeCursor, ascii.length)
            SMBoardMyanglishEngine.recordUserSelection(context, ascii, prevBurmese, chosen)
        }
    }

    private fun isPureAsciiLetters(s: String): Boolean {
        if (s.isEmpty()) return false
        for (i in 0 until s.length) {
            val c = s[i]
            if (!(c in 'a'..'z' || c in 'A'..'Z')) return false
        }
        return true
    }

    private fun extractTrailingAsciiWord(text: CharSequence?): String? {
        if (text.isNullOrEmpty()) return null
        val end = text.length
        var start = end
        while (start > 0) {
            val c = text[start - 1]
            if (c in 'a'..'z' || c in 'A'..'Z') start-- else break
        }
        return if (start < end) text.subSequence(start, end).toString() else null
    }

    private fun extractPrevBurmeseWord(text: CharSequence?, trailingAsciiLen: Int): String? {
        if (text.isNullOrEmpty()) return null
        var end = (text.length - trailingAsciiLen).coerceAtLeast(0)
        while (end > 0 && text[end - 1] == ' ') end--
        if (end == 0) return null
        if (!MBoardSuggestionHelper.isBurmeseLetter(text[end - 1])) return null
        var start = end
        while (start > 0 && MBoardSuggestionHelper.isBurmeseLetter(text[start - 1])) {
            start--
            if (end - start >= 8) break
        }
        val chunk = text.subSequence(start, end).toString()
        val commonTails = listOf("မင်္ဂလာ", "ကျေးဇူး", "အဆင်", "အလုပ်", "မဟုတ်", "ဗိုက်", "သတိ", "ဖုန်း", "ဘာ", "လုပ်", "နေ", "ကောင်း", "ပြေ", "စား", "ပြီး", "ပြီ", "ဘယ်", "သွား", "ဟုတ်", "ဒီ", "စိတ်", "နား", "တစ်", "မ")
        for (t in commonTails) {
            if (chunk.endsWith(t)) return t
        }
        return chunk
    }
}
