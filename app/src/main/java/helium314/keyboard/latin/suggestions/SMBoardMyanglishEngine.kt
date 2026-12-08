package helium314.keyboard.latin.suggestions

import android.content.Context
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

object SMBoardMyanglishEngine {

    private const val PREF_USER = "smboard_myanglish_user"
    private const val MAX_USER_ENTRIES = 1200

    @Volatile private var loaded = false
    @Volatile private var burmeseLoaded = false

    private val dict = HashMap<String, List<String>>(1024)
    private val sortedKeys = ArrayList<String>(1024)
    private val userWordPrefs = ConcurrentHashMap<String, MutableMap<String, Int>>()
    private val userBigramPrefs = ConcurrentHashMap<String, MutableMap<String, Int>>()
    private val realBurmeseWords = HashSet<String>(65536)

    private val contextBigrams: Map<String, Map<String, String>> = mapOf(
        "ဘာ" to mapOf("lote" to "လုပ်", "loke" to "လုပ်", "phyit" to "ဖြစ်", "sarr" to "စား", "sar" to "စား", "lo" to "လို့", "loe" to "လို့", "pyaw" to "ပြော", "bar" to "ဘာ"),
        "လုပ်" to mapOf("nay" to "နေ", "ne" to "နေ", "nae" to "နေ", "tal" to "တယ်", "tl" to "တယ်", "mal" to "မယ်", "ml" to "မယ်", "par" to "ပါ", "p" to "ပြီး", "pee" to "ပြီး", "pyee" to "ပြီး"),
        "နေ" to mapOf("lel" to "လဲ", "lae" to "လဲ", "le" to "လဲ", "ll" to "လဲ", "kaung" to "ကောင်း", "tal" to "တယ်", "tl" to "တယ်", "par" to "ပါ", "p" to "ပြီ", "pyi" to "ပြီ", "lar" to "လား"),
        "ကောင်း" to mapOf("lar" to "လား", "la" to "လား", "tal" to "တယ်", "tl" to "တယ်", "par" to "ပါတယ်"),
        "မင်္ဂလာ" to mapOf("bar" to "ပါ", "par" to "ပါ", "ba" to "ပါ", "pa" to "ပါ"),
        "အဆင်" to mapOf("pyay" to "ပြေ", "pyae" to "ပြေ"),
        "ပြေ" to mapOf("lar" to "လား", "la" to "လား", "tal" to "တယ်", "tl" to "တယ်", "par" to "ပါတယ်"),
        "ကျေးဇူး" to mapOf("par" to "ပါ", "bar" to "ပါ", "tin" to "တင်", "myar" to "များ"),
        "စား" to mapOf("p" to "ပြီး", "pp" to "ပြီးပြီ", "pee" to "ပြီး", "pyee" to "ပြီး", "kaung" to "ကောင်း", "mal" to "မယ်", "ml" to "မယ်", "nay" to "နေ"),
        "ပြီး" to mapOf("p" to "ပြီ", "pyi" to "ပြီ", "lar" to "လား", "taw" to "တော့", "yin" to "ရင်"),
        "ပြီ" to mapOf("lar" to "လား", "la" to "လား"),
        "မ" to mapOf("hote" to "ဟုတ်", "hoke" to "ဟုတ်", "thi" to "သိ", "ya" to "ရ", "shi" to "ရှိ", "kaung" to "ကောင်း", "lote" to "လုပ်", "thwar" to "သွား", "pyaw" to "ပြော", "sarr" to "စား"),
        "ဘယ်" to mapOf("thwar" to "သွား", "mar" to "မှာ", "lout" to "လောက်", "thu" to "သူ", "lo" to "လို", "loe" to "လို", "to" to "တော့", "daw" to "တော့", "lel" to "လဲ"),
        "သွား" to mapOf("mal" to "မယ်", "ml" to "မယ်", "taw" to "တော့", "nay" to "နေ", "p" to "ပြီ", "par" to "ပါ", "chin" to "ချင်"),
        "ဟုတ်" to mapOf("tal" to "တယ်", "tl" to "တယ်", "par" to "ပါတယ်", "kae" to "ကဲ့", "bu" to "ဘူး", "lar" to "လား"),
        "မဟုတ်" to mapOf("bu" to "ဘူး", "pu" to "ဘူး", "par" to "ပါဘူး"),
        "ဒီ" to mapOf("nay" to "နေ့", "mar" to "မှာ", "lo" to "လို", "loe" to "လို", "khu" to "ခု", "har" to "ဟာ"),
        "အလုပ်" to mapOf("lote" to "လုပ်", "sin" to "ဆင်း", "sinn" to "ဆင်း", "pate" to "ပိတ်", "peik" to "ပိတ်", "shi" to "ရှိ", "myar" to "များ"),
        "စိတ်" to mapOf("pu" to "ပူ", "so" to "ဆိုး", "soe" to "ဆိုး", "kaung" to "ကောင်း", "pyat" to "ပျက်", "win" to "ဝင်"),
        "ဗိုက်" to mapOf("sar" to "ဆာ", "sarr" to "ဆာ"),
        "သတိ" to mapOf("ya" to "ရ", "ra" to "ရ", "htar" to "ထား"),
        "နား" to mapOf("lae" to "လည်", "lel" to "လည်", "lay" to "လည်", "htaung" to "ထောင်", "yat" to "ရက်"),
        "ဖုန်း" to mapOf("set" to "ဆက်", "pyaw" to "ပြော", "khaw" to "ခေါ်"),
        "တစ်" to mapOf("khu" to "ခု", "yauk" to "ယောက်", "khar" to "ခါ", "yat" to "ရက်", "la" to "လ", "hnit" to "နှစ်"),
    )

