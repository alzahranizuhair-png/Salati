package com.salati.app.ui.quran

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.Bookmark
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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.salati.app.R
import com.salati.app.data.importer.ContentState
import com.salati.app.domain.model.Surah
import com.salati.app.ui.common.ImportProgress
import com.salati.app.ui.common.SalatiTopBar
import com.salati.app.ui.common.SearchField
import com.salati.app.ui.common.isArabic
import com.salati.app.ui.common.localizedNumber
import com.salati.app.ui.theme.QuranFont

@Composable
fun SurahListScreen(
    onOpen: (surah: Int, ayah: Int) -> Unit,
    viewModel: SurahListViewModel = viewModel(factory = SurahListViewModel.Factory),
) {
    val content by viewModel.content.collectAsStateWithLifecycle()
    val surahs by viewModel.surahs.collectAsStateWithLifecycle()
    val bookmarks by viewModel.bookmarks.collectAsStateWithLifecycle()
    val reader by viewModel.reader.collectAsStateWithLifecycle()
    val query by viewModel.query.collectAsStateWithLifecycle()
    val results by viewModel.results.collectAsStateWithLifecycle()
    var tab by rememberSaveable { mutableIntStateOf(0) }
    val context = LocalContext.current
    val arabic = isArabic(context)

    Scaffold(topBar = { SalatiTopBar(stringResource(R.string.quran_title)) }) { padding ->
        val c = content
        if (c != ContentState.Ready && surahs.size < 114) {
            Box(Modifier.padding(padding)) {
                ImportProgress((c as? ContentState.Importing)?.progress, c == ContentState.Failed, viewModel::retryImport)
            }
            return@Scaffold
        }
        Column(Modifier.fillMaxSize().padding(padding)) {
            SearchField(
                value = query,
                onValueChange = { viewModel.query.value = it },
                placeholder = stringResource(R.string.search_surah),
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
            )
            if (query.trim().length >= 2) {
                val matchingSurahs = surahs.filter {
                    it.nameArabic.contains(query.trim()) || it.nameEnglish.contains(query.trim(), ignoreCase = true) ||
                        it.number.toString() == query.trim()
                }
                LazyColumn(Modifier.fillMaxSize()) {
                    items(matchingSurahs, key = { "s${it.number}" }) { s -> SurahRow(s, arabic) { onOpen(s.number, 0) } }
                    if (results.isNotEmpty()) {
                        item { SectionLabel(stringResource(R.string.search_results)) }
                    }
                    items(results, key = { "r${it.surah}:${it.ayah}" }) { r ->
                        Column(
                            Modifier.fillMaxWidth().clickable { onOpen(r.surah, r.ayah) }.padding(horizontal = 16.dp, vertical = 10.dp),
                        ) {
                            Text(
                                stringResource(R.string.surah_ayah, r.surahName, r.ayah),
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary,
                            )
                            Text(r.text, maxLines = 3, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium)
                        }
                        HorizontalDivider()
                    }
                    if (results.isEmpty() && matchingSurahs.isEmpty()) {
                        item { SectionLabel(stringResource(R.string.no_results)) }
                    }
                }
                return@Scaffold
            }

            TabRow(selectedTabIndex = tab) {
                Tab(selected = tab == 0, onClick = { tab = 0 }, text = { Text(stringResource(R.string.nav_quran)) })
                Tab(selected = tab == 1, onClick = { tab = 1 }, text = { Text(stringResource(R.string.bookmarks)) })
            }
            if (tab == 0) {
                LazyColumn(Modifier.fillMaxSize()) {
                    if (reader.lastReadSurah in 1..114) {
                        val last = surahs.firstOrNull { it.number == reader.lastReadSurah }
                        if (last != null) {
                            item {
                                Card(
                                    onClick = { onOpen(last.number, reader.lastReadAyah) },
                                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                                    shape = RoundedCornerShape(20.dp),
                                ) {
                                    Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                                        Icon(Icons.AutoMirrored.Filled.MenuBook, null)
                                        Spacer(Modifier.width(12.dp))
                                        Column {
                                            Text(stringResource(R.string.continue_reading), style = MaterialTheme.typography.titleSmall)
                                            Text(
                                                stringResource(
                                                    R.string.surah_ayah,
                                                    if (arabic) last.nameArabic else last.nameEnglish,
                                                    reader.lastReadAyah.coerceAtLeast(1),
                                                ),
                                                style = MaterialTheme.typography.bodyMedium,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                    items(surahs, key = { it.number }) { s -> SurahRow(s, arabic) { onOpen(s.number, 0) } }
                }
            } else {
                LazyColumn(Modifier.fillMaxSize()) {
                    if (bookmarks.isEmpty()) item { SectionLabel(stringResource(R.string.no_results)) }
                    items(bookmarks, key = { it.id }) { a ->
                        val s = surahs.firstOrNull { it.number == a.surah }
                        Row(
                            Modifier.fillMaxWidth().clickable { onOpen(a.surah, a.number) }.padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(Icons.Filled.Bookmark, null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(
                                    stringResource(R.string.surah_ayah, (if (arabic) s?.nameArabic else s?.nameEnglish) ?: "", a.number),
                                    style = MaterialTheme.typography.labelLarge,
                                )
                                Text(a.textArabic, fontFamily = QuranFont, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            }
                        }
                        HorizontalDivider()
                    }
                }
            }
        }
    }
}

@Composable
private fun SurahRow(surah: Surah, arabic: Boolean, onClick: () -> Unit) {
    val context = LocalContext.current
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.secondaryContainer),
            contentAlignment = Alignment.Center,
        ) {
            Text(localizedNumber(context, surah.number), style = MaterialTheme.typography.labelLarge)
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(if (arabic) surah.nameArabic else surah.nameEnglish, style = MaterialTheme.typography.titleMedium)
            Text(
                "${stringResource(if (surah.isMakki) R.string.makki else R.string.madani)} · " +
                    stringResource(R.string.ayahs_count, surah.ayahCount) +
                    if (!arabic) " · ${surah.nameTranslation}" else "",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Text(surah.nameArabic, fontFamily = QuranFont, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary)
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text,
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}
