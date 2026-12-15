// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.keyboard

import android.content.Context
import helium314.keyboard.latin.settings.Defaults
import helium314.keyboard.latin.settings.Settings
import helium314.keyboard.latin.utils.prefs

object SMBoardVoiceCleanup {
    private val MY_DIGITS = charArrayOf('၀', '၁', '၂', '၃', '၄', '၅', '၆', '၇', '၈', '၉')

    private val DIGIT_WORDS = linkedMapOf(
        "ခုနစ်" to 7, "ခုနှစ်" to 7,
        "ခြောက်" to 6,
        "တစ်" to 1, "နှစ်" to 2, "သုံး" to 3, "လေး" to 4,
        "ငါး" to 5, "ရှစ်" to 8, "ကိုး" to 9, "သုည" to 0
    )

    private val UNITS = listOf(
        "နာရီ", "မိနစ်", "စက္ကန့်", "ရက်", "ပတ်",
        "ကျပ်", "ဘတ်", "ဒေါ်လာ", "ယူရို", "ယွမ်", "ယန်း", "ဝမ်",
        "ရာခိုင်နှုန်း", "ကီလို", "ဂရမ်", "မီတာ", "လက်မ", "မိုင်",
        "ယောက်", "ချောင်း", "ပုလင်း", "ပန်းကန်", "ထုပ်", "ခွက်",
        "လုံး", "ခု", "ကြိမ်", "ခေါက်", "ထပ်", "လွှာ", "ခန်း", "စောင်", "အုပ်", "မျိုး", "စုံ", "တွဲ", "စီး"
    )

    private const val SAFE_SHORT_UNITS =
        "လ(?!(?:ိုက်|ို့|ို|ည်း|ား|ာ|ျ|ွ|ှ|ေ|ဲ|ံ|့|း|က်|င်|ည်|ပ်|တ်|န်|စ်|မ်|ယ်|ုတ်|ုပ်))|ပေ(?!(?:း|မယ့်|မဲ့|ါ))|ကောင်(?!း)|ခါ(?!း)"

    private const val THONE_VERB_SUFFIX_PAT =
        "(?:ချင်|နေ|တယ်|မယ်|ပြီ|ပြီး|လိုက်|လို့|ကြည့်|ပေး|ပါ|နိုင်|တတ်|ဖူး|စွဲ|ဆောင်|သပ်|ခွင့်|မိ|ခဲ့|ထား|ဦး|အုံး|သေး|ဘူး|တာ|တဲ့|ဖို့|ရင်း|မလို့|လျက်|ပစ်|ဖြုန်း|ကြ(?:တယ်|မယ်|ပါ|ရအောင်)|ရ(?:တယ်|မယ်|ပြီ|ပါ|တာ|တဲ့|လား|ဘူး|အောင်))"

    private val THREE_AS_VERB_SUFFIX_REGEX = Regex("[၃3][ \\t]*($THONE_VERB_SUFFIX_PAT)")
    private val THREE_AS_VERB_PREFIX_REGEX = Regex(
        "(အ|ပြန်|ထပ်|တွဲ|ဆက်|ဝယ်|ယူ|တပ်|လက်)[ \\t]*[၃3](?![ \\t]*(?:${UNITS.joinToString("|") { Regex.escape(it) }}|လ(?:ပိုင်း|ကုန်|မှာ|ကို|က|နဲ့|တိုင်း|လောက်|ကျော်|$)|ပေ(?:အမြင့်|အရှည်|လောက်|$)|ကောင်(?!း)|[၀-၉0-9]))"
    )
    private val MA_THONE_VERB_REGEX = Regex(
        "(?<!အ)(?<!ညီ)(?<!ဆရာ)မ[ \\t]*[၃3](?=[ \\t]*(?:$THONE_VERB_SUFFIX_PAT|ဘူး|နဲ့|တော့|ရ))"
    )

