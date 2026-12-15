package helium314.keyboard.latin.suggestions

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Myanglish easier-typing rules: space auto-convert is exact-only, common
 * English words and capitalized names never auto-convert, and whole-sentence
 * conversion preserves spacing. Pure-logic tests only (no Android Context);
 * the curated dictionary asset is read directly to guard its contents.
 */
class SMBoardMyanglishEngineTest {

    private fun curatedDictLines(): List<String> {
        var dir: File? = File(System.getProperty("user.dir"))
        repeat(6) {
            val base = dir ?: return@repeat
            for (rel in listOf(
                "app/src/main/assets/smboard/myanglish_dict.tsv",
                "src/main/assets/smboard/myanglish_dict.tsv"
            )) {
                val f = File(base, rel)
                if (f.isFile) return f.readLines(Charsets.UTF_8)
            }
            dir = base.parentFile
        }
        error("myanglish_dict.tsv not found from ${System.getProperty("user.dir")}")
    }

    private fun curatedDict(): Map<String, List<String>> =
        SMBoardMyanglishEngine.parseCuratedDict(curatedDictLines())

    @Test
    fun `common English words are guard words, core Myanglish is not`() {
        for (w in listOf("to", "me", "go", "so", "we", "be", "do", "no", "call", "at", "out", "the", "you")) {
            assertTrue(SMBoardMyanglishEngine.isEnglishGuardWord(w), w)
        }
        for (w in listOf("ma", "par", "mal", "nay", "shi", "ya", "lal", "tha", "a", "kaung", "lote", "pyaw", "pyi")) {
            assertFalse(SMBoardMyanglishEngine.isEnglishGuardWord(w), w)
        }
    }

    @Test
    fun `English guard words never auto-convert from curated or context matches`() {
        val dict = curatedDict()
        for (w in listOf("to", "me", "go", "so", "we", "be")) {
            // They stay in the dictionary so the strip can still offer them...
            assertTrue(dict.containsKey(w), "$w should remain a strip candidate")
            // ...but space must not commit them.
            assertNull(
                SMBoardMyanglishEngine.selectExactCandidate(
                    custom = null, learnedBigram = null, contextBigram = "တော့",
                    learned = null, curated = dict[w], guarded = true
                ), w
            )
        }
    }

    @Test
    fun `explicit user choices override the English guard`() {
        assertEquals(
            "မယ်",
            SMBoardMyanglishEngine.selectExactCandidate(null, null, null, mapOf("မယ်" to 2), listOf("မယ်"), guarded = true)
        )
        assertEquals(
            "ကို",
            SMBoardMyanglishEngine.selectExactCandidate("ကို", null, null, null, null, guarded = true)
        )
        assertEquals(
            "တော့",
            SMBoardMyanglishEngine.selectExactCandidate(null, mapOf("တော့" to 1), null, null, null, guarded = true)
        )
    }

    @Test
    fun `exact curated and context matches convert, guesses do not`() {
        val dict = curatedDict()
        assertEquals(
            "လဲ",
            SMBoardMyanglishEngine.selectExactCandidate(null, null, null, null, dict["lal"], guarded = false)
        )
        // Context bigram beats the curated first choice (asin pyae -> အဆင်ပြေ).
        assertEquals(
            "ပြေ",
            SMBoardMyanglishEngine.selectExactCandidate(null, null, "ပြေ", null, dict["pyae"], guarded = false)
        )
        // No exact match (prefix/phonetic/compound only) -> no auto-convert.
        assertNull(
            SMBoardMyanglishEngine.selectExactCandidate(null, null, null, null, null, guarded = false)
        )
    }

    @Test
    fun `curated dictionary fixes`() {
        val dict = curatedDict()
        assertEquals("လဲ", dict["lal"]?.first())
        assertEquals("သာ", dict["tha"]?.first())
        assertEquals("အ", dict["a"]?.first())
        assertEquals("ခါ", dict["kha"]?.first())
        assertEquals("ပြေ", dict["pyae"]?.first())
        assertEquals("ကျေးဇူး", dict["kyayzuu"]?.first())
        assertEquals("ကျေး", dict["kyay"]?.first())
        assertEquals("ဇူး", dict["zuu"]?.first())
        assertEquals("အဆင်", dict["asin"]?.first())
        assertEquals("အဆင်ပြေ", dict["asinpyae"]?.first())
        assertEquals("နေကောင်း", dict["naykaung"]?.first())
        assertEquals("မယ်", dict["mel"]?.first())
        assertEquals("ဝါ", dict["wa"]?.first())
        assertFalse(dict.values.flatten().contains("ဝ၂"), "wa junk candidate must be gone")
        // Existing common chat words keep their expected first choice.
        assertEquals("ကောင်း", dict["kaung"]?.first())
        assertEquals("ပြော", dict["pyaw"]?.first())
        assertEquals("လုပ်", dict["lote"]?.first())
        assertEquals("နေ", dict["nay"]?.first())
        assertEquals("ရှိ", dict["shi"]?.first())
        assertEquals("မ", dict["ma"]?.first())
        assertEquals("ပါ", dict["par"]?.first())
        assertEquals("မယ်", dict["mal"]?.first())
        assertEquals("ပြီ", dict["pyi"]?.first())
        assertEquals("ရ", dict["ya"]?.first())
    }