    private val onsetRules: List<Pair<String, List<String>>> = listOf(
        "khy" to listOf("ချ"), "khw" to listOf("ခွ"), "kyw" to listOf("ကျွ"), "gyw" to listOf("ဂျွ"),
        "shw" to listOf("ရွှ"), "hlw" to listOf("လွှ"), "hmw" to listOf("မွှ"), "hnw" to listOf("နွှ"),
        "hng" to listOf("ငှ"), "hny" to listOf("ညှ"), "thw" to listOf("သွ"), "phw" to listOf("ဖွ"),
        "phy" to listOf("ဖြ", "ဖျ"), "myw" to listOf("မြွ"), "pyw" to listOf("ပြွ"),
        "ky" to listOf("ကျ", "ကြ"), "gy" to listOf("ဂျ"), "ch" to listOf("ချ"),
        "kh" to listOf("ခ"), "gh" to listOf("ဃ"), "ng" to listOf("င"), "ny" to listOf("ည"),
        "th" to listOf("သ"), "ht" to listOf("ထ"), "ph" to listOf("ဖ"), "hp" to listOf("ဖ"),
        "sh" to listOf("ရှ"), "hl" to listOf("လှ"), "hm" to listOf("မှ"), "hn" to listOf("နှ"),
        "hw" to listOf("ဝှ"), "kw" to listOf("ကွ"), "gw" to listOf("ဂွ"), "sw" to listOf("စွ", "ဆွ"),
        "tw" to listOf("တွ"), "dw" to listOf("ဒွ"), "nw" to listOf("နွ"), "pw" to listOf("ပွ"),
        "bw" to listOf("ဗွ", "ဘွ"), "mw" to listOf("မွ"), "yw" to listOf("ရွ", "ယွ"), "lw" to listOf("လွ"),
        "my" to listOf("မြ", "မျ"), "py" to listOf("ပြ", "ပျ"), "by" to listOf("ဗြ", "ဗျ"),
        "kr" to listOf("ကြ"), "pr" to listOf("ပြ"), "mr" to listOf("မြ"), "br" to listOf("ဗြ"),
        "k" to listOf("က"), "g" to listOf("ဂ", "က"), "c" to listOf("စ", "ဆ"), "s" to listOf("စ", "ဆ"),
        "z" to listOf("ဇ"), "t" to listOf("တ"), "d" to listOf("ဒ", "တ"), "n" to listOf("န"),
        "p" to listOf("ပ"), "b" to listOf("ဘ", "ဗ", "ပ"), "f" to listOf("ဖ"), "m" to listOf("မ"),
        "y" to listOf("ယ", "ရ"), "r" to listOf("ရ"), "l" to listOf("လ"), "w" to listOf("ဝ"),
        "h" to listOf("ဟ"), "j" to listOf("ဂျ"), "v" to listOf("ဗ"),
        "" to listOf("အ")
    )

