package helium314.keyboard.latin.utils

/**
 * Myanmar Unicode smart input engine.
 * Auto aa/tall-aa rules (with ပ္ပ / ဏ္ဍ exceptions) and double-tap alternates
 * adapted from eimg/mboard (MIT License).
 */
class MyanmarInputEngine @JvmOverloads constructor(
    var config: Config = Config()
) {
    data class Config @JvmOverloads constructor(
        val reorderVowelE: Boolean = true,
        val reorderMedialRa: Boolean = true,
        val visualFirstVowelE: Boolean = true,
        val visualFirstMedialRa: Boolean = false,
        val sortMedials: Boolean = true,
        val normalizeVowels: Boolean = true,
        val autoSelectAa: Boolean = true,
        val enableDoubleTapAlternate: Boolean = true,
        val doubleTapWindowMs: Long = 500L
    )

    data class EditResult(val deleteBeforeCursor: Int, val replacement: String)

    private var pendingE = false
    private var pendingRa = false
    private var lastChar: Char? = null
    private var lastTimeMs = 0L

    fun reset() {
        pendingE = false
        pendingRa = false
        clearTap()
    }

    private fun clearTap() {
        lastChar = null
        lastTimeMs = 0L
    }

    private fun recordTap(ch: Char, nowMs: Long) {
        if (nowMs > 0L) { lastChar = ch; lastTimeMs = nowMs } else clearTap()
    }

    @JvmOverloads
    fun process(before: CharSequence, input: Char, nowMs: Long = 0L): EditResult? {
        if (config.enableDoubleTapAlternate && nowMs > 0L && before.isNotEmpty()) {
            val dt = nowMs - lastTimeMs
            if (lastChar == input && before.last() == input && dt in 0..config.doubleTapWindowMs) {
                DOUBLE_TAP_MAP[input]?.let { alt ->
                    reset()
                    val del = if (before.length >= 2 && before[before.length - 2] == '\u200C') 2 else 1
                    return EditResult(del, alt)
                }
            }
        }
        if (before.isEmpty()) {
            pendingE = input == VOWEL_E && config.visualFirstVowelE
            pendingRa = input == MEDIAL_RA && config.visualFirstMedialRa
            recordTap(input, nowMs)
            return null
        }

        val len = before.length
        val last = before[len - 1]
        val prev = before.getOrNull(len - 2)
        val prev2 = before.getOrNull(len - 3)

        if (pendingE && last != VOWEL_E && !(prev == VOWEL_E && isMedial(last))) pendingE = false
        if (pendingRa && !isMedial(last) && !(isMedial(prev ?: ' ') && last == VOWEL_E)) pendingRa = false

        if (input == VOWEL_E) {
            // Typed after a final consonant (တစ် + ေ) or after a syllable
            // that already has a vowel (ဖေ + ေ for ဖေဖေ):
            // keep the vowel standing alone instead of letting it attach to
            // the previous syllable. ZWNJ breaks shaping; it is removed
            // again when the next consonant reorders the vowel.
            // Visual-first typing: vowel-e is typed before its consonant,
            // so after any Myanmar letter it belongs to the next syllable
            // (အဆင်မ + ေ + ြပ) and must stand alone, not attach (မေ).
            if (config.reorderVowelE && (last == ASAT || last == VOWEL_E ||
                    last in '\u102B'..'\u1038' || isConsonant(last) ||
                    isMedial(last) || last == VIRAMA || last in '\u1022'..'\u102A')) {
                pendingE = true
                recordTap(input, nowMs)
                return EditResult(0, "\u200C$VOWEL_E")
            }
            pendingE = config.visualFirstVowelE
            pendingRa = pendingE && pendingRa && last == MEDIAL_RA
            recordTap(input, nowMs)
            return null
        }
        if (isMedial(input)) {
            if (pendingE && last == VOWEL_E && config.reorderMedialRa) {
                pendingRa = true; recordTap(input, nowMs); return null
            }
            if (input == MEDIAL_RA && config.visualFirstMedialRa) {
                pendingRa = true; pendingE = false; recordTap(input, nowMs); return null
            }
        }

        if (config.reorderVowelE && config.reorderMedialRa && isConsonant(input)) {
            val pair = (prev == VOWEL_E && isMedial(last)) || (isMedial(prev ?: ' ') && last == VOWEL_E)
            val solo = prev2 == null || prev2 == '\u200C' || (!isConsonant(prev2) && !isMedial(prev2))
            if (pair && ((pendingE && pendingRa) || solo)) {
                reset()
                val del = if (prev2 == '\u200C') 3 else 2
                val medial = if (prev == VOWEL_E) last else prev
                return EditResult(del, "$input$medial$VOWEL_E")
            }
        }
        if (config.reorderVowelE && last == VOWEL_E && isConsonant(input)) {
            if (pendingE || prev == null || (!isConsonant(prev) && !isMedial(prev))) {
                reset()
                val del = if (prev == '\u200C') 2 else 1
                return EditResult(del, "$input$VOWEL_E")
            }
        }
        if (config.reorderMedialRa && last == MEDIAL_RA && isConsonant(input)) {
            if (pendingRa || prev == null || (!isConsonant(prev) && !isMedial(prev))) {
                reset(); return EditResult(1, "$input$MEDIAL_RA")
            }
        }
        pendingE = false; pendingRa = false

        if (config.reorderVowelE && last == VOWEL_E && isMedial(input) &&
            prev != null && (isConsonant(prev) || isMedial(prev))) {
            val medials = collectTrailing(before, len - 2) { isMedial(it) }
            if (input !in medials) {
                val del = medials.size + 1
                medials.add(input)
                val out = if (config.sortMedials) medials.sortedBy { medialRank(it) } else medials
                clearTap(); return EditResult(del, out.joinToString("") + VOWEL_E)
            }
        }
        if (config.reorderVowelE && last == VOWEL_E && input == VIRAMA && prev != null && isConsonant(prev)) {
            clearTap(); return EditResult(1, "$VIRAMA$VOWEL_E")
        }
        if (config.sortMedials && isMedial(last) && isMedial(input) && medialRank(input) < medialRank(last)) {
            val medials = collectTrailing(before, len - 1) { isMedial(it) }
            if (input !in medials) {
                val del = medials.size
                medials.add(input)
                clearTap(); return EditResult(del, medials.sortedBy { medialRank(it) }.joinToString(""))
            }
        }
        if (config.autoSelectAa && (input == ROUND_AA || input == TALL_AA)) {
            val chosen = resolveAa(before, input)
            if (chosen != input) { clearTap(); return EditResult(0, chosen.toString()) }
        }
        if (config.normalizeVowels && isMark(last) && isMark(input) && markRank(input) < markRank(last)) {
            val marks = collectTrailing(before, len - 1) { isMark(it) }
            if (input !in marks) {
                val del = marks.size
                marks.add(input)
                clearTap(); return EditResult(del, marks.sortedBy { markRank(it) }.joinToString(""))
            }
        }

        recordTap(input, nowMs)
        return null
    }

    private fun collectTrailing(s: CharSequence, from: Int, pred: (Char) -> Boolean): MutableList<Char> {
        val list = mutableListOf<Char>()
        var i = from
        while (i >= 0 && pred(s[i])) { list.add(0, s[i]); i-- }
        return list
    }

    private fun resolveAa(before: CharSequence, typed: Char): Char {
        var i = before.length - 1
        if (i >= 0 && before[i] == VOWEL_E) i--
        if (i < 0 || isMedial(before[i])) return typed
        val base = before[i]
        if (!isConsonant(base)) return typed
        val eff = if (i >= 2 && before[i - 1] == VIRAMA) {
            val up = before[i - 2]
            when {
                up == ASAT -> base
                isConsonant(up) -> {
                    if ((up == '\u1015' && base == '\u1015') || (up == '\u100F' && base == '\u100D')) return typed
                    up
                }
                else -> base
            }
        } else base
        return if (eff in TALL_AA_BASE) TALL_AA else ROUND_AA
    }

    companion object {
        private const val TALL_AA = '\u102B'
        private const val ROUND_AA = '\u102C'
        private const val VOWEL_E = '\u1031'
        private const val VIRAMA = '\u1039'
        private const val ASAT = '\u103A'
        private const val MEDIAL_RA = '\u103C'
        private val TALL_AA_BASE = setOf('\u1001', '\u1002', '\u1004', '\u1012', '\u1015', '\u101D')

        val DOUBLE_TAP_MAP = mapOf(
            'ဆ' to "ဈ", 'တ' to "ဝ", 'န' to "ဣ", 'မ' to "၎", 'အ' to "ဤ",
            'ပ' to "၌", 'က' to "ဥ", 'င' to "၍", 'သ' to "ဿ", 'စ' to "ဏ",
            'ဟ' to "ဧ", 'ေ' to "ဗ", 'ျ' to "ှ", 'ိ' to "ီ", '်' to "္",
            'ါ' to "ွ", '့' to "ံ", 'ြ' to "ဲ", 'ု' to "ဒ", 'ူ' to "ဓ",
            'း' to "ဂ", 'ဖ' to "ဇ", 'ထ' to "ဌ", 'ခ' to "ဃ", 'လ' to "ဠ",
            'ဘ' to "ယ", 'ည' to "ဉ", 'ာ' to "ဦ", 'ရ' to "၏"
        )

        @JvmStatic
        fun isMyanmarChar(codePoint: Int): Boolean = codePoint in 0x1000..0x109F

        private fun isConsonant(c: Char) = c in '\u1000'..'\u1021' || c == '\u103F'
        private fun isMedial(c: Char) = c in '\u103B'..'\u103E'
        private fun medialRank(c: Char) = when (c) { '\u103B', '\u103C' -> 1; '\u103D' -> 2; '\u103E' -> 3; else -> 99 }
        private fun markRank(c: Char) = when (c) {
            '\u102D', '\u102E' -> 1; '\u102F', '\u1030' -> 2
            '\u1036' -> 3; '\u1037' -> 4; '\u1038' -> 5; else -> 99
        }
        private fun isMark(c: Char) = markRank(c) != 99
    }
}
// END_OF_MYANMAR_ENGINE

