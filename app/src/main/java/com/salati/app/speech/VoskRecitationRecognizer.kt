package com.salati.app.speech

import android.content.Context
import android.os.Handler
import android.os.Looper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.vosk.Model
import org.vosk.Recognizer
import org.vosk.android.RecognitionListener
import org.vosk.android.SpeechService
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.zip.ZipInputStream

/**
 * Offline Arabic speech recognition with Vosk (Kaldi). Used when the phone has no system
 * recogniser — e.g. Huawei phones without Google services. The model (~320 MB, Apache-2.0,
 * trained on Modern Standard Arabic) is downloaded once on request.
 */
class VoskModelManager(private val context: Context) {

    sealed interface State {
        data object NotInstalled : State
        data class Downloading(val progress: Float) : State
        data object Installed : State
        data class Failed(val message: String) : State
    }

    private val modelDir = File(context.filesDir, "vosk/ar-mgb2")
    private val _state = MutableStateFlow(if (isInstalled()) State.Installed else State.NotInstalled)
    val state: StateFlow<State> = _state.asStateFlow()

    fun isInstalled(): Boolean = File(modelDir, "READY").exists()
    val path: String get() = modelDir.absolutePath

    suspend fun download() = withContext(Dispatchers.IO) {
        if (isInstalled()) { _state.value = State.Installed; return@withContext }
        try {
            modelDir.deleteRecursively()
            modelDir.mkdirs()
            val conn = URL(MODEL_URL).openConnection() as HttpURLConnection
            conn.connectTimeout = 20_000
            conn.readTimeout = 60_000
            val total = conn.contentLengthLong.takeIf { it > 0 } ?: APPROX_SIZE
            var read = 0L
            ZipInputStream(CountingStream(conn.inputStream) { n ->
                read += n
                _state.value = State.Downloading((read.toFloat() / total).coerceIn(0f, 1f))
            }).use { zip ->
                var entry = zip.nextEntry
                while (entry != null) {
                    // Strip the top-level folder inside the zip.
                    val rel = entry.name.substringAfter('/', "")
                    if (rel.isNotEmpty()) {
                        val out = File(modelDir, rel)
                        if (!out.canonicalPath.startsWith(modelDir.canonicalPath)) throw SecurityException("Bad zip entry")
                        if (entry.isDirectory) out.mkdirs() else {
                            out.parentFile?.mkdirs()
                            out.outputStream().use { zip.copyTo(it) }
                        }
                    }
                    entry = zip.nextEntry
                }
            }
            conn.disconnect()
            File(modelDir, "READY").writeText("ok")
            _state.value = State.Installed
        } catch (e: Exception) {
            modelDir.deleteRecursively()
            _state.value = State.Failed(e.message ?: e.javaClass.simpleName)
        }
    }

    fun delete() {
        modelDir.deleteRecursively()
        _state.value = State.NotInstalled
    }

    private class CountingStream(private val inner: java.io.InputStream, private val onRead: (Int) -> Unit) : java.io.InputStream() {
        override fun read(): Int = inner.read().also { if (it >= 0) onRead(1) }
        override fun read(b: ByteArray, off: Int, len: Int): Int = inner.read(b, off, len).also { if (it > 0) onRead(it) }
        override fun close() = inner.close()
    }

    companion object {
        const val MODEL_URL = "https://alphacephei.com/vosk/models/vosk-model-ar-mgb2-0.4.zip"
        private const val APPROX_SIZE = 333_000_000L
    }
}

class VoskRecitationRecognizer(private val modelPath: String) : RecitationRecognizer {

    private var model: Model? = null
    private var service: SpeechService? = null
    private val main = Handler(Looper.getMainLooper())
    private val json = Json { ignoreUnknownKeys = true }
    private val finalText = StringBuilder()

    override fun start(listener: RecitationRecognizer.Listener) {
        stop()
        finalText.clear()
        Thread {
            try {
                val m = model ?: Model(modelPath).also { model = it }
                val svc = SpeechService(Recognizer(m, SAMPLE_RATE), SAMPLE_RATE)
                service = svc
                main.post { listener.onReady() }
                svc.startListening(object : RecognitionListener {
                    override fun onPartialResult(hypothesis: String?) {
                        val p = field(hypothesis, "partial")
                        if (p.isNotBlank()) main.post { listener.onPartial((finalText.toString() + " " + p).trim()) }
                    }

                    override fun onResult(hypothesis: String?) {
                        val t = field(hypothesis, "text")
                        if (t.isNotBlank()) finalText.append(' ').append(t)
                        main.post { listener.onPartial(finalText.toString().trim()) }
                    }

                    override fun onFinalResult(hypothesis: String?) {
                        val t = field(hypothesis, "text")
                        if (t.isNotBlank()) finalText.append(' ').append(t)
                        main.post { listener.onFinal(finalText.toString().trim()) }
                    }

                    override fun onError(exception: Exception?) {
                        main.post { listener.onError(exception?.message ?: "vosk_error") }
                    }

                    override fun onTimeout() {
                        main.post { listener.onFinal(finalText.toString().trim()) }
                    }
                })
            } catch (e: Throwable) {
                main.post { listener.onError(e.message ?: "vosk_error") }
            }
        }.start()
    }

    /** Stops listening; Vosk then delivers onFinalResult. */
    override fun stop() {
        service?.stop()
        service?.shutdown()
        service = null
    }

    override fun release() {
        stop()
        model?.close()
        model = null
    }

    private fun field(hypothesis: String?, key: String): String = runCatching {
        json.parseToJsonElement(hypothesis ?: "{}").jsonObject[key]?.jsonPrimitive?.content.orEmpty()
    }.getOrDefault("")

    private companion object {
        const val SAMPLE_RATE = 16000f
    }
}
