\
    // SPDX-License-Identifier: GPL-3.0-only
    package helium314.keyboard.keyboard

    import android.content.Context
    import helium314.keyboard.latin.settings.Defaults
    import helium314.keyboard.latin.settings.Settings
    import helium314.keyboard.latin.utils.prefs
    import org.json.JSONArray
    import org.json.JSONObject
    import java.net.HttpURLConnection
    import java.net.URL

    object SMBoardVoiceCleanup {
        private val MY_DIGITS = charArrayOf('၀', '၁', '၂', '၃', '၄', '၅', '၆', '၇', '၈', '၉')

        private val DIGIT_WORDS = linkedMapOf(
            "ခုနစ်" to 7, "ခုနှစ်" to 7,
            "ခြောက်" to 6,
            "တစ်" to 1, "နှစ်" to 2, "သုံး" to 3, "လေး" to 4,
            "ငါး" to 5, "ရှစ်" to 8, "ကိုး" to 9, "သုည" to 0
        )

        private val UNITS = listOf(
            "နာရီ", "မိနစ်", "စက္ကန့်", "ရက်", "ပတ်", "လ",
            "ကျပ်", "ဘတ်", "ဒေါ်လာ", "ယူရို", "ယွမ်", "ယန်း", "ဝမ်",
            "ရာခိုင်နှုန်း", "ကီလို", "ဂရမ်", "မီတာ", "လက်မ", "မိုင်", "ပေ",
            "ယောက်", "ကောင်", "ချောင်း", "ပုလင်း", "ပန်းကန်", "ထုပ်", "ခွက်",
            "လုံး", "ခု", "ကြိမ်", "ခေါက်", "ခါ", "ထပ်", "လွှာ", "ခန်း", "စောင်", "အုပ်", "မျိုး", "စုံ", "တွဲ", "စီး"
        )

        private val UNIT_PATTERN = UNITS.joinToString("|") { Regex.escape(it) }

        // Spoken number phrase: e.g., နှစ်ထောင့်ငါးရာ, ဆယ့်နှစ်, ငါး, သုံးဆယ့်ငါး
        private val D_PAT = "(?:ခုနစ်|ခုနှစ်|ခြောက်|တစ်|နှစ်|သုံး|လေး|ငါး|ရှစ်|ကိုး|သုည)"
        private val COMPOUND_PAT =
            "(?:(?:$D_PAT)?(?:သန်း|သိန်း|သောင်း|ထောင့်|ထောင်|ရာ့|ရာ|ဆယ့်|ဆယ်)(?:(?:$D_PAT)?(?:သိန်း|သောင်း|ထောင့်|ထောင်|ရာ့|ရာ|ဆယ့်|ဆယ်))*(?:$D_PAT)?(?:ခွဲ)?)"

        private val COMPOUND_REGEX = Regex(COMPOUND_PAT)
        private val SINGLE_UNIT_REGEX = Regex("(?<!က)(?<!ငယ်)(?<!သား)(?<!သမီး)($D_PAT)\\s*($UNIT_PATTERN)")
        private val COMPOUND_UNIT_REGEX = Regex("($COMPOUND_PAT)\\s*($UNIT_PATTERN)")
        private val HALF_UNIT_REGEX = Regex("([၀-၉]+)($UNIT_PATTERN)")

        // Self-correction triggers (supports repeated triggers like မဟုတ်ဘူး၊ မဟုတ်ဘူး)
        private const val CORE_TRIGGER =
            "(?:အဲ့ဒါမဟုတ်ပါဘူး|အဲဒါမဟုတ်ပါဘူး|အဲ့ဒါမဟုတ်ဘူး|အဲဒါမဟုတ်ဘူး|မဟုတ်ပါဘူး|မဟုတ်သေးဘူး|မဟုတ်ဘူး|ဆောရီးပါ|ဆော်ရီးပါ|ဆောရီး|ဆော်ရီး|sorry|မှားပြောမိလို့|မှားသွားလို့|မှားလို့|ပြန်ပြောမယ်|ပြင်ပြောမယ်)"
        private val TRIGGER_REGEX = Regex(
            "($CORE_TRIGGER(?:[\\s,၊။။\\-]*$CORE_TRIGGER)*)[\\s,၊။။\\-]*",
            RegexOption.IGNORE_CASE
        )

        private val NUM_UNIT_START_REGEX = Regex("^([၀-၉0-9]+)\\s*($UNIT_PATTERN)")
        private val POSTPOSITIONS = listOf(
            "ဆိုင်မှာ", "ဆိုင်ကို", "ဆိုင်က", "ကျောင်းမှာ", "ရုံးမှာ", "အိမ်မှာ",
            "နေ့မှာ", "နေ့", "လမှာ", "ပိုင်း", "ဘက်မှာ", "ဘက်ကို",
            "မှာ", "ကို", "နဲ့", "နှင့်", "တွင်", "ထဲမှာ", "ပေါ်မှာ", "အောက်မှာ", "ကနေ", "အထိ"
        )

        fun toMyanmarDigits(num: Long): String {
            val s = num.toString()
            val sb = StringBuilder(s.length)
            for (ch in s) {
                if (ch in '0'..'9') sb.append(MY_DIGITS[ch - '0']) else sb.append(ch)
            }
            return sb.toString()
        }

        private fun parseBurmeseNumber(phrase: String): Long? {
            var s = phrase.trim()
            if (s.isEmpty()) return null
            val hasHalf = s.endsWith("ခွဲ")
            if (hasHalf) s = s.removeSuffix("ခွဲ")
            if (s.isEmpty()) return null
            DIGIT_WORDS[s]?.let { return it.toLong() }

            var total = 0L
            var current = 0L
            var lastMag = 0L
            var idx = 0
            var matchedAny = false

            val mags = listOf(
                "သန်း" to 1_000_000L,
                "သိန်း" to 100_000L,
                "သောင်း" to 10_000L,
                "ထောင့်" to 1_000L, "ထောင်" to 1_000L,
                "ရာ့" to 100L, "ရာ" to 100L,
                "ဆယ့်" to 10L, "ဆယ်" to 10L
            )

            while (idx < s.length) {
                var advanced = false
                for ((w, v) in DIGIT_WORDS) {
                    if (s.startsWith(w, idx)) {
                        current = v.toLong()
                        idx += w.length
                        advanced = true
                        matchedAny = true
                        break
                    }
                }
                if (advanced) continue
                for ((w, m) in mags) {
                    if (s.startsWith(w, idx)) {
                        val mult = if (current == 0L) 1L else current
                        total += mult * m
                        current = 0L
                        lastMag = m
                        idx += w.length
                        advanced = true
                        matchedAny = true
                        break
                    }
                }
                if (!advanced) return null
            }
            total += current
            if (!matchedAny) return null
            if (hasHalf) {
                if (lastMag >= 100L) total += lastMag / 2L
                else return null
            }
            return total
        }

        fun applyBasicCleanup(input: String): String {
            var text = input.trim()
            if (text.isEmpty()) return text

            // 1. Compound spoken numbers + unit (e.g. ဆယ့်နှစ်နာရီ -> ၁၂ နာရီ)
            text = COMPOUND_UNIT_REGEX.replace(text) { m ->
                val rawNum = m.groupValues[1]
                val unit = m.groupValues[2]
                val parsed = parseBurmeseNumber(rawNum)
                if (parsed != null) " ${toMyanmarDigits(parsed)} $unit " else m.value
            }

            // 2. Single spoken digits + unit (e.g. ငါးနာရီ -> ၅ နာရီ, ခြောက်နာရီ -> ၆ နာရီ)
            text = SINGLE_UNIT_REGEX.replace(text) { m ->
                val dWord = m.groupValues[1]
                val unit = m.groupValues[2]
                // Avoid converting standalone "နှစ်လ" if it means "year/month" ambiguity? "နှစ်လ" = 2 months is fine!
                val parsed = DIGIT_WORDS[dWord]
                if (parsed != null) " ${toMyanmarDigits(parsed.toLong())} $unit " else m.value
            }

            // 3. Standalone compound numbers (e.g. နှစ်ထောင့်ငါးရာ -> ၂၅၀၀, ငါးသောင်း -> ၅၀၀၀၀)
            text = COMPOUND_REGEX.replace(text) { m ->
                val raw = m.value
                // Skip very short ambiguous words like "ဆယ်" alone unless prefixed/suffixed
                if (raw == "ဆယ်" || raw == "ရာ" || raw == "ထောင်" || raw == "သောင်း" || raw == "သိန်း") {
                    raw
                } else {
                    val parsed = parseBurmeseNumber(raw)
                    if (parsed != null && parsed >= 10L) " ${toMyanmarDigits(parsed)} " else raw
                }
            }

            // 4. Clean spacing around Myanmar digits & units
            text = HALF_UNIT_REGEX.replace(text) { m -> "${m.groupValues[1]} ${m.groupValues[2]}" }
            text = text.replace(Regex("\\s+([၊။?!.,])"), "$1")
            text = text.replace(Regex("\\s{2,}"), " ").trim()
            return text
        }

        fun applySmartCleanup(input: String): String {
            var text = input.trim()
            if (text.isEmpty()) return text

            var safety = 0
            while (safety < 8) {
                safety++
                val match = TRIGGER_REGEX.find(text) ?: break
                val leftRaw = text.substring(0, match.range.first).trimEnd(' ', '၊', ',', '။', '-')
                val rightRaw = text.substring(match.range.last + 1).trimStart(' ', '၊', ',', '။', '-')

                if (rightRaw.isEmpty()) {
                    text = leftRaw
                    break
                }
                if (leftRaw.isEmpty()) {
                    text = rightRaw
                    continue
                }

                val trimmedLeft = trimMistakeFromLeft(leftRaw, rightRaw)
                text = if (trimmedLeft.isEmpty()) rightRaw else "$trimmedLeft $rightRaw"
                text = text.replace(Regex("\\s{2,}"), " ").trim()
            }

            // Remove immediate stuttered duplicate words (e.g. "တွေ့မယ် တွေ့မယ်")
            text = text.replace(Regex("(\\S{2,})\\s+\\1(?=\\s|$)"), "$1")
            return text.replace(Regex("\\s{2,}"), " ").trim()
        }

        private fun trimMistakeFromLeft(left: String, right: String): String {
            // Case 1: Replacement starts with number + unit (e.g. "၆ နာရီ ...")
            val numUnit = NUM_UNIT_START_REGEX.find(right)
            if (numUnit != null) {
                val unit = numUnit.groupValues[2]
                val sameUnitInLeft = Regex("[၀-၉0-9]+\\s*${Regex.escape(unit)}").findAll(left).lastOrNull()
                if (sameUnitInLeft != null && sameUnitInLeft.range.first >= left.length - 28) {
                    return left.substring(0, sameUnitInLeft.range.first).trimEnd(' ', '၊', ',')
                }
                val anyNumInLeft = Regex("[၀-၉0-9]+\\s*(?:$UNIT_PATTERN)?").findAll(left).lastOrNull()
                if (anyNumInLeft != null && anyNumInLeft.range.first >= left.length - 24) {
                    return left.substring(0, anyNumInLeft.range.first).trimEnd(' ', '၊', ',')
                }
            }

            // Case 2: Replacement starts with a phrase sharing a Burmese postposition/suffix (e.g. "စားသောက်ဆိုင်မှာ" vs "ကော်ဖီဆိုင်မှာ")
            val firstRightToken = right.substringBefore(' ').trimEnd('၊', '။', ',')
            for (suf in POSTPOSITIONS) {
                val idxInRight = firstRightToken.indexOf(suf)
                if (idxInRight > 0 && idxInRight <= 18) {
                    if (left.endsWith(suf)) {
                        val lastSpace = left.lastIndexOf(' ')
                        if (lastSpace >= 0) {
                            return left.substring(0, lastSpace).trimEnd(' ', '၊', ',')
                        }
                        // No spaces: cut back ~10 chars before suffix
                        val cut = (left.length - suf.length - 8).coerceAtLeast(0)
                        return left.substring(0, cut).trimEnd(' ', '၊', ',')
                    }
                }
            }

            // Case 3: Fallback — remove last space-separated token (or last short phrase)
            val lastSpace = left.lastIndexOf(' ')
            if (lastSpace > 0) {
                val lastTok = left.substring(lastSpace + 1)
                // If last token is a unit preceded by a number, cut both number and unit
                if (UNITS.contains(lastTok)) {
                    val prevSpace = left.lastIndexOf(' ', lastSpace - 1)
                    if (prevSpace >= 0) return left.substring(0, prevSpace).trimEnd(' ', '၊', ',')
                    return ""
                }
                return left.substring(0, lastSpace).trimEnd(' ', '၊', ',')
            }
            return ""
        }

        fun cleanText(ctx: Context, rawText: String): String {
            val p = ctx.prefs()
            val basicOn = p.getBoolean(Settings.PREF_VOICE_CLEANUP, Defaults.PREF_VOICE_CLEANUP)
            val smartOn = p.getBoolean(Settings.PREF_VOICE_SMART_CLEANUP, Defaults.PREF_VOICE_SMART_CLEANUP)
            var out = rawText.trim()
            if (out.isEmpty()) return out
            if (basicOn) out = applyBasicCleanup(out)
            if (smartOn) out = applySmartCleanup(out)

            // Optional Gemini AI boost if user enabled Gemini Pro engine with API key & text has correction markers
            if (smartOn) {
                val eng = p.getString(Settings.PREF_TRANS_ENGINE, Defaults.PREF_TRANS_ENGINE)
                val key = (p.getString(Settings.PREF_TRANS_GEMINI_KEY, Defaults.PREF_TRANS_GEMINI_KEY) ?: "").trim()
                val model = p.getString(Settings.PREF_TRANS_GEMINI_MODEL, Defaults.PREF_TRANS_GEMINI_MODEL) ?: Defaults.PREF_TRANS_GEMINI_MODEL
                if (eng == SMBoardTranslateEngine.ENGINE_GEMINI && key.isNotEmpty() && rawText.length >= 14) {
                    val aiOut = tryGeminiCleanup(key, model, rawText)
                    if (!aiOut.isNullOrBlank()) return aiOut.trim()
                }
            }
            return out
        }

        private fun tryGeminiCleanup(apiKey: String, model: String, rawText: String): String? {
            return runCatching {
                val url = URL("https://generativelanguage.googleapis.com/v1beta/models/$model:generateContent?key=$apiKey")
                val conn = (url.openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"
                    connectTimeout = 2800
                    readTimeout = 4200
                    doOutput = true
                    setRequestProperty("Content-Type", "application/json; charset=UTF-8")
                }
                val prompt =
                    "Clean up this Burmese voice dictation text. " +
                    "1) Convert spoken Burmese numbers/times to Burmese digits (e.g. ငါးနာရီ -> ၅ နာရီ). " +
                    "2) If the speaker corrected themselves (e.g. မဟုတ်ဘူး, ဆောရီး, မှားလို့), remove the mistaken part and keep only the intended meaning. " +
                    "3) Keep the original Burmese wording natural and concise. Return ONLY the cleaned text, no quotes or explanation.\n\nText: $rawText"
                val body = JSONObject().apply {
                    put("contents", JSONArray().put(JSONObject().apply {
                        put("parts", JSONArray().put(JSONObject().put("text", prompt)))
                    }))
                    put("generationConfig", JSONObject().put("temperature", 0.1))
                }.toString()
                conn.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
                if (conn.responseCode !in 200..299) return null
                val resp = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                val json = JSONObject(resp)
                json.getJSONArray("candidates")
                    .getJSONObject(0)
                    .getJSONObject("content")
                    .getJSONArray("parts")
                    .getJSONObject(0)
                    .getString("text")
                    .trim()
                    .trim('"', '“', '”')
            }.getOrNull()
        }
    }
