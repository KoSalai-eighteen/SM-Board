package helium314.keyboard.latin.suggestions

import android.content.Context
import android.os.SystemClock
import helium314.keyboard.keyboard.Keyboard
import helium314.keyboard.latin.InputStyle
import helium314.keyboard.latin.NgramContext
import helium314.keyboard.latin.WordComposer
import helium314.keyboard.latin.common.InputPointers
import helium314.keyboard.latin.dictionary.Dictionary
import helium314.keyboard.latin.settings.Defaults
import helium314.keyboard.latin.settings.Settings
import helium314.keyboard.latin.utils.prefs
import java.util.Locale
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * Built-in Pure-Kotlin Offline Geometric Swipe Decoder (SHARK2-inspired)
 * Supports English, Myanglish (Dedicated + Toggle), and Myanmar (3-row & 4-row)
 * with zero external native .so dependencies.
 */
object SMBoardSwipeEngine {

    private enum class Mode { ENGLISH, MYANGLISH, MYANMAR }

    private data class KeyPoint(val id: Int, val x: Float, val y: Float)

    private class SwipeEntry(
        val displayWord: String,
        val keys: IntArray,      // deduplicated sequence of key IDs along the keyboard
        val freqBonus: Float,
        val keyLen: Float,       // polyline length in key-width units
        val latinKey: String? = null
    )

    private class LayoutIndex(
        val cacheKey: String,
        val keyWidth: Float,
        val keyXs: FloatArray,
        val keyYs: FloatArray,
        val keyCount: Int,
        val buckets: HashMap<Int, ArrayList<SwipeEntry>> // (startKeyId shl 8) or endKeyId -> entries
    )

    @Volatile private var enLoaded = false
    @Volatile private var myLoaded = false
    @Volatile private var mlLoaded = false
    @Volatile private var shiftMapLoaded = false

    private var enVocab: List<Pair<String, Float>> = emptyList()
    private var myVocab: List<Pair<String, Float>> = emptyList()
    private var mlVocab: List<Triple<String, String, Float>> = emptyList() // (asciiKey, burmese, freq)
    private var shiftMap3Row: Map<String, String> = emptyMap()
    private var shiftMap4Row: Map<String, String> = emptyMap()
    private var shiftMapTtStyle: Map<String, String> = emptyMap()

    private val indexLock = Any()
    @Volatile private var cachedIndex: LayoutIndex? = null
    @Volatile private var lastUpdateMs: Long = 0L

    fun preloadAsync(context: Context) {
        val app = context.applicationContext
        Thread {
            ensureShiftMaps(app)
            ensureEnVocab(app)
            ensureMyVocab(app)
            ensureMlVocab(app)
        }.start()
    }

