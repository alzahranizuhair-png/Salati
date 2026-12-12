package com.salati.app.ui.mushaf

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.salati.app.R
import com.salati.app.data.importer.ContentState
import com.salati.app.data.mushaf.MarkerKind
import com.salati.app.data.mushaf.MushafMarker
import com.salati.app.data.mushaf.MushafRepository
import com.salati.app.di.AppContainer
import com.salati.app.domain.model.AyahSearchResult
import com.salati.app.domain.model.Surah
import com.salati.app.ui.common.ImportProgress
import com.salati.app.ui.common.SalatiTopBar
import com.salati.app.ui.common.SearchField
import com.salati.app.ui.common.appViewModelFactory
import com.salati.app.ui.common.isArabic
import com.salati.app.ui.common.localizedNumber
import com.salati.app.ui.theme.QuranFont
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.stateIn

@OptIn(FlowPreview::class, kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class MushafIndexViewModel(private val container: AppContainer) : ViewModel() {
    val content: StateFlow<ContentState> = container.contentReadiness.state
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ContentState.Importing(0f))
    val surahs: StateFlow<List<Surah>> = container.quranRepository.surahs()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val lastPage: StateFlow<Int> = container.mushafState.lastPage.stateIn(viewModelScope, SharingStarted.Eagerly, 1)
    val markers: StateFlow<List<MushafMarker>> = container.mushafState.markers
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val query = MutableStateFlow("")
    val results: StateFlow<List<AyahSearchResult>> = query.debounce(300).distinctUntilChanged()
        .mapLatest { q -> if (q.trim().length < 2) emptyList() else container.quranRepository.search(q) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun retryImport() = container.contentReadiness.retry()

    companion object {
        val Factory = appViewModelFactory { c, _, _ -> MushafIndexViewModel(c) }
    }
}

@Composable
fun MushafIndexScreen(
    onOpenPage: (Int) -> Unit,
    onOpenAyah: (surah: Int, ayah: Int) -> Unit,
    viewModel: MushafIndexViewModel = viewModel(factory = MushafIndexViewModel.Factory),
) {
    val content by viewModel.content.collectAsStateWithLifecycle()
    val surahs by viewModel.surahs.collectAsStateWithLifecycle()
    val lastPage by viewModel.lastPage.collectAsStateWithLifecycle()
    val markers by viewModel.markers.collectAsStateWithLifecycle()
    val query by viewModel.query.collectAsStateWithLifecycle()
    val results by viewModel.results.collectAsStateWithLifecycle()
    var tab by rememberSaveable { mutableIntStateOf(0) }
    val context = LocalContext.current
    val arabic = isArabic(context)

    Scaffold(topBar = { SalatiTopBar(stringResource(R.string.mushaf_title)) }) { padding ->
        val c = content
        if (c != ContentState.Ready && surahs.size < 114) {
            Box(Modifier.padding(padding)) {
                ImportProgress((c as? ContentState.Importing)?.progress, c == ContentState.Failed, viewModel::retryImport)
            }
            return@Scaffold
        }
        LazyColumn(Modifier.fillMaxSize().padding(padding)) {
            item {
                SearchField(query, { viewModel.query.value = it }, stringResource(R.string.search_surah),
                    Modifier.padding(horizontal = 16.dp, vertical = 4.dp))
            }
            if (query.trim().length >= 2) {
                val q = query.trim()
                val matching = surahs.filter { it.nameArabic.contains(q) || it.nameEnglish.contains(q, true) || it.number.toString() == q }
                items(matching, key = { "s${it.number}" }) { s -> SurahRow(s, arabic) { onOpenAyah(s.number, 1) } }
                items(results, key = { "r${it.surah}:${it.ayah}" }) { r ->
                    Column(Modifier.fillMaxWidth().clickable { onOpenAyah(r.surah, r.ayah) }.padding(horizontal = 16.dp, vertical = 10.dp)) {
                        Text(stringResource(R.string.surah_ayah, r.surahName, r.ayah), style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary)
                        Text(r.text, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                }
                return@LazyColumn
            }

            // Continue reading hero card
            item {
                Card(
                    onClick = { onOpenPage(lastPage) },
                    modifier = Modifier.fillMaxWidth().padding(16.dp)
                        .border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f), RoundedCornerShape(28.dp)),
                    shape = RoundedCornerShape(28.dp),
                    colors = CardDefaults.cardColors(containerColor = com.salati.app.ui.theme.LocalQuranColors.current.heroCard),
                ) {
                    Row(Modifier.padding(20.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.AutoMirrored.Filled.MenuBook, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(32.dp))
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            Text(stringResource(R.string.continue_reading), style = MaterialTheme.typography.labelLarge,
                                color = com.salati.app.ui.theme.LocalQuranColors.current.accent)
                            Text(stringResource(R.string.page, lastPage) + " · " + stringResource(R.string.juz, MushafRepository.juzOfPage(lastPage)),
                                style = MaterialTheme.typography.titleLarge)
                        }
                    }
                }
            }
            if (markers.isNotEmpty()) {
                item {
                    LazyRow(contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        items(markers.sortedBy { it.kind.ordinal }) { m ->
                            val label = when (m.kind) {
                                MarkerKind.READING -> R.string.marker_reading
                                MarkerKind.HIFZ -> R.string.marker_hifz
                                MarkerKind.REVIEW -> R.string.marker_review
                            }
                            val name = surahs.firstOrNull { it.number == m.surah }?.let { if (arabic) it.nameArabic else it.nameEnglish } ?: ""
                            Card(onClick = { onOpenAyah(m.surah, m.ayah) }, shape = RoundedCornerShape(16.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
                                Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Box(Modifier.size(width = 6.dp, height = 34.dp).background(markerColor(m.kind), RoundedCornerShape(3.dp)))
                                    Spacer(Modifier.width(10.dp))
                                    Column {
                                        Text(stringResource(label), style = MaterialTheme.typography.labelLarge)
                                        Text(stringResource(R.string.surah_ayah, name, m.ayah), style = MaterialTheme.typography.bodySmall)
                                    }
                                }
                            }
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                }
            }
            item {
                TabRow(selectedTabIndex = tab) {
                    Tab(selected = tab == 0, onClick = { tab = 0 }, text = { Text(stringResource(R.string.surahs)) })
                    Tab(selected = tab == 1, onClick = { tab = 1 }, text = { Text(stringResource(R.string.ajza)) })
                }
            }
            if (tab == 0) {
                items(surahs, key = { it.number }) { s -> SurahRow(s, arabic) { onOpenAyah(s.number, 1) } }
            } else {
                items((1..30).toList(), key = { "j$it" }) { j ->
                    val startPage = MushafRepository.JUZ_START_PAGES[j - 1]
                    Row(Modifier.fillMaxWidth().clickable { onOpenPage(startPage) }.padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        NumberBadge(localizedNumber(context, j))
                        Spacer(Modifier.width(14.dp))
                        Text(stringResource(R.string.juz, j), style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                        Text(stringResource(R.string.page, startPage), style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                }
            }
        }
    }
}

@Composable
private fun NumberBadge(text: String) {
    Box(Modifier.size(38.dp).clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.surfaceContainerHigh)
        .border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.3f), RoundedCornerShape(12.dp)), contentAlignment = Alignment.Center) {
        Text(text, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
    }
}

@Composable
private fun SurahRow(surah: Surah, arabic: Boolean, onClick: () -> Unit) {
    val context = LocalContext.current
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically) {
        NumberBadge(localizedNumber(context, surah.number))
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(if (arabic) surah.nameArabic else surah.nameEnglish, style = MaterialTheme.typography.titleMedium)
            Text(stringResource(if (surah.isMakki) R.string.makki else R.string.madani) + " · " + stringResource(R.string.ayahs_count, surah.ayahCount),
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Text(surah.nameArabic, fontFamily = QuranFont, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary)
    }
}
