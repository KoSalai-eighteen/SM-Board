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

    private val EN_LOANWORDS: List<Pair<String, String>> = listOf(
        "ဗီဒီယိုကောလ်" to "video call", "ဗီဒီယိုကော" to "video call",
        "ဗီဒီယို" to "video", "ဗွီဒီယို" to "video",
        "ကွန်းမန့်" to "comment", "ကွန်မန့်" to "comment", "ကောမန့်" to "comment", "ကွမ့်မန့်" to "comment",
        "ဖေ့စ်ဘွတ်ခ်" to "Facebook", "ဖေ့စ်ဘွတ်" to "Facebook", "ဖေ့ဘွတ်ခ်" to "Facebook", "ဖေ့ဘွတ်" to "Facebook",
        "ယူကျု့" to "YouTube", "ယူကျု" to "YouTube", "ယူကျူ့" to "YouTube", "ယူကျူ" to "YouTube",
        "တစ်ခ်တော့ခ်" to "TikTok", "တစ်တော့ခ်" to "TikTok", "တစ်တော့" to "TikTok", "တစ်ခ်တော့" to "TikTok",
        "အင်စတာဂရမ်" to "Instagram", "အင်စတာ" to "Instagram",
        "မက်ဆင်ဂျာ" to "Messenger", "မက်ဆေ့ချ်" to "message", "မက်ဆေ့" to "message",
        "တယ်လီဂရမ်" to "Telegram", "ဗိုက်ဘာ" to "Viber", "ဝှက်စ်အပ်" to "WhatsApp",
        "ဂူဂဲလ်" to "Google", "ဂျီမေးလ်" to "Gmail", "အီးမေးလ်" to "email",
        "စခရင်ရှော့" to "screenshot", "စခရင်ရှော့တ်" to "screenshot", "စခရင်" to "screen",
        "ပရိုဖိုင်" to "profile", "ပို့စ်" to "post", "စတိုရီ" to "story", "ရီးလ်" to "reel",
        "ဖော်လိုဝါ" to "follower", "ဖော်လို" to "follow", "ဆပ်စ်ခရိုက်" to "subscribe", "ဆပ်ခရိုက်" to "subscribe",
        "လိုက်ခ်" to "like", "ရှယ်ယာ" to "share", "ဗျူး" to "view", "လိုက်ဖ်" to "live",
        "ချတ်ဘောက်စ်" to "chatbox", "ချတ်" to "chat", "ဂရု" to "group", "ဂရုဖ်" to "group", "ပေ့ချ်" to "page",
        "လင့်ခ်" to "link", "ကော်ပီ" to "copy", "ပေ့စ်" to "paste", "အက်ဒ်မင်" to "admin",
        "နိုတီ" to "noti", "နိုတီဖီကေးရှင်း" to "notification", "ရီပလိုင်း" to "reply", "ရီအက်" to "react",
        "စတစ်ကာ" to "sticker", "အီမိုဂျီ" to "emoji", "ဖိုတို" to "photo", "ကင်မရာ" to "camera",
        "အယ်လ်ဘမ်" to "album", "ပလေးလစ်" to "playlist", "မူဗီ" to "movie", "စီးရီး" to "series",
        "အိုင်ဖုန်း" to "iPhone", "အိုင်ပက်" to "iPad", "အန်းဒရွိုက်" to "Android",
        "ဆမ်ဆောင်း" to "Samsung", "ရှောင်မီ" to "Xiaomi", "အော့ပို" to "Oppo", "ဗီဗို" to "Vivo",
        "ကွန်ပျူတာ" to "computer", "လက်တော့ပ်" to "laptop", "လက်တော့" to "laptop", "တက်ဘလက်" to "tablet",
        "ကီးဘုတ်" to "keyboard", "မောက်စ်" to "mouse", "စပီကာ" to "speaker", "ဟက်ဖုန်း" to "headphone",
        "ဘလူးတုသ်" to "Bluetooth", "ဘလူးတု" to "Bluetooth", "ဝိုင်ဖိုင်" to "Wi-Fi", "အင်တာနက်" to "internet",
        "အွန်လိုင်း" to "online", "အော့ဖ်လိုင်း" to "offline", "ဒေတာ" to "data", "ဆာဗာ" to "server",
        "အက်ပ်" to "app", "အက်ပလီကေးရှင်း" to "application", "ဆော့ဖ်ဝဲ" to "software", "ဆော့ဝဲ" to "software",
        "အပ်ဒိတ်" to "update", "ဒေါင်းလုဒ်" to "download", "ဒေါင်းလုတ်" to "download", "အပ်လုဒ်" to "upload",
        "အင်စတော" to "install", "ဗားရှင်း" to "version", "စက်တင်" to "setting", "ဆက်တင်" to "setting",
        "လော့ဂ်အင်" to "login", "လော့အင်" to "login", "အကောင့်" to "account", "ပတ်စ်ဝါ့ဒ်" to "password", "ပတ်စ်ဝက်" to "password",
        "ဘက်ထရီ" to "battery", "ချာဂျာ" to "charger", "ပါဝါဘဏ်" to "power bank",
        "ဝက်ဘ်ဆိုက်" to "website", "ဝက်ဆိုက်" to "website", "ဘရောက်ဇာ" to "browser", "ဖိုင်" to "file", "ဖိုဒါ" to "folder",
        "ဘက်ကပ်" to "backup", "ရီစတတ်" to "restart", "ကုဒ်" to "code", "ဘတ်ဂ်" to "bug", "အယ်ရာ" to "error",
        "ဂိမ်း" to "game", "ပလေယာ" to "player", "စကင်း" to "skin", "ရန့်ခ်" to "rank", "ဒိုင်းမွန်း" to "diamond",
        "အိုတီ" to "OT", "အော့ဖ်ဒေး" to "off day", "ဒေးရှစ်" to "day shift", "နိုက်ရှစ်" to "night shift",
        "မီတင်" to "meeting", "အင်တာဗျူး" to "interview", "စီဗီ" to "CV", "ပရောဂျက်" to "project",
        "အော်ဒါ" to "order", "ဒီလီဗာရီ" to "delivery", "ဒီလီ" to "deli", "ပရိုမိုးရှင်း" to "promotion",
        "ဒစ်စကောင့်" to "discount", "စတော့ခ်" to "stock", "ဘောက်ချာ" to "voucher", "ဘီလ်" to "bill",
        "ကတ်စတန်မာ" to "customer", "ဆားဗစ်" to "service", "မန်နေဂျာ" to "manager", "စူပါဗိုက်ဇာ" to "supervisor",
        "ပတ်စ်ပို့" to "passport", "ဗီဇာ" to "visa", "တစ်ကက်" to "ticket", "ဟိုတယ်" to "hotel",
        "တက္ကစီ" to "taxi", "ဘတ်စ်ကား" to "bus", "အဲကွန်း" to "aircon", "မီနူး" to "menu",
        "ဖက်ရှင်" to "fashion", "စတိုင်" to "style", "ဒီဇိုင်း" to "design", "ဆိုဒ်" to "size",
        "ပါတီ" to "party", "ဘတ်ဒေး" to "birthday", "ဟက်ပီးဘတ်ဒေး" to "Happy Birthday",
        "အိုကေ" to "OK", "အိုခေ" to "OK", "သန့်စ်" to "thanks", "သန့်ကျူး" to "thank you", "ဘိုင်ဘိုင်" to "bye bye"
    ).sortedByDescending { it.first.length }

    private val EN_REGEX = Regex(EN_LOANWORDS.joinToString("|") { Regex.escape(it.first) })
    private val EN_MAP = EN_LOANWORDS.toMap()

    private val QUESTION_ENDINGS = listOf(
        "မလား", "ပြီလား", "သေးလား", "နိုင်လား", "ရလား", "ဟုတ်လား", "ပဲလား", "လား",
        "ဘာလဲ", "ဘယ်လဲ", "ဘယ်မှာလဲ", "ဘယ်တော့လဲ", "ဘယ်လောက်လဲ", "ဘယ်သူလဲ", "ဘာဖြစ်လို့လဲ", "ဘာကြောင့်လဲ", "လဲ"
    )

    private val STATEMENT_ENDINGS = listOf(
        "သွားပြီ", "လာပြီ", "ရပြီ", "ပြီးပြီ", "ဟုတ်ပြီ", "ပြီ",
        "ပါတယ်", "ကောင်းတယ်", "ဖြစ်တယ်", "ရှိတယ်", "လုပ်တယ်", "တယ်",
        "ပါမယ်", "တွေ့မယ်", "သွားမယ်", "လာမယ်", "လုပ်မယ်", "မယ်",
        "ပါဘူး", "မဟုတ်ဘူး", "မရှိဘူး", "မရဘူး", "ဘူး",
        "လိုက်ပါ", "ပေးပါ", "ကျေးဇူးပါ", "နော်", "ခင်ဗျာ", "ခင်ဗျ", "ရှင့်", "ပါ"
    )

    private val UNIT_PATTERN = UNITS.joinToString("|") { Regex.escape(it) }

    private val D_PAT = "(?:ခုနစ်|ခုနှစ်|ခြောက်|တစ်|နှစ်|သုံး|လေး|ငါး|ရှစ်|ကိုး|သုည)"
    private val COMPOUND_PAT =
        "(?:(?:$D_PAT)?(?:သန်း|သိန်း|သောင်း|ထောင့်|ထောင်|ရာ့|ရာ|ဆယ့်|ဆယ်)(?:(?:$D_PAT)?(?:သိန်း|သောင်း|ထောင့်|ထောင်|ရာ့|ရာ|ဆယ့်|ဆယ်))*(?:$D_PAT)?(?:ခွဲ)?)"

    private val COMPOUND_REGEX = Regex(COMPOUND_PAT)
    private val SINGLE_UNIT_REGEX = Regex("(?<!က)(?<!ငယ်)(?<!သား)(?<!သမီး)($D_PAT)\\s*($UNIT_PATTERN)")
    private val COMPOUND_UNIT_REGEX = Regex("($COMPOUND_PAT)\\s*($UNIT_PATTERN)")
    private val HALF_UNIT_REGEX = Regex("([၀-၉]+)($UNIT_PATTERN)")

    private const val CORE_TRIGGER =
        "(?:အဲ့ဒါမဟုတ်ပါဘူး|အဲဒါမဟုတ်ပါဘူး|အဲ့ဒါမဟုတ်ဘူး|အဲဒါမဟုတ်ဘူး|အဲ့လိုမဟုတ်ဘူး|အဲလိုမဟုတ်ဘူး|မဟုတ်ပါဘူး|မဟုတ်သေးဘူး|မဟုတ်ဘူးဗျာ|မဟုတ်ဘူးဗျ|မဟုတ်ဘူးနော်|မဟုတ်ဘူးလေ|မဟုတ်ဘူး|ဆောရီးပါ|ဆော်ရီးပါ|ဆောရီးနော်|ဆောရီးဗျာ|ဆောရီး|ဆော်ရီး|sorry|မှားပြောမိလို့|မှားပြောမိတယ်|မှားပြောတယ်|မှားသွားလို့|မှားသွားတယ်|မှားလို့ပါ|မှားလို့|ပြန်ပြောမယ်|ပြင်ပြောမယ်|ပြန်ပြင်မယ်)"
    private val TRIGGER_REGEX = Regex(
        "($CORE_TRIGGER(?:[\\s,၊။\\-]*$CORE_TRIGGER)*)[\\s,၊။\\-]*",
        RegexOption.IGNORE_CASE
    )

    private val NUM_UNIT_START_REGEX = Regex("^([၀-၉0-9]+)\\s*($UNIT_PATTERN)")
    private val POSTPOSITIONS = listOf(
        "ဆိုင်မှာ", "ဆိုင်ကို", "ဆိုင်က", "ကျောင်းမှာ", "ရုံးမှာ", "အိမ်မှာ",
        "နေ့မှာ", "နေ့", "လမှာ", "ပိုင်း", "ဘက်မှာ", "ဘက်ကို",
        "မှာ", "ကို", "နဲ့", "နှင့်", "တွင်", "ထဲမှာ", "ပေါ်မှာ", "အောက်မှာ", "ကနေ", "အထိ"
    )

    // Burmese spacing normalization patterns
    private val MY_TO_EN_REGEX = Regex("([\u1000-\u103F\u1040-\u1049\u104C-\u109F])([A-Za-z0-9])")
    private val EN_TO_MY_REGEX = Regex("([A-Za-z0-9])([\u1000-\u103F\u1040-\u1049\u104C-\u109F])")
    private val MY_GAP_REGEX = Regex("([\u1000-\u103F\u104C-\u109F])[ \\t]+([\u1000-\u103F\u104C-\u109F])")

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

    fun applyEnglishLoanwords(input: String): String {
        if (input.isEmpty()) return input
        return EN_REGEX.replace(input) { m ->
            val en = EN_MAP[m.value] ?: return@replace m.value
            " $en "
        }
    }

    fun fixBurmeseSpacing(input: String): String {
        var text = input.trim()
        if (text.isEmpty()) return text
        text = MY_TO_EN_REGEX.replace(text, "$1 $2")
        text = EN_TO_MY_REGEX.replace(text, "$1 $2")
        for (i in 0 until 4) {
            val next = MY_GAP_REGEX.replace(text, "$1$2")
            if (next == text) break
            text = next
        }
        text = text.replace(Regex("[ \\t]+([၊။?!.,])"), "$1")
        text = text.replace(Regex("[ \\t]{2,}"), " ").trim()
        return text
    }

    fun applyAutoPunctuation(input: String): String {
        val t = input.trim()
        if (t.length < 4) return t
        val last = t.last()
        if (last == '။' || last == '၊' || last == '?' || last == '!' || last == '.' || last == '…') {
            return t
        }
        if (QUESTION_ENDINGS.any { t.endsWith(it) }) {
            return "$t?"
        }
        if (STATEMENT_ENDINGS.any { t.endsWith(it) }) {
            return "$t။"
        }
        return t
    }

    fun applyBasicCleanup(input: String): String {
        var text = input.trim()
        if (text.isEmpty()) return text

        text = applyEnglishLoanwords(text)

        text = COMPOUND_UNIT_REGEX.replace(text) { m ->
            val rawNum = m.groupValues[1]
            val unit = m.groupValues[2]
            val parsed = parseBurmeseNumber(rawNum)
            if (parsed != null) " ${toMyanmarDigits(parsed)} $unit " else m.value
        }

        text = SINGLE_UNIT_REGEX.replace(text) { m ->
            val dWord = m.groupValues[1]
            val unit = m.groupValues[2]
            val parsed = DIGIT_WORDS[dWord]
            if (parsed != null) " ${toMyanmarDigits(parsed.toLong())} $unit " else m.value
        }

        text = COMPOUND_REGEX.replace(text) { m ->
            val raw = m.value
            if (raw == "ဆယ်" || raw == "ရာ" || raw == "ထောင်" || raw == "သောင်း" || raw == "သိန်း") {
                raw
            } else {
                val parsed = parseBurmeseNumber(raw)
                if (parsed != null && parsed >= 10L) " ${toMyanmarDigits(parsed)} " else raw
            }
        }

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

        text = text.replace(Regex("(\\S{2,})\\s+\\1(?=\\s|$)"), "$1")
        return text.replace(Regex("\\s{2,}"), " ").trim()
    }

    private fun trimMistakeFromLeft(left: String, right: String): String {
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

        val firstRightToken = right.substringBefore(' ').trimEnd('၊', '။', ',')
        for (suf in POSTPOSITIONS) {
            val idxInRight = firstRightToken.indexOf(suf)
            if (idxInRight > 0 && idxInRight <= 18) {
                if (left.endsWith(suf)) {
                    val lastSpace = left.lastIndexOf(' ')
                    if (lastSpace >= 0) {
                        return left.substring(0, lastSpace).trimEnd(' ', '၊', ',')
                    }
                    val cut = (left.length - suf.length - 8).coerceAtLeast(0)
                    return left.substring(0, cut).trimEnd(' ', '၊', ',')
                }
            }
        }

        val lastSpace = left.lastIndexOf(' ')
        if (lastSpace > 0) {
            val lastTok = left.substring(lastSpace + 1)
            if (UNITS.contains(lastTok)) {
                val prevSpace = left.lastIndexOf(' ', lastSpace - 1)
                if (prevSpace >= 0) return left.substring(0, prevSpace).trimEnd(' ', '၊', ',')
                return ""
            }
            return left.substring(0, lastSpace).trimEnd(' ', '၊', ',')
        }
        return ""
    }

    fun cleanAfterGemini(ctx: Context, geminiText: String): String {
        val p = ctx.prefs()
        val basicOn = p.getBoolean(Settings.PREF_VOICE_CLEANUP, Defaults.PREF_VOICE_CLEANUP)
        val smartOn = p.getBoolean(Settings.PREF_VOICE_SMART_CLEANUP, Defaults.PREF_VOICE_SMART_CLEANUP)
        var out = geminiText.trim()
        if (out.isEmpty()) return out
        if (basicOn) out = applyBasicCleanup(out)
        if (smartOn) out = applySmartCleanup(out)
        out = fixBurmeseSpacing(out)
        if (basicOn) out = applyAutoPunctuation(out)
        return out
    }

    fun cleanTextOffline(ctx: Context, rawText: String): String {
        val p = ctx.prefs()
        val basicOn = p.getBoolean(Settings.PREF_VOICE_CLEANUP, Defaults.PREF_VOICE_CLEANUP)
        val smartOn = p.getBoolean(Settings.PREF_VOICE_SMART_CLEANUP, Defaults.PREF_VOICE_SMART_CLEANUP)
        var out = rawText.trim()
        if (out.isEmpty()) return out
        if (basicOn) out = applyBasicCleanup(out)
        if (smartOn) out = applySmartCleanup(out)
        out = fixBurmeseSpacing(out)
        if (basicOn) out = applyAutoPunctuation(out)
        return out
    }

    fun cleanText(ctx: Context, rawText: String): String {
        val p = ctx.prefs()
        val basicOn = p.getBoolean(Settings.PREF_VOICE_CLEANUP, Defaults.PREF_VOICE_CLEANUP)
        val smartOn = p.getBoolean(Settings.PREF_VOICE_SMART_CLEANUP, Defaults.PREF_VOICE_SMART_CLEANUP)
        var out = rawText.trim()
        if (out.isEmpty()) return out
        if (basicOn) out = applyBasicCleanup(out)
        if (smartOn) out = applySmartCleanup(out)
        out = fixBurmeseSpacing(out)
        if (basicOn) out = applyAutoPunctuation(out)

        if (smartOn) {
            val eng = p.getString(Settings.PREF_TRANS_ENGINE, Defaults.PREF_TRANS_ENGINE)
            val key = (p.getString(Settings.PREF_TRANS_GEMINI_KEY, Defaults.PREF_TRANS_GEMINI_KEY) ?: "").trim()
            val model = p.getString(Settings.PREF_TRANS_GEMINI_MODEL, Defaults.PREF_TRANS_GEMINI_MODEL) ?: Defaults.PREF_TRANS_GEMINI_MODEL
            if (eng == SMBoardTranslateEngine.ENGINE_GEMINI && key.isNotEmpty() && rawText.length >= 10) {
                val aiOut = tryGeminiCleanup(key, model, rawText)
                if (!aiOut.isNullOrBlank()) return cleanAfterGemini(ctx, aiOut)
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
                "1) Do NOT insert spaces between Burmese words. Keep single spaces around English words and digits. " +
                "2) Convert spoken Burmese numbers/times to Burmese digits (e.g. ငါးနာရီ -> ၅ နာရီ, နှစ်ဆယ့်ငါးခု -> ၂၅ ခု). " +
                "3) Convert spoken English loanwords to natural English spelling. " +
                "4) If the speaker corrected themselves (e.g. မဟုတ်ဘူး, ဆောရီး, မှားလို့), remove the mistaken part and trigger word, keeping only the intended meaning. " +
                "5) Add natural Burmese punctuation (။ or ?). Return ONLY the cleaned text.\n\nText: $rawText"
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
