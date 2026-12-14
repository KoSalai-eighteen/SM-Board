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

    private val SUBJECT_PREFIXES = listOf(
        "ကျွန်တော်တို့", "ကျွန်မတို့", "ကျနော်တို့", "ငါတို့", "သူတို့", "မင်းတို့", "နင်တို့",
        "ကျွန်တော်က", "ကျွန်မက", "ကျနော်က", "ကျွန်တော်", "ကျွန်မ", "ကျနော်",
        "အစ်ကို", "အစ်မ", "ညီလေး", "ညီမလေး", "အမေ", "အဖေ",
        "ကိုယ်", "မင်း", "နင်", "ငါက", "သူက", "ငါ", "သူ"
    )

    private val TIME_PREFIXES = listOf(
        "မနက်ဖြန်မနက်", "မနက်ဖြန်ညနေ", "မနက်ဖြန်ည", "မနက်ဖြန်",
        "ဒီနေ့မနက်", "ဒီနေ့ညနေ", "ဒီနေ့ည", "ဒီနေ့",
        "မနေ့က", "ညက", "မနက်ပိုင်း", "နေ့လယ်ပိုင်း", "ညနေပိုင်း", "ညပိုင်း",
        "တနင်္လာနေ့", "အင်္ဂါနေ့", "ဗုဒ္ဓဟူးနေ့", "ကြာသပတေးနေ့", "သောကြာနေ့", "စနေနေ့", "တနင်္ဂနွေနေ့",
        "မနက်", "နေ့လယ်", "ညနေ", "နောက်နေ့", "ခုနက", "အခု", "ည"
    )

    private val GENERIC_ANCHORS = setOf(
        "သွားတယ်", "သွားမယ်", "သွားပြီ", "သွားနေ", "လာတယ်", "လာမယ်",
        "နေတယ်", "ပါတယ်", "လုပ်တယ်", "လုပ်မယ်", "ရှိတယ်", "ဖြစ်တယ်", "မယ်", "တယ်"
    )

    private val UNIT_PATTERN = UNITS.joinToString("|") { Regex.escape(it) }

    private val D_PAT = "(?:ခုနစ်|ခုနှစ်|ခြောက်|တစ်|နှစ်|သုံး|လေး|ငါး|ရှစ်|ကိုး|သုည)"
    private val COMPOUND_PAT =
        "(?:(?:$D_PAT)?(?:သန်း|သိန်း|သောင်း|ထောင့်|ထောင်|ရာ့|ရာ|ဆယ့်|ဆယ်)(?:(?:$D_PAT)?(?:သိန်း|သောင်း|ထောင့်|ထောင်|ရာ့|ရာ|ဆယ့်|ဆယ်))*(?:$D_PAT)?(?:ခွဲ)?)"

    private val COMPOUND_REGEX = Regex(COMPOUND_PAT)
    private val SINGLE_UNIT_REGEX = Regex("(?<!သား)(?<!သမီး)($D_PAT)\\s*($UNIT_PATTERN)")
    private val COMPOUND_UNIT_REGEX = Regex("($COMPOUND_PAT)\\s*($UNIT_PATTERN)")
    private val HALF_UNIT_REGEX = Regex("([၀-၉]+)($UNIT_PATTERN)")

    private const val CORE_TRIGGER =
        "(?:ခုနကပြောတာဖျက်လိုက်|အကုန်ဖျက်လိုက်|အဲ့ဒါမဟုတ်ပါဘူး|အဲဒါမဟုတ်ပါဘူး|အဲ့ဒါမဟုတ်ဘူး|အဲဒါမဟုတ်ဘူး|အဲ့လိုမဟုတ်ဘူး|အဲလိုမဟုတ်ဘူး|မဟုတ်ပါဘူး|မဟုတ်သေးဘူး|မဟုတ်ဘူးဗျာ|မဟုတ်ဘူးဗျ|မဟုတ်ဘူးနော်|မဟုတ်ဘူးလေ|မဟုတ်ဘူး|ဆောရီးပါ|ဆော်ရီးပါ|ဆောရီးနော်|ဆောရီးဗျာ|ဆောရီး|ဆော်ရီး|sorry|မှားပြောမိလို့|မှားပြောမိတယ်|မှားပြောတယ်|မှားသွားလို့|မှားသွားတယ်|မှားလို့ပါ|မှားလို့|ပြန်ပြောမယ်|ပြင်ပြောမယ်|ပြန်ပြင်မယ်)"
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
    private val MY_TO_DIG_REGEX = Regex("([\u1000-\u103F\u104C-\u109F])([\u1040-\u1049])")
    private val DIG_TO_MY_REGEX = Regex("([\u1040-\u1049])([\u1000-\u103F\u104C-\u109F])")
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
        text = MY_TO_DIG_REGEX.replace(text, "$1 $2")
        text = DIG_TO_MY_REGEX.replace(text, "$1 $2")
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

    private fun isCombiningMark(c: Char): Boolean {
        val code = c.code
        return (code in 0x102B..0x103E) || (code in 0x1056..0x1059) || (code in 0x105E..0x1060)
    }

    private fun extractPreservedPrefix(left: String, right: String): String {
        val rightHasSubject = SUBJECT_PREFIXES.any { right.startsWith(it) }
        val rightHasTime = TIME_PREFIXES.any { right.startsWith(it) }

        var pos = 0
        val sb = StringBuilder()

        // Check Subject -> Time OR Time -> Subject order at start of left
        for (pass in 0 until 2) {
            val rem = left.substring(pos).trimStart()
            val sub = SUBJECT_PREFIXES.firstOrNull { rem.startsWith(it) }
            if (sub != null && !rightHasSubject && sb.isEmpty()) {
                sb.append(sub)
                pos = left.indexOf(sub, pos) + sub.length
                continue
            }
            val tim = TIME_PREFIXES.firstOrNull { rem.startsWith(it) }
            if (tim != null && !rightHasTime) {
                if (sb.isNotEmpty()) sb.append(' ')
                sb.append(tim)
                pos = left.indexOf(tim, pos) + tim.length
                continue
            }
            break
        }

        val kept = sb.toString().trim()
        return if (kept.isNotEmpty() && kept.length < left.length) kept else ""
    }

    fun applySmartCleanup(input: String): String {
        var text = input.trim()
        if (text.isEmpty()) return text

        var safety = 0
        while (safety < 8) {
            safety++
            val match = TRIGGER_REGEX.find(text) ?: break
            val trig = match.value
            val leftAll = text.substring(0, match.range.first).trimEnd(' ', '၊', ',', '။', '-')
            val rightRaw = text.substring(match.range.last + 1).trimStart(' ', '၊', ',', '။', '-')

            if (rightRaw.isEmpty()) {
                text = if (trig.contains("ဖျက်")) "" else leftAll
                break
            }
            if (leftAll.isEmpty()) {
                text = rightRaw
                continue
            }

            // Protect earlier completed sentences before the last '။'
            val lastSentEnd = leftAll.lastIndexOf('။')
            val keptPrior = if (lastSentEnd >= 0) leftAll.substring(0, lastSentEnd + 1).trim() else ""
            val leftClause = if (lastSentEnd >= 0) leftAll.substring(lastSentEnd + 1).trim() else leftAll

            val trimmedClause = trimMistakeFromLeft(leftClause, rightRaw)
            val mergedClause = if (trimmedClause.isEmpty()) rightRaw else "$trimmedClause $rightRaw"
            text = if (keptPrior.isEmpty()) mergedClause else "$keptPrior $mergedClause"
            text = text.replace(Regex("\\s{2,}"), " ").trim()
        }

        text = text.replace(Regex("(\\S{2,})\\s+\\1(?=\\s|$)"), "$1")
        return text.replace(Regex("\\s{2,}"), " ").trim()
    }

    private fun trimMistakeFromLeft(left: String, right: String): String {
        if (left.isEmpty()) return ""

        // Case 1: Replacement starts with number + unit (e.g. "၈ နာရီကျရင်သွားမယ်")
        val numUnit = NUM_UNIT_START_REGEX.find(right)
        if (numUnit != null) {
            val unit = numUnit.groupValues[2]
            val sameUnitInLeft = Regex("[၀-၉0-9]+\\s*${Regex.escape(unit)}").findAll(left).lastOrNull()
            if (sameUnitInLeft != null && sameUnitInLeft.range.first >= left.length - 60) {
                return left.substring(0, sameUnitInLeft.range.first).trimEnd(' ', '၊', ',')
            }
            val anyNumInLeft = Regex("[၀-၉0-9]+\\s*(?:$UNIT_PATTERN)?").findAll(left).lastOrNull()
            if (anyNumInLeft != null && anyNumInLeft.range.first >= left.length - 50) {
                return left.substring(0, anyNumInLeft.range.first).trimEnd(' ', '၊', ',')
            }
        }

        // Case 2: Shared stem/anchor near start of right (e.g. "သူပြင်သွားနေတယ်" vs "အပြင်သွားတယ်" -> keeps "သူ")
        val maxOff = minOf(2, (right.length - 4).coerceAtLeast(0))
        for (off in 0..maxOff) {
            if (isCombiningMark(right[off])) continue
            val maxLen = minOf(8, right.length - off)
            for (len in maxLen downTo 4) {
                val anchor = right.substring(off, off + len)
                if (anchor.contains(' ') || GENERIC_ANCHORS.contains(anchor)) continue
                val idx = left.lastIndexOf(anchor)
                if (idx >= 0) {
                    if (idx == 0) return ""
                    // Ensure we don't split inside a Burmese combining sequence
                    if (!isCombiningMark(left[idx])) {
                        return left.substring(0, idx).trimEnd(' ', '၊', ',')
                    }
                }
            }
        }

        // Case 3: Replacement shares a Burmese postposition (e.g. "ကော်ဖီဆိုင်မှာ" vs "စားသောက်ဆိုင်မှာ")
        val firstRightToken = right.substringBefore(' ').trimEnd('၊', '။', ',')
        for (suf in POSTPOSITIONS) {
            val idxInRight = firstRightToken.indexOf(suf)
            if (idxInRight > 0 && idxInRight <= 18 && left.endsWith(suf)) {
                val preserved = extractPreservedPrefix(left, right)
                if (preserved.isNotEmpty()) return preserved
                return ""
            }
        }

        // Case 4: Preserve unchanged leading subject/time-of-day (e.g. "သူ", "မနက်") if right didn't provide a new one;
        // otherwise replace the entire mistaken clause cleanly (NEVER chop only the trailing "တယ်")
        return extractPreservedPrefix(left, right)
    }

    fun cleanAfterGemini(ctx: Context, geminiText: String): String {
        val p = ctx.prefs()
        val basicOn = p.getBoolean(Settings.PREF_VOICE_CLEANUP, Defaults.PREF_VOICE_CLEANUP)
        val smartOn = p.getBoolean(Settings.PREF_VOICE_SMART_CLEANUP, Defaults.PREF_VOICE_SMART_CLEANUP)
        var out = fixBurmeseSpacing(geminiText)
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
        var out = fixBurmeseSpacing(rawText)
        if (out.isEmpty()) return out
        if (basicOn) out = applyBasicCleanup(out)
        if (smartOn) out = applySmartCleanup(out)
        out = fixBurmeseSpacing(out)
        if (basicOn) out = applyAutoPunctuation(out)
        return out
    }

    fun cleanText(ctx: Context, rawText: String): String {
        return cleanTextOffline(ctx, rawText)
    }
}
