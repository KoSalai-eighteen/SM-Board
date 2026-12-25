package helium314.keyboard.latin.suggestions

import android.content.Context
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

/**
 * SM-Board v1.2.0 Pro Offline Myanglish Engine:
 * 1. User Custom Shortcuts (highest priority, editable in Settings)
 * 2. User Learning (per-word & bigram frequency, resettable in Settings)
 * 3. Curated Chat/Slang Dictionary (assets/smboard/myanglish_dict.tsv)
 * 4. 41,000+ Official Burmese Word Reverse Index (assets/smboard/myanglish_auto.tsv)
 * 5. Compound DP Segmenter + Phonetic Transliterator
 * 6. 150+ Conversational Burmese Next-Word Predictions + User Burmese Bigrams
 */
object SMBoardMyanglishEngine {

    private const val PREF_USER = "smboard_myanglish_user"
    private const val PREF_CUSTOM = "smboard_myanglish_custom"
    private const val MAX_USER_ENTRIES = 1600

    @Volatile private var loaded = false
    @Volatile private var autoLoaded = false
    @Volatile private var burmeseLoaded = false

    private val dict = HashMap<String, List<String>>(2048)
    private val sortedKeys = ArrayList<String>(2048)
    private val autoDict = HashMap<String, List<String>>(65536)
    private val autoSortedKeys = ArrayList<String>(65536)

    private val customShortcuts = ConcurrentHashMap<String, String>()
    private val userWordPrefs = ConcurrentHashMap<String, MutableMap<String, Int>>()
    private val userBigramPrefs = ConcurrentHashMap<String, MutableMap<String, Int>>()
    private val userBurmeseNextPrefs = ConcurrentHashMap<String, MutableMap<String, Int>>()
    private val realBurmeseWords = HashSet<String>(65536)

    // Common English words that also exist as Myanglish spellings (to=တို, me=မယ်,
    // go=ကို, call=ခေါ်, ...). These are never auto-converted on space/punctuation
    // from the curated dictionary or context bigrams; they still appear in the
    // suggestion strip, and an explicit pick (learned) or a custom shortcut
    // overrides the guard. Core Myanglish particles that are not common English
    // (ma, par, mal, nay, shi, ya, ...) are intentionally not listed.
    private val englishGuardWords: Set<String> = setOf(
        "aeroplane", "all", "am", "an", "and", "are", "as", "at", "be", "bill",
        "but", "by", "call", "can", "chat", "day", "did", "do", "down", "for",
        "from", "game", "get", "go", "good", "got", "have", "he", "hello", "hi",
        "home", "how", "i", "if", "in", "is", "it", "just", "know", "like",
        "line", "love", "may", "me", "miss", "morning", "my", "night", "no",
        "not", "now", "of", "on", "one", "or", "our", "out", "phone", "please",
        "save", "send", "set", "she", "shit", "so", "sorry", "thank", "thanks",
        "than", "that", "the", "they", "this", "time", "to", "today", "tomorrow",
        "up", "us", "was", "way", "we", "what", "when", "where", "who", "why",
        "will", "win", "with", "work", "yes", "yesterday", "you", "your"
    )

