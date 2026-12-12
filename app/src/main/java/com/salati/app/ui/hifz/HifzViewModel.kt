package com.salati.app.ui.hifz

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.salati.app.audio.RecitationState
import com.salati.app.di.AppContainer
import com.salati.app.domain.hifz.RecitationChecker
import com.salati.app.domain.hifz.RecitationResult
import com.salati.app.domain.model.Ayah
import com.salati.app.domain.model.Reciter
import com.salati.app.domain.model.Surah
import com.salati.app.speech.RecitationRecognizer
import com.salati.app.speech.SystemRecitationRecognizer
import com.salati.app.speech.VoskModelManager
import com.salati.app.speech.VoskRecitationRecognizer
import com.salati.app.ui.common.appViewModelFactory
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class HifzMode { LISTEN, RECITE }

sealed interface ListenState {
    data object Idle : ListenState
    data object Starting : ListenState
    data class Listening(val partial: String) : ListenState
    data class Done(val result: RecitationResult, val heard: String) : ListenState
    data class Error(val reason: String) : ListenState
}

enum class Engine { SYSTEM, VOSK, NONE }

data class HifzUi(
    val surah: Int = 1,
    val from: Int = 1,
    val to: Int = 7,
    val index: Int = 0,
    val ayahs: List<Ayah> = emptyList(),
    val mode: HifzMode = HifzMode.RECITE,
    val repeat: Int = 3,
    val reveal: Int = 0, // 0 hidden, 1 first word hint, 2 full text
    val listen: ListenState = ListenState.Idle,
) {
    val current: Ayah? get() = ayahs.getOrNull(index)
}

class HifzViewModel(private val container: AppContainer, handle: SavedStateHandle) : ViewModel() {

    private val startSurah: Int = handle.get<Int>("surah") ?: 0
    private val startAyah: Int = handle.get<Int>("ayah") ?: 0

    val surahs: StateFlow<List<Surah>> = container.quranRepository.surahs()
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val scores: StateFlow<Map<Int, Int>> = container.hifzStore.scores
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyMap())
    val recitation: StateFlow<RecitationState> = container.quranPlayer.state
    val reciterId: StateFlow<String> = container.settingsRepository.settings.map { it.reader.reciterId }
        .stateIn(viewModelScope, SharingStarted.Eagerly, Reciter.DEFAULT_ID)

    private val _ui = MutableStateFlow(HifzUi())
    val ui: StateFlow<HifzUi> = _ui.asStateFlow()

    val vosk = container.voskModels
    private var recognizer: RecitationRecognizer? = null

    init {
        viewModelScope.launch {
            val (s, f, t) = if (startSurah > 0) {
                val count = container.quranRepository.surahs().first().firstOrNull { it.number == startSurah }?.ayahCount ?: startAyah
                Triple(startSurah, startAyah.coerceAtLeast(1), (startAyah.coerceAtLeast(1) + 4).coerceAtMost(count))
            } else {
                container.hifzStore.lastRange.first()
            }
            setRange(s, f, t)
        }
    }

    fun engine(): Engine = when {
        SystemRecitationRecognizer.isAvailable(container.appContext) -> Engine.SYSTEM
        vosk.isInstalled() -> Engine.VOSK
        else -> Engine.NONE
    }

    fun setRange(surah: Int, from: Int, to: Int) {
        viewModelScope.launch {
            val all = container.quranRepository.ayahs(surah).first()
            if (all.isEmpty()) return@launch
            val f = from.coerceIn(1, all.size)
            val t = to.coerceIn(f, all.size)
            _ui.update { it.copy(surah = surah, from = f, to = t, index = 0, ayahs = all.subList(f - 1, t), listen = ListenState.Idle, reveal = 0) }
            container.hifzStore.saveRange(surah, f, t)
        }
    }

    fun setMode(mode: HifzMode) { cancelListening(); _ui.update { it.copy(mode = mode, listen = ListenState.Idle, reveal = 0) } }
    fun setRepeat(n: Int) = _ui.update { it.copy(repeat = n) }
    fun reveal() = _ui.update { it.copy(reveal = (it.reveal + 1).coerceAtMost(2)) }

    fun go(delta: Int) {
        cancelListening()
        _ui.update { it.copy(index = (it.index + delta).coerceIn(0, (it.ayahs.size - 1).coerceAtLeast(0)), listen = ListenState.Idle, reveal = 0) }
    }

    /** Listen & repeat: the reciter plays the current ayah [repeat] times (or the whole range). */
    fun playCurrent(wholeRange: Boolean = false) {
        val u = _ui.value
        val a = u.current ?: return
        val name = surahs.value.firstOrNull { it.number == u.surah }?.nameArabic ?: ""
        val from = if (wholeRange) u.ayahs.first().number else a.number
        val to = if (wholeRange) u.ayahs.last().number else a.number
        container.quranPlayer.play(u.surah, name, from, to, Reciter.byId(reciterId.value), repeatEach = u.repeat)
    }

    fun stopAudio() = container.quranPlayer.stop()

    fun startListening() {
        val ayah = _ui.value.current ?: return
        container.quranPlayer.stop()
        val r = when (engine()) {
            Engine.SYSTEM -> SystemRecitationRecognizer(container.appContext)
            Engine.VOSK -> VoskRecitationRecognizer(vosk.path)
            Engine.NONE -> { _ui.update { it.copy(listen = ListenState.Error("no_engine")) }; return }
        }
        recognizer?.release()
        recognizer = r
        _ui.update { it.copy(listen = ListenState.Starting) }
        r.start(object : RecitationRecognizer.Listener {
            override fun onReady() { _ui.update { it.copy(listen = ListenState.Listening("")) } }
            override fun onPartial(text: String) { _ui.update { it.copy(listen = ListenState.Listening(text)) } }
            override fun onFinal(text: String) {
                val result = RecitationChecker.check(ayah.textArabic, text)
                _ui.update { it.copy(listen = ListenState.Done(result, text), reveal = 2) }
                viewModelScope.launch { container.hifzStore.recordScore(ayah.surah, ayah.number, result.score) }
            }
            override fun onError(message: String) {
                // A partial transcript is better than an error when the user simply paused.
                val partial = (_ui.value.listen as? ListenState.Listening)?.partial
                if (!partial.isNullOrBlank()) onFinal(partial) else _ui.update { it.copy(listen = ListenState.Error(message)) }
            }
        })
    }

    fun stopListening() { recognizer?.stop() }

    private fun cancelListening() {
        recognizer?.release()
        recognizer = null
    }

    fun downloadVosk() = container.appScope.launch { vosk.download() }

    override fun onCleared() {
        recognizer?.release()
        super.onCleared()
    }

    companion object {
        val Factory = appViewModelFactory { c, _, h -> HifzViewModel(c, h) }
    }
}