    private val EN_LOANWORDS: List<Pair<String, String>> = listOf(
        // Payments & Myanmar Apps
        "ကေဘီဇက်ပေး" to "KBZPay", "ကေပေး" to "KPay", "ဝေ့ဖ်ပေး" to "WavePay", "ဝေ့ဖ်မန်းနီး" to "Wave Money",
        "အေဝိုင်အေပေး" to "AYA Pay", "စီဘီပေး" to "CB Pay", "ယူအေဘီပေး" to "UAB Pay",
        "မိုဘိုင်းဘဏ်ကင်း" to "Mobile Banking", "အေတီအမ်" to "ATM", "ကျူအာကုဒ်" to "QR code", "ကျူအာ" to "QR",
        "စကန်ဖတ်" to "scan ဖတ်", "စကန်" to "scan", "ကက်ရှ်" to "cash",
        // AI & Voice & Keyboard
        "ဖတ်စ်ဖရီး" to "Fast Free", "ဂျီမီနိုင်း" to "Gemini", "ဂျမ်မာ" to "Gemma",
        "ချက်ဂျီပီတီ" to "ChatGPT", "အိုပင်အေအိုင်" to "OpenAI", "ကလော့ဒ်" to "Claude", "အေအိုင်" to "AI",
        "ဗွိုက်စ်" to "voice", "ဒီလေး" to "delay", "အပ်ဂရိတ်" to "upgrade", "အင်ပရု" to "improve",
        "ဖီချာ" to "feature", "ယူအိုင်" to "UI", "ယူအက်စ်" to "UX", "သီးမ်" to "theme", "ဖောင့်" to "font",
        "ဒတ်မုဒ်" to "Dark Mode", "လိုက်မုဒ်" to "Light Mode", "လေးအောက်" to "layout",
        "ကလင်းအပ်" to "clean up", "စမတ်" to "smart", "အော်တို" to "auto", "မန်နျူရယ်" to "manual",
        "ဖရီးဗားရှင်း" to "free version", "ပရိုဗားရှင်း" to "Pro version",
        // Social & Messaging
        "ဗီဒီယိုကောလ်" to "video call", "ဗီဒီယိုကော" to "video call", "ဗွိုက်စ်ကောလ်" to "voice call",
        "ဗီဒီယို" to "video", "ဗွီဒီယို" to "video", "အော်ဒီယို" to "audio",
        "ကွန်းမန့်" to "comment", "ကွန်မန့်" to "comment", "ကောမန့်" to "comment", "ကွမ့်မန့်" to "comment",
        "ဖေ့စ်ဘွတ်ခ်" to "Facebook", "ဖေ့စ်ဘွတ်" to "Facebook", "ဖေ့ဘွတ်ခ်" to "Facebook", "ဖေ့ဘွတ်" to "Facebook",
        "ယူကျု့" to "YouTube", "ယူကျု" to "YouTube", "ယူကျူ့" to "YouTube", "ယူကျူ" to "YouTube",
        "တစ်ခ်တော့ခ်" to "TikTok", "တစ်တော့ခ်" to "TikTok", "တစ်တော့" to "TikTok", "တစ်ခ်တော့" to "TikTok",
        "အင်စတာဂရမ်" to "Instagram", "အင်စတာ" to "Instagram",
        "မက်ဆင်ဂျာ" to "Messenger", "မက်ဆေ့ချ်" to "message", "မက်ဆေ့" to "message",
        "တယ်လီဂရမ်" to "Telegram", "ဗိုက်ဘာ" to "Viber", "ဝှက်စ်အပ်" to "WhatsApp",
        "ဂစ်ဟပ်" to "GitHub", "ဂစ်ဟတ်" to "GitHub", "နိုရှင်း" to "Notion", "ဒစ်စကော့ဒ်" to "Discord",
        "ဂူဂဲလ်" to "Google", "ဂျီမေးလ်" to "Gmail", "အီးမေးလ်" to "email", "ခရုမ်း" to "Chrome",
        "စခရင်ရှော့" to "screenshot", "စခရင်ရှော့တ်" to "screenshot", "စခရင်ရီကော့" to "screen record", "စခရင်" to "screen",
        "ပရိုဖိုင်" to "profile", "ပို့စ်" to "post", "စတိုရီ" to "story", "ရီးလ်" to "reel", "ရှော့တ်" to "short",
        "ဖော်လိုဝါ" to "follower", "ဖော်လို" to "follow", "ဆပ်စ်ခရိုက်" to "subscribe", "ဆပ်ခရိုက်" to "subscribe",
        "လိုက်ခ်" to "like", "ရှယ်ယာ" to "share", "ဗျူး" to "view", "လိုက်ဖ်" to "live", "စထရင်း" to "stream",
        "ချတ်ဘောက်စ်" to "chatbox", "ချတ်" to "chat", "ဂရုဖ်" to "group", "ဂရု" to "group", "ချန်နယ်" to "channel", "ပေ့ချ်" to "page",
        "လင့်ခ်" to "link", "ကော်ပီ" to "copy", "ပေ့စ်" to "paste", "အက်ဒ်မင်" to "admin",
        "နိုတီဖီကေးရှင်း" to "notification", "နိုတီ" to "noti", "ရီပလိုင်း" to "reply", "ရီအက်" to "react",
        "ဘလော့ခ်" to "block", "အန်ဘလော့ခ်" to "unblock", "ရီပို့တ်" to "report", "မန်ရှင်" to "mention", "တက်ဂ်" to "tag",
        "စတစ်ကာ" to "sticker", "အီမိုဂျီ" to "emoji", "ဖိုတို" to "photo", "ကင်မရာ" to "camera", "ဖီလ်တာ" to "filter",
        "အယ်လ်ဘမ်" to "album", "ပလေးလစ်" to "playlist", "မူဗီ" to "movie", "စီးရီး" to "series", "အက်ပီဆုတ်" to "episode",
        "ပေါ့ဒ်ကတ်စ်" to "podcast", "စပေါ့တီဖိုင်" to "Spotify", "နက်ဖလစ်" to "Netflix",
        // Devices & Tech
        "အိုင်ဖုန်း" to "iPhone", "အိုင်ပက်" to "iPad", "အိုင်အိုအက်စ်" to "iOS", "မက်ဘွတ်" to "MacBook",
        "အန်းဒရွိုက်" to "Android", "ဝင်းဒိုး" to "Windows", "လင်းနပ်စ်" to "Linux",
        "ဆမ်ဆောင်း" to "Samsung", "ရှောင်မီ" to "Xiaomi", "ရက်ဒ်မီ" to "Redmi", "အော့ပို" to "Oppo", "ဗီဗို" to "Vivo", "ရီရယ်လ်မီ" to "Realme",
        "ကွန်ပျူတာ" to "computer", "လက်တော့ပ်" to "laptop", "လက်တော့" to "laptop", "တက်ဘလက်" to "tablet", "မော်နီတာ" to "monitor",
        "ကီးဘုတ်" to "keyboard", "မောက်စ်" to "mouse", "စပီကာ" to "speaker", "ဟက်ဖုန်း" to "headphone", "အီးယားဘတ်" to "earbuds",
        "မိုက်ခရိုဖုန်း" to "microphone", "မိုက်" to "mic",
        "ဘလူးတုသ်" to "Bluetooth", "ဘလူးတု" to "Bluetooth", "ဝိုင်ဖိုင်" to "Wi-Fi", "ဟော့စပေါ့" to "hotspot",
        "အင်တာနက်" to "internet", "နက်ဝေါ့ခ်" to "network", "ဆစ်ဂနယ်" to "signal",
        "အွန်လိုင်း" to "online", "အော့ဖ်လိုင်း" to "offline", "ဒေတာ" to "data", "ဆာဗာ" to "server", "ကလောက်ဒ်" to "cloud",
        "အက်ပလီကေးရှင်း" to "application", "အက်ပ်" to "app", "အေပီကေ" to "APK", "ဆော့ဖ်ဝဲ" to "software", "ဆော့ဝဲ" to "software", "ဟာ့ဒ်ဝဲ" to "hardware",
        "အပ်ဒိတ်" to "update", "ဒေါင်းလုဒ်" to "download", "ဒေါင်းလုတ်" to "download", "အပ်လုဒ်" to "upload",
        "အင်စတော" to "install", "အန်အင်စတော" to "uninstall", "ဗားရှင်း" to "version", "စက်တင်" to "setting", "ဆက်တင်" to "setting",
        "လော့ဂ်အင်" to "login", "လော့အင်" to "login", "လော့ဂ်အောက်" to "logout", "ဆိုင်းအပ်" to "sign up",
        "အကောင့်" to "account", "ပတ်စ်ဝါ့ဒ်" to "password", "ပတ်စ်ဝက်" to "password", "အိုတီပီ" to "OTP", "ဗယ်ရီဖိုင်" to "verify",
        "ဘက်ထရီ" to "battery", "ချာဂျာ" to "charger", "ပါဝါဘဏ်" to "power bank", "ကေဘယ်" to "cable", "အဒက်ပတာ" to "adapter",
        "စတိုးရေ့ချ်" to "storage", "မမ်မိုရီ" to "memory", "ရမ်" to "RAM", "စီပီယူ" to "CPU", "ဂျီပီယူ" to "GPU",
        "ဝက်ဘ်ဆိုက်" to "website", "ဝက်ဆိုက်" to "website", "ဘရောက်ဇာ" to "browser", "ဖိုင်" to "file", "ဖိုဒါ" to "folder",
        "ဘက်ကပ်" to "backup", "ရီစတိုး" to "restore", "ရီစတတ်" to "restart", "ရီဆက်" to "reset",
        "ကုဒ်" to "code", "ဘတ်ဂ်" to "bug", "အယ်ရာ" to "error", "ဖစ်ခ်စ်" to "fix", "တက်စ်" to "test", "ဘီလ်ဒ်" to "build",
        "စပီဒ်" to "speed", "ကွာလတီ" to "quality", "ပရိုင်ဗေစီ" to "privacy", "ဆယ်ကျူရတီ" to "security", "ပါမစ်ရှင်" to "permission",
        // Gaming & Sports
        "မိုဘိုင်းလက်ဂျန့်" to "Mobile Legends", "ဂိမ်း" to "game", "ပလေယာ" to "player", "ဟီးရိုး" to "hero",
        "စကင်း" to "skin", "ရန့်ခ်" to "rank", "ဒိုင်းမွန်း" to "diamond", "စကွက်" to "squad", "မက်ချ်" to "match",
        "လက်ဂ်" to "lag", "အက်ဖ်ပီအက်စ်" to "FPS", "အမ်ဗီပီ" to "MVP", "ကွန်ဘို" to "combo",
        "ပရီးမီးယားလိဂ်" to "Premier League", "ချန်ပီယံလိဂ်" to "Champions League", "ဂိုး" to "goal", "ပင်နယ်တီ" to "penalty",
        // Work, Factory, Business & Daily
        "အိုတီ" to "OT", "အော့ဖ်ဒေး" to "off day", "ဒေးရှစ်" to "day shift", "နိုက်ရှစ်" to "night shift",
        "စီအန်စီ" to "CNC", "မက်ရှင်း" to "machine", "ဆင်ဆာ" to "sensor", "မော်တာ" to "motor", "အော့ဖ်ဆက်" to "offset",
        "မီတင်" to "meeting", "အင်တာဗျူး" to "interview", "စီဗီ" to "CV", "ပရောဂျက်" to "project", "တီးမ်" to "team",
        "အော်ဒါ" to "order", "ဒီလီဗာရီ" to "delivery", "ဒီလီ" to "deli", "ပရိုမိုးရှင်း" to "promotion",
        "ဒစ်စကောင့်" to "discount", "စတော့ခ်" to "stock", "ဘောက်ချာ" to "voucher", "ဘီလ်" to "bill", "အင်ဗွိုက်စ်" to "invoice",
        "ကတ်စတန်မာ" to "customer", "ဆားဗစ်" to "service", "မန်နေဂျာ" to "manager", "စူပါဗိုက်ဇာ" to "supervisor", "လီဒါ" to "leader",
        "ဆယ်လာရီ" to "salary", "ဘိုးနပ်စ်" to "bonus", "ဘတ်ဂျက်" to "budget", "ပလန်" to "plan", "စကက်ဂျူး" to "schedule",
        // Travel, Lifestyle & Everyday
        "ပတ်စ်ပို့" to "passport", "ဗီဇာ" to "visa", "ဝေါ့ခ်ပါမစ်" to "work permit", "တစ်ကက်" to "ticket", "ဟိုတယ်" to "hotel",
        "တက္ကစီ" to "taxi", "ဂရပ်" to "Grab", "ဘတ်စ်ကား" to "bus", "ဘီတီအက်စ်" to "BTS", "အမ်အာတီ" to "MRT",
        "အဲကွန်း" to "aircon", "မီနူး" to "menu", "အိုက်စ်ကော်ဖီ" to "iced coffee", "လာတေး" to "latte", "အမေရိကာနို" to "Americano",
        "ဖက်ရှင်" to "fashion", "စတိုင်" to "style", "ဒီဇိုင်း" to "design", "ဆိုဒ်" to "size", "ကာလာ" to "color", "တက်တူး" to "tattoo",
        "ပါတီ" to "party", "ဘတ်ဒေး" to "birthday", "ဟက်ပီးဘတ်ဒေး" to "Happy Birthday", "နယူးယီးယား" to "New Year",
        "အိုကေ" to "OK", "အိုခေ" to "OK", "သန့်စ်" to "thanks", "သန့်ကျူး" to "thank you", "ဘိုင်ဘိုင်" to "bye bye",
        "ပါဖက်" to "perfect", "စပယ်ရှယ်" to "special", "နော်မယ်" to "normal", "နိုက်စ်" to "nice", "ဖရီး" to "free"
    )

