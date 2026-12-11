package com.salati.app.data.importer

import android.content.Context
import androidx.room.withTransaction
import com.salati.app.data.db.AyahEntity
import com.salati.app.data.db.HadithBookEntity
import com.salati.app.data.db.HadithEntity
import com.salati.app.data.db.SalatiDatabase
import com.salati.app.data.db.SurahEntity
import com.salati.app.data.settings.RuntimeStateStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json

/**
 * Imports the bundled Quran and Sahih al-Bukhari assets into Room once (and again
 * whenever [CONTENT_VERSION] is bumped). Bookmarks and favourites live in separate
 * tables and survive re-imports.
 */
class ContentImporter(
    private val context: Context,
    private val db: SalatiDatabase,
    private val runtime: RuntimeStateStore,
) {
    private val json = Json { ignoreUnknownKeys = true }

    suspend fun isUpToDate(): Boolean {
        return runtime.importedContentVersionNow() >= CONTENT_VERSION &&
            db.quranDao().ayahCount() == EXPECTED_AYAHS &&
            db.hadithDao().hadithCount() > 0
    }

    /** @param onProgress fraction 0..1 */
    suspend fun importAll(onProgress: suspend (Float) -> Unit = {}) = withContext(Dispatchers.IO) {
        if (isUpToDate()) { onProgress(1f); return@withContext }

        val surahs = context.assets.open("data/surahs.json").bufferedReader().use {
            json.decodeFromString(ListSerializer(SurahJson.serializer()), it.readText())
        }
        db.quranDao().insertSurahs(surahs.map {
            SurahEntity(it.number, it.nameArabic, it.nameEnglish, it.nameTranslation, it.revelation == "Mecca", it.ayahCount)
        })
        onProgress(0.02f)

        importLines("data/quran.jsonl", AyahJson.serializer(), batch = 500, totalHint = EXPECTED_AYAHS,
            progressRange = 0.02f..0.35f, onProgress = onProgress) { rows ->
            db.quranDao().insertAyahs(rows.map {
                AyahEntity(it.s * 1000 + it.a, it.s, it.a, it.j, it.p, it.sj, it.ar, it.pl, it.en, it.tf)
            })
        }

        val books = context.assets.open("data/bukhari_books.json").bufferedReader().use {
            json.decodeFromString(ListSerializer(HadithBookJson.serializer()), it.readText())
        }
        db.hadithDao().insertBooks(books.map { HadithBookEntity(it.id, it.ar, it.en, it.count) })

        importLines("data/bukhari.jsonl", HadithJson.serializer(), batch = 400, totalHint = 7277,
            progressRange = 0.35f..1f, onProgress = onProgress) { rows ->
            db.hadithDao().insertHadiths(rows.map { HadithEntity(it.id, it.n, it.b, it.ar, it.pl, it.nr, it.en) })
        }

        runtime.setImportedContentVersion(CONTENT_VERSION)
        onProgress(1f)
    }

    /** Streams a JSON-lines asset so the 17 MB hadith file never sits in memory at once. */
    private suspend fun <T> importLines(
        asset: String,
        serializer: kotlinx.serialization.KSerializer<T>,
        batch: Int,
        totalHint: Int,
        progressRange: ClosedFloatingPointRange<Float>,
        onProgress: suspend (Float) -> Unit,
        insert: suspend (List<T>) -> Unit,
    ) {
        var count = 0
        val buffer = ArrayList<T>(batch)
        context.assets.open(asset).bufferedReader().useLines { lines ->
            val iterator = lines.iterator()
            while (iterator.hasNext()) {
                val line = iterator.next()
                if (line.isBlank()) continue
                buffer += json.decodeFromString(serializer, line)
                if (buffer.size >= batch) {
                    flush(buffer, insert)
                    count += batch
                    val f = (count.toFloat() / totalHint).coerceAtMost(1f)
                    onProgress(progressRange.start + (progressRange.endInclusive - progressRange.start) * f)
                }
            }
        }
        if (buffer.isNotEmpty()) flush(buffer, insert)
    }

    private suspend fun <T> flush(buffer: ArrayList<T>, insert: suspend (List<T>) -> Unit) {
        val rows = ArrayList(buffer)
        buffer.clear()
        db.withTransaction { insert(rows) }
    }

    @Serializable private data class SurahJson(
        val number: Int, val nameArabic: String, val nameEnglish: String,
        val nameTranslation: String, val revelation: String, val ayahCount: Int,
    )
    @Serializable private data class AyahJson(
        val s: Int, val a: Int, val j: Int, val p: Int, val sj: Boolean,
        val ar: String, val pl: String, val en: String, val tf: String,
    )
    @Serializable private data class HadithBookJson(val id: Int, val ar: String, val en: String, val count: Int)
    @Serializable private data class HadithJson(
        val id: Int, val n: Int, val b: Int, val ar: String, val pl: String, val nr: String, val en: String,
    )

    companion object {
        const val CONTENT_VERSION = 1
        const val EXPECTED_AYAHS = 6236
    }
}

private suspend fun RuntimeStateStore.importedContentVersionNow(): Int = importedContentVersion.first()
