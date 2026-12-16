// SPDX-License-Identifier: MIT AND GPL-3.0-only
package helium314.keyboard.latin.utils

import android.content.Context
import java.io.BufferedReader
import java.io.InputStreamReader
import java.math.BigDecimal
import java.math.MathContext
import java.math.RoundingMode
import java.util.Arrays
import java.util.Locale

/**
 * Offline suggestion engine adapted from eimg/mboard (MIT License) using assets/mboard/:
 * - Burmese 41,113-word dictionary + additions/exclusions/corrections
 * - Burmese & English next-word predictions
 * - Inline arithmetic calculator (ASCII & Myanmar digits)
 * - Bilingual (English + Myanmar) emoji search
 */
object MBoardSuggestionEngine {

    private const val DIR = "mboard"
    private const val MAX_PREFIX_SCAN = 400
    private const val MAX_TAIL_CHARS = 24
    private const val MAX_EXPR_CHARS = 64
    private val MATH_CTX = MathContext(12, RoundingMode.HALF_UP)
    private val MAX_RESULT_ABS = BigDecimal("1000000000000000") // 1e15

    data class WordMatch(
        val word: String,
        val matchedPrefix: String,
        val isCorrection: Boolean = false
    )

    data class CalcMatch(
        val expression: String,
        val result: String,
        val myanmarResult: String?,
        val hasTrailingEquals: Boolean
    )

    private data class EmojiEntry(
        val emoji: String,
        val nameLower: String,
        val keywords: List<String>,
        val weight: Float,
        // space-free forms, so Burmese typed without spaces still matches
        // multi-word keyword phrases (e.g. "ပြုံးမျက်နှာ" vs "ပြုံးဖြဲဖြဲ မျက်နှာ")
        val nameCompact: String = nameLower.replace(" ", ""),
        val keywordsCompact: List<String> = keywords.map { it.replace(" ", "") },
        val nameWords: List<String> = nameLower.split(' ')
    )

    private val dictLock = Any()
    private val nextWordLock = Any()
    private val emojiLock = Any()

    @Volatile private var dictLoaded = false
    @Volatile private var burmeseWords: Array<String> = emptyArray()
    @Volatile private var burmeseCorrections: Map<String, List<String>> = emptyMap()

    @Volatile private var nextWordLoaded = false
    @Volatile private var englishNextCorpus: Map<String, List<String>> = emptyMap()

    @Volatile private var emojiLoaded = false
    @Volatile private var emojiEntries: List<EmojiEntry> = emptyList()

    private val burmeseNextWords: Map<String, List<String>> = mapOf(
        "မင်္ဂလာပါ" to listOf("နေကောင်းလား"),
        "ဟုတ်ကဲ့" to listOf("ကျေးဇူးတင်ပါတယ်"),
        "မနက်ဖြန်" to listOf("ပြန်တွေ့မယ်"),
        "နောက်မှ" to listOf("ပြန်ခေါ်မယ်", "ပြန်တွေ့မယ်")
    )

    private val englishPreferredPhrases: Map<String, List<String>> by lazy {
        val raw = listOf(
            "hello there", "hello again", "hi there", "hey there", "happy birthday",
            "good night", "good luck", "how are you", "on my way", "see you soon",
            "see you tomorrow", "be right back", "looking forward to", "for your help",
            "for your time", "nice to meet", "have a good", "have a nice", "i love you"
        )
        val map = HashMap<String, MutableList<String>>()
        for (phrase in raw) {
            val parts = phrase.split(' ')
            if (parts.size < 2) continue
            val key = parts.dropLast(1).joinToString(" ")
            val next = parts.last()
            val list = map.getOrPut(key) { ArrayList() }
            if (!list.contains(next)) list.add(next)
        }
        map
    }

    /** Background warm-up (Burmese dict + English next-word; emoji loads only when searched). */
    fun preloadAsync(context: Context) {
        val appCtx = context.applicationContext
        if (dictLoaded && nextWordLoaded) return
        Thread({
            ensureBurmeseDictLoaded(appCtx)
            ensureEnglishNextLoaded(appCtx)
        }, "smboard-dict-preload").apply {
            isDaemon = true
            start()
        }
    }