    @JvmStatic
    fun decodeBatch(
        context: Context,
        composer: WordComposer,
        keyboard: Keyboard?,
        textBeforeCursor: CharSequence?,
        ngramContext: NgramContext?,
        inputStyle: InputStyle,
        sequenceNumber: Int
    ): SuggestedWords {
        if (keyboard == null) return SuggestedWords.emptyBatchInstance
        val pointers: InputPointers = composer.inputPointers ?: return SuggestedWords.emptyBatchInstance

        // Throttle live UPDATE_BATCH slightly for buttery-smooth preview
        if (inputStyle == InputStyle.UPDATE_BATCH) {
            val now = SystemClock.uptimeMillis()
            if (now - lastUpdateMs < 55L) {
                return SuggestedWords.emptyBatchInstance
            }
            lastUpdateMs = now
        }

        // Thread-safe snapshot of pointer coordinates
        val rawSize = pointers.pointerSize
        val rawXs = pointers.xCoordinates
        val rawYs = pointers.yCoordinates
        val nRaw = min(rawSize, min(rawXs.size, rawYs.size))
        if (nRaw < 2) return SuggestedWords.emptyBatchInstance

        val xs = FloatArray(nRaw)
        val ys = FloatArray(nRaw)
        for (i in 0 until nRaw) {
            xs[i] = rawXs[i].toFloat()
            ys[i] = rawYs[i].toFloat()
        }

        val mode = detectMode(context, keyboard)
        val idx = getOrBuildIndex(context, keyboard, mode) ?: return SuggestedWords.emptyBatchInstance
        val kw = idx.keyWidth.coerceAtLeast(1f)

        // Filter tiny micro-drags
        val cleanX = FloatArray(nRaw)
        val cleanY = FloatArray(nRaw)
        var cLen = 0
        var totalDist = 0f
        for (i in 0 until nRaw) {
            val px = xs[i] / kw
            val py = ys[i] / kw
            if (cLen == 0) {
                cleanX[0] = px; cleanY[0] = py; cLen = 1
            } else {
                val d = hypot(px - cleanX[cLen - 1], py - cleanY[cLen - 1])
                if (d >= 0.08f) {
                    cleanX[cLen] = px; cleanY[cLen] = py; cLen++
                    totalDist += d
                }
            }
        }
        if (cLen < 2 || totalDist < 0.50f) return SuggestedWords.emptyBatchInstance

        val isTail = (inputStyle == InputStyle.TAIL_BATCH)
        val samples = if (isTail) 20 else 12
        val ux = FloatArray(samples)
        val uy = FloatArray(samples)
        resamplePath(cleanX, cleanY, cLen, totalDist, samples, ux, uy)

        val sx = FloatArray(samples)
        val sy = FloatArray(samples)
        normalizeShape(ux, uy, samples, sx, sy)

        val startX = ux[0]; val startY = uy[0]
        val endX = ux[samples - 1]; val endY = uy[samples - 1]

        val maxNear = if (isTail) 4 else 3
        val nearStart = findNearestKeys(idx, startX, startY, maxNear, 1.85f)
        val nearEnd = findNearestKeys(idx, endX, endY, maxNear, 1.85f)
        if (nearStart.isEmpty() || nearEnd.isEmpty()) return SuggestedWords.emptyBatchInstance

        val rejected = composer.rejectedBatchModeSuggestion
        val prevMm = if (mode == Mode.MYANGLISH) extractPrevBurmeseTail(textBeforeCursor) else null

        // Reusable scratch buffers for candidate resampling
        val cx = FloatArray(samples)
        val cy = FloatArray(samples)
        val csx = FloatArray(samples)
        val csy = FloatArray(samples)
        val candPtsX = FloatArray(32)
        val candPtsY = FloatArray(32)

        // Keep top 6 unique display words with best (lowest) score
        val bestMap = HashMap<String, Float>(32)
        val latinFallback = HashMap<String, Float>(8)

        val minPathLen = max(0.2f, totalDist * 0.38f - 1.4f)
        val maxPathLen = totalDist * 2.35f + 2.2f

        for (sKey in nearStart) {
            val sDist = hypot(startX - idx.keyXs[sKey], startY - idx.keyYs[sKey])
            for (eKey in nearEnd) {
                val bucket = idx.buckets[(sKey shl 8) or eKey] ?: continue
                val eDist = hypot(endX - idx.keyXs[eKey], endY - idx.keyYs[eKey])
                val anchorCost = (sDist + eDist) * 0.85f

                for (bIdx in 0 until bucket.size) {
                    val entry = bucket[bIdx]
                    if (entry.keyLen < minPathLen || entry.keyLen > maxPathLen) continue
                    val kCount = entry.keys.size
                    if (kCount == 0 || kCount > 32) continue

                    for (k in 0 until kCount) {
                        val kid = entry.keys[k]
                        candPtsX[k] = idx.keyXs[kid]
                        candPtsY[k] = idx.keyYs[kid]
                    }
                    resamplePath(candPtsX, candPtsY, kCount, entry.keyLen, samples, cx, cy)

                    // Location channel distance
                    var locSum = 0f
                    for (t in 0 until samples) {
                        val dx = ux[t] - cx[t]
                        val dy = uy[t] - cy[t]
                        locSum += sqrt(dx * dx + dy * dy)
                    }
                    val locCost = locSum / samples

                    // Shape channel distance
                    var shapeCost = 0f
                    if (kCount >= 3) {
                        normalizeShape(cx, cy, samples, csx, csy)
                        var shSum = 0f
                        for (t in 0 until samples) {
                            val dx = sx[t] - csx[t]
                            val dy = sy[t] - csy[t]
                            shSum += sqrt(dx * dx + dy * dy)
                        }
                        shapeCost = (shSum / samples) * 0.55f
                    }

                    // Subtle penalty if every middle key of candidate is far from the user's path
                    var missPenalty = 0f
                    if (kCount >= 3) {
                        var missed = 0
                        for (k in 1 until kCount - 1) {
                            val kx = candPtsX[k]; val ky = candPtsY[k]
                            var minD = 99f
                            for (t in 0 until samples) {
                                val dx = ux[t] - kx; val dy = uy[t] - ky
                                val d2 = dx * dx + dy * dy
                                if (d2 < minD) minD = d2
                            }
                            if (minD > 1.85f * 1.85f) missed++
                        }
                        missPenalty = missed * 0.55f
                    }

                    var cost = locCost + shapeCost + anchorCost + missPenalty - entry.freqBonus
                    if (rejected != null && entry.displayWord.equals(rejected, ignoreCase = true)) {
                        cost += 1.6f
                    }
                    if (cost > 4.2f) continue

                    val prevScore = bestMap[entry.displayWord]
                    if (prevScore == null || cost < prevScore) {
                        bestMap[entry.displayWord] = cost
                    }
                    if (mode == Mode.MYANGLISH && entry.latinKey != null) {
                        val pl = latinFallback[entry.latinKey]
                        if (pl == null || cost < pl) latinFallback[entry.latinKey] = cost
                    }
                }
            }
        }

        if (bestMap.isEmpty()) return SuggestedWords.emptyBatchInstance

        // For Myanglish mode, enrich top matched Latin key with context-aware Burmese candidates
        val ranked = bestMap.entries.sortedBy { it.value }.take(if (isTail) 5 else 3)
        val outWords = LinkedHashSet<String>(7)

        if (mode == Mode.MYANGLISH && !prevMm.isNullOrEmpty()) {
            val topLatin = latinFallback.entries.minByOrNull { it.value }?.key
            if (topLatin != null) {
                val ctxCands = SMBoardMyanglishEngine.suggest(context, topLatin, prevMm, maxResults = 3)
                for (w in ctxCands) outWords.add(w)
            }
        }

        val applyCap = (mode == Mode.ENGLISH) &&
            (composer.isAllUpperCase || (ngramContext?.isBeginningOfSentenceContext == true))
        val allCaps = (mode == Mode.ENGLISH) && composer.isAllUpperCase

        for ((w, _) in ranked) {
            val formatted = when {
                allCaps -> w.uppercase(Locale.US)
                applyCap -> w.replaceFirstChar { it.uppercaseChar() }
                else -> w
            }
            outWords.add(formatted)
            if (outWords.size >= 5) break
        }

        // In Myanglish mode, append best Latin word at the end so user can still pick English if intended
        if (mode == Mode.MYANGLISH && isTail) {
            latinFallback.entries.minByOrNull { it.value }?.key?.let { outWords.add(it) }
        }

        val list = ArrayList<SuggestedWordInfo>(outWords.size)
        var i = 0
        for (w in outWords) {
            list.add(
                SuggestedWordInfo(
                    w,
                    "",
                    SuggestedWordInfo.MAX_SCORE - 10 - i,
                    SuggestedWordInfo.KIND_COMPLETION,
                    Dictionary.DICTIONARY_HARDCODED,
                    SuggestedWordInfo.NOT_AN_INDEX,
                    SuggestedWordInfo.NOT_A_CONFIDENCE
                )
            )
            i++
        }

        return SuggestedWords(
            list,
            null,
            list[0],
            true,
            false,
            false,
            inputStyle,
            sequenceNumber
        )
    }

