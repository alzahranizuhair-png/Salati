package com.salati.app.ui.quran

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.salati.app.audio.RecitationState
import com.salati.app.data.importer.ContentState
import com.salati.app.di.AppContainer
import com.salati.app.domain.model.Ayah
import com.salati.app.domain.model.AyahSearchResult
import com.salati.app.domain.model.QuranReaderPrefs
import com.salati.app.domain.model.Reciter
import com.salati.app.domain.model.Surah
import com.salati.app.ui.common.appViewModelFactory
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@OptIn(FlowPreview::class, kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class SurahListViewModel(private val container: AppContainer) : ViewModel() {

    val content: StateFlow<ContentState> = container.contentReadiness.state
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ContentState.Importing(0f))

    val surahs: StateFlow<List<Surah>> = container.quranRepository.surahs()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val bookmarks: StateFlow<List<Ayah>> = container.quranRepository.bookmarks()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val reader: StateFlow<QuranReaderPrefs> = container.settingsRepository.settings.map { it.reader }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), QuranReaderPrefs())

    val query = MutableStateFlow("")

    val results: StateFlow<List<AyahSearchResult>> = query
        .debounce(300)
        .distinctUntilChanged()
        .mapLatest { q -> if (q.trim().length < 2) emptyList() else container.quranRepository.search(q) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun retryImport() = container.contentReadiness.retry()

    companion object {
        val Factory = appViewModelFactory { c, _, _ -> SurahListViewModel(c) }
    }
}

class QuranReaderViewModel(
    private val container: AppContainer,
    handle: SavedStateHandle,
) : ViewModel() {

    val surahNumber: Int = (handle.get<Int>("surah") ?: 1).coerceIn(1, 114)
    val initialAyah: Int = handle.get<Int>("ayah") ?: 0

    val surah: StateFlow<Surah?> = container.quranRepository.surahs()
        .map { list -> list.firstOrNull { it.number == surahNumber } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val ayahs: StateFlow<List<Ayah>> = container.quranRepository.ayahs(surahNumber)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val prefs: StateFlow<QuranReaderPrefs> = container.settingsRepository.settings.map { it.reader }
        .stateIn(viewModelScope, SharingStarted.Eagerly, QuranReaderPrefs())

    val recitation: StateFlow<RecitationState> = container.quranPlayer.state

    fun play(fromAyah: Int, continuous: Boolean) {
        val s = surah.value ?: return
        val last = if (continuous) s.ayahCount else fromAyah
        val name = if (container.isArabicUi()) s.nameArabic else s.nameEnglish
        container.quranPlayer.play(s.number, name, fromAyah, last, Reciter.byId(prefs.value.reciterId))
    }

    fun togglePause() = container.quranPlayer.togglePause()
    fun stop() = container.quranPlayer.stop()
    fun clearError() = container.quranPlayer.clearError()

    fun toggleBookmark(ayah: Ayah) = viewModelScope.launch { container.quranRepository.toggleBookmark(ayah) }
    fun setFontSize(sp: Float) = viewModelScope.launch { container.settingsRepository.setReaderFontSize(sp) }
    fun setTextColor(argb: Long) = viewModelScope.launch { container.settingsRepository.setReaderTextColor(argb) }
    fun setShowTranslation(show: Boolean) = viewModelScope.launch { container.settingsRepository.setReaderShowTranslation(show) }

    fun setReciter(id: String) {
        viewModelScope.launch {
            container.settingsRepository.setReciter(id)
            // Restart the current recitation with the new voice.
            val r = recitation.value
            if (r.active && r.surah == surahNumber) {
                val s = surah.value ?: return@launch
                val name = if (container.isArabicUi()) s.nameArabic else s.nameEnglish
                container.quranPlayer.play(s.number, name, r.ayah, s.ayahCount, Reciter.byId(id))
            }
        }
    }

    fun saveLastRead(ayah: Int) = viewModelScope.launch { container.settingsRepository.setLastRead(surahNumber, ayah) }

    companion object {
        val Factory = appViewModelFactory { c, _, handle -> QuranReaderViewModel(c, handle) }
    }
}