    // -------------------------------------------------------------------------
    // 1. Burmese Dictionary & Prefix / Tail Completions (41,113+ words)
    // -------------------------------------------------------------------------

    fun suggestBurmesePrefix(context: Context, prefix: String, maxResults: Int = 6): List<WordMatch> {
        val clean = prefix.trim()
        if (clean.isEmpty() || maxResults <= 0) return emptyList()
        ensureBurmeseDictLoaded(context.applicationContext)
        return findBurmeseMatches(clean, maxResults)
    }

    /**
     * Finds Burmese suggestions from text right before cursor (works even without spaces).
     * [WordMatch.matchedPrefix] holds the exact trailing slice to replace on tap.
     */
    fun suggestBurmeseForTextBeforeCursor(
        context: Context,
        textBeforeCursor: CharSequence?,
        maxResults: Int = 6
    ): List<WordMatch> {
        if (textBeforeCursor.isNullOrEmpty() || maxResults <= 0) return emptyList()
        val tail = extractBurmeseTail(textBeforeCursor)
        if (tail.isEmpty()) return emptyList()
        ensureBurmeseDictLoaded(context.applicationContext)

        val fullMatches = findBurmeseMatches(tail, maxResults)
        if (fullMatches.isNotEmpty()) return fullMatches

        val starts = collectSyllableStarts(tail)
        for (start in starts) {
            if (start == 0) continue
            val slice = tail.substring(start)
            if (slice.length < 2) break
            val matches = findBurmeseMatches(slice, maxResults)
            if (matches.isNotEmpty()) return matches
        }
        return emptyList()
    }

    fun isKnownBurmeseWord(context: Context, word: String): Boolean {
        if (word.isEmpty()) return false
        ensureBurmeseDictLoaded(context.applicationContext)
        return Arrays.binarySearch(burmeseWords, word) >= 0
    }

    private fun findBurmeseMatches(prefix: String, maxResults: Int): List<WordMatch> {
        val results = ArrayList<WordMatch>(maxResults)
        val seen = HashSet<String>(maxResults * 2)

        burmeseCorrections[prefix]?.forEach { fix ->
            if (fix != prefix && seen.add(fix)) {
                results.add(WordMatch(word = fix, matchedPrefix = prefix, isCorrection = true))
                if (results.size >= maxResults) return results
            }
        }

        val words = burmeseWords
        if (words.isEmpty()) return results
        val rawIdx = Arrays.binarySearch(words, prefix)
        var idx = if (rawIdx >= 0) rawIdx else -rawIdx - 1

        val candidates = ArrayList<String>(64)
        var scanned = 0
        while (idx < words.size && scanned < MAX_PREFIX_SCAN) {
            val w = words[idx]
            if (!w.startsWith(prefix)) break
            if (w != prefix && !seen.contains(w)) {
                candidates.add(w)
            }
            idx++
            scanned++
        }

        // Prefer shorter everyday words over long compound entries
        candidates.sortWith(compareBy<String> { it.length }.thenBy { it })
        for (w in candidates) {
            if (seen.add(w)) {
                results.add(WordMatch(word = w, matchedPrefix = prefix, isCorrection = false))
                if (results.size >= maxResults) break
            }
        }
        return results
    }

    private fun extractBurmeseTail(text: CharSequence): String {
        val end = text.length
        var start = end
        val limit = maxOf(0, end - MAX_TAIL_CHARS)
        while (start > limit && isBurmeseWordChar(text[start - 1])) {
            start--
        }
        return if (start < end) text.subSequence(start, end).toString() else ""
    }

    private fun isBurmeseWordChar(c: Char): Boolean {
        val code = c.code
        // Exclude Myanmar digits (U+1040..U+1049) and punctuation (U+104A, U+104B)
        if (code in 0x1040..0x104B) return false
        return (code in 0x1000..0x109F) || (code in 0xAA60..0xAA7F) || (code in 0xA9E0..0xA9FF)
    }