    private fun detectMode(context: Context, keyboard: Keyboard): Mode {
        if (SMBoardMyanglishHelper.isActive(context, keyboard)) return Mode.MYANGLISH
        if (keyboard.mId.locale.language == "my") return Mode.MYANMAR
        return Mode.ENGLISH
    }

    private fun getOrBuildIndex(context: Context, keyboard: Keyboard, mode: Mode): LayoutIndex? {
        val keys = keyboard.sortedKeys
        if (keys.isEmpty() || keyboard.mOccupiedWidth <= 0) return null
        val is4Row = context.prefs().getBoolean(Settings.PREF_MYANMAR_4ROW, Defaults.PREF_MYANMAR_4ROW)
        val layoutName = keyboard.mId.subtype.mainLayoutName
        val sampleLbl = keys.firstOrNull { !it.label.isNullOrEmpty() }?.label ?: ""
        val cacheKey = "${mode.name}:${keyboard.mId.locale}:$layoutName:$is4Row:${keyboard.mOccupiedWidth}x${keyboard.mOccupiedHeight}:$sampleLbl"

        val cur = cachedIndex
        if (cur != null && cur.cacheKey == cacheKey) return cur

        val app = context.applicationContext
        ensureShiftMaps(app)
        when (mode) {
            Mode.ENGLISH -> ensureEnVocab(app)
            Mode.MYANGLISH -> ensureMlVocab(app)
            Mode.MYANMAR -> ensureMyVocab(app)
        }

        synchronized(indexLock) {
            val again = cachedIndex
            if (again != null && again.cacheKey == cacheKey) return again

            val keyWidth = (keyboard.mOccupiedWidth / 10f).coerceAtLeast(16f)
            val charToId = HashMap<String, Int>(96)
            val xsList = ArrayList<Float>(64)
            val ysList = ArrayList<Float>(64)

            for (k in keys) {
                val rawText = when {
                    !k.outputText.isNullOrEmpty() -> k.outputText
                    !k.label.isNullOrEmpty() -> k.label
                    k.code > 32 -> String(Character.toChars(k.code))
                    else -> null
                } ?: continue
                val norm = if (mode == Mode.MYANMAR) rawText else rawText.lowercase(Locale.US)
                if (norm.length > 3) continue
                // Skip non-letter keys (space, enter, shift, digits on Latin)
                if (mode != Mode.MYANMAR && !(norm.length == 1 && norm[0] in 'a'..'z')) continue
                if (mode == Mode.MYANMAR && !containsMmChar(norm)) continue

                val cx = (k.x + k.width * 0.5f) / keyWidth
                val cy = (k.y + k.height * 0.5f) / keyWidth
                val id = xsList.size
                if (id >= 120) break
                xsList.add(cx)
                ysList.add(cy)
                charToId[norm] = id
                if (norm.length == 1) {
                    charToId[norm] = id
                } else {
                    // Also map individual chars of multi-char key if unmapped
                    for (ch in norm) {
                        val cs = ch.toString()
                        if (!charToId.containsKey(cs)) charToId[cs] = id
                    }
                }
            }

            // For Myanmar layout, map Shift & Popup chars onto their base key coordinates!
            if (mode == Mode.MYANMAR) {
                val smap = when {
                    layoutName == "myanmar_tt_style" -> shiftMapTtStyle
                    is4Row -> shiftMap4Row
                    else -> shiftMap3Row
                }
                for ((up, lo) in smap) {
                    val baseId = charToId[lo] ?: continue
                    if (!charToId.containsKey(up)) {
                        charToId[up] = baseId
                    }
                    if (up.length > 1) {
                        for (ch in up) {
                            val cs = ch.toString()
                            if (!charToId.containsKey(cs)) charToId[cs] = baseId
                        }
                    }
                }
            }

            val keyCount = xsList.size
            if (keyCount < 10) return null
            val keyXs = FloatArray(keyCount) { xsList[it] }
            val keyYs = FloatArray(keyCount) { ysList[it] }
            val buckets = HashMap<Int, ArrayList<SwipeEntry>>(1024)

            fun registerEntry(display: String, keySeq: IntArray, freqBonus: Float, latinKey: String? = null) {
                if (keySeq.size < 2) return
                var plen = 0f
                for (i in 1 until keySeq.size) {
                    plen += hypot(keyXs[keySeq[i]] - keyXs[keySeq[i - 1]], keyYs[keySeq[i]] - keyYs[keySeq[i - 1]])
                }
                if (plen < 0.25f) return
                val bKey = (keySeq[0] shl 8) or keySeq[keySeq.size - 1]
                val entry = SwipeEntry(display, keySeq, freqBonus, plen, latinKey)
                buckets.getOrPut(bKey) { ArrayList(16) }.add(entry)
            }

            when (mode) {
                Mode.ENGLISH -> {
                    for ((w, fb) in enVocab) {
                        val seq = toLatinKeySeq(w, charToId) ?: continue
                        registerEntry(w, seq, fb)
                    }
                }
                Mode.MYANGLISH -> {
                    // Include user custom shortcuts with highest priority
                    for ((k, v) in SMBoardMyanglishEngine.getCustomShortcuts(app)) {
                        val seq = toLatinKeySeq(k, charToId) ?: continue
                        registerEntry(v, seq, 0.72f, k)
                    }
                    for ((ascii, mm, fb) in mlVocab) {
                        val seq = toLatinKeySeq(ascii, charToId) ?: continue
                        registerEntry(mm, seq, fb, ascii)
                    }
                }
                Mode.MYANMAR -> {
                    for ((w, fb) in myVocab) {
                        val seq = toBurmeseKeySeq(w, charToId)
                        if (seq != null) registerEntry(w, seq, fb)
                        // Also add visual-order 'ေ' (U+1031 before consonant) variant for natural Myanmar swiping
                        if (w.indexOf('\u1031') >= 1) {
                            val vis = toVisualOrderE(w)
                            if (vis != w) {
                                val seqV = toBurmeseKeySeq(vis, charToId)
                                if (seqV != null) registerEntry(w, seqV, fb)
                            }
                        }
                    }
                }
            }

            val built = LayoutIndex(cacheKey, keyWidth, keyXs, keyYs, keyCount, buckets)
            cachedIndex = built
            return built
        }
    }

