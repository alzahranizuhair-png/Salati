package com.salati.app.domain

import com.salati.app.domain.hifz.RecitationChecker
import com.salati.app.domain.hifz.WordVerdict
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RecitationCheckerTest {

    // Al-Fatiha 2 in the KFGQPC Hafs script used by the app
    private val fatiha2 = "ٱلۡحَمۡدُ لِلَّهِ رَبِّ ٱلۡعَٰلَمِينَ"

    @Test
    fun perfectRecitationScoresFull() {
        val r = RecitationChecker.check(fatiha2, "الحمد لله رب العالمين")
        assertEquals(4, r.words.size)
        assertEquals(100, r.score)
        assertTrue(r.passed)
    }

    @Test
    fun missedWordIsMarkedWithoutShiftingTheRest() {
        val r = RecitationChecker.check(fatiha2, "الحمد رب العالمين")
        assertEquals(listOf(WordVerdict.CORRECT, WordVerdict.MISSED, WordVerdict.CORRECT, WordVerdict.CORRECT), r.words.map { it.verdict })
        assertEquals(75, r.score)
        assertFalse(r.passed)
    }

    @Test
    fun wrongWordIsMarkedWrong() {
        val r = RecitationChecker.check(fatiha2, "الحمد لله رب الناس")
        assertEquals(WordVerdict.WRONG, r.words[3].verdict)
    }

    @Test
    fun ayahNumberMarkerIsIgnored() {
        val r = RecitationChecker.check("$fatiha2 ٢", "الحمد لله رب العالمين")
        assertEquals(4, r.words.size)
        assertEquals(100, r.score)
    }

    @Test
    fun extraWordsAreReported() {
        val r = RecitationChecker.check(fatiha2, "الحمد لله رب العالمين امين")
        assertEquals(100, r.score)
        assertEquals(1, r.extraWords.size)
    }

    @Test
    fun spellingVariantsMatch() {
        assertTrue(RecitationChecker.similar(RecitationChecker.normalizeWord("ٱلصَّلَوٰةَ"), RecitationChecker.normalizeWord("الصلاة")))
        assertTrue(RecitationChecker.similar(RecitationChecker.normalizeWord("يُؤۡمِنُونَ"), RecitationChecker.normalizeWord("يؤمنون")))
    }
}