    private val rhymeRules: Map<String, List<String>> = mapOf(
        "aung" to listOf("ောင်", "ောင်း", "ောင့်"),
        "oung" to listOf("ောင်", "ောင်း"),
        "aing" to listOf("ိုင်", "ိုင်း", "ိုင့်"),
        "eing" to listOf("ိန်", "ိန်း"),
        "aun" to listOf("ောင့်", "ောင်"),
        "aut" to listOf("ောက်"), "out" to listOf("ောက်"), "auk" to listOf("ောက်"),
        "aik" to listOf("ိုက်"), "ite" to listOf("ိုက်", "ိတ်"), "ait" to listOf("ိုက်", "ိတ်"),
        "eik" to listOf("ိတ်", "ိပ်"), "eit" to listOf("ိတ်", "ိပ်"),
        "oat" to listOf("ုတ်", "ုပ်"), "ote" to listOf("ုတ်", "ုပ်", "ိုတ်"), "oke" to listOf("ုတ်", "ုပ်", "ောက်"),
        "one" to listOf("ုန်", "ုံး", "ွန်"), "oun" to listOf("ုန်", "ုံး"),
        "ang" to listOf("န်", "န်း", "ံ"), "ann" to listOf("န်း", "န်"), "an" to listOf("န်", "န်း", "ံ", "မ်"), "am" to listOf("မ်", "မ်း", "ံ"),
        "ing" to listOf("င်", "င်း"), "inn" to listOf("င်း", "င်"), "in" to listOf("င်", "င်း", "ိန်"), "im" to listOf("ိမ်", "ိမ်း"),
        "ung" to listOf("ုန်", "ုံး"), "un" to listOf("ုန်", "ွန်", "ွန်း"), "on" to listOf("ုန်", "ုံး", "ွန်"),
        "at" to listOf("တ်", "ပ်", "က်"), "et" to listOf("က်", "တ်", "ပ်"), "it" to listOf("စ်", "ိတ်", "ိပ်"),
        "ut" to listOf("ုတ်", "ုပ်"), "ot" to listOf("ော့", "ုတ်", "ောက်"),
        "ak" to listOf("က်"), "ek" to listOf("က်"), "ik" to listOf("ိုက်", "ိတ်"), "ok" to listOf("ုတ်", "ောက်"),
        "aw" to listOf("ော်", "ော", "ော့"), "or" to listOf("ော်", "ော"),
        "ay" to listOf("ေ", "ေး", "ယ်", "ဲ"), "ae" to listOf("ဲ", "ယ်", "ေ", "ဲ့"), "ei" to listOf("ေ", "ိ", "ီ"),
        "el" to listOf("ယ်", "ဲ"), "al" to listOf("ယ်", "ာ"),
        "ar" to listOf("ာ", "ား", "ါ"), "aa" to listOf("ာ", "ား"), "arr" to listOf("ား", "ာ"),
        "ee" to listOf("ီ", "ီး", "ေ"), "ii" to listOf("ီ", "ီး"),
        "uu" to listOf("ူ", "ူး"), "oo" to listOf("ူ", "ူး", "ို"),
        "oe" to listOf("ို", "ိုး", "ို့"), "oh" to listOf("ို့", "ို", "ော့"),
        "ai" to listOf("ိုင်", "ဲ", "ယ်"), "au" to listOf("ောက်", "ောင်"),
        "a" to listOf("", "ာ", "ား", "ါ"),
        "e" to listOf("ေ", "ဲ", "ယ်", "ေး"),
        "i" to listOf("ိ", "ီ", "ီး"),
        "o" to listOf("ို", "ို့", "ိုး", "ော"),
        "u" to listOf("ု", "ူ", "ူး")
    )