    private fun toLatinKeySeq(word: String, charToId: Map<String, Int>): IntArray? {
        val tmp = IntArray(word.length)
        var len = 0
        var prev = -1
        for (i in 0 until word.length) {
            val id = charToId[word[i].toString()] ?: return null
            if (id != prev) {
                tmp[len++] = id
                prev = id
            }
        }
        return if (len >= 2) tmp.copyOf(len) else null
    }

    private fun toBurmeseKeySeq(word: String, charToId: Map<String, Int>): IntArray? {
        val tmp = IntArray(word.length)
        var len = 0
        var prev = -1
        for (i in 0 until word.length) {
            val ch = word[i]
            // Skip virama (္) when swiping stacked consonants so user can glide smoothly
            if (ch == '\u1039') continue
            val id = charToId[ch.toString()] ?: continue
            if (id != prev) {
                tmp[len++] = id
                prev = id
            }
        }
        return if (len >= 2) tmp.copyOf(len) else null
    }

    private fun toVisualOrderE(word: String): String {
        val chars = word.toCharArray()
        val sb = StringBuilder(chars.size)
        var i = 0
        while (i < chars.size) {
            val c = chars[i]
            if (c in '\u1000'..'\u1021') {
                var j = i + 1
                while (j < chars.size && chars[j] in '\u103B'..'\u103E') j++
                if (j < chars.size && chars[j] == '\u1031') {
                    sb.append('\u1031')
                    for (k in i until j) sb.append(chars[k])
                    i = j + 1
                    continue
                }
            }
            sb.append(c)
            i++
        }
        return sb.toString()
    }

