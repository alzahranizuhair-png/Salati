package com.salati.app.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface QuranDao {
    @Query("SELECT * FROM surah ORDER BY number")
    fun surahs(): Flow<List<SurahEntity>>

    @Query(
        """
        SELECT a.id, a.surah, a.ayah, a.juz, a.page, a.sajda, a.text_ar, a.translation_en, a.tafsir_ar,
               (b.ayah_id IS NOT NULL) AS bookmarked
        FROM ayah a LEFT JOIN ayah_bookmark b ON b.ayah_id = a.id
        WHERE a.surah = :surah ORDER BY a.ayah
        """
    )
    fun ayahs(surah: Int): Flow<List<AyahWithBookmark>>

    @Query(
        """
        SELECT a.id, a.surah, a.ayah, a.juz, a.page, a.sajda, a.text_ar, a.translation_en, a.tafsir_ar,
               1 AS bookmarked
        FROM ayah a INNER JOIN ayah_bookmark b ON b.ayah_id = a.id
        ORDER BY b.created_at DESC
        """
    )
    fun bookmarks(): Flow<List<AyahWithBookmark>>

    @Query(
        """
        SELECT a.surah, a.ayah, s.name_ar, s.name_en, a.text_ar, a.translation_en
        FROM ayah a INNER JOIN surah s ON s.number = a.surah
        WHERE a.text_plain LIKE '%' || :plainQuery || '%' OR a.translation_en LIKE '%' || :rawQuery || '%'
        ORDER BY a.id LIMIT :limit
        """
    )
    suspend fun search(plainQuery: String, rawQuery: String, limit: Int): List<AyahSearchRow>

    @Query(
        """
        SELECT a.id, a.surah, a.ayah, a.juz, a.page, a.sajda, a.text_ar, a.translation_en, a.tafsir_ar,
               (b.ayah_id IS NOT NULL) AS bookmarked
        FROM ayah a LEFT JOIN ayah_bookmark b ON b.ayah_id = a.id
        WHERE a.id = :id
        """
    )
    suspend fun ayah(id: Int): AyahWithBookmark?

    @Query("SELECT COUNT(*) FROM ayah")
    suspend fun ayahCount(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSurahs(items: List<SurahEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAyahs(items: List<AyahEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun addBookmark(item: AyahBookmarkEntity)

    @Query("DELETE FROM ayah_bookmark WHERE ayah_id = :ayahId")
    suspend fun removeBookmark(ayahId: Int)
}

@Dao
interface HadithDao {
    @Query("SELECT * FROM hadith_book ORDER BY id")
    fun books(): Flow<List<HadithBookEntity>>

    @Query(
        """
        SELECT h.id, h.number, h.book_id, h.arabic, h.narrator_en, h.text_en,
               (f.hadith_id IS NOT NULL) AS favorite
        FROM hadith h LEFT JOIN hadith_favorite f ON f.hadith_id = h.id
        WHERE h.book_id = :bookId ORDER BY h.number
        """
    )
    fun hadiths(bookId: Int): Flow<List<HadithWithFavorite>>

    @Query(
        """
        SELECT h.id, h.number, h.book_id, h.arabic, h.narrator_en, h.text_en, 1 AS favorite
        FROM hadith h INNER JOIN hadith_favorite f ON f.hadith_id = h.id
        ORDER BY f.created_at DESC
        """
    )
    fun favorites(): Flow<List<HadithWithFavorite>>

    @Query(
        """
        SELECT h.id, h.number, h.book_id, h.arabic, h.narrator_en, h.text_en,
               (f.hadith_id IS NOT NULL) AS favorite
        FROM hadith h LEFT JOIN hadith_favorite f ON f.hadith_id = h.id
        WHERE h.arabic_plain LIKE '%' || :plainQuery || '%' OR h.text_en LIKE '%' || :rawQuery || '%'
        ORDER BY h.number LIMIT :limit
        """
    )
    suspend fun search(plainQuery: String, rawQuery: String, limit: Int): List<HadithWithFavorite>

    @Query(
        """
        SELECT h.id, h.number, h.book_id, h.arabic, h.narrator_en, h.text_en,
               (f.hadith_id IS NOT NULL) AS favorite
        FROM hadith h LEFT JOIN hadith_favorite f ON f.hadith_id = h.id
        WHERE length(h.text_en) BETWEEN 80 AND 700
        ORDER BY h.id LIMIT 1 OFFSET :offset
        """
    )
    suspend fun shortHadithAt(offset: Int): HadithWithFavorite?

    @Query("SELECT COUNT(*) FROM hadith WHERE length(text_en) BETWEEN 80 AND 700")
    suspend fun shortHadithCount(): Int

    @Query("SELECT COUNT(*) FROM hadith")
    suspend fun hadithCount(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertBooks(items: List<HadithBookEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertHadiths(items: List<HadithEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun addFavorite(item: HadithFavoriteEntity)

    @Query("DELETE FROM hadith_favorite WHERE hadith_id = :id")
    suspend fun removeFavorite(id: Int)
}
