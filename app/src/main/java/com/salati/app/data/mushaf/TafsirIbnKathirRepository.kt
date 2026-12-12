package com.salati.app.data.mushaf

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/**
 * Full tafsir (Ibn Kathir, Arabic). It is ~60 MB in total, so instead of bloating the app it is
 * downloaded one surah at a time the first time it is opened, then kept on the device for
 * offline reading. Source is pinned to a fixed commit so content never changes underneath us.
 */
class TafsirIbnKathirRepository(private val context: Context) {

    private val dir = File(context.filesDir, "tafsir/ibn_kathir").apply { mkdirs() }
    private val json = Json { ignoreUnknownKeys = true }
    private val memory = HashMap<Int, Map<Int, String>>()

    fun isDownloaded(surah: Int): Boolean = File(dir, "$surah.json").let { it.exists() && it.length() > 0 }

    /** @throws java.io.IOException when the surah is not cached and there is no connection. */
    suspend fun tafsir(surah: Int, ayah: Int): String = withContext(Dispatchers.IO) {
        val map = synchronized(memory) { memory[surah] } ?: loadSurah(surah).also { synchronized(memory) { memory[surah] = it } }
        map[ayah] ?: ""
    }

    private fun loadSurah(surah: Int): Map<Int, String> {
        val file = File(dir, "$surah.json")
        if (!isDownloaded(surah)) {
            val tmp = File(dir, "$surah.part")
            val conn = URL(URL_TEMPLATE.format(surah)).openConnection() as HttpURLConnection
            conn.connectTimeout = 15_000
            conn.readTimeout = 30_000
            try {
                if (conn.responseCode != 200) throw java.io.IOException("HTTP ${conn.responseCode}")
                conn.inputStream.use { input -> tmp.outputStream().use { input.copyTo(it) } }
            } finally {
                conn.disconnect()
            }
            if (!tmp.renameTo(file)) throw java.io.IOException("Could not save tafsir")
        }
        val arr = json.parseToJsonElement(file.readText()).jsonArray
        return arr.associate { el ->
            val o = el.jsonObject
            o["ayah"]!!.jsonPrimitive.int to clean(o["text"]!!.jsonPrimitive.content)
        }
    }

    companion object {
        private const val URL_TEMPLATE =
            "https://raw.githubusercontent.com/spa5k/tafsir_api/311a038bf532fa84566ca1bb2cdbeb210da3d5ed/tafsir/ar-tafsir-ibn-kathir/%d.json"

        /** Removes manuscript footnotes like [[في أ: "..."]] and tidies blank lines. */
        internal fun clean(text: String): String =
            text.replace(Regex("\\[\\[.*?]]", RegexOption.DOT_MATCHES_ALL), "")
                .replace(Regex("[ \\t]+"), " ")
                .replace(Regex("\\n{3,}"), "\n\n")
                .trim()
    }
}