    // ASR phonetic variants: the Burmese-only CTC model renders English words
    // with dropped asat, tone changes and ဖ/ပ-type confusions, so the spoken
    // form often differs from the dictionary spelling above (e.g. offline
    // comes back as အော်ဖလိုင်း / အော်ပလိုင်း, not အော့ဖ်လိုင်း).
    private val EN_VARIANTS: List<Pair<String, String>> = listOf(
        "အော်ဖလိုင်း" to "offline", "အော်ပလိုင်း" to "offline", "အော့လိုင်း" to "offline", "အော်လိုင်း" to "offline",
        "အွန်းလိုင်း" to "online", "အုန်းလိုင်း" to "online", "အုန်လိုင်း" to "online",
        "ပီဒီယို" to "video", "ဖီဒီယို" to "video",
        "ကော့မန့်" to "comment", "ကွမ်းမန့်" to "comment", "ကောမန်း" to "comment", "ကွန်မန်း" to "comment",
        "မီတင်း" to "meeting", "မီးတင်" to "meeting", "မိတင်" to "meeting",
        "ဒလီဗာရီ" to "delivery", "ဒီလီဗာလီ" to "delivery",
        "အက်ဒိတ်" to "update", "အပ်ဒစ်" to "update", "အပ်ဒိပ်" to "update",
        "ဒေါင်လုဒ်" to "download", "ဒေါင်လုတ်" to "download", "အက်လုဒ်" to "upload",
        "အက်ပ်" to "app", "မက်စေ့" to "message", "မက်ဆေ့ဂျ်" to "message",
        "ကောလ်" to "call", "ကော်လ်" to "call", "ဂရုပ်" to "group", "ဂရူ" to "group",
        "ပေချ်" to "page", "ပေ့ဂျ်" to "page", "ပို့စ်" to "post", "ပိုစ်" to "post",
        "ရှဲယာ" to "share", "ဖောလိုး" to "follow", "ဖော်လိုး" to "follow", "ဖလို" to "follow",
        "စက်ခရိုက်" to "subscribe", "ဆတ်ခရိုက်" to "subscribe", "လိုက်ဗ်" to "live",
        "စတြင်း" to "stream", "စထရင်းမ်" to "stream", "အင်တနက်" to "internet",
        "ဝိုင်ဖိုင်း" to "Wi-Fi", "ဝှိုင်ဖိုင်" to "Wi-Fi", "ဘလူတု" to "Bluetooth",
        "ကီးဘုဒ်" to "keyboard", "ကီဘုတ်" to "keyboard", "စခရင်းရှော့" to "screenshot",
        "ဖေ့ဘွက်" to "Facebook", "ဖေ့စ်ဘွက်" to "Facebook", "တစ်တောက်" to "TikTok",
        "ယူကျုပ်" to "YouTube", "ဂျီမီနီ" to "Gemini", "ကလောက်ဒ်" to "cloud",
        "ဆက်တင်း" to "setting", "စက်တင်း" to "setting", "အင်စတောလ်" to "install",
        "လော့အင်န်" to "login", "အကောန့်" to "account", "ပတ်စဝါ့" to "password"
    )

