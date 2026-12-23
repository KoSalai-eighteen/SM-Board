// SPDX-License-Identifier: MIT AND GPL-3.0-only
package helium314.keyboard.latin.suggestions

import helium314.keyboard.latin.utils.prefs

import helium314.keyboard.latin.settings.Settings

import helium314.keyboard.latin.settings.Defaults

import android.content.Context
import helium314.keyboard.keyboard.Keyboard
import helium314.keyboard.latin.InputStyle
import helium314.keyboard.latin.NgramContext
import helium314.keyboard.latin.SingleDictionaryFacilitator
import helium314.keyboard.latin.WordComposer
import helium314.keyboard.latin.common.splitOnWhitespace
import helium314.keyboard.latin.dictionary.Dictionary
import helium314.keyboard.latin.utils.MBoardSuggestionEngine
import java.util.Locale

/**
 * Bridges [MBoardSuggestionEngine] with HeliBoard's suggestion strip & inline emoji search.
 */
object MBoardSuggestionHelper {

    private const val MAX_TOTAL_SUGGESTIONS = 12
    @Volatile private var inlineMathEnabled: Boolean = Defaults.PREF_INLINE_MATH

    @JvmStatic
    fun setInlineMathEnabled(enabled: Boolean) {
        inlineMathEnabled = enabled
    }

    @JvmStatic
    fun isBurmeseLetter(c: Char): Boolean {
        val code = c.code
        if (code in 0x1040..0x104B) return false // digits & punctuation
        return (code in 0x1000..0x109F) || (code in 0xAA60..0xAA7F) || (code in 0xA9E0..0xA9FF)
    }

    @JvmStatic
    fun containsBurmese(text: CharSequence?): Boolean {
        if (text.isNullOrEmpty()) return false
        for (i in 0 until text.length) {
  if (isBurmeseLetter(text[i])) return true
        }
        return false
    }

    @JvmStatic
    fun shouldBypassNoBigramCheck(keyboard: Keyboard?, textBeforeCursor: CharSequence?): Boolean {
        if (textBeforeCursor.isNullOrEmpty()) return false
        if (keyboard?.mId?.locale?.language == "my") return true
        if (keyboard != null && SMBoardMyanglishHelper.isActiveNoContext(keyboard)) return true
        if (isBurmeseLetter(textBeforeCursor[textBeforeCursor.length - 1])) return true
        return inlineMathEnabled && MBoardSuggestionEngine.evaluateInlineCalculation(textBeforeCursor) != null
    }