    // Contextual Myanglish bigrams: prevBurmese -> (myanglishKey -> preferredBurmese)
    private val contextBigrams: Map<String, Map<String, String>> = mapOf(
        "ဘာ" to mapOf("lote" to "လုပ်", "loke" to "လုပ်", "phyit" to "ဖြစ်", "sarr" to "စား", "sar" to "စား", "lo" to "လို့", "loe" to "လို့", "pyaw" to "ပြော", "bar" to "ဘာ"),
        "လုပ်" to mapOf("nay" to "နေ", "ne" to "နေ", "nae" to "နေ", "tal" to "တယ်", "tl" to "တယ်", "mal" to "မယ်", "ml" to "မယ်", "par" to "ပါ", "p" to "ပြီး", "pee" to "ပြီး", "pyee" to "ပြီး"),
        "နေ" to mapOf("lel" to "လဲ", "lae" to "လဲ", "le" to "လဲ", "ll" to "လဲ", "kaung" to "ကောင်း", "tal" to "တယ်", "tl" to "တယ်", "par" to "ပါ", "p" to "ပြီ", "pyi" to "ပြီ", "lar" to "လား"),
        "ကောင်း" to mapOf("lar" to "လား", "la" to "လား", "tal" to "တယ်", "tl" to "တယ်", "par" to "ပါတယ်"),
        "မင်္ဂလာ" to mapOf("bar" to "ပါ", "par" to "ပါ", "ba" to "ပါ", "pa" to "ပါ"),
        "အဆင်" to mapOf("pyay" to "ပြေ", "pyae" to "ပြေ"),
        "ပြေ" to mapOf("lar" to "လား", "la" to "လား", "tal" to "တယ်", "tl" to "တယ်", "par" to "ပါတယ်"),
        "ကျေးဇူး" to mapOf("par" to "ပါ", "bar" to "ပါ", "tin" to "တင်", "myar" to "များ"),
        "ကျေး" to mapOf("zuu" to "ဇူး", "zu" to "ဇူး"),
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

    // Rich everyday Burmese Next-Word Predictions (works in Dedicated Myanglish, Toggle & Myanmar layout)
    private val burmeseNextWordMap: Map<String, List<String>> = mapOf(
        "မင်္ဂလာပါ" to listOf("နေကောင်းလား", "အဆင်ပြေလား", "ဘာလုပ်နေလဲ"),
        "မင်္ဂလာ" to listOf("ပါ", "နံနက်ခင်းပါ"),
        "နေကောင်း" to listOf("လား", "ပါတယ်", "တယ်"),
        "နေကောင်းလား" to listOf("ဘာလုပ်နေလဲ", "အဆင်ပြေလား", "စားပြီးပြီလား"),
        "နေကောင်းပါတယ်" to listOf("ကျေးဇူးပါ", "အဆင်ပြေပါတယ်"),
        "အဆင်" to listOf("ပြေလား", "ပြေတယ်", "ပြေပါတယ်"),
        "အဆင်ပြေ" to listOf("လား", "တယ်", "ပါတယ်", "မလား"),
        "အဆင်ပြေလား" to listOf("ဘာလုပ်နေလဲ", "အလုပ်အဆင်ပြေလား"),
        "ဘာ" to listOf("လုပ်နေလဲ", "ဖြစ်လို့လဲ", "စားပြီးပြီလား", "လို့လဲ", "စားမလဲ"),
        "ဘာလုပ်" to listOf("နေလဲ", "မလဲ", "နေတာလဲ"),
        "ဘာလုပ်နေ" to listOf("လဲ", "တာလဲ"),
        "ဘာဖြစ်" to listOf("လို့လဲ", "လဲ", "သွားလဲ"),
        "ဘယ်" to listOf("သွားမလဲ", "မှာလဲ", "လောက်လဲ", "သူလဲ", "လိုလဲ", "တော့လဲ"),
        "ဘယ်သွား" to listOf("မလဲ", "နေလဲ", "တာလဲ"),
        "ဘယ်မှာ" to listOf("လဲ", "နေလဲ", "ရှိလဲ"),
        "ဘယ်လောက်" to listOf("လဲ", "ကျလဲ", "ကြာမလဲ"),
        "ဘယ်လို" to listOf("လဲ", "လုပ်မလဲ", "နေလဲ"),
        "စား" to listOf("ပြီးပြီလား", "ပြီးပြီ", "ကောင်းတယ်", "မယ်", "နေတယ်"),
        "စားပြီး" to listOf("ပြီလား", "ပြီ"),
        "ထမင်း" to listOf("စားပြီးပြီလား", "စားပြီးပြီ", "စားမယ်", "ချက်နေတယ်"),
        "ဗိုက်" to listOf("ဆာတယ်", "ဆာနေပြီ", "ပြည့်ပြီ"),
        "ကျေးဇူး" to listOf("ပါ", "တင်ပါတယ်", "အများကြီးတင်ပါတယ်"),
        "ကျေးဇူးတင်" to listOf("ပါတယ်"),
        "ဟုတ်" to listOf("တယ်", "ပါတယ်", "ကဲ့", "လား"),
        "ဟုတ်ကဲ့" to listOf("ကျေးဇူးပါ", "ပါ", "နားလည်ပါပြီ"),
        "မဟုတ်" to listOf("ဘူး", "ပါဘူး"),
        "မ" to listOf("သိဘူး", "ရှိဘူး", "ရဘူး", "ဟုတ်ဘူး", "ကောင်းဘူး", "အားဘူး"),
        "မသိ" to listOf("ဘူး", "ပါဘူး", "သေးဘူး"),
        "မရှိ" to listOf("ဘူး", "ပါဘူး", "တော့ဘူး"),
        "မရ" to listOf("ဘူး", "ပါဘူး", "သေးဘူး"),
        "ရ" to listOf("တယ်", "ပါတယ်", "မလား", "ပြီ"),
        "သိ" to listOf("တယ်", "ပါတယ်", "လား", "ပြီ"),
        "ရှိ" to listOf("တယ်", "ပါတယ်", "လား", "သေးလား"),
        "ကောင်း" to listOf("တယ်", "ပါတယ်", "လား", "ကောင်းနေ"),
        "လုပ်" to listOf("နေတယ်", "နေလဲ", "မယ်", "ပြီးပြီ", "ပါ", "ကြည့်"),
        "နေ" to listOf("တယ်", "လဲ", "ကောင်းလား", "ပြီ", "ပါတယ်"),
        "သွား" to listOf("မယ်", "တော့မယ်", "ပြီ", "နေပြီ", "လိုက်မယ်", "ချင်တယ်"),
        "ပြန်" to listOf("လာပြီ", "သွားပြီ", "တော့မယ်", "တွေ့မယ်", "ပြောမယ်", "ရောက်ပြီ"),
        "ရောက်" to listOf("ပြီ", "ပြီလား", "နေပြီ", "တော့မယ်"),
        "လာ" to listOf("ပြီ", "မယ်", "နေပြီ", "ပါ", "ခဲ့"),
        "အိပ်" to listOf("တော့မယ်", "နေပြီလား", "ပျော်နေပြီ", "ကောင်းလား"),
        "ခဏ" to listOf("လေး", "စောင့်ပါ", "နေဦး", "နားမယ်"),
        "ခဏလေး" to listOf("စောင့်ပါ", "နော်", "ပါ"),
        "အခု" to listOf("ဘယ်မှာလဲ", "ဘာလုပ်နေလဲ", "ပဲ", "လာနေပြီ", "ပြီးပြီ"),
        "ဒီနေ့" to listOf("အလုပ်ဆင်းလား", "ပိတ်ရက်လား", "ဘာလုပ်မလဲ", "အဆင်ပြေလား"),
        "မနက်ဖြန်" to listOf("တွေ့မယ်", "ပြန်တွေ့မယ်", "အလုပ်ဆင်းမယ်", "ပိတ်ရက်"),
        "မနေ့က" to listOf("ဘာဖြစ်လဲ", "အလုပ်များတယ်"),
        "ညနေ" to listOf("တွေ့မယ်", "ပြန်မယ်", "ကျရင်"),
        "နောက်မှ" to listOf("ပြန်ခေါ်မယ်", "ပြန်တွေ့မယ်", "ပြောမယ်"),
        "အလုပ်" to listOf("ဆင်းနေလား", "ပိတ်လား", "များတယ်", "အဆင်ပြေလား", "ပြီးပြီ"),
        "အလုပ်ဆင်း" to listOf("နေတယ်", "ပြီ", "မယ်", "လား"),
        "အိုတီ" to listOf("ရှိလား", "ဆင်းမယ်", "ရှိတယ်", "မရှိဘူး"),
        "စက်ရုံ" to listOf("မှာ", "ရောက်ပြီ", "ပိတ်တယ်"),
        "လစာ" to listOf("ထုတ်ပြီ", "ရောက်ပြီ", "ထုတ်မယ်"),
        "ပိုက်ဆံ" to listOf("လွှဲပြီးပြီ", "ရှိလား", "ပို့ပေးမယ်"),
        "ဖုန်း" to listOf("ဆက်မယ်", "ဆက်လိုက်", "ကိုင်ပါ", "အားကုန်နေပြီ"),
        "စိတ်" to listOf("မပူနဲ့", "ချ", "ဆိုးနေလား", "ကောင်းတယ်", "ညစ်တယ်"),
        "စိတ်မပူ" to listOf("နဲ့", "ပါနဲ့"),
        "သတိ" to listOf("ရတယ်", "ထားပါ", "ရနေတယ်"),
        "နား" to listOf("လည်တယ်", "မလည်ဘူး", "ထောင်ပါ", "ရက်"),
        "နားလည်" to listOf("တယ်", "ပါပြီ", "လား"),
        "ဂရု" to listOf("စိုက်ပါ", "စိုက်နော်"),
        "ကျွန်တော်" to listOf("လည်း", "က", "တို့", "အခု", "မသိဘူး"),
        "ကျွန်မ" to listOf("လည်း", "က", "တို့", "အခု"),
        "ငါ" to listOf("လည်း", "က", "တို့", "မသိဘူး", "သွားတော့မယ်"),
        "မင်း" to listOf("ဘာလုပ်နေလဲ", "ဘယ်မှာလဲ", "အဆင်ပြေလား"),
        "သူ" to listOf("တို့", "က", "လည်း", "ပြောတယ်"),
        "ကိုကြီး" to listOf("နေကောင်းလား", "ဘာလုပ်နေလဲ", "အဆင်ပြေလား"),
        "ညီလေး" to listOf("နေကောင်းလား", "ဘာလုပ်နေလဲ", "စားပြီးပြီလား"),
        "အမေ" to listOf("နေကောင်းလား", "စားပြီးပြီလား"),
        "အဖေ" to listOf("နေကောင်းလား", "စားပြီးပြီလား"),
        "သူငယ်ချင်း" to listOf("နေကောင်းလား", "ဘာလုပ်နေလဲ"),
        "ဒါပေမဲ့" to listOf("အဆင်ပြေပါတယ်", "မရဘူး", "ကောင်းတယ်"),
        "ဒါနဲ့" to listOf("မေးမလို့", "ပြောမလို့", "ဘယ်မှာလဲ"),
        "အဲ့ဒါ" to listOf("ကြောင့်", "ပေါ့", "လေ", "ဟုတ်တယ်"),
        "တကယ်" to listOf("လား", "ပြောတာ", "ကောင်းတယ်", "ပါ"),
        "အရမ်း" to listOf("ကောင်းတယ်", "လှတယ်", "ပင်ပန်းတယ်", "မိုက်တယ်", "ချစ်တယ်"),
        "တော်တော်" to listOf("ကောင်းတယ်", "လေး", "ပင်ပန်းတယ်"),
        "နည်းနည်း" to listOf("ပဲ", "လေး", "စောင့်ပါ"),
        "ပြော" to listOf("ပါ", "ကြည့်", "တယ်", "ပြမယ်", "လိုက်"),
        "ပေး" to listOf("ပါ", "မယ်", "လိုက်", "ပြီးပြီ"),
        "ပို့" to listOf("ပေးမယ်", "ပြီးပြီ", "လိုက်မယ်", "ပေးပါ"),
        "ကြည့်" to listOf("လိုက်", "မယ်", "နေတယ်", "ပါဦး"),
        "စောင့်" to listOf("နေတယ်", "ပါဦး", "ပေးပါ"),
        "ဝယ်" to listOf("မယ်", "ပြီးပြီ", "လာမယ်"),
        "ချစ်" to listOf("တယ်", "ပါတယ်", "စရာလေး"),
        "လွမ်း" to listOf("တယ်", "နေတယ်", "ပါတယ်"),
        "ပင်ပန်း" to listOf("တယ်", "နေပြီ", "လား"),
        "မော" to listOf("တယ်", "နေပြီ", "လား"),
        "လိုင်း" to listOf("မကောင်းဘူး", "ကောင်းတယ်", "ကျနေတယ်"),
        "ဘာမှ" to listOf("မဖြစ်ဘူး", "မဟုတ်ဘူး", "မရှိဘူး"),
        "ပြီး" to listOf("ပြီ", "ပြီလား", "တော့မယ်", "ရင်"),
        "ပြီးပြီ" to listOf("လား", "နော်", "ဗျ"),
        "ပြီ" to listOf("လား", "နော်"),
        "တစ်" to listOf("ခု", "ယောက်", "ခါ", "ရက်", "လ", "နှစ်"),
        "နှစ်" to listOf("ခု", "ယောက်", "ခါ", "ရက်", "နာရီ"),
        "သုံး" to listOf("ခု", "ယောက်", "ရက်", "နာရီ"),
        "မြန်မာ" to listOf("စာ", "နိုင်ငံ", "လို", "ပြည်"),
        "ထိုင်း" to listOf("စကား", "နိုင်ငံ", "လို", "ဘတ်"),
        "ရန်ကုန်" to listOf("မှာ", "သွားမယ်", "ပြန်မယ်"),
        "ဘန်ကောက်" to listOf("မှာ", "သွားမယ်"),
        "အိုကေ" to listOf("ပါ", "နော်", "ကျေးဇူးပါ"),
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
        if (!loaded) {
            synchronized(this) {
                if (!loaded) {
                    runCatching {
                        context.assets.open("smboard/myanglish_dict.tsv").bufferedReader().useLines { lines ->
                            dict.putAll(parseCuratedDict(lines.asIterable()))
                        }
                    }
                    sortedKeys.clear()
                    sortedKeys.addAll(dict.keys)
                    sortedKeys.sort()
                    loadUserPrefs(context)
                    loadCustomShortcuts(context)
                    loaded = true
                }
            }
        }
        if (!autoLoaded || !burmeseLoaded) {
            val appCtx = context.applicationContext
            Thread {
                loadAutoIndex(appCtx)
                loadBurmeseValidationSet(appCtx)
            }.start()
        }
    }

    private fun loadAutoIndex(appCtx: Context) {
        if (autoLoaded) return
        synchronized(autoDict) {
            if (autoLoaded) return
            runCatching {
                appCtx.assets.open("smboard/myanglish_auto.tsv").bufferedReader().useLines { lines ->
                    lines.forEach { raw ->
                        val tab = raw.indexOf('	')
                        if (tab <= 0) return@forEach
                        val key = raw.substring(0, tab)
                        val vals = raw.substring(tab + 1).split('|').filter { it.isNotEmpty() }
                        if (vals.isNotEmpty()) {
                            autoDict[key] = vals
                        }
                    }
                }
                autoSortedKeys.clear()
                autoSortedKeys.addAll(autoDict.keys)
                autoSortedKeys.sort()
            }
            autoLoaded = true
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
                        if (w.isNotEmpty() && w.length <= 18) realBurmeseWords.add(w)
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
                when {
                    keyPart.startsWith("b:") -> {
                        val map = userBigramPrefs.getOrPut(keyPart.substring(2)) { ConcurrentHashMap() }
                        map[wordPart] = count
                    }
                    keyPart.startsWith("n:") -> {
                        val map = userBurmeseNextPrefs.getOrPut(keyPart.substring(2)) { ConcurrentHashMap() }
                        map[wordPart] = count
                    }
                    else -> {
                        val map = userWordPrefs.getOrPut(keyPart) { ConcurrentHashMap() }
                        map[wordPart] = count
                    }
                }
            }
        }
    }

