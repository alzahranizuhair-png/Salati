package com.salati.app.data.db

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "surah")
data class SurahEntity(
    @PrimaryKey val number: Int,
    @ColumnInfo(name = "name_ar") val nameArabic: String,
    @ColumnInfo(name = "name_en") val nameEnglish: String,
    @ColumnInfo(name = "name_translation") val nameTranslation: String,
    @ColumnInfo(name = "is_makki") val isMakki: Boolean,
    @ColumnInfo(name = "ayah_count") val ayahCount: Int,
)

@Entity(tableName = "ayah", indices = [Index("surah")])
data class AyahEntity(
    /** surah * 1000 + ayah */
    @PrimaryKey val id: Int,
    val surah: Int,
    val ayah: Int,
    val juz: Int,
    val page: Int,
    val sajda: Boolean,
    @ColumnInfo(name = "text_ar") val textArabic: String,
    /** Arabic without diacritics, normalised for search. */
    @ColumnInfo(name = "text_plain") val textPlain: String,
    @ColumnInfo(name = "translation_en") val translation: String,
    @ColumnInfo(name = "tafsir_ar") val tafsir: String,
)

@Entity(tableName = "ayah_bookmark")
data class AyahBookmarkEntity(
    @PrimaryKey @ColumnInfo(name = "ayah_id") val ayahId: Int,
    @ColumnInfo(name = "created_at") val createdAt: Long,
)

@Entity(tableName = "hadith_book")
data class HadithBookEntity(
    @PrimaryKey val id: Int,
    @ColumnInfo(name = "title_ar") val titleArabic: String,
    @ColumnInfo(name = "title_en") val titleEnglish: String,
    @ColumnInfo(name = "hadith_count") val hadithCount: Int,
)

@Entity(tableName = "hadith", indices = [Index("book_id")])
data class HadithEntity(
    @PrimaryKey val id: Int,
    val number: Int,
    @ColumnInfo(name = "book_id") val bookId: Int,
    val arabic: String,
    @ColumnInfo(name = "arabic_plain") val arabicPlain: String,
    @ColumnInfo(name = "narrator_en") val narratorEnglish: String,
    @ColumnInfo(name = "text_en") val textEnglish: String,
)

/** Favourites live in their own table so a content re-import never loses them. */
@Entity(tableName = "hadith_favorite")
data class HadithFavoriteEntity(
    @PrimaryKey @ColumnInfo(name = "hadith_id") val hadithId: Int,
    @ColumnInfo(name = "created_at") val createdAt: Long,
)

/** Row shapes for joined queries. */
data class AyahWithBookmark(
    val id: Int,
    val surah: Int,
    val ayah: Int,
    val juz: Int,
    val page: Int,
    val sajda: Boolean,
    @ColumnInfo(name = "text_ar") val textArabic: String,
    @ColumnInfo(name = "translation_en") val translation: String,
    @ColumnInfo(name = "tafsir_ar") val tafsir: String,
    val bookmarked: Boolean,
)

data class HadithWithFavorite(
    val id: Int,
    val number: Int,
    @ColumnInfo(name = "book_id") val bookId: Int,
    val arabic: String,
    @ColumnInfo(name = "narrator_en") val narratorEnglish: String,
    @ColumnInfo(name = "text_en") val textEnglish: String,
    val favorite: Boolean,
)

data class AyahSearchRow(
    val surah: Int,
    val ayah: Int,
    @ColumnInfo(name = "name_ar") val nameArabic: String,
    @ColumnInfo(name = "name_en") val nameEnglish: String,
    @ColumnInfo(name = "text_ar") val textArabic: String,
    @ColumnInfo(name = "translation_en") val translation: String,
)