    private val EN_ALL: List<Pair<String, String>> =
        (EN_LOANWORDS + EN_VARIANTS).sortedByDescending { it.first.length }

    private val EN_REGEX = Regex(EN_ALL.joinToString("|") { Regex.escape(it.first) })
    private val EN_MAP = EN_ALL.toMap()

    // --- Phonetic-normalized fallback matching ---
    // Normalize by dropping asat/tone marks (် ့ း) and merging consonant
    // pairs the ASR commonly confuses (ခ/ဂ/ဃ→က, ဆ/ဇ/ဈ→စ, ထ/ဒ/ဓ→တ,
    // ဖ/ဗ/ဘ→ပ, ျ→ြ). Both keys and input go through the same normalization,
    // so အော့ဖ်လိုင်း / အော်ဖလိုင်း / အော်ပလိုင်း all become အေါပလိုင်�.
    // Guards: normalized key must be >= 6 chars, match must start at a base
    // letter and not be followed by a combining mark, and normalized forms
    // that map to two different English words are dropped entirely.
    private const val FUZZY_MIN_LEN = 6

    // Normalized forms that collide with common native words:
    // ကြာကြာ (a long time) from ချာဂျာ charger; တီစိုင (ဒီဆိုင်, this shop)
    // from ဒီဇိုင်း design. These convert only via exact/variant match.
    private val FUZZY_BLOCKLIST = setOf("ကြာကြာ", "တီစိုင")