    fun ensureLoaded(context: Context) {
        if (loaded) return
        synchronized(this) {
            if (loaded) return
            runCatching {
                context.assets.open("smboard/myanglish_dict.tsv").bufferedReader().useLines { lines ->
                    lines.forEach { raw ->
                        val line = raw.trim()
                        if (line.isEmpty() || line.startsWith("#")) return@forEach
                        val tab = line.indexOf('	')
                        if (tab <= 0) return@forEach
                        val key = line.substring(0, tab).lowercase(Locale.ROOT)
                        val vals = line.substring(tab + 1).split('|').filter { it.isNotEmpty() }
                        if (vals.isNotEmpty()) {
                            val existing = dict[key]
                            if (existing == null) {
                                dict[key] = vals
                            } else {
                                val merged = LinkedHashSet<String>(existing.size + vals.size)
                                merged.addAll(existing)
                                merged.addAll(vals)
                                dict[key] = merged.toList()
                            }
                        }
                    }
                }
            }
            sortedKeys.clear()
            sortedKeys.addAll(dict.keys)
            sortedKeys.sort()
            loadUserPrefs(context)
            loaded = true
        }
        if (!burmeseLoaded) {
            Thread {
                loadBurmeseValidationSet(context.applicationContext)
            }.start()
        }
    }

    private fun loadBurmeseValidationSet(appCtx: Context) {
        if (burmeseLoaded) return
        synchronized(realBurmeseWords) {
            if (burmeseLoaded) return
            runCatching {
                appCtx.assets.open("mboard/BurmeseWords.txt").bufferedReader().useLines { lines ->
                    lines.forEach { l ->
                        val w = l.trim()
                        if (w.isNotEmpty() && w.length <= 16) realBurmeseWords.add(w)
                    }
                }
            }
            burmeseLoaded = true
        }
    }

    private fun loadUserPrefs(context: Context) {
        runCatching {
            val sp = context.getSharedPreferences(PREF_USER, Context.MODE_PRIVATE)
            for ((k, v) in sp.all) {
                val count = (v as? Int) ?: continue
                val sep = k.indexOf('|')
                if (sep <= 0) continue
                val keyPart = k.substring(0, sep)
                val wordPart = k.substring(sep + 1)
                if (keyPart.startsWith("b:")) {
                    val map = userBigramPrefs.getOrPut(keyPart.substring(2)) { ConcurrentHashMap() }
                    map[wordPart] = count
                } else {
                    val map = userWordPrefs.getOrPut(keyPart) { ConcurrentHashMap() }
                    map[wordPart] = count
                }
            }
        }
    }

    fun recordUserSelection(context: Context, rawTyped: String, prevBurmese: String?, chosenBurmese: String) {
        val key = normalizeAscii(rawTyped)
        if (key.isEmpty() || chosenBurmese.isEmpty()) return
        ensureLoaded(context)

        val wMap = userWordPrefs.getOrPut(key) { ConcurrentHashMap() }
        val newCnt = (wMap[chosenBurmese] ?: 0) + 1
        wMap[chosenBurmese] = newCnt

        var bKeyFull: String? = null
        var newBCnt = 0
        if (!prevBurmese.isNullOrEmpty()) {
            val bk = "$prevBurmese>$key"
            val bMap = userBigramPrefs.getOrPut(bk) { ConcurrentHashMap() }
            newBCnt = (bMap[chosenBurmese] ?: 0) + 1
            bMap[chosenBurmese] = newBCnt
            bKeyFull = "b:$bk|$chosenBurmese"
        }

        runCatching {
            val sp = context.getSharedPreferences(PREF_USER, Context.MODE_PRIVATE)
            val ed = sp.edit()
            if (sp.all.size > MAX_USER_ENTRIES) {
                val toDrop = sp.all.entries
                    .filter { it.value is Int }
                    .sortedBy { it.value as Int }
                    .take(200)
                for (e in toDrop) ed.remove(e.key)
            }
            ed.putInt("$key|$chosenBurmese", newCnt)
            if (bKeyFull != null) ed.putInt(bKeyFull, newBCnt)
            ed.apply()
        }
    }

