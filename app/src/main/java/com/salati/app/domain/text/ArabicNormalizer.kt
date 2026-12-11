package com.salati.app.domain.text

/**
 * Normalises Arabic for search: removes diacritics, Quranic marks and tatweel, and
 * unifies alef / taa marbuta / alef maqsura forms. Must stay identical to the
 * normalisation used when the bundled assets were generated (tools/prepare_data.py).
 */
object ArabicNormalizer {
    private val diacritics = Regex("[ؐ-ًؚ-ٰٟۖ-ۭـ]")

    fun normalize(input: String): String {
        var s = diacritics.replace(input, "")
        for (alef in charArrayOf('ٱ', 'إ', 'أ', 'آ')) s = s.replace(alef, 'ا')
        return s.replace('ة', 'ه').replace('ى', 'ي').trim()
    }

    /** Escapes LIKE wildcards in user input. */
    fun escapeLike(input: String): String = input.replace("%", "").replace("_", "")
}