    @JvmStatic
    fun augmentSuggestedWords(
        context: Context,
        base: SuggestedWords,
        wordComposer: WordComposer,
        keyboard: Keyboard,
        textBeforeCursor: CharSequence?,
        ngramContext: NgramContext,
        hasPhantomSpace: Boolean,
        sequenceNumber: Int
    ): SuggestedWords {
        if (textBeforeCursor.isNullOrEmpty()) return base

        val typedWord = wordComposer.typedWord
        val isComposing = wordComposer.isComposingWord
        val locale = keyboard.mId.locale

        val calcItems = ArrayList<SuggestedWordInfo>(2)
        inlineMathEnabled = context.prefs().getBoolean(Settings.PREF_INLINE_MATH, Defaults.PREF_INLINE_MATH)
        val calc = if (inlineMathEnabled) MBoardSuggestionEngine.evaluateInlineCalculation(textBeforeCursor) else null
        if (calc != null) {
  val replaceTarget = if (calc.hasTrailingEquals) null else calc.expression
  if (calc.myanmarResult != null) {
      calcItems.add(
          SuggestedWordInfo(
              calc.myanmarResult,
              "",
              SuggestedWordInfo.MAX_SCORE - 1,
              SuggestedWordInfo.KIND_SHORTCUT,
              Dictionary.DICTIONARY_HARDCODED,
              SuggestedWordInfo.NOT_AN_INDEX,
              SuggestedWordInfo.NOT_A_CONFIDENCE
          ).apply { wordToReplace = replaceTarget }
      )
  }
  calcItems.add(
      SuggestedWordInfo(
          calc.result,
          "",
          SuggestedWordInfo.MAX_SCORE - 2,
          SuggestedWordInfo.KIND_SHORTCUT,
          Dictionary.DICTIONARY_HARDCODED,
          SuggestedWordInfo.NOT_AN_INDEX,
          SuggestedWordInfo.NOT_A_CONFIDENCE
      ).apply { wordToReplace = replaceTarget }
  )
        }

        val wordItems = ArrayList<SuggestedWordInfo>(6)
        var isEnglishNext = false
        val lastChar = textBeforeCursor[textBeforeCursor.length - 1]
        val endsWithSpace = lastChar == ' '
        val endsWithMm = isBurmeseLetter(lastChar)

        val myanglishActive = SMBoardMyanglishHelper.isActive(context, keyboard)
        val myanglishItems = if (myanglishActive) {
            SMBoardMyanglishHelper.buildMyanglishSuggestions(context, wordComposer, keyboard, textBeforeCursor)
        } else emptyList()

        if (myanglishItems.isNotEmpty()) {
            wordItems.addAll(myanglishItems)
        } else if (myanglishActive) {
            val nextMm = SMBoardMyanglishHelper.buildNextWordSuggestions(context, textBeforeCursor)
            if (nextMm.isNotEmpty()) {
                wordItems.addAll(nextMm)
            }
        } else if (endsWithMm) {
  val matches = MBoardSuggestionEngine.suggestBurmeseForTextBeforeCursor(
      context, textBeforeCursor, maxResults = 6
  )
  for (i in matches.indices) {
      val m = matches[i]
      val kind = if (m.isCorrection) {
          SuggestedWordInfo.KIND_CORRECTION
      } else {
          SuggestedWordInfo.KIND_COMPLETION
      }
      val info = SuggestedWordInfo(
          m.word,
          "",
          SuggestedWordInfo.MAX_SCORE - 10 - i,
          kind,
          Dictionary.DICTIONARY_HARDCODED,
          SuggestedWordInfo.NOT_AN_INDEX,
          SuggestedWordInfo.NOT_A_CONFIDENCE
      )
      info.wordToReplace = if (isComposing && typedWord == m.matchedPrefix) null else m.matchedPrefix
      wordItems.add(info)
  }
  // Next-word prediction without needing a space: when the typed tail ends
  // with a known word (matched at a syllable boundary), offer what usually
  // follows it. wordToReplace="" appends instead of replacing typed text.
  val nextMm = SMBoardMyanglishEngine.suggestBurmeseNextWords(context, textBeforeCursor, maxResults = 5)
  for (w in nextMm) {
      if (wordItems.size >= 8) break
      if (wordItems.any { it.word == w }) continue
      val info = SuggestedWordInfo(
          w,
          "",
          SuggestedWordInfo.MAX_SCORE - 20 - wordItems.size,
          SuggestedWordInfo.KIND_PREDICTION,
          Dictionary.DICTIONARY_HARDCODED,
          SuggestedWordInfo.NOT_AN_INDEX,
          SuggestedWordInfo.NOT_A_CONFIDENCE
      )
      info.wordToReplace = ""
      wordItems.add(info)
  }
        } else if (locale.language == "my" && (endsWithSpace || hasPhantomSpace)) {
  val lastToken = extractLastTokenBeforeSpaces(textBeforeCursor)
  if (lastToken != null) {
      val nextMm = (SMBoardMyanglishEngine.suggestBurmeseNextWords(context, textBeforeCursor, maxResults = 5) + MBoardSuggestionEngine.suggestBurmeseNextWords(lastToken, maxResults = 3)).distinct().take(5)
      for (i in nextMm.indices) {
          wordItems.add(
              SuggestedWordInfo(
                  nextMm[i],
                  lastToken,
                  SuggestedWordInfo.MAX_SCORE - 10 - i,
                  SuggestedWordInfo.KIND_PREDICTION,
                  Dictionary.DICTIONARY_HARDCODED,
                  SuggestedWordInfo.NOT_AN_INDEX,
                  SuggestedWordInfo.NOT_A_CONFIDENCE
              )
          )
      }
  }
        } else if (locale.language == "en" && !isComposing && typedWord.isEmpty() && (endsWithSpace || hasPhantomSpace)) {
  val pair = extractEnglishTailWords(textBeforeCursor, ngramContext)
  if (pair != null) {
      val (last, prev) = pair
      val nextEn = MBoardSuggestionEngine.suggestEnglishNextWords(
          context = context,
          lastWord = last,
          previousWord = prev,
          shift = ngramContext.isBeginningOfSentenceContext,
          allCaps = wordComposer.isAllUpperCase,
          maxResults = 3
      )
      if (nextEn.isNotEmpty()) {
          isEnglishNext = true
          for (i in nextEn.indices) {
              wordItems.add(
                  SuggestedWordInfo(
                      nextEn[i],
                      last,
                      SuggestedWordInfo.MAX_SCORE - 10 - i,
                      SuggestedWordInfo.KIND_PREDICTION,
                      Dictionary.DICTIONARY_HARDCODED,
                      SuggestedWordInfo.NOT_AN_INDEX,
                      SuggestedWordInfo.NOT_A_CONFIDENCE
                  )
              )
          }
      }
  }
        }

        if (calcItems.isEmpty() && wordItems.isEmpty()) return base

        // willAutoCorrect highlights list[1] (the top Myanglish candidate) and
        // makes InputLogic commit it on space. Only set it when that candidate
        // is an exact match space-convert would really commit, so the
        // highlight always tells the truth and guesses never auto-commit.
        val willAutoCorrect = myanglishItems.isNotEmpty() && calcItems.isEmpty() &&
            SMBoardMyanglishHelper.willAutoConvertOnSpace(
                context, typedWord, textBeforeCursor, myanglishItems.first().word
            )

        val seen = HashSet<String>(MAX_TOTAL_SUGGESTIONS * 2)
        fun keyOf(w: String): String = if (isEnglishNext) w.lowercase(Locale.ROOT) else w

        val merged = ArrayList<SuggestedWordInfo>(MAX_TOTAL_SUGGESTIONS)
        if (isComposing && typedWord.isNotEmpty()) {
  val typedInfo = base.typedWordInfo ?: SuggestedWordInfo(
      typedWord, "", SuggestedWordInfo.MAX_SCORE, SuggestedWordInfo.KIND_TYPED,
      Dictionary.DICTIONARY_USER_TYPED, SuggestedWordInfo.NOT_AN_INDEX, SuggestedWordInfo.NOT_A_CONFIDENCE
  )
  merged.add(typedInfo)
  // Allow calc items even if result text equals typedWord (e.g. "0+5" -> "5")
  for (item in calcItems) {
      if (seen.add("calc:" + item.word)) merged.add(item)
  }
  seen.add(keyOf(typedWord))
  for (item in wordItems) {
      if (merged.size >= MAX_TOTAL_SUGGESTIONS) break
      if (seen.add(keyOf(item.word))) merged.add(item)
  }
  for (item in base.suggestedWordInfoList) {
      if (merged.size >= MAX_TOTAL_SUGGESTIONS) break
      if (item.isKindOf(SuggestedWordInfo.KIND_TYPED)) continue
      if (seen.add(keyOf(item.word))) merged.add(item)
  }
  return SuggestedWords(
      merged,
      base.rawSuggestions,
      typedInfo,
      base.typedWordValid,
      willAutoCorrect,
      false,
      InputStyle.TYPING,
      sequenceNumber
  )
        } else {
  for (item in calcItems) {
      if (seen.add(keyOf(item.word))) merged.add(item)
  }
  for (item in wordItems) {
      if (merged.size >= MAX_TOTAL_SUGGESTIONS) break
      if (seen.add(keyOf(item.word))) merged.add(item)
  }
  for (item in base.suggestedWordInfoList) {
      if (merged.size >= MAX_TOTAL_SUGGESTIONS) break
      if (item.isKindOf(SuggestedWordInfo.KIND_TYPED)) continue
      if (seen.add(keyOf(item.word))) merged.add(item)
  }
  return SuggestedWords(
      merged,
      base.rawSuggestions,
      null,
      false,
      false,
      false,
      InputStyle.PREDICTION,
      sequenceNumber
  )
        }
    }