    fun suggest(context: Context, rawAscii: String, prevBurmese: String?, maxResults: Int = 6): List<String> {
        val key = normalizeAscii(rawAscii)
        if (key.isEmpty()) return emptyList()
        ensureLoaded(context)

        val scored = LinkedHashMap<String, Int>(maxResults * 4)
        fun addScore(word: String, score: Int) {
            if (word.isEmpty()) return
            val prev = scored[word]
            if (prev == null || score > prev) scored[word] = score
        }

        if (!prevBurmese.isNullOrEmpty()) {
            userBigramPrefs["$prevBurmese>$key"]?.forEach { (w, cnt) ->
                addScore(w, 10000 + cnt.coerceAtMost(500) * 10)
            }
            contextBigrams[prevBurmese]?.get(key)?.let { w ->
                addScore(w, 9200)
            }
        }

        userWordPrefs[key]?.forEach { (w, cnt) ->
            addScore(w, 8000 + cnt.coerceAtMost(500) * 8)
        }

        val exact = dict[key]
        if (exact != null) {
            for (i in exact.indices) {
                addScore(exact[i], 7000 - i * 40)
            }
        }

        val collapsed = collapseRepeats(key)
        if (collapsed != key) {
            dict[collapsed]?.forEachIndexed { i, w ->
                addScore(w, 6400 - i * 40)
            }
        }

        if (key.length >= 4) {
            val segmented = segmentCompound(key, prevBurmese)
            segmented.forEachIndexed { i, w ->
                addScore(w, 6100 - i * 60)
            }
        }

        if (key.length >= 2) {
            val prefixes = findPrefixMatches(key, limit = 5)
            prefixes.forEachIndexed { i, w ->
                addScore(w, 5000 - i * 50)
            }
        }

        if (scored.size < maxResults) {
            val phonetics = transliteratePhonetic(key, maxOut = 6)
            phonetics.forEachIndexed { i, w ->
                val inDict = burmeseLoaded && realBurmeseWords.contains(w)
                val base = if (inDict) 4500 else 3000
                addScore(w, base - i * 30)
            }
        }

        return scored.entries
            .sortedByDescending { it.value }
            .take(maxResults)
            .map { it.key }
    }

    private fun normalizeAscii(s: String): String {
        val sb = StringBuilder(s.length)
        for (ch in s) {
            if (ch in 'a'..'z') sb.append(ch)
            else if (ch in 'A'..'Z') sb.append(ch.lowercaseChar())
        }
        return sb.toString()
    }

    private fun collapseRepeats(s: String): String {
        if (s.length < 3) return s
        val sb = StringBuilder(s.length)
        var prev = ' '
        var run = 0
        for (ch in s) {
            if (ch == prev) {
                run++
                if (run <= 1) sb.append(ch)
            } else {
                prev = ch
                run = 0
                sb.append(ch)
            }
        }
        return sb.toString()
    }

    private fun findPrefixMatches(prefix: String, limit: Int): List<String> {
        val idx = sortedKeys.binarySearch(prefix)
        var pos = if (idx >= 0) idx else -idx - 1
        val out = LinkedHashSet<String>(limit)
        var scanned = 0
        while (pos < sortedKeys.size && scanned < 24 && out.size < limit) {
            val k = sortedKeys[pos]
            if (!k.startsWith(prefix)) break
            if (k != prefix) {
                dict[k]?.firstOrNull()?.let { out.add(it) }
            }
            pos++
            scanned++
        }
        return out.toList()
    }