    private fun normalizePhonetic(s: String): String {
        val sb = StringBuilder(s.length)
        for (c in s) {
            when (c) {
                '်', '့', 'း' -> Unit // asat / tone marks: drop
                'ခ', 'ဂ', 'ဃ' -> sb.append('က')
                'ဆ', 'ဇ', 'ဈ' -> sb.append('စ')
                'ထ', 'ဒ', 'ဓ' -> sb.append('တ')
                'ဖ', 'ဗ', 'ဘ' -> sb.append('ပ')
                'ျ' -> sb.append('ြ')
                else -> sb.append(c)
            }
        }
        return sb.toString()
    }

    private val EN_FUZZY_MAP: Map<String, String> = run {
        val map = HashMap<String, String>()
        val ambiguous = HashSet<String>()
        for ((key, en) in EN_ALL) {
            val n = normalizePhonetic(key)
            if (n.length < FUZZY_MIN_LEN || n in FUZZY_BLOCKLIST) continue
            val prev = map[n]
            if (prev != null && prev != en) ambiguous.add(n) else map[n] = en
        }
        for (n in ambiguous) map.remove(n)
        map
    }

    private val EN_FUZZY_MAX_LEN = EN_FUZZY_MAP.keys.maxOfOrNull { it.length } ?: 0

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