    @JvmStatic
    fun buildInlineEmojiSuggestions(
        context: Context,
        input: String,
        nativeFacilitator: SingleDictionaryFacilitator?,
        sequenceNumber: Int
    ): SuggestedWords {
        val emojis = LinkedHashSet<String>()
        emojis.addAll(MBoardSuggestionEngine.searchEmojis(context, input, maxResults = 30))
        if (nativeFacilitator != null) {
  nativeFacilitator.getSuggestions(input.splitOnWhitespace()).forEach { info ->
      if (info.isEmoji) emojis.add(info.word)
  }
        }
        if (emojis.isEmpty()) return SuggestedWords(emptyList(), null, null, false, false, false, InputStyle.NONE, sequenceNumber)


        val typedWordInfo = SuggestedWordInfo(
  input, "", SuggestedWordInfo.MAX_SCORE, SuggestedWordInfo.KIND_TYPED,
  Dictionary.DICTIONARY_USER_TYPED, SuggestedWordInfo.NOT_AN_INDEX, SuggestedWordInfo.NOT_A_CONFIDENCE
        )
        val list = ArrayList<SuggestedWordInfo>(emojis.size + 1)
        list.add(typedWordInfo)
        var idx = 0
        for (emoji in emojis) {
  val raw = SuggestedWordInfo(
      emoji,
      "",
      SuggestedWordInfo.MAX_SCORE - 10 - idx,
      SuggestedWordInfo.KIND_SHORTCUT,
      Dictionary.DICTIONARY_HARDCODED,
      SuggestedWordInfo.NOT_AN_INDEX,
      SuggestedWordInfo.NOT_A_CONFIDENCE
  )
  list.add(Suggest.useDefaultEmojiSkinTone(raw))
  idx++
        }
        return SuggestedWords(list, null, typedWordInfo, false, false, false, InputStyle.TYPING, sequenceNumber)
    }