    private fun segmentCompound(key: String, initialPrev: String?): List<String> {
        val n = key.length
        if (n < 4 || n > 28) return emptyList()
        val dpScore = IntArray(n + 1) { Int.MIN_VALUE / 4 }
        val dpText = arrayOfNulls<String>(n + 1)
        val dpLastWord = arrayOfNulls<String>(n + 1)
        val dpPieces = IntArray(n + 1) { 0 }
        dpScore[0] = 0
        dpText[0] = ""
        dpLastWord[0] = initialPrev

        for (i in 0 until n) {
            if (dpScore[i] <= Int.MIN_VALUE / 8) continue
            val maxLen = minOf(14, n - i)
            for (len in 2..maxLen) {
                if (i == 0 && len == n) continue
                val sub = key.substring(i, i + len)
                val cands = dict[sub] ?: continue
                val prevW = dpLastWord[i]
                val chosen = if (prevW != null) {
                    contextBigrams[prevW]?.get(sub) ?: cands[0]
                } else cands[0]
                val bigramBonus = if (prevW != null && contextBigrams[prevW]?.get(sub) == chosen) 120 else 0
                val pieceScore = dpScore[i] + len * 35 + bigramBonus - 25
                val nextPos = i + len
                if (pieceScore > dpScore[nextPos] && dpPieces[i] < 6) {
                    dpScore[nextPos] = pieceScore
                    dpText[nextPos] = (dpText[i] ?: "") + chosen
                    dpLastWord[nextPos] = chosen
                    dpPieces[nextPos] = dpPieces[i] + 1
                }
            }
        }
        val best = dpText[n]
        return if (!best.isNullOrEmpty() && dpPieces[n] >= 2) listOf(best) else emptyList()
    }

    private fun transliteratePhonetic(key: String, maxOut: Int): List<String> {
        if (key.isEmpty() || key.length > 20) return emptyList()
        val single = transliterateSingleSyllable(key)
        if (single.isNotEmpty()) return single.take(maxOut)

        val results = LinkedHashSet<String>(maxOut)
        fun dfs(pos: Int, acc: String, depth: Int) {
            if (results.size >= maxOut || depth > 4) return
            if (pos == key.length) {
                if (acc.isNotEmpty()) results.add(acc)
                return
            }
            val maxL = minOf(6, key.length - pos)
            for (len in maxL downTo 1) {
                val sub = key.substring(pos, pos + len)
                val dictHit = dict[sub]?.firstOrNull()
                if (dictHit != null && len >= 2) {
                    dfs(pos + len, acc + dictHit, depth + 1)
                    if (results.size >= maxOut) return
                }
                val syls = transliterateSingleSyllable(sub)
                if (syls.isNotEmpty()) {
                    for (s in syls.take(2)) {
                        dfs(pos + len, acc + s, depth + 1)
                        if (results.size >= maxOut) return
                    }
                }
            }
        }
        dfs(0, "", 0)
        return results.toList()
    }

    private fun transliterateSingleSyllable(syl: String): List<String> {
        if (syl.isEmpty() || syl.length > 7) return emptyList()
        val out = LinkedHashSet<String>(6)
        for ((onKey, onVals) in onsetRules) {
            if (!syl.startsWith(onKey)) continue
            val rest = syl.substring(onKey.length)
            if (rest.isEmpty()) {
                if (onKey.isNotEmpty() && syl.length <= 2) {
                    for (ov in onVals) out.add(ov)
                }
                continue
            }
            val rhymes = rhymeRules[rest] ?: continue
            for (ov in onVals) {
                for (rv in rhymes) {
                    val combined = combineOnsetRhyme(ov, rv)
                    if (combined.isNotEmpty()) out.add(combined)
                    if (out.size >= 8) return out.toList()
                }
            }
            if (out.isNotEmpty()) break
        }
        return out.toList()
    }

    private fun combineOnsetRhyme(onset: String, rhyme: String): String {
        if (rhyme.isEmpty()) return onset
        val fixedRhyme = if (rhyme.startsWith("ါ") && onset.isNotEmpty()) {
            val base = onset[0]
            val tallAa = base == 'ခ' || base == 'ဂ' || base == 'င' || base == 'ဒ' || base == 'ပ' || base == 'ဝ'
            if (tallAa) rhyme else "ာ" + rhyme.substring(1)
        } else if (rhyme.startsWith("ာ") && onset.length == 1) {
            val base = onset[0]
            val tallAa = base == 'ခ' || base == 'ဂ' || base == 'င' || base == 'ဒ' || base == 'ပ' || base == 'ဝ'
            if (tallAa) "ါ" + rhyme.substring(1) else rhyme
        } else rhyme
        return onset + fixedRhyme
    }
}