    @Test
    fun `curated dictionary keys are sorted and unique`() {
        val keys = curatedDictLines().filter { it.isNotBlank() }.map { it.substringBefore('\t') }
        assertEquals(keys.sorted(), keys)
        assertEquals(keys.size, keys.toSet().size)
    }

    @Test
    fun `convertSentence preserves spaces`() {
        val map = mapOf("nay" to "နေ", "kaung" to "ကောင်း", "lar" to "လား", "asin" to "အဆင်", "pyae" to "ပြေ")
        val out = SMBoardMyanglishEngine.convertSentencePreservingSpaces("nay  kaung\tlar\nasin pyae.") { core, _, _ ->
            map[core]
        }
        assertEquals("နေ  ကောင်း\tလား\nအဆင် ပြေ.", out)
    }

    @Test
    fun `convertSentence keeps unconverted words and punctuation`() {
        val out = SMBoardMyanglishEngine.convertSentencePreservingSpaces("hello, nay!") { core, _, _ ->
            if (core == "nay") "နေ" else null
        }
        assertEquals("hello, နေ!", out)
    }

    @Test
    fun `capitalized names are guarded mid-sentence but not at sentence start`() {
        assertTrue(SMBoardMyanglishEngine.isCapitalGuarded("Aung", isSentenceStart = false))
        assertTrue(SMBoardMyanglishEngine.isCapitalGuarded("Thura", isSentenceStart = false))
        assertFalse(SMBoardMyanglishEngine.isCapitalGuarded("Nay", isSentenceStart = true))
        assertFalse(SMBoardMyanglishEngine.isCapitalGuarded("nay", isSentenceStart = false))
        assertTrue(SMBoardMyanglishEngine.isCapitalGuarded("OK", isSentenceStart = true))
        assertTrue(SMBoardMyanglishEngine.isCapitalGuarded("McDonald", isSentenceStart = false))
    }

    @Test
    fun `sentence start detection`() {
        assertTrue(SMBoardMyanglishEngine.isSentenceStartBefore(null, "Nay"))
        assertTrue(SMBoardMyanglishEngine.isSentenceStartBefore("Nay", "Nay"))
        assertTrue(SMBoardMyanglishEngine.isSentenceStartBefore("kaung tal. Nay", "Nay"))
        assertTrue(SMBoardMyanglishEngine.isSentenceStartBefore("kaung tal\nNay", "Nay"))
        assertFalse(SMBoardMyanglishEngine.isSentenceStartBefore("kaung Aung", "Aung"))
        assertFalse(SMBoardMyanglishEngine.isSentenceStartBefore("နေကောင်း Aung", "Aung"))
    }

    @Test
    fun `single a converts in Burmese context but stays English mid-sentence`() {
        assertTrue(SMBoardMyanglishEngine.isAutoConvertGuarded("a", "a", null, isSentenceStart = false))
        assertFalse(SMBoardMyanglishEngine.isAutoConvertGuarded("a", "a", null, isSentenceStart = true))
        assertFalse(SMBoardMyanglishEngine.isAutoConvertGuarded("a", "a", "နေ", isSentenceStart = false))
        assertTrue(SMBoardMyanglishEngine.isAutoConvertGuarded("to", "to", "ဘယ်", isSentenceStart = false))
        assertFalse(SMBoardMyanglishEngine.isAutoConvertGuarded("lal", "lal", null, isSentenceStart = false))
    }

    @Test
    fun `parseCuratedDict merges duplicates and skips comments`() {
        val dict = SMBoardMyanglishEngine.parseCuratedDict(
            listOf("# comment", "", "lal\tလဲ|လည်း", "lal\tလဲ|လယ်", "badline")
        )
        assertEquals(listOf("လဲ", "လည်း", "လယ်"), dict["lal"])
        assertEquals(1, dict.size)
    }
}