    private fun containsMmChar(s: String): Boolean {
        for (c in s) {
            if (c in '\u1000'..'\u109F') return true
        }
        return false
    }

    private fun findNearestKeys(idx: LayoutIndex, px: Float, py: Float, maxCount: Int, maxRadius: Float): IntArray {
        val bestIds = IntArray(maxCount) { -1 }
        val bestD = FloatArray(maxCount) { maxRadius }
        for (i in 0 until idx.keyCount) {
            val d = hypot(px - idx.keyXs[i], py - idx.keyYs[i])
            if (d >= bestD[maxCount - 1]) continue
            var pos = maxCount - 1
            while (pos > 0 && d < bestD[pos - 1]) {
                bestD[pos] = bestD[pos - 1]
                bestIds[pos] = bestIds[pos - 1]
                pos--
            }
            bestD[pos] = d
            bestIds[pos] = i
        }
        var cnt = 0
        while (cnt < maxCount && bestIds[cnt] >= 0) cnt++
        return bestIds.copyOf(cnt)
    }

    private fun resamplePath(
        inX: FloatArray, inY: FloatArray, count: Int, totalLen: Float,
        outN: Int, outX: FloatArray, outY: FloatArray
    ) {
        if (count <= 1 || totalLen <= 1e-4f) {
            for (i in 0 until outN) {
                outX[i] = inX[0]; outY[i] = inY[0]
            }
            return
        }
        outX[0] = inX[0]; outY[0] = inY[0]
        val step = totalLen / (outN - 1)
        var target = step
        var acc = 0f
        var seg = 0
        var outIdx = 1
        while (outIdx < outN - 1 && seg < count - 1) {
            val x0 = inX[seg]; val y0 = inY[seg]
            val x1 = inX[seg + 1]; val y1 = inY[seg + 1]
            val segLen = hypot(x1 - x0, y1 - y0)
            if (segLen < 1e-5f) {
                seg++
                continue
            }
            if (acc + segLen >= target) {
                val t = ((target - acc) / segLen).coerceIn(0f, 1f)
                outX[outIdx] = x0 + (x1 - x0) * t
                outY[outIdx] = y0 + (y1 - y0) * t
                outIdx++
                target += step
            } else {
                acc += segLen
                seg++
            }
        }
        while (outIdx < outN) {
            outX[outIdx] = inX[count - 1]
            outY[outIdx] = inY[count - 1]
            outIdx++
        }
    }