    private fun loadCustomShortcuts(context: Context) {
        runCatching {
            val sp = context.getSharedPreferences(PREF_CUSTOM, Context.MODE_PRIVATE)
            customShortcuts.clear()
            for ((k, v) in sp.all) {
                val s = (v as? String)?.trim()
                val nk = normalizeAscii(k)
                if (nk.isNotEmpty() && !s.isNullOrEmpty()) {
                    customShortcuts[nk] = s
                }
            }
        }
    }

    // --- Public Settings Management API ---
    fun getCustomShortcuts(context: Context): List<Pair<String, String>> {
        ensureLoaded(context)
        return customShortcuts.entries.sortedBy { it.key }.map { it.key to it.value }
    }

    fun addCustomShortcut(context: Context, rawKey: String, burmeseValue: String): Boolean {
        val k = normalizeAscii(rawKey)
        val v = burmeseValue.trim()
        if (k.isEmpty() || v.isEmpty()) return false
        ensureLoaded(context)
        customShortcuts[k] = v
        runCatching {
            context.getSharedPreferences(PREF_CUSTOM, Context.MODE_PRIVATE)
                .edit().putString(k, v).apply()
        }
        return true
    }

    fun removeCustomShortcut(context: Context, rawKey: String) {
        val k = normalizeAscii(rawKey)
        customShortcuts.remove(k)
        runCatching {
            context.getSharedPreferences(PREF_CUSTOM, Context.MODE_PRIVATE)
                .edit().remove(k).apply()
        }
    }