    private val UNIT_PATTERN = UNITS.joinToString("|") { Regex.escape(it) } + "|" + SAFE_SHORT_UNITS

    private val D_PAT = "(?:ခုနစ်|ခုနှစ်|ခြောက်|တစ်|နှစ်|သုံး|လေး|ငါး|ရှစ်|ကိုး|သုည)"
    private val COMPOUND_PAT =
        "(?:(?:$D_PAT)?(?:သန်း|သိန်း|သောင်း|ထောင့်|ထောင်|ရာ့|ရာ|ဆယ့်|ဆယ်)(?:(?:$D_PAT)?(?:သိန်း|သောင်း|ထောင့်|ထောင်|ရာ့|ရာ|ဆယ့်|ဆယ်))*(?:$D_PAT)?(?:ခွဲ)?)"

    private val COMPOUND_REGEX = Regex(COMPOUND_PAT)
    private val SINGLE_UNIT_REGEX = Regex("(?<!သား)(?<!သမီး)(?<!အ)($D_PAT)\\s*($UNIT_PATTERN)")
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

    fun fixThoneVerbContext(input: String): String {
        if (!input.contains('၃') && !input.contains('3')) return input
        var text = input
        text = THREE_AS_VERB_SUFFIX_REGEX.replace(text) { m -> "သုံး${m.groupValues[1]}" }
        text = MA_THONE_VERB_REGEX.replace(text, "မသုံး")
        text = THREE_AS_VERB_PREFIX_REGEX.replace(text) { m -> "${m.groupValues[1]}သုံး" }
        return text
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
        val exact = EN_REGEX.replace(input) { m ->
            val en = EN_MAP[m.value] ?: return@replace m.value
            " $en "
        }
        return applyFuzzyLoanwords(exact)
    }