    private fun normalizeShape(inX: FloatArray, inY: FloatArray, n: Int, outX: FloatArray, outY: FloatArray) {
        var minX = inX[0]; var maxX = inX[0]
        var minY = inY[0]; var maxY = inY[0]
        var sumX = 0f; var sumY = 0f
        for (i in 0 until n) {
            val x = inX[i]; val y = inY[i]
            sumX += x; sumY += y
            if (x < minX) minX = x; if (x > maxX) maxX = x
            if (y < minY) minY = y; if (y > maxY) maxY = y
        }
        val cx = sumX / n
        val cy = sumY / n
        val scale = max(maxX - minX, maxY - minY).coerceAtLeast(0.5f)
        for (i in 0 until n) {
            outX[i] = (inX[i] - cx) / scale
            outY[i] = (inY[i] - cy) / scale
        }
    }

    private fun extractPrevBurmeseTail(text: CharSequence?): String? {
        if (text.isNullOrEmpty()) return null
        var end = text.length
        while (end > 0 && text[end - 1] == ' ') end--
        if (end == 0 || !MBoardSuggestionHelper.isBurmeseLetter(text[end - 1])) return null
        var start = end
        while (start > 0 && MBoardSuggestionHelper.isBurmeseLetter(text[start - 1]) && end - start < 8) start--
        return text.subSequence(start, end).toString()
    }

    private fun ensureShiftMaps(appCtx: Context) {
        if (shiftMapLoaded) return
        synchronized(this) {
            if (shiftMapLoaded) return
            val m3 = HashMap<String, String>(64)
            val m4 = HashMap<String, String>(64)
            val mTt = HashMap<String, String>(64)
            runCatching {
                appCtx.assets.open("smboard/myanmar_shift_map.tsv").bufferedReader().useLines { lines ->
                    lines.forEach { raw ->
                        val parts = raw.split('\t')
                        if (parts.size >= 3) {
                            if (parts[0] == "3row") m3[parts[1]] = parts[2]
                            else if (parts[0] == "4row") m4[parts[1]] = parts[2]
                            else if (parts[0] == "tt") mTt[parts[1]] = parts[2]
                        }
                    }
                }
            }
            shiftMap3Row = m3
            shiftMap4Row = m4
            shiftMapTtStyle = mTt
            shiftMapLoaded = true
        }
    }