    private fun collectSyllableStarts(s: String): List<Int> {
        val out = ArrayList<Int>(s.length)
        for (i in s.indices) {
            val code = s[i].code
            val isStarter = (code in 0x1000..0x102A) || code == 0x103F || code == 0x104E
            if (!isStarter) continue
            if (i > 0 && s[i - 1].code == 0x1039) continue // stacked consonant after virama
            if (i + 1 < s.length && s[i + 1].code == 0x103A) continue // killed final consonant
            out.add(i)
        }
        return out
    }

    private fun ensureBurmeseDictLoaded(appCtx: Context) {
        if (dictLoaded) return
        synchronized(dictLock) {
            if (dictLoaded) return
            val exclusions = HashSet<String>()
            readAssetLines(appCtx, "$DIR/exclusions.txt") { line ->
                if (line.isNotEmpty() && !line.startsWith("#")) exclusions.add(line)
            }

            val wordSet = HashSet<String>(45_000)
            readAssetLines(appCtx, "$DIR/BurmeseWords.txt") { line ->
                if (line.isNotEmpty() && !exclusions.contains(line)) wordSet.add(line)
            }
            readAssetLines(appCtx, "$DIR/additions.txt") { line ->
                if (line.isNotEmpty() && !line.startsWith("#") && !exclusions.contains(line)) {
                    wordSet.add(line)
                }
            }

            val sorted = wordSet.toTypedArray()
            Arrays.sort(sorted)
            burmeseWords = sorted

            val corrMap = HashMap<String, MutableList<String>>()
            readAssetLines(appCtx, "$DIR/corrections.tsv") { line ->
                if (line.isEmpty() || line.startsWith("#")) return@readAssetLines
                val cols = line.split('\t')
                if (cols.size >= 2) {
                    val wrong = cols[0].trim()
                    if (wrong.isNotEmpty()) {
                        val list = corrMap.getOrPut(wrong) { ArrayList() }
                        for (i in 1 until cols.size) {
                            val right = cols[i].trim()
                            if (right.isNotEmpty() && !list.contains(right)) list.add(right)
                        }
                    }
                }
            }
            burmeseCorrections = corrMap
            dictLoaded = true
        }
    }

    // -------------------------------------------------------------------------
    // 2. Next-Word Predictions (Burmese & English)
    // -------------------------------------------------------------------------

    fun suggestBurmeseNextWords(lastWord: String?, maxResults: Int = 3): List<String> {
        val key = lastWord?.trim().orEmpty()
        if (key.isEmpty() || maxResults <= 0) return emptyList()
        return burmeseNextWords[key]?.take(maxResults) ?: emptyList()
    }

    fun suggestEnglishNextWords(
        context: Context,
        lastWord: String?,
        previousWord: String? = null,
        shift: Boolean = false,
        allCaps: Boolean = false,
        maxResults: Int = 3
    ): List<String> {
        val last = normalizeEnglishKey(lastWord)
        if (last.isEmpty() || maxResults <= 0) return emptyList()
        val prev = normalizeEnglishKey(previousWord).takeIf { it.isNotEmpty() }

        ensureEnglishNextLoaded(context.applicationContext)

        val keys = if (prev != null) listOf("$prev $last", last) else listOf(last)
        for (key in keys) {
            val preferred = englishPreferredPhrases[key].orEmpty()
            val fromCorpus = englishNextCorpus[key].orEmpty()
            if (preferred.isEmpty() && fromCorpus.isEmpty()) continue

            val combined = ArrayList<String>(maxResults)
            for (w in preferred) {
                if (!combined.contains(w)) {
                    combined.add(w)
                    if (combined.size >= maxResults) break
                }
            }
            if (combined.size < maxResults) {
                for (w in fromCorpus) {
                    if (!combined.contains(w)) {
                        combined.add(w)
                        if (combined.size >= maxResults) break
                    }
                }
            }
            if (combined.isNotEmpty()) {
                return combined.map { word ->
                    when {
                        allCaps -> word.uppercase(Locale.ROOT)
                        shift -> word.replaceFirstChar { it.uppercase(Locale.ROOT) }
                        else -> word
                    }
                }
            }
        }
        return emptyList()
    }

