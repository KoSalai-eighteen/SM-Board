package helium314.keyboard.latin.utils

import java.math.BigDecimal
import java.math.RoundingMode

/**
 * Myanmar Unicode smart input engine.
 * Auto aa/tall-aa rules (including ပ္ပ / ဏ္ဍ exceptions), double-tap alternates,
 * and inline calculation behavior are adapted from eimg/mboard (MIT License).
 */
class MyanmarInputEngine(
    var config: Config = Config()
) {
    data class Config(
        val reorderVowelE: Boolean = true,
        val reorderMedialRa: Boolean = true,
        val visualFirstVowelE: Boolean = false,
        val visualFirstMedialRa: Boolean = false,
        val sortMedials: Boolean = true,
        val normalizeVowels: Boolean = true,
        val autoSelectAa: Boolean = true,
        val enableDoubleTapAlternate: Boolean = false,
        val doubleTapWindowMs: Long = 320L
    )

    data class EditResult(
        val deleteBeforeCursor: Int,
        val replacement: String
    )

    data class CalcResult(
        val expression: String,
        val answer: String,
        val fullEquation: String
    )

    private var pendingE = false
    private var pendingRa = false
    private var lastTypedChar: Char? = null
    private var lastTypedTimeMs: Long = 0L

    fun reset() {
        pendingE = false
        pendingRa = false
        clearTap()
    }

    private fun clearTap() {
        lastTypedChar = null
        lastTypedTimeMs = 0L
    }

    private fun recordTap(ch: Char, nowMs: Long) {
        if (nowMs > 0L) {
            lastTypedChar = ch
            lastTypedTimeMs = nowMs
        } else {
            clearTap()
        }
    }

    fun process(
        textBeforeCursor: CharSequence,
        inputChar: Char,
        nowMs: Long = 0L
    ): EditResult? {
        // MBoard double-tap alternate (e.g. က + က -> ဥ)
        if (config.enableDoubleTapAlternate && nowMs > 0L && textBeforeCursor.isNotEmpty()) {
            val last = textBeforeCursor[textBeforeCursor.length - 1]
            val delta = nowMs - lastTypedTimeMs
            if (lastTypedChar == inputChar && last == inputChar && delta in 0..config.doubleTapWindowMs) {
                val alt = DOUBLE_TAP_MAP[inputChar]
                if (alt != null) {
                    reset()
                    return EditResult(1, alt)
                }
            }
        }

        if (textBeforeCursor.isEmpty()) {
            pendingE = inputChar == VOWEL_E && config.visualFirstVowelE
            pendingRa = inputChar == MEDIAL_RA && config.visualFirstMedialRa
            recordTap(inputChar, nowMs)
            return null
        }

        val len = textBeforeCursor.length
        val last = textBeforeCursor[len - 1]
        val prev = if (len >= 2) textBeforeCursor[len - 2] else null
        val prev2 = if (len >= 3) textBeforeCursor[len - 3] else null

        if (pendingE && last != VOWEL_E && !(prev == VOWEL_E && last == MEDIAL_RA)) {
            pendingE = false
        }
        if (pendingRa && last != MEDIAL_RA && !(prev == MEDIAL_RA && last == VOWEL_E)) {
            pendingRa = false
        }

        if (inputChar == VOWEL_E) {
            if (config.visualFirstVowelE) {
                pendingE = true
                pendingRa = pendingRa && last == MEDIAL_RA
            } else {
                pendingE = false
                pendingRa = false
            }
            recordTap(inputChar, nowMs)
            return null
        }

        if (inputChar == MEDIAL_RA) {
            if (pendingE && last == VOWEL_E && config.reorderMedialRa) {
                pendingRa = true
                recordTap(inputChar, nowMs)
                return null
            }
            if (config.visualFirstMedialRa) {
                pendingRa = true
                pendingE = false
                recordTap(inputChar, nowMs)
                return null
            }
        }

        // [ေ+ြ] or [ြ+ေ] + consonant -> consonant + ြ + ေ
        if (config.reorderVowelE && config.reorderMedialRa && isConsonant(inputChar)) {
            val isVisualERa = (prev == VOWEL_E && last == MEDIAL_RA) ||
                (prev == MEDIAL_RA && last == VOWEL_E)
            val isStandalonePair = prev2 == null || (!isConsonant(prev2) && !isMedial(prev2))
            if (isVisualERa && ((pendingE && pendingRa) || isStandalonePair)) {
                reset()
                return EditResult(2, "$inputChar$MEDIAL_RA$VOWEL_E")
            }
        }

        // [ေ] + consonant -> consonant + ေ
        if (config.reorderVowelE && last == VOWEL_E && isConsonant(inputChar)) {
            val isStandaloneE = prev == null || (!isConsonant(prev) && !isMedial(prev))
            if (pendingE || isStandaloneE) {
                reset()
                return EditResult(1, "$inputChar$VOWEL_E")
            }
        }

        // [ြ] + consonant -> consonant + ြ
        if (config.reorderMedialRa && last == MEDIAL_RA && isConsonant(inputChar)) {
            val isStandaloneRa = prev == null || (!isConsonant(prev) && !isMedial(prev))
            if (pendingRa || isStandaloneRa) {
                reset()
                return EditResult(1, "$inputChar$MEDIAL_RA")
            }
        }

        pendingE = false
        pendingRa = false

        // consonant/medial + ေ + medial -> sorted medials + ေ
        if (config.reorderVowelE && last == VOWEL_E && isMedial(inputChar)) {
            if (prev != null && (isConsonant(prev) || isMedial(prev))) {
                val medials = mutableListOf<Char>()
                var i = len - 2
                while (i >= 0 && isMedial(textBeforeCursor[i])) {
                    medials.add(0, textBeforeCursor[i])
                    i--
                }
                if (inputChar !in medials) {
                    val deleteCount = medials.size + 1
                    medials.add(inputChar)
                    val sorted = if (config.sortMedials) medials.sortedBy { medialRank(it) } else medials
                    clearTap()
                    return EditResult(deleteCount, sorted.joinToString("") + VOWEL_E)
                }
            }
        }

        // consonant + ေ + virama (္) -> consonant + ္ + ေ
        if (config.reorderVowelE && last == VOWEL_E && inputChar == VIRAMA) {
            if (prev != null && isConsonant(prev)) {
                clearTap()
                return EditResult(1, "$VIRAMA$VOWEL_E")
            }
        }

        // Sort medials: ျ/ြ -> ွ -> ှ
        if (config.sortMedials && isMedial(last) && isMedial(inputChar)) {
            if (medialRank(inputChar) < medialRank(last)) {
                val medials = mutableListOf<Char>()
                var i = len - 1
                while (i >= 0 && isMedial(textBeforeCursor[i])) {
                    medials.add(0, textBeforeCursor[i])
                    i--
                }
                if (inputChar !in medials) {
                    val deleteCount = medials.size
                    medials.add(inputChar)
                    clearTap()
                    return EditResult(deleteCount, medials.sortedBy { medialRank(it) }.joinToString(""))
                }
            }
        }

        // MBoard auto ာ / ါ selection
        if (config.autoSelectAa && (inputChar == ROUND_AA || inputChar == TALL_AA)) {
            val chosen = resolveAa(textBeforeCursor, inputChar)
            if (chosen != inputChar) {
                clearTap()
                return EditResult(0, chosen.toString())
            }
        }

        // Normalize trailing vowels & tone marks
        if (config.normalizeVowels && isTrailingMark(last) && isTrailingMark(inputChar)) {
            if (trailingMarkRank(inputChar) < trailingMarkRank(last)) {
                val marks = mutableListOf<Char>()
                var i = len - 1
                while (i >= 0 && isTrailingMark(textBeforeCursor[i])) {
                    marks.add(0, textBeforeCursor[i])
                    i--
                }
                if (inputChar !in marks) {
                    val deleteCount = marks.size
                    marks.add(inputChar)
                    clearTap()
                    return EditResult(deleteCount, marks.sortedBy { trailingMarkRank(it) }.joinToString(""))
                }
            }
        }

        recordTap(inputChar, nowMs)
        return null
    }

    private fun resolveAa(textBeforeCursor: CharSequence, typed: Char): Char {
        var i = textBeforeCursor.length - 1
        if (i < 0) return typed

        if (textBeforeCursor[i] == VOWEL_E) {
            i--
            if (i < 0) return typed
        }
        if (isMedial(textBeforeCursor[i])) return typed

        val base = textBeforeCursor[i]
        if (!isConsonant(base)) return typed

        val effectiveBase = if (i >= 2 && textBeforeCursor[i - 1] == VIRAMA) {
            val beforeVirama = textBeforeCursor[i - 2]
            when {
                beforeVirama == ASAT -> base
                isConsonant(beforeVirama) -> {
                    val isPaPa = beforeVirama == '\u1015' && base == '\u1015'
                    val isNaDa = beforeVirama == '\u100F' && base == '\u100D'
                    if (isPaPa || isNaDa) return typed
                    beforeVirama
                }
                else -> base
            }
        } else base

        return if (effectiveBase in TALL_AA_CONSONANTS) TALL_AA else ROUND_AA
    }

    private class ExprParser(private val expr: String) {
        var pos = 0
        var hasBinaryOp = false

        fun parse(): BigDecimal? {
            val value = parseExpr() ?: return null
            return if (pos == expr.length && hasBinaryOp) value else null
        }

        private fun parseExpr(): BigDecimal? {
            var left = parseTerm() ?: return null
            while (pos < expr.length) {
                val op = expr[pos]
                if (op == '+' || op == '-') {
                    pos++
                    hasBinaryOp = true
                    val right = parseTerm() ?: return null
                    left = if (op == '+') left.add(right) else left.subtract(right)
                } else break
            }
            return left
        }

        private fun parseTerm(): BigDecimal? {
            var left = parseFactor() ?: return null
            while (pos < expr.length) {
                val op = expr[pos]
                if (op == '*' || op == '/') {
                    pos++
                    hasBinaryOp = true
                    val right = parseFactor() ?: return null
                    left = if (op == '*') {
                        left.multiply(right)
                    } else {
                        if (right.compareTo(BigDecimal.ZERO) == 0) return null
                        left.divide(right, 10, RoundingMode.HALF_UP)
                    }
                } else break
            }
            return left
        }

        private fun parseFactor(): BigDecimal? {
            if (pos >= expr.length) return null
            return when (expr[pos]) {
                '+' -> { pos++; parseFactor() }
                '-' -> { pos++; parseFactor()?.negate() }
                '(' -> {
                    pos++
                    val inner = parseExpr() ?: return null
                    if (pos >= expr.length || expr[pos] != ')') return null
                    pos++
                    inner
                }
                else -> parseNumber()
            }
        }

        private fun parseNumber(): BigDecimal? {
            val start = pos
            var dotCount = 0
            while (pos < expr.length) {
                val c = expr[pos]
                if (c in '0'..'9') {
                    pos++
                } else if (c == '.') {
                    dotCount++
                    if (dotCount > 1) return null
                    pos++
                } else break
            }
            if (pos == start) return null
            val token = expr.substring(start, pos)
            if (token == ".") return null
            return token.toBigDecimalOrNull()
        }
    }

    companion object {
        private const val TALL_AA = '\u102B'
        private const val ROUND_AA = '\u102C'
        private const val VOWEL_E = '\u1031'
        private const val VIRAMA = '\u1039'
        private const val ASAT = '\u103A'
        private const val MEDIAL_RA = '\u103C'

        private val TALL_AA_CONSONANTS = setOf(
            '\u1001', '\u1002', '\u1004', '\u1012', '\u1015', '\u101D'
        )

        val DOUBLE_TAP_MAP: Map<Char, String> = mapOf(
            'ဆ' to "ဈ", 'တ' to "ဝ", 'န' to "ဣ", 'မ' to "၎", 'အ' to "ဤ",
            'ပ' to "၌", 'က' to "ဥ", 'င' to "၍", 'သ' to "ဿ", 'စ' to "ဏ",
            'ဟ' to "ဧ", 'ေ' to "ဗ", 'ျ' to "ှ", 'ိ' to "ီ", '်' to "္",
            'ါ' to "ွ", '့' to "ံ", 'ြ' to "ဲ", 'ု' to "ဒ", 'ူ' to "ဓ",
            'း' to "ဂ", 'ဖ' to "ဇ", 'ထ' to "ဌ", 'ခ' to "ဃ", 'လ' to "ဠ",
            'ဘ' to "ယ", 'ည' to "ဉ", 'ာ' to "ဦ", 'ရ' to "၏"
        )

        fun isMyanmarChar(codePoint: Int): Boolean = codePoint in 0x1000..0x109F

        fun evaluateCalculation(textBeforeCursor: CharSequence): CalcResult? {
            if (!textBeforeCursor.endsWith('=')) return null
            val end = textBeforeCursor.length - 1
            var start = end
            while (start > 0 && isCalcChar(textBeforeCursor[start - 1])) start--

            val rawExpr = textBeforeCursor.substring(start, end)
                .trimStart('+', '*', '/', '×', '÷', ')')
            if (rawExpr.length < 3 || rawExpr.length > 48) return null

            val useMyanmarDigits = rawExpr.any { it in '\u1040'..'\u1049' }
            val normalized = buildString(rawExpr.length) {
                for (c in rawExpr) {
                    append(
                        when (c) {
                            in '\u1040'..'\u1049' -> ('0'.code + (c.code - 0x1040)).toChar()
                            '×' -> '*'
                            '÷' -> '/'
                            else -> c
                        }
                    )
                }
            }

            return try {
                val result = ExprParser(normalized).parse() ?: return null
                val rounded = result.setScale(6, RoundingMode.HALF_UP)
                val ascii = if (rounded.compareTo(BigDecimal.ZERO) == 0) {
                    "0"
                } else {
                    rounded.stripTrailingZeros().toPlainString()
                }
                if (ascii.length > 24) return null
                val formatted = if (useMyanmarDigits) toMyanmarDigits(ascii) else ascii
                val exprWithEq = "$rawExpr="
                CalcResult(exprWithEq, formatted, "$exprWithEq$formatted")
            } catch (_: Exception) {
                null
            }
        }

        private fun isCalcChar(c: Char): Boolean =
            c in '0'..'9' || c in '\u1040'..'\u1049' ||
                c == '.' || c == '+' || c == '-' || c == '*' || c == '/' ||
                c == '×' || c == '÷' || c == '(' || c == ')'

        private fun toMyanmarDigits(input: String): String = buildString(input.length) {
            for (c in input) {
                append(if (c in '0'..'9') (0x1040 + (c.code - '0'.code)).toChar() else c)
            }
        }

        private fun isConsonant(c: Char): Boolean = c in '\u1000'..'\u1021' || c == '\u103F'
        private fun isMedial(c: Char): Boolean = c in '\u103B'..'\u103E'

        private fun medialRank(c: Char): Int = when (c) {
            '\u103B', '\u103C' -> 1
            '\u103D' -> 2
            '\u103E' -> 3
            else -> 99
        }

        private fun trailingMarkRank(c: Char): Int = when (c) {
            '\u102D', '\u102E' -> 1
            '\u102F', '\u1030' -> 2
            '\u1036' -> 3
            '\u1037' -> 4
            '\u1038' -> 5
            else -> 99
        }

        private fun isTrailingMark(c: Char): Boolean = trailingMarkRank(c) != 99
    }
}
