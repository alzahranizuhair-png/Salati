package com.salati.app.ui.mushaf

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.salati.app.audio.RecitationState
import com.salati.app.data.mushaf.MarkerKind
import com.salati.app.data.mushaf.MushafMarker
import com.salati.app.data.mushaf.MushafPage
import com.salati.app.di.AppContainer
import com.salati.app.domain.model.Ayah
import com.salati.app.domain.model.Reciter
import com.salati.app.domain.model.Surah
import com.salati.app.ui.common.appViewModelFactory
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface FullTafsirState {
    data object Idle : FullTafsirState
    data object Loading : FullTafsirState
    data class Ready(val text: String) : FullTafsirState
    data object Failed : FullTafsirState
}

data class SelectedAyah(
    val surah: Int,
    val ayah: Int,
    val page: Int,
    val detail: Ayah? = null,
    val fullTafsir: FullTafsirState = FullTafsirState.Idle,
) {
    val key: Int get() = surah * 1000 + ayah
}

class MushafViewModel(private val container: AppContainer, handle: SavedStateHandle) : ViewModel() {

    private val repo = container.mushafRepository
    private val requestedPage: Int = handle.get<Int>("page") ?: 0
    private val requestedSurah: Int = handle.get<Int>("surah") ?: 0
    private val requestedAyah: Int = handle.get<Int>("ayah") ?: 0

    private val _pages = MutableStateFlow<List<MushafPage>>(emptyList())
    val pages: StateFlow<List<MushafPage>> = _pages.asStateFlow()

    /** Page to open first (1-based); null until resolved. */
    private val _initialPage = MutableStateFlow<Int?>(null)
    val initialPage: StateFlow<Int?> = _initialPage.asStateFlow()

    private val _selected = MutableStateFlow<SelectedAyah?>(null)
    val selected: StateFlow<SelectedAyah?> = _selected.asStateFlow()

    val surahs: StateFlow<List<Surah>> = container.quranRepository.surahs()
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val markers: StateFlow<List<MushafMarker>> = container.mushafState.markers
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val reciterId: StateFlow<String> = container.settingsRepository.settings.map { it.reader.reciterId }
        .stateIn(viewModelScope, SharingStarted.Eagerly, Reciter.DEFAULT_ID)

    val recitation: StateFlow<RecitationState> = container.quranPlayer.state

    private var tafsirJob: Job? = null

    init {
        viewModelScope.launch {
            _pages.value = repo.pages()
            _initialPage.value = when {
                requestedSurah > 0 -> repo.pageOf(requestedSurah, requestedAyah.coerceAtLeast(1))
                requestedPage > 0 -> requestedPage
                else -> container.mushafState.lastPage.first()
            }
            if (requestedSurah > 0 && requestedAyah > 0) select(requestedSurah, requestedAyah, openSheet = false)
        }
    }

    fun surahName(number: Int, arabic: Boolean): String =
        surahs.value.firstOrNull { it.number == number }?.let { if (arabic) it.nameArabic else it.nameEnglish }
            ?: (if (arabic) "سورة $number" else "Surah $number")

    fun onPageShown(page: Int) {
        viewModelScope.launch { container.mushafState.setLastPage(page) }
    }

    private val _sheetOpen = MutableStateFlow(false)
    val sheetOpen: StateFlow<Boolean> = _sheetOpen.asStateFlow()

    fun select(surah: Int, ayah: Int, openSheet: Boolean = true) {
        viewModelScope.launch {
            val page = repo.pageOf(surah, ayah)
            _selected.value = SelectedAyah(surah, ayah, page)
            _sheetOpen.value = openSheet
            val detail = container.quranRepository.ayah(surah, ayah)
            _selected.value = _selected.value?.takeIf { it.key == surah * 1000 + ayah }?.copy(detail = detail)
        }
    }

    fun closeSheet() { _sheetOpen.value = false }
    fun clearSelection() { _sheetOpen.value = false; _selected.value = null }

    fun loadFullTafsir() {
        val sel = _selected.value ?: return
        if (sel.fullTafsir is FullTafsirState.Ready || sel.fullTafsir is FullTafsirState.Loading) return
        tafsirJob?.cancel()
        _selected.value = sel.copy(fullTafsir = FullTafsirState.Loading)
        tafsirJob = viewModelScope.launch {
            val state = runCatching { container.ibnKathir.tafsir(sel.surah, sel.ayah) }
                .fold(onSuccess = { FullTafsirState.Ready(it) }, onFailure = { FullTafsirState.Failed })
            _selected.value = _selected.value?.takeIf { it.key == sel.key }?.copy(fullTafsir = state)
        }
    }

    fun setMarker(kind: MarkerKind) {
        val sel = _selected.value ?: return
        viewModelScope.launch {
            container.mushafState.setMarker(MushafMarker(kind, sel.surah, sel.ayah, sel.page, System.currentTimeMillis()))
        }
    }

    fun toggleBookmark() {
        val detail = _selected.value?.detail ?: return
        viewModelScope.launch {
            container.quranRepository.toggleBookmark(detail)
            _selected.value = _selected.value?.copy(detail = detail.copy(bookmarked = !detail.bookmarked))
        }
    }

    /** Plays from the selected ayah: one ayah, or continuously to the end of the surah. */
    fun play(continuous: Boolean, arabic: Boolean) {
        val sel = _selected.value ?: return
        playFrom(sel.surah, sel.ayah, continuous, arabic)
    }

    /** Plays the page from its first ayah to the end of that surah. */
    fun playPage(page: Int, arabic: Boolean) {
        val first = _pages.value.getOrNull(page - 1)?.firstAyah ?: return
        playFrom(first.surah, first.ayah, continuous = true, arabic = arabic)
    }

    private fun playFrom(surah: Int, ayah: Int, continuous: Boolean, arabic: Boolean) {
        val count = surahs.value.firstOrNull { it.number == surah }?.ayahCount ?: ayah
        container.quranPlayer.play(surah, surahName(surah, arabic), ayah, if (continuous) count else ayah, Reciter.byId(reciterId.value))
    }

    fun togglePause() = container.quranPlayer.togglePause()
    fun stop() = container.quranPlayer.stop()
    fun setReciter(id: String) = viewModelScope.launch { container.settingsRepository.setReciter(id) }

    suspend fun pageOf(surah: Int, ayah: Int): Int = repo.pageOf(surah, ayah)

    companion object {
        val Factory = appViewModelFactory { c, _, handle -> MushafViewModel(c, handle) }
    }
}