    private fun normalizeEnglishKey(raw: String?): String {
        if (raw.isNullOrBlank()) return ""
        return raw.trim()
            .replace('\u2019', '\'')
            .replace('\u2018', '\'')
            .lowercase(Locale.ROOT)
    }

    private fun ensureEnglishNextLoaded(appCtx: Context) {
        if (nextWordLoaded) return
        synchronized(nextWordLock) {
            if (nextWordLoaded) return
            val map = HashMap<String, List<String>>(5_000)
            readAssetLines(appCtx, "$DIR/EnglishNextWords.tsv") { line ->
                if (line.isEmpty()) return@readAssetLines
                val cols = line.split('\t')
                if (cols.size >= 2) {
                    val key = cols[0].trim()
                    if (key.isNotEmpty()) {
                        map[key] = cols.drop(1).map { it.trim() }.filter { it.isNotEmpty() }
                    }
                }
            }
            englishNextCorpus = map
            nextWordLoaded = true
        }
    }

    // -------------------------------------------------------------------------
    // 3. Inline Arithmetic Calculator (ASCII & Myanmar digits ၀-၉)
    // -------------------------------------------------------------------------

    fun evaluateInlineCalculation(textBeforeCursor: CharSequence?): CalcMatch? {
        if (textBeforeCursor.isNullOrEmpty()) return null
        val len = textBeforeCursor.length
        if (textBeforeCursor[len - 1].isWhitespace()) return null

        val limit = maxOf(0, len - MAX_EXPR_CHARS)
        var start = len
        while (start > limit && isCalcChar(textBeforeCursor[start - 1])) {
            start--
        }
        if (start >= len) return null

        val raw = textBeforeCursor.subSequence(start, len).toString()
        val expr = trimBeforeAdjacentValues(raw).trimStart()
        if (expr.isEmpty()) return null

        val hasTrailingEquals = expr.endsWith("=")
        val bodyRaw = if (hasTrailingEquals) expr.dropLast(1).trimEnd() else expr
        if (bodyRaw.isEmpty() || bodyRaw.contains('=')) return null

        var hasMyanmarDigits = false
        var hasAsciiDigits = false
        val normalized = StringBuilder(bodyRaw.length)
        for (c in bodyRaw) {
            when {
                c in '\u1040'..'\u1049' -> {
                    hasMyanmarDigits = true
                    normalized.append(('0'.code + (c.code - 0x1040)).toChar())
                }
                c in '0'..'9' -> {
                    hasAsciiDigits = true
                    normalized.append(c)
                }
                c == '×' || c == '✕' -> normalized.append('*')
                c == '÷' -> normalized.append('/')
                c == '−' || c == '–' -> normalized.append('-')
                c == ',' || c == ' ' -> {}
                else -> normalized.append(c)
            }
        }
        val clean = normalized.toString()
        if (clean.isEmpty()) return null

        // Skip phone numbers (09-123456) and dates (2026-06-12) unless '=' is typed
        if (!hasTrailingEquals && looksLikePhoneOrDate(clean)) return null

        val parser = ArithmeticParser(clean)
        val value = parser.parse() ?: return null
        if (!parser.hasBinaryOp && !(parser.hasPercentOp && hasTrailingEquals)) return null
        if (value.abs() > MAX_RESULT_ABS) return null

        val formatted = formatNumber(value)
        val myanmarFormatted = if (hasMyanmarDigits && !hasAsciiDigits) toMyanmarDigits(formatted) else null
        return CalcMatch(
            expression = expr,
            result = formatted,
            myanmarResult = myanmarFormatted,
            hasTrailingEquals = hasTrailingEquals
        )
    }

    /** Prevents "2026 10+5" from merging into "202610+5"; keeps only "10+5". */
    private fun trimBeforeAdjacentValues(raw: String): String {
        var i = raw.length - 1
        while (i >= 0) {
            if (raw[i] == ' ') {
                var r = i + 1
                while (r < raw.length && raw[r] == ' ') r++
                var l = i - 1
                while (l >= 0 && raw[l] == ' ') l--
                if (l >= 0 && r < raw.length && isValueEnd(raw[l]) && isValueStart(raw[r])) {
                    return raw.substring(r)
                }
                i = l
            } else {
                i--
            }
        }
        return raw
    }