    fun getLearnedCount(context: Context): Int {
        return runCatching {
            context.getSharedPreferences(PREF_USER, Context.MODE_PRIVATE).all.size
        }.getOrDefault(0)
    }

    fun clearUserLearning(context: Context) {
        userWordPrefs.clear()
        userBigramPrefs.clear()
        userBurmeseNextPrefs.clear()
        runCatching {
            context.getSharedPreferences(PREF_USER, Context.MODE_PRIVATE).edit().clear().apply()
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
        var nKeyFull: String? = null
        var newNCnt = 0
        if (!prevBurmese.isNullOrEmpty()) {
            val bk = "$prevBurmese>$key"
            val bMap = userBigramPrefs.getOrPut(bk) { ConcurrentHashMap() }
            newBCnt = (bMap[chosenBurmese] ?: 0) + 1
            bMap[chosenBurmese] = newBCnt
            bKeyFull = "b:$bk|$chosenBurmese"

            val nMap = userBurmeseNextPrefs.getOrPut(prevBurmese) { ConcurrentHashMap() }
            newNCnt = (nMap[chosenBurmese] ?: 0) + 1
            nMap[chosenBurmese] = newNCnt
            nKeyFull = "n:$prevBurmese|$chosenBurmese"
        }

        runCatching {
            val sp = context.getSharedPreferences(PREF_USER, Context.MODE_PRIVATE)
            val ed = sp.edit()
            if (sp.all.size > MAX_USER_ENTRIES) {
                val toDrop = sp.all.entries
                    .filter { it.value is Int }
                    .sortedBy { it.value as Int }
                    .take(250)
                for (e in toDrop) ed.remove(e.key)
            }
            ed.putInt("$key|$chosenBurmese", newCnt)
            if (bKeyFull != null) ed.putInt(bKeyFull, newBCnt)
            if (nKeyFull != null) ed.putInt(nKeyFull, newNCnt)
            ed.apply()
        }
    }

    fun decrementUserSelection(context: Context, rawTyped: String, chosenBurmese: String) {
        val key = normalizeAscii(rawTyped)
        if (key.isEmpty() || chosenBurmese.isEmpty()) return
        val wMap = userWordPrefs[key] ?: return
        val cur = wMap[chosenBurmese] ?: return
        val next = (cur - 1).coerceAtLeast(0)
        if (next == 0) wMap.remove(chosenBurmese) else wMap[chosenBurmese] = next
        runCatching {
            val ed = context.getSharedPreferences(PREF_USER, Context.MODE_PRIVATE).edit()
            if (next == 0) ed.remove("$key|$chosenBurmese") else ed.putInt("$key|$chosenBurmese", next)
            ed.apply()
        }
    }

    fun suggestBurmeseNextWords(context: Context, textBeforeCursor: CharSequence?, maxResults: Int = 5): List<String> {
        if (textBeforeCursor.isNullOrEmpty() || maxResults <= 0) return emptyList()
        ensureLoaded(context)
        var end = textBeforeCursor.length
        while (end > 0 && textBeforeCursor[end - 1] == ' ') end--
        if (end == 0) return emptyList()
        if (!MBoardSuggestionHelper.isBurmeseLetter(textBeforeCursor[end - 1])) return emptyList()

        var start = end
        while (start > 0 && MBoardSuggestionHelper.isBurmeseLetter(textBeforeCursor[start - 1])) {
            start--
            if (end - start >= 18) break
        }
        val tail = textBeforeCursor.subSequence(start, end).toString()
        if (tail.isEmpty()) return emptyList()

        val out = LinkedHashSet<String>(maxResults * 2)
        // Match longest suffix first, but only at syllable boundaries
        // (pyidaungsu-style segmentation), so a key never matches mid-syllable.
        val starts = helium314.keyboard.latin.utils.MyanmarSegmenter.boundaries(tail)
            .filter { tail.length - it <= 12 }
        for (start in starts) {
            val sub = tail.substring(start)
            // User learned Burmese next words first
            userBurmeseNextPrefs[sub]?.entries
                ?.sortedByDescending { it.value }
                ?.forEach { (w, _) ->
                    if (out.size < maxResults) out.add(w)
                }
            // Built-in 150+ conversational Burmese next words
            burmeseNextWordMap[sub]?.forEach { w ->
                if (out.size < maxResults) out.add(w)
            }
            if (out.size >= maxResults) break
        }
        return out.take(maxResults)
    }

    fun convertSentence(context: Context, text: String): String {
        ensureLoaded(context)
        val out = convertSentencePreservingSpaces(text) { core, prevMm, sentenceStart ->
            if (!core.all { it in 'a'..'z' || it in 'A'..'Z' }) {
                null
            } else if (isGuardedFromConversion(core, prevMm, sentenceStart)) {
                // English words and capitalized names stay as typed, even in
                // whole-sentence conversion, unless the user explicitly taught
                // this spelling via a custom shortcut or a suggestion pick.
                null
            } else {
                suggest(context, core, prevMm, maxResults = 1).firstOrNull()
            }
        }
        return out.ifBlank { text }
    }

    /**
     * Pure sentence conversion: whitespace between words is preserved exactly
     * (multiple spaces, tabs, newlines). [convertWord] returns the replacement
     * for a word core, or null to keep it as typed. It receives the previous
     * word's output (converted or kept) and whether this word starts a sentence.
     */
    internal fun convertSentencePreservingSpaces(
        text: String,
        convertWord: (core: String, prevConverted: String?, isSentenceStart: Boolean) -> String?
    ): String {
        if (text.isEmpty()) return text
        val tokens = text.split(Regex("(?<=\\s)|(?=\\s)"))
        val sb = StringBuilder(text.length * 2)
        var prevMm: String? = null
        var sentenceStart = true
        for (tok in tokens) {
            if (tok.isEmpty()) continue
            if (tok.isBlank()) {
                sb.append(tok)
                if (tok.contains('\n')) sentenceStart = true
                continue
            }
            // Separate leading/trailing punctuation
            var start = 0
            var end = tok.length
            while (start < end && !tok[start].isLetter()) start++
            while (end > start && !tok[end - 1].isLetter()) end--
            val lead = tok.substring(0, start)
            val core = tok.substring(start, end)
            val trail = tok.substring(end)
            sb.append(lead)
            if (core.isNotEmpty()) {
                val converted = convertWord(core, prevMm, sentenceStart)
                val out = converted ?: core
                sb.append(out)
                prevMm = out
                sentenceStart = false
            }
            sb.append(trail)
            if (trail.any { it == '.' || it == '!' || it == '?' || it == '။' } ||
                (core.isEmpty() && tok.any { it == '.' || it == '!' || it == '?' || it == '။' })
            ) {
                sentenceStart = true
            }
        }
        return sb.toString()
    }

    internal fun parseCuratedDict(lines: Iterable<String>): Map<String, List<String>> {
        val out = LinkedHashMap<String, List<String>>()
        for (raw in lines) {
            val line = raw.trim()
            if (line.isEmpty() || line.startsWith("#")) continue
            val tab = line.indexOf('\t')
            if (tab <= 0) continue
            val key = line.substring(0, tab).lowercase(Locale.ROOT)
            val vals = line.substring(tab + 1).split('|').filter { it.isNotEmpty() }
            if (vals.isEmpty()) continue
            val existing = out[key]
            out[key] = if (existing == null) vals else LinkedHashSet(existing).apply { addAll(vals) }.toList()
        }
        return out
    }

    internal fun isEnglishGuardWord(key: String): Boolean = key in englishGuardWords

    /**
     * Capitalized words mid-sentence are treated as names (Aung, Thura) and
     * all-caps words as acronyms: neither auto-converts. A capitalized word at
     * sentence start still converts, because the keyboard auto-capitalizes it.
     */
    internal fun isCapitalGuarded(rawWord: String, isSentenceStart: Boolean): Boolean {
        val letters = rawWord.filter { it in 'a'..'z' || it in 'A'..'Z' }
        if (letters.none { it in 'A'..'Z' }) return false
        if (letters.all { it in 'A'..'Z' }) return true
        val capitalized = letters[0] in 'A'..'Z' && letters.drop(1).all { it in 'a'..'z' }
        return if (capitalized) !isSentenceStart else true
    }

    /** Whether [rawWord], found at the end of [textBeforeCursor], starts a sentence. */
    internal fun isSentenceStartBefore(textBeforeCursor: CharSequence?, rawWord: String): Boolean {
        if (textBeforeCursor.isNullOrEmpty()) return true
        var end = textBeforeCursor.length
        if (rawWord.isNotEmpty() && end >= rawWord.length &&
            textBeforeCursor.subSequence(end - rawWord.length, end).toString() == rawWord
        ) {
            end -= rawWord.length
        }
        while (end > 0 && (textBeforeCursor[end - 1] == ' ' || textBeforeCursor[end - 1] == '\t')) end--
        if (end == 0) return true
        val c = textBeforeCursor[end - 1]
        return c == '\n' || c == '.' || c == '!' || c == '?' || c == '။'
    }

    /**
     * Exact-match selection for auto-conversion on space/punctuation. Only
     * custom shortcuts, learned picks, built-in context bigrams and curated
     * dictionary entries qualify — never prefix, compound, collapsed-repeat,
     * auto-index or phonetic guesses (those stay in the suggestion strip).
     * When [guarded] (common English word or capitalized name), only explicit
     * user choices (custom/learned) may convert.
     */
    internal fun selectExactCandidate(
        custom: String?,
        learnedBigram: Map<String, Int>?,
        contextBigram: String?,
        learned: Map<String, Int>?,
        curated: List<String>?,
        guarded: Boolean
    ): String? {
        custom?.let { return it }
        learnedBigram?.maxByOrNull { it.value }?.key?.let { return it }
        if (guarded) return learned?.maxByOrNull { it.value }?.key
        contextBigram?.let { return it }
        learned?.maxByOrNull { it.value }?.key?.let { return it }
        return curated?.firstOrNull()
    }

    internal fun isAutoConvertGuarded(
        key: String,
        rawWord: String,
        prevBurmese: String?,
        isSentenceStart: Boolean
    ): Boolean {
        if (isEnglishGuardWord(key) || isCapitalGuarded(rawWord, isSentenceStart)) return true
        // Single "a" is အ in Myanglish, but the English article in the middle
        // of an English sentence (no Burmese context, not sentence start).
        return key == "a" && prevBurmese.isNullOrEmpty() && !isSentenceStart
    }

    private fun isGuardedFromConversion(rawWord: String, prevConverted: String?, isSentenceStart: Boolean): Boolean {
        val key = normalizeAscii(rawWord)
        if (key.isEmpty()) return true
        if (customShortcuts.containsKey(key) || userWordPrefs.containsKey(key)) return false
        val prevBurmese = prevConverted?.takeIf { p -> p.any { it.code in 0x1000..0x109F } }
        if (!prevBurmese.isNullOrEmpty() && userBigramPrefs.containsKey("$prevBurmese>$key")) return false
        return isAutoConvertGuarded(key, rawWord, prevBurmese, isSentenceStart)
    }

    /**
     * The word [rawTyped] would auto-convert to on space/punctuation, or null
     * if it must stay as typed (no exact match, English guard word, or
     * capitalized name). Suggestion-strip candidates are unaffected.
     */
    fun autoConvertCandidate(
        context: Context,
        rawTyped: String,
        prevBurmese: String?,
        isSentenceStart: Boolean
    ): String? {
        val key = normalizeAscii(rawTyped)
        if (key.isEmpty() || key.length != rawTyped.length) return null
        ensureLoaded(context)
        return selectExactCandidate(
            custom = customShortcuts[key],
            learnedBigram = if (!prevBurmese.isNullOrEmpty()) userBigramPrefs["$prevBurmese>$key"] else null,
            contextBigram = if (!prevBurmese.isNullOrEmpty()) contextBigrams[prevBurmese]?.get(key) else null,
            learned = userWordPrefs[key],
            curated = dict[key],
            guarded = isAutoConvertGuarded(key, rawTyped, prevBurmese, isSentenceStart)
        )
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

        // 0. Custom user shortcut (highest priority)
        customShortcuts[key]?.let { addScore(it, 12000) }

        // 1. User learned bigram & built-in contextual bigram
        if (!prevBurmese.isNullOrEmpty()) {
            userBigramPrefs["$prevBurmese>$key"]?.forEach { (w, cnt) ->
                addScore(w, 10000 + cnt.coerceAtMost(500) * 10)
            }
            contextBigrams[prevBurmese]?.get(key)?.let { w ->
                addScore(w, 9200)
            }
        }

        // 2. User learned exact word
        userWordPrefs[key]?.forEach { (w, cnt) ->
            addScore(w, 8000 + cnt.coerceAtMost(500) * 8)
        }

        // 3. Curated exact match
        dict[key]?.forEachIndexed { i, w ->
            addScore(w, 7200 - i * 40)
        }

        // 3b. 41,000-word Official Burmese Auto Index exact match
        if (autoLoaded) {
            autoDict[key]?.forEachIndexed { i, w ->
                addScore(w, 6600 - i * 35)
            }
        }

        // 3c. Collapsed double-letter normalization (e.g. "barrr" -> "bar")
        val collapsed = collapseRepeats(key)
        if (collapsed != key) {
            dict[collapsed]?.forEachIndexed { i, w -> addScore(w, 6400 - i * 40) }
            if (autoLoaded) {
                autoDict[collapsed]?.forEachIndexed { i, w -> addScore(w, 5900 - i * 35) }
            }
        }

        // 4. Compound / Multi-word DP segmentation
        if (key.length >= 4) {
            segmentCompound(key, prevBurmese).forEachIndexed { i, w ->
                addScore(w, 6100 - i * 60)
            }
        }

        // 5. Prefix completions (curated first, then 41k auto index)
        if (key.length >= 2) {
            findPrefixMatches(sortedKeys, dict, key, limit = 5).forEachIndexed { i, w ->
                addScore(w, 5200 - i * 50)
            }
            if (autoLoaded && key.length >= 3 && scored.size < maxResults) {
                findPrefixMatches(autoSortedKeys, autoDict, key, limit = 4).forEachIndexed { i, w ->
                    addScore(w, 4800 - i * 45)
                }
            }
        }

        // 6. Phonetic rule transliteration fallback
        if (scored.size < maxResults) {
            transliteratePhonetic(key, maxOut = 6).forEachIndexed { i, w ->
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
        var prev = '\u0000'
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

    private fun findPrefixMatches(keys: List<String>, table: Map<String, List<String>>, prefix: String, limit: Int): List<String> {
        val idx = keys.binarySearch(prefix)
        var pos = if (idx >= 0) idx else -idx - 1
        val out = LinkedHashSet<String>(limit)
        var scanned = 0
        while (pos < keys.size && scanned < 24 && out.size < limit) {
            val k = keys[pos]
            if (!k.startsWith(prefix)) break
            if (k != prefix) {
                table[k]?.firstOrNull()?.let { out.add(it) }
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
                val cands = dict[sub] ?: (if (autoLoaded) autoDict[sub] else null) ?: continue
                val prevW = dpLastWord[i]
                val chosen = if (prevW != null) {
                    contextBigrams[prevW]?.get(sub) ?: cands[0]
                } else cands[0]
                val bigramBonus = if (prevW != null && contextBigrams[prevW]?.get(sub) == chosen) 120 else 0
                val curBonus = if (dict.containsKey(sub)) 15 else 0
                val pieceScore = dpScore[i] + len * 35 + bigramBonus + curBonus - 25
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
