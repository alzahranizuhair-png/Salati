package com.salati.app.domain.hifz

import com.salati.app.domain.text.ArabicNormalizer

enum class WordVerdict { CORRECT, WRONG, MISSED }

data class CheckedWord(val original: String, val verdict: WordVerdict, val heard: String? = null)

data class RecitationResult(val words: List<CheckedWord>, val extraWords: List<String>) {
    val correctCount: Int get() = words.count { it.verdict == WordVerdict.CORRECT }
    /** 0..100 */
    val score: Int get() = if (words.isEmpty()) 0 else (correctCount * 100) / words.size
    val passed: Boolean get() = score >= PASS_SCORE

    companion object {
        const val PASS_SCORE = 85
    }
}

/**
 * Compares what the user recited (speech-recognition text) with the ayah, word by word.
 *
 * Both sides are normalised (no diacritics, unified alef/hamza/taa marbuta forms), then aligned
 * with a weighted edit distance on words so a skipped or extra word doesn't shift every
 * following word into "wrong". Words are fuzzy-matched because recognisers often differ in
 * spelling details that don't change the recitation (e.g. hamza seats).
 * Pure Kotlin, unit tested.
 */
object RecitationChecker {

    fun check(ayahText: String, recognized: String): RecitationResult {
        val expectedOriginal = ayahText.split(Regex("\\s+")).filter { isWord(it) }
        val expected = expectedOriginal.map { normalizeWord(it) }
        val heard = recognized.split(Regex("\\s+")).map { normalizeWord(it) }.filter { it.isNotEmpty() }

        val n = expected.size
        val m = heard.size
        // dp[i][j] = min cost aligning expected[0..i) with heard[0..j)
        val dp = Array(n + 1) { IntArray(m + 1) }
        for (i in 1..n) dp[i][0] = i * GAP
        for (j in 1..m) dp[0][j] = j * GAP
        for (i in 1..n) for (j in 1..m) {
            val sub = if (similar(expected[i - 1], heard[j - 1])) 0 else SUBSTITUTE
            dp[i][j] = minOf(dp[i - 1][j - 1] + sub, dp[i - 1][j] + GAP, dp[i][j - 1] + GAP)
        }
        // Backtrack
        val verdicts = arrayOfNulls<CheckedWord>(n)
        val extras = ArrayList<String>()
        var i = n
        var j = m
        while (i > 0 || j > 0) {
            if (i > 0 && j > 0) {
                val same = similar(expected[i - 1], heard[j - 1])
                val sub = if (same) 0 else SUBSTITUTE
                if (dp[i][j] == dp[i - 1][j - 1] + sub) {
                    verdicts[i - 1] = CheckedWord(expectedOriginal[i - 1], if (same) WordVerdict.CORRECT else WordVerdict.WRONG, heard[j - 1])
                    i--; j--; continue
                }
            }
            if (i > 0 && dp[i][j] == dp[i - 1][j] + GAP) {
                verdicts[i - 1] = CheckedWord(expectedOriginal[i - 1], WordVerdict.MISSED)
                i--
            } else {
                extras += heard[j - 1]
                j--
            }
        }
        return RecitationResult(verdicts.map { it!! }, extras.reversed())
    }

    /** Ayah-end markers, waqf signs and digits are not words. */
    private fun isWord(token: String): Boolean = normalizeWord(token).any { it in 'ء'..'ي' }

    internal fun normalizeWord(word: String): String {
        var s = ArabicNormalizer.normalize(word)
        s = s.replace(Regex("[^\\u0621-\\u064A]"), "")
        s = s.replace('ؤ', 'و').replace('ئ', 'ي').replace("ء", "")
        return s
    }

    internal fun similar(a: String, b: String): Boolean {
        if (a == b) return true
        if (a.isEmpty() || b.isEmpty()) return false
        val d = levenshtein(a, b)
        val maxLen = maxOf(a.length, b.length)
        return when {
            maxLen <= 3 -> d == 0 || (maxLen == 3 && d <= 1 && a.first() == b.first())
            maxLen <= 6 -> d <= 1
            else -> d <= 2
        }
    }

    private fun levenshtein(a: String, b: String): Int {
        var prev = IntArray(b.length + 1) { it }
        var cur = IntArray(b.length + 1)
        for (i in 1..a.length) {
            cur[0] = i
            for (j in 1..b.length) {
                val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                cur[j] = minOf(prev[j] + 1, cur[j - 1] + 1, prev[j - 1] + cost)
            }
            val t = prev; prev = cur; cur = t
        }
        return prev[b.length]
    }

    private const val GAP = 2
    private const val SUBSTITUTE = 3
}