    private fun isValueEnd(c: Char): Boolean =
        c in '0'..'9' || c in '\u1040'..'\u1049' || c == ')' || c == '%'

    private fun isValueStart(c: Char): Boolean =
        c in '0'..'9' || c in '\u1040'..'\u1049' || c == '(' || c == '.'

    private fun isCalcChar(c: Char): Boolean =
        c in '0'..'9' || c in '\u1040'..'\u1049' ||
            c == '+' || c == '-' || c == '−' || c == '–' ||
            c == '*' || c == '×' || c == '✕' ||
            c == '/' || c == '÷' || c == '%' ||
            c == '.' || c == ',' || c == '(' || c == ')' ||
            c == '=' || c == ' '

    private fun looksLikePhoneOrDate(clean: String): Boolean {
        for (i in clean.indices) {
            if (clean[i] == '0' && (i == 0 || (clean[i - 1] !in '0'..'9' && clean[i - 1] != '.'))) {
                if (i + 1 < clean.length && clean[i + 1] in '0'..'9') return true
            }
        }
        return false
    }

    private fun formatNumber(value: BigDecimal): String {
        if (value.compareTo(BigDecimal.ZERO) == 0) return "0"
        val rounded = if (value.scale() > 6) value.setScale(6, RoundingMode.HALF_UP) else value
        val stripped = rounded.stripTrailingZeros()
        return if (stripped.compareTo(BigDecimal.ZERO) == 0) "0" else stripped.toPlainString()
    }

    private fun toMyanmarDigits(ascii: String): String {
        val sb = StringBuilder(ascii.length)
        for (c in ascii) {
            if (c in '0'..'9') sb.append((0x1040 + (c.code - '0'.code)).toChar()) else sb.append(c)
        }
        return sb.toString()
    }

    private class ArithmeticParser(private val s: String) {
        private var pos = 0
        private var depth = 0
        var hasBinaryOp = false
        var hasPercentOp = false

        fun parse(): BigDecimal? = try {
            val res = parseAddSub() ?: return null
            if (pos != s.length) null else res
        } catch (_: Exception) {
            null
        }

        private fun parseAddSub(): BigDecimal? {
            var left = parseMulDiv() ?: return null
            while (pos < s.length) {
                val op = s[pos]
                if (op != '+' && op != '-') break
                pos++
                val right = parseMulDiv() ?: return null
                hasBinaryOp = true
                left = if (op == '+') left.add(right, MATH_CTX) else left.subtract(right, MATH_CTX)
            }
            return left
        }

        private fun parseMulDiv(): BigDecimal? {
            var left = parseUnary() ?: return null
            while (pos < s.length) {
                val op = s[pos]
                if (op != '*' && op != '/') break
                pos++
                val right = parseUnary() ?: return null
                hasBinaryOp = true
                left = if (op == '*') {
                    left.multiply(right, MATH_CTX)
                } else {
                    if (right.compareTo(BigDecimal.ZERO) == 0) return null
                    left.divide(right, MATH_CTX)
                }
            }
            return left
        }

        private fun parseUnary(): BigDecimal? {
            if (pos >= s.length) return null
            return when (s[pos]) {
                '+' -> {
                    pos++
                    parseUnary()
                }
                '-' -> {
                    pos++
                    parseUnary()?.negate()
                }
                else -> parsePostfix()
            }
        }

        private fun parsePostfix(): BigDecimal? {
            var value = parsePrimary() ?: return null
            while (pos < s.length && s[pos] == '%') {
                pos++
                hasPercentOp = true
                value = value.divide(BigDecimal(100), MATH_CTX)
            }
            return value
        }