    private fun ensureEnVocab(appCtx: Context) {
        if (enLoaded) return
        synchronized(this) {
            if (enLoaded) return
            val list = ArrayList<Pair<String, Float>>(12000)
            runCatching {
                appCtx.assets.open("smboard/swipe_en.txt").bufferedReader().useLines { lines ->
                    lines.forEach { raw ->
                        val tab = raw.indexOf('\t')
                        if (tab > 0) {
                            val w = raw.substring(0, tab)
                            val f = raw.substring(tab + 1).toIntOrNull() ?: 1
                            // Smooth log-like bonus in [0.0 .. 0.55]
                            val bonus = (kotlin.math.ln(f.toDouble() + 1.0) / 17.0).toFloat().coerceIn(0f, 0.55f)
                            list.add(w to bonus)
                        }
                    }
                }
            }
            enVocab = list
            enLoaded = true
        }
    }

    private fun ensureMlVocab(appCtx: Context) {
        if (mlLoaded) return
        synchronized(this) {
            if (mlLoaded) return
            val list = ArrayList<Triple<String, String, Float>>(18000)
            val seen = HashSet<String>(24000)
            // 1. Curated everyday chat Myanglish dictionary (highest bonus)
            runCatching {
                appCtx.assets.open("smboard/myanglish_dict.tsv").bufferedReader().useLines { lines ->
                    lines.forEach { raw ->
                        val tab = raw.indexOf('\t')
                        if (tab > 1) {
                            val k = raw.substring(0, tab).lowercase(Locale.US)
                            val v = raw.substring(tab + 1).substringBefore('|')
                            if (k.length in 2..16 && v.isNotEmpty() && seen.add(k)) {
                                list.add(Triple(k, v, 0.55f))
                            }
                        }
                    }
                }
            }
            // 2. Official Burmese reverse index (up to 15,000 concise entries for speed)
            var autoCnt = 0
            runCatching {
                appCtx.assets.open("smboard/myanglish_auto.tsv").bufferedReader().useLines { lines ->
                    lines.forEach { raw ->
                        if (autoCnt >= 15000) return@forEach
                        val tab = raw.indexOf('\t')
                        if (tab > 1) {
                            val k = raw.substring(0, tab).lowercase(Locale.US)
                            val v = raw.substring(tab + 1).substringBefore('|')
                            if (k.length in 2..14 && v.length <= 12 && v.isNotEmpty() && seen.add(k)) {
                                list.add(Triple(k, v, 0.22f))
                                autoCnt++
                            }
                        }
                    }
                }
            }
            mlVocab = list
            mlLoaded = true
        }
    }

    private fun ensureMyVocab(appCtx: Context) {
        if (myLoaded) return
        synchronized(this) {
            if (myLoaded) return
            val boosted = HashSet<String>(2048)
            runCatching {
                appCtx.assets.open("smboard/myanglish_dict.tsv").bufferedReader().useLines { lines ->
                    lines.forEach { raw ->
                        val tab = raw.indexOf('\t')
                        if (tab > 0) {
                            raw.substring(tab + 1).split('|').forEach { w ->
                                if (w.length in 2..14) boosted.add(w)
                            }
                        }
                    }
                }
            }
            val list = ArrayList<Pair<String, Float>>(42000)
            val seen = HashSet<String>(45000)
            // Add everyday chat Burmese words first with strong priority
            for (w in boosted) {
                if (seen.add(w)) list.add(w to 0.55f)
            }
            // Add all 41,113 official Burmese words
            runCatching {
                appCtx.assets.open("mboard/BurmeseWords.txt").bufferedReader().useLines { lines ->
                    lines.forEach { raw ->
                        val w = raw.trim()
                        if (w.length in 2..14 && seen.add(w)) {
                            val lenBonus = if (w.length <= 6) 0.22f else 0.14f
                            list.add(w to lenBonus)
                        }
                    }
                }
            }
            myVocab = list
            myLoaded = true
        }
    }
}