    private fun extractLastTokenBeforeSpaces(text: CharSequence): String? {
        var end = text.length
        while (end > 0 && text[end - 1] == ' ') end--
        if (end == 0) return null
        var start = end
        while (start > 0 && !text[start - 1].isWhitespace()) start--
        return if (start < end) text.subSequence(start, end).toString() else null
    }

    private fun extractEnglishTailWords(
        text: CharSequence,
        ngramContext: NgramContext
    ): Pair<String, String?>? {
        val trimmedEnd = text.trimEnd { it == ' ' }
        if (trimmedEnd.isNotEmpty()) {
  val lineStart = maxOf(trimmedEnd.lastIndexOf('\n'), trimmedEnd.lastIndexOf('\r')) + 1
  val line = trimmedEnd.subSequence(lineStart, trimmedEnd.length).toString()
  val words = line.split(' ').filter { it.isNotEmpty() }
  if (words.isNotEmpty()) {
      val last = words.last()
      val prev = if (words.size >= 2) words[words.size - 2] else null
      return last to prev
  }
        }
        val n1 = ngramContext.getNthPrevWord(1)?.toString()?.takeIf { it.isNotBlank() } ?: return null
        val n2 = ngramContext.getNthPrevWord(2)?.toString()?.takeIf { it.isNotBlank() }
        return n1 to n2
    }
}