    /**
     * Second pass for ASR spellings that are not in the variant list:
     * scan the phonetic-normalized text for normalized loanword keys and
     * replace the corresponding original span. Deterministic, longest
     * match first; input is a single voice utterance so this stays cheap.
     */
    private fun applyFuzzyLoanwords(input: String): String {
        if (EN_FUZZY_MAP.isEmpty() || input.length < FUZZY_MIN_LEN) return input

        // Normalized text plus, for each normalized char, its index in input.
        val norm = StringBuilder(input.length)
        val indexMap = IntArray(input.length)
        var normLen = 0
        for (i in input.indices) {
            val c = input[i]
            val mapped = when (c) {
                '်', '့', 'း' -> null
                'ခ', 'ဂ', 'ဃ' -> 'က'
                'ဆ', 'ဇ', 'ဈ' -> 'စ'
                'ထ', 'ဒ', 'ဓ' -> 'တ'
                'ဖ', 'ဗ', 'ဘ' -> 'ပ'
                'ျ' -> 'ြ'
                else -> c
            }
            if (mapped != null) {
                norm.append(mapped)
                indexMap[normLen++] = i
            }
        }
        val normText = norm.toString()

        val out = StringBuilder(input.length + 16)
        var copiedUpTo = 0 // original index already written to out
        var i = 0
        var changed = false
        while (i < normLen) {
            val startOrig = indexMap[i]
            // Match must start at a base letter, not a combining mark, and
            // not right after a medial/virama (i.e. mid-syllable).
            val startCode = input[startOrig].code
            val prevCode = if (startOrig > 0) input[startOrig - 1].code else 0
            if (startCode !in 0x1000..0x102A || prevCode in 0x103B..0x103E) {
                i++
                continue
            }
            var matched = false
            val maxLen = minOf(EN_FUZZY_MAX_LEN, normLen - i)
            for (len in maxLen downTo FUZZY_MIN_LEN) {
                val en = EN_FUZZY_MAP[normText.substring(i, i + len)] ?: continue
                // Extend over trailing asat/tone marks in the original.
                var endOrig = indexMap[i + len - 1] + 1
                while (endOrig < input.length &&
                    (input[endOrig] == '်' || input[endOrig] == '့' || input[endOrig] == 'း')
                ) endOrig++
                // Followed by a combining mark means this is only part of a
                // longer native syllable/word; do not convert.
                if (endOrig < input.length && input[endOrig].code in 0x102B..0x103E) continue
                out.append(input, copiedUpTo, startOrig)
                out.append(' ').append(en).append(' ')
                copiedUpTo = endOrig
                i += len
                matched = true
                changed = true
                break
            }
            if (!matched) i++
        }
        if (!changed) return input
        out.append(input, copiedUpTo, input.length)
        return out.toString()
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
        var text = fixThoneVerbContext(input.trim())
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
        text = fixThoneVerbContext(text)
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
                    if (!isCombiningMark(left[idx])) {
                        return left.substring(0, idx).trimEnd(' ', '၊', ',')
                    }
                }
            }
        }

        val firstRightToken = right.substringBefore(' ').trimEnd('၊', '။', ',')
        for (suf in POSTPOSITIONS) {
            val idxInRight = firstRightToken.indexOf(suf)
            if (idxInRight > 0 && idxInRight <= 18 && left.endsWith(suf)) {
                val preserved = extractPreservedPrefix(left, right)
                if (preserved.isNotEmpty()) return preserved
                return ""
            }
        }

        return extractPreservedPrefix(left, right)
    }

    fun cleanAfterLocalAi(ctx: Context, localAiText: String): String {
        val p = ctx.prefs()
        val basicOn = p.getBoolean(Settings.PREF_VOICE_CLEANUP, Defaults.PREF_VOICE_CLEANUP)
        val smartOn = p.getBoolean(Settings.PREF_VOICE_SMART_CLEANUP, Defaults.PREF_VOICE_SMART_CLEANUP)
        var out = fixThoneVerbContext(fixBurmeseSpacing(localAiText))
        if (out.isEmpty()) return out
        if (basicOn) out = applyBasicCleanup(out)
        if (smartOn) out = applySmartCleanup(out)
        out = fixThoneVerbContext(fixBurmeseSpacing(out))
        if (basicOn) out = applyAutoPunctuation(out)
        return out
    }

    fun cleanAfterGemini(ctx: Context, geminiText: String): String {
        val p = ctx.prefs()
        val basicOn = p.getBoolean(Settings.PREF_VOICE_CLEANUP, Defaults.PREF_VOICE_CLEANUP)
        val smartOn = p.getBoolean(Settings.PREF_VOICE_SMART_CLEANUP, Defaults.PREF_VOICE_SMART_CLEANUP)
        var out = fixThoneVerbContext(fixBurmeseSpacing(geminiText))
        if (out.isEmpty()) return out
        if (basicOn) out = applyBasicCleanup(out)
        if (smartOn) out = applySmartCleanup(out)
        out = fixThoneVerbContext(fixBurmeseSpacing(out))
        if (basicOn) out = applyAutoPunctuation(out)
        return out
    }

    fun cleanTextOffline(ctx: Context, rawText: String): String {
        val p = ctx.prefs()
        val basicOn = p.getBoolean(Settings.PREF_VOICE_CLEANUP, Defaults.PREF_VOICE_CLEANUP)
        val smartOn = p.getBoolean(Settings.PREF_VOICE_SMART_CLEANUP, Defaults.PREF_VOICE_SMART_CLEANUP)
        var out = fixThoneVerbContext(fixBurmeseSpacing(rawText))
        if (out.isEmpty()) return out
        if (basicOn) out = applyBasicCleanup(out)
        if (smartOn) out = applySmartCleanup(out)
        out = fixThoneVerbContext(fixBurmeseSpacing(out))
        if (basicOn) out = applyAutoPunctuation(out)
        return out
    }

    fun cleanText(ctx: Context, rawText: String): String {
        return cleanTextOffline(ctx, rawText)
    }
}
