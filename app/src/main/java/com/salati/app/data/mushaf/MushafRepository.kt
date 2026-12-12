package com.salati.app.data.mushaf

import android.content.Context
import android.graphics.Typeface
import android.util.LruCache
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/** One glyph token on a Madinah Mushaf page (a word or an ayah-end marker). */
data class MushafToken(val glyph: String, val surah: Int, val ayah: Int) {
    val ayahKey: Int get() = surah * 1000 + ayah
}

sealed interface MushafLine {
    data class SurahHeader(val surah: Int) : MushafLine
    data class Basmala(val glyphs: String) : MushafLine
    data class Text(val tokens: List<MushafToken>) : MushafLine
}

data class MushafPage(val number: Int, val lines: List<MushafLine>) {
    val firstAyah: MushafToken? get() = lines.firstNotNullOfOrNull { (it as? MushafLine.Text)?.tokens?.firstOrNull() }
    val ayahKeys: Set<Int> get() = lines.flatMap { (it as? MushafLine.Text)?.tokens.orEmpty() }.map { it.ayahKey }.toSet()
}

/**
 * The printed Madinah Mushaf (King Fahd Complex, 1405H edition, 604 pages) rendered with the
 * Complex's per-page QCF fonts: every word is one glyph, so lines break exactly as in print.
 * Layout and fonts ship inside the app, so the Mushaf works fully offline.
 */
class MushafRepository(private val context: Context) {

    private val mutex = Mutex()
    @Volatile private var pages: List<MushafPage>? = null
    private val ayahToPage = HashMap<Int, Int>(6300)
    private val typefaces = LruCache<Int, Typeface>(12)
    private var basmalaTypeface: Typeface? = null

    suspend fun pages(): List<MushafPage> = pages ?: mutex.withLock {
        pages ?: withContext(Dispatchers.IO) { load() }.also { pages = it }
    }

    suspend fun page(number: Int): MushafPage = pages()[(number - 1).coerceIn(0, PAGE_COUNT - 1)]

    suspend fun pageOf(surah: Int, ayah: Int): Int {
        pages()
        return ayahToPage[surah * 1000 + ayah] ?: ayahToPage[surah * 1000 + 1] ?: 1
    }

    fun typeface(page: Int): Typeface = synchronized(typefaces) {
        typefaces.get(page) ?: Typeface.createFromAsset(context.assets, "mushaf/fonts/p%03d.ttf".format(page))
            .also { typefaces.put(page, it) }
    }

    fun basmalaTypeface(): Typeface = basmalaTypeface
        ?: Typeface.createFromAsset(context.assets, "mushaf/fonts/bsml.ttf").also { basmalaTypeface = it }

    private fun load(): List<MushafPage> {
        val json = Json { ignoreUnknownKeys = true }
        val result = ArrayList<MushafPage>(PAGE_COUNT)
        context.assets.open("mushaf/pages.jsonl").bufferedReader().useLines { lines ->
            lines.filter { it.isNotBlank() }.forEach { raw ->
                val obj = json.parseToJsonElement(raw).jsonObject
                val number = obj["p"]!!.jsonPrimitive.int
                val parsed = obj["l"]!!.jsonArray.map { el -> parseLine(el.jsonObject, number) }
                result += MushafPage(number, parsed)
            }
        }
        return result
    }

    private fun parseLine(o: JsonObject, page: Int): MushafLine = when {
        "h" in o -> MushafLine.SurahHeader(o["h"]!!.jsonPrimitive.int)
        "b" in o -> MushafLine.Basmala(o["b"]!!.jsonPrimitive.content)
        else -> MushafLine.Text(
            (o["w"] as JsonArray).map { w ->
                val a = w.jsonArray
                val token = MushafToken(a[0].jsonPrimitive.content, a[1].jsonPrimitive.int, a[2].jsonPrimitive.int)
                ayahToPage.putIfAbsent(token.ayahKey, page)
                token
            },
        )
    }

    companion object {
        const val PAGE_COUNT = 604

        /** First page of each juz in the Madinah Mushaf. */
        val JUZ_START_PAGES = intArrayOf(
            1, 22, 42, 62, 82, 102, 121, 142, 162, 182, 201, 222, 242, 262, 282,
            302, 322, 342, 362, 382, 402, 422, 442, 462, 482, 502, 522, 542, 562, 582,
        )

        fun juzOfPage(page: Int): Int = JUZ_START_PAGES.indexOfLast { it <= page } + 1
    }
}
