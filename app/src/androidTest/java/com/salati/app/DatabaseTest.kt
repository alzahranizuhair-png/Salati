package com.salati.app

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.salati.app.data.db.AyahBookmarkEntity
import com.salati.app.data.db.AyahEntity
import com.salati.app.data.db.HadithBookEntity
import com.salati.app.data.db.HadithEntity
import com.salati.app.data.db.HadithFavoriteEntity
import com.salati.app.data.db.SalatiDatabase
import com.salati.app.data.db.SurahEntity
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class DatabaseTest {
    private lateinit var db: SalatiDatabase

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, SalatiDatabase::class.java).allowMainThreadQueries().build()
    }

    @After
    fun tearDown() = db.close()

    @Test
    fun ayahsBookmarksAndSearch() = runTest {
        val dao = db.quranDao()
        dao.insertSurahs(listOf(SurahEntity(1, "الفاتحة", "Al-Faatiha", "The Opening", true, 2)))
        dao.insertAyahs(listOf(
            AyahEntity(1001, 1, 1, 1, 1, false, "بِسۡمِ ٱللَّهِ", "بسم الله", "In the name of Allah", "tafsir 1"),
            AyahEntity(1002, 1, 2, 1, 1, false, "ٱلۡحَمۡدُ لِلَّهِ", "الحمد لله", "All praise", "tafsir 2"),
        ))
        assertEquals(2, dao.ayahs(1).first().size)
        assertFalse(dao.ayahs(1).first()[0].bookmarked)

        dao.addBookmark(AyahBookmarkEntity(1002, 1L))
        assertTrue(dao.ayahs(1).first()[1].bookmarked)
        assertEquals(listOf(1002), dao.bookmarks().first().map { it.id })

        assertEquals(1, dao.search("الحمد", "الحمد", 10).size)
        assertEquals(1, dao.search("praise", "praise", 10).size)

        // Re-import keeps bookmarks (separate table).
        dao.insertAyahs(listOf(AyahEntity(1002, 1, 2, 1, 1, false, "x", "x", "x", "x")))
        assertTrue(dao.ayahs(1).first()[1].bookmarked)
    }

    @Test
    fun hadithFavoritesAndDailyPick() = runTest {
        val dao = db.hadithDao()
        dao.insertBooks(listOf(HadithBookEntity(1, "كتاب", "Book", 1)))
        val longEnglish = "x".repeat(120)
        dao.insertHadiths(listOf(HadithEntity(1, 1, 1, "حديث", "حديث", "Narrated", longEnglish)))
        assertEquals(1, dao.shortHadithCount())
        assertEquals(1, dao.shortHadithAt(0)?.id)
        dao.addFavorite(HadithFavoriteEntity(1, 1L))
        assertTrue(dao.hadiths(1).first().single().favorite)
        dao.removeFavorite(1)
        assertFalse(dao.hadiths(1).first().single().favorite)
    }
}
