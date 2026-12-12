package com.salati.app.data.repository

import com.salati.app.data.db.AyahBookmarkEntity
import com.salati.app.data.db.AyahWithBookmark
import com.salati.app.data.db.HadithDao
import com.salati.app.data.db.HadithFavoriteEntity
import com.salati.app.data.db.HadithWithFavorite
import com.salati.app.data.db.QuranDao
import com.salati.app.domain.model.Ayah
import com.salati.app.domain.model.AyahSearchResult
import com.salati.app.domain.model.Hadith
import com.salati.app.domain.model.HadithBook
import com.salati.app.domain.model.Surah
import com.salati.app.domain.repository.HadithRepository
import com.salati.app.domain.repository.QuranRepository
import com.salati.app.domain.text.ArabicNormalizer
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class QuranRepositoryImpl(private val dao: QuranDao, private val arabicUi: () -> Boolean) : QuranRepository {

    override fun surahs(): Flow<List<Surah>> = dao.surahs().map { list ->
        list.map { Surah(it.number, it.nameArabic, it.nameEnglish, it.nameTranslation, it.isMakki, it.ayahCount) }
    }

    override fun ayahs(surah: Int): Flow<List<Ayah>> = dao.ayahs(surah).map { rows -> rows.map { it.toDomain() } }

    override suspend fun ayah(surah: Int, ayah: Int): Ayah? = dao.ayah(surah * 1000 + ayah)?.toDomain()

    override fun bookmarks(): Flow<List<Ayah>> = dao.bookmarks().map { rows -> rows.map { it.toDomain() } }

    override suspend fun toggleBookmark(ayah: Ayah) {
        if (ayah.bookmarked) dao.removeBookmark(ayah.id)
        else dao.addBookmark(AyahBookmarkEntity(ayah.id, System.currentTimeMillis()))
    }

    override suspend fun search(query: String, limit: Int): List<AyahSearchResult> {
        val raw = ArabicNormalizer.escapeLike(query.trim())
        if (raw.length < 2) return emptyList()
        val plain = ArabicNormalizer.normalize(raw)
        val arabic = arabicUi()
        return dao.search(plain, raw, limit).map {
            AyahSearchResult(
                surah = it.surah,
                ayah = it.ayah,
                surahName = if (arabic) it.nameArabic else it.nameEnglish,
                text = if (containsArabic(raw)) it.textArabic else it.translation,
            )
        }
    }

    private fun AyahWithBookmark.toDomain() =
        Ayah(surah, ayah, juz, page, sajda, textArabic, translation, tafsir, bookmarked)
}

class HadithRepositoryImpl(private val dao: HadithDao) : HadithRepository {

    override fun books(): Flow<List<HadithBook>> = dao.books().map { list ->
        list.map { HadithBook(it.id, it.titleArabic, it.titleEnglish, it.hadithCount) }
    }

    override fun hadiths(bookId: Int): Flow<List<Hadith>> = dao.hadiths(bookId).map { rows -> rows.map { it.toDomain() } }

    override fun favorites(): Flow<List<Hadith>> = dao.favorites().map { rows -> rows.map { it.toDomain() } }

    override suspend fun setFavorite(id: Int, favorite: Boolean) {
        if (favorite) dao.addFavorite(HadithFavoriteEntity(id, System.currentTimeMillis()))
        else dao.removeFavorite(id)
    }

    override suspend fun search(query: String, limit: Int): List<Hadith> {
        val raw = ArabicNormalizer.escapeLike(query.trim())
        if (raw.length < 2) return emptyList()
        return dao.search(ArabicNormalizer.normalize(raw), raw, limit).map { it.toDomain() }
    }

    /** Deterministic "hadith of the day": the same hadith for everyone on a given date. */
    override suspend fun hadithOfTheDay(epochDay: Long): Hadith? {
        val count = dao.shortHadithCount()
        if (count == 0) return null
        val offset = Math.floorMod(epochDay * 7919L, count.toLong()).toInt()
        return dao.shortHadithAt(offset)?.toDomain()
    }

    private fun HadithWithFavorite.toDomain() =
        Hadith(id, number, bookId, arabic, narratorEnglish, textEnglish, favorite)
}

internal fun containsArabic(s: String): Boolean = s.any { it in '؀'..'ۿ' }