        private fun parsePrimary(): BigDecimal? {
            if (pos >= s.length) return null
            if (s[pos] == '(') {
                if (++depth > 16) return null
                pos++
                val inner = parseAddSub() ?: return null
                if (pos >= s.length || s[pos] != ')') return null
                pos++
                depth--
                return inner
            }
            val start = pos
            var hasDigit = false
            var hasDot = false
            while (pos < s.length) {
                val c = s[pos]
                when {
                    c in '0'..'9' -> {
                        hasDigit = true
                        pos++
                    }
                    c == '.' && !hasDot -> {
                        hasDot = true
                        pos++
                    }
                    else -> break
                }
            }
            if (!hasDigit) return null
            return BigDecimal(s.substring(start, pos))
        }
    }

    // -------------------------------------------------------------------------
    // 4. Bilingual Emoji Search (English + Myanmar via Emoji.tsv)
    // -------------------------------------------------------------------------

    // Common Myanglish words -> English keywords used in Emoji.tsv, so emoji
    // search also works when typing Burmese in Latin letters.
    private val myanglishEmojiAliases: Map<String, List<String>> = mapOf(
        "pyone" to listOf("smile"), "pyon" to listOf("smile"),
        "yee" to listOf("laugh"), "yi" to listOf("laugh"),
        "chit" to listOf("love", "heart"), "achit" to listOf("love", "heart"),
        "athel" to listOf("heart"),
        "pyaw" to listOf("happy"), "wannae" to listOf("sad"), "wan" to listOf("sad"),
        "deitha" to listOf("angry"), "kyauk" to listOf("fear"),
        "kyaung" to listOf("cat"), "khway" to listOf("dog"), "khwe" to listOf("dog"),
        "nga" to listOf("fish"), "ngar" to listOf("fish"), "hnget" to listOf("bird"),
        "pan" to listOf("flower"), "nay" to listOf("sun", "day"), "la" to listOf("moon"),
        "kyal" to listOf("star"), "kye" to listOf("star"),
        "yay" to listOf("water"), "mee" to listOf("fire"), "htee" to listOf("umbrella"),
        "aein" to listOf("house"), "eain" to listOf("house"), "kar" to listOf("car"),
        "thinbaw" to listOf("ship"), "htamin" to listOf("rice"),
        "moe" to listOf("rain"), "hnin" to listOf("snow"), "lay" to listOf("wind"),
        "myetlone" to listOf("eye"), "nar" to listOf("ear"),
        "hnakhaung" to listOf("nose"), "let" to listOf("hand"), "lak" to listOf("hand"),
        "ngwe" to listOf("money"), "shwe" to listOf("gold"), "sein" to listOf("diamond"),
        "thachin" to listOf("music"), "yokeshin" to listOf("movie"),
        "kyezu" to listOf("pray", "thanks"), "aye" to listOf("cold"), "pu" to listOf("hot"),
        "hla" to listOf("flower"), "lha" to listOf("flower")
    )

    /** Removes skin-tone modifiers (U+1F3FB..U+1F3FF), leaving the neutral emoji. */
    fun stripEmojiSkinTones(emoji: String): String {
        if (emoji.none { it.code in 0xDFFB..0xDFFF }) return emoji
        // tone modifiers are surrogate pairs D83C DFFB..DFFF; drop both halves
        val sb = StringBuilder(emoji.length)
        var i = 0
        while (i < emoji.length) {
            val c = emoji[i]
            if (c.code == 0xD83C && i + 1 < emoji.length && emoji[i + 1].code in 0xDFFB..0xDFFF) {
                i += 2
            } else {
                sb.append(c)
                i++
            }
        }
        return sb.toString()
    }

