package helium314.keyboard.latin.utils

/**
 * Rule-based Myanmar syllable segmentation, following the same approach as
 * pyidaungsu (syllable = onset + optional stack/medials + vowel signs +
 * optional final consonant with asat + tone marks). Written from the
 * Unicode Myanmar block structure; used so prediction only matches at
 * real syllable boundaries instead of arbitrary substrings.
 */
object MyanmarSegmenter {

    private const val VIRAMA = '\u1039'
    private const val ASAT = '\u103A'

    private fun isOnset(c: Char): Boolean =
        c in '\u1000'..'\u102A' || c == '\u103F' || c == '\u104E'

    private fun isMedial(c: Char): Boolean = c in '\u103B'..'\u103E'

    private fun isVowelSign(c: Char): Boolean =
        c in '\u102B'..'\u1038' && c != ASAT || c == '\u1031'

    /** Start indices of each syllable in [s]. */
    fun boundaries(s: String): List<Int> {
        val out = ArrayList<Int>(s.length / 2 + 1)
        var i = 0
        while (i < s.length) {
            if (!isOnset(s[i])) { i++; continue }
            // A consonant killed by asat is a final, not a new syllable.
            if (i + 1 < s.length && s[i + 1] == ASAT) { i += 2; continue }
            out.add(i)
            i++
            // Stacked consonants (virama + consonant), possibly repeated.
            while (i + 1 < s.length && s[i] == VIRAMA && isOnset(s[i + 1])) i += 2
            while (i < s.length && isMedial(s[i])) i++
            while (i < s.length && isVowelSign(s[i])) i++
            // Final consonant + asat, then tone marks.
            if (i + 1 < s.length && isOnset(s[i]) && s[i + 1] == ASAT) {
                i += 2
                while (i < s.length && s[i] in '\u1036'..'\u1038') i++
            }
        }
        return out
    }

    fun segment(s: String): List<String> {
        val bounds = boundaries(s)
        if (bounds.isEmpty()) return if (s.isEmpty()) emptyList() else listOf(s)
        val out = ArrayList<String>(bounds.size)
        for (idx in bounds.indices) {
            val start = bounds[idx]
            val end = if (idx + 1 < bounds.size) bounds[idx + 1] else s.length
            out.add(s.substring(start, end))
        }
        return out
    }
}