    fun searchEmojis(context: Context, query: String, maxResults: Int = 60): List<String> {
        // drop punctuation users may type around a word (":smile:", "ပြုံး။")
        val clean = query.trim().lowercase(Locale.ROOT)
            .replace(Regex("[\\p{Punct}၊။]+"), " ")
            .replace(Regex("\\s+"), " ").trim()
        if (clean.isEmpty() || maxResults <= 0) return emptyList()
        ensureEmojiLoaded(context.applicationContext)

        val tokens = clean.split(' ').filter { it.isNotEmpty() }
        if (tokens.isEmpty()) return emptyList()
        // each token may also match via its Myanglish alias keywords (slightly lower score)
        val tokenOptions: List<List<Pair<String, Float>>> = tokens.map { token ->
            listOf(token to 1f) + (myanglishEmojiAliases[token]?.map { it to 0.9f } ?: emptyList())
        }
        val compactQuery = clean.replace(" ", "")

        val scored = ArrayList<Pair<String, Float>>(64)
        for (entry in emojiEntries) {
            var totalScore = 0f
            var matchedAll = true
            for (options in tokenOptions) {
                var best = 0f
                for ((token, factor) in options) {
                    var s = when {
                        entry.nameLower == token -> 100f
                        entry.nameLower.startsWith(token) -> 60f
                        entry.nameWords.contains(token) -> 80f
                        entry.nameLower.contains(token) -> 25f
                        else -> 0f
                    }
                    if (s < 100f) {
                        for (kw in entry.keywords) {
                            val ks = when {
                                kw == token -> 100f
                                kw.startsWith(token) -> 55f
                                kw.contains(token) -> 20f
                                else -> 0f
                            }
                            if (ks > s) s = ks
                            if (s >= 100f) break
                        }
                    }
                    // Burmese is often typed without spaces: also try space-free forms
                    if (s == 0f && token.length >= 2) {
                        if (entry.nameCompact.contains(token)) s = 30f
                        else if (entry.keywordsCompact.any { it.contains(token) }) s = 22f
                    }
                    s *= factor
                    if (s > best) best = s
                    if (best >= 100f) break
                }
                if (best == 0f) {
                    matchedAll = false
                    break
                }
                totalScore += best
            }
            // whole query typed as one space-free phrase matching a keyword phrase
            if (!matchedAll && compactQuery.length >= 3 &&
                (entry.nameCompact.contains(compactQuery) ||
                    entry.keywordsCompact.any { it.contains(compactQuery) })
            ) {
                matchedAll = true
                totalScore = 45f
            }
            if (matchedAll) {
                scored.add(entry.emoji to (totalScore + entry.weight * 10f))
            }
        }

        scored.sortByDescending { it.second }
        val result = ArrayList<String>(minOf(maxResults, scored.size))
        // Emoji.tsv lists every skin-tone variant as its own row; collapse them
        // to one result per emoji (callers apply the default tone / long-press variants)
        val seen = HashSet<String>(maxResults * 2)
        for ((emoji, _) in scored) {
            if (seen.add(stripEmojiSkinTones(emoji).replace("\uFE0F", ""))) {
                result.add(emoji)
                if (result.size >= maxResults) break
            }
        }
        return result
    }

    private fun ensureEmojiLoaded(appCtx: Context) {
        if (emojiLoaded) return
        synchronized(emojiLock) {
            if (emojiLoaded) return
            val list = ArrayList<EmojiEntry>(4_000)
            readAssetLines(appCtx, "$DIR/Emoji.tsv") { line ->
                if (line.isEmpty()) return@readAssetLines
                val cols = line.split('\t')
                if (cols.size < 4) return@readAssetLines
                val emoji = cols[1].trim()
                if (emoji.isEmpty()) return@readAssetLines
                val nameLower = cols[2].trim().lowercase(Locale.ROOT)
                val keywords = cols[3]
                    .split('|')
                    .map { it.trim().lowercase(Locale.ROOT) }
                    .filter { it.isNotEmpty() }
                val weight = cols.getOrNull(4)?.trim()?.toFloatOrNull() ?: 0.5f
                list.add(EmojiEntry(emoji, nameLower, keywords, weight))
            }
            emojiEntries = list
            emojiLoaded = true
        }
    }

    private inline fun readAssetLines(appCtx: Context, path: String, onLine: (String) -> Unit) {
        try {
            appCtx.assets.open(path).use { stream ->
                BufferedReader(InputStreamReader(stream, Charsets.UTF_8)).use { reader ->
                    var line = reader.readLine()
                    while (line != null) {
                        onLine(line.trim())
                        line = reader.readLine()
                    }
                }
            }
        } catch (_: Exception) {
            // Degrade gracefully without crashing IME
        }
    }
}
