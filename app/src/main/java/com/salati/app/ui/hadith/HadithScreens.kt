package com.salati.app.ui.hadith

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.salati.app.R
import com.salati.app.data.importer.ContentState
import com.salati.app.di.AppContainer
import com.salati.app.domain.model.Hadith
import com.salati.app.domain.model.HadithBook
import com.salati.app.ui.common.ImportProgress
import com.salati.app.ui.common.SalatiTopBar
import com.salati.app.ui.common.SearchField
import com.salati.app.ui.common.appViewModelFactory
import com.salati.app.ui.common.isArabic
import com.salati.app.ui.common.localizedNumber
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
class HadithBooksViewModel(private val container: AppContainer) : ViewModel() {
    val content: StateFlow<ContentState> = container.contentReadiness.state
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ContentState.Importing(0f))
    val books: StateFlow<List<HadithBook>> = container.hadithRepository.books()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val favorites: StateFlow<List<Hadith>> = container.hadithRepository.favorites()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val query = MutableStateFlow("")
    val results: StateFlow<List<Hadith>> = query.debounce(350).distinctUntilChanged()
        .mapLatest { q -> if (q.trim().length < 2) emptyList() else container.hadithRepository.search(q) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun setFavorite(h: Hadith, fav: Boolean) = viewModelScope.launch { container.hadithRepository.setFavorite(h.id, fav) }
    fun retryImport() = container.contentReadiness.retry()

    companion object {
        val Factory = appViewModelFactory { c, _, _ -> HadithBooksViewModel(c) }
    }
}

class HadithListViewModel(private val container: AppContainer, handle: SavedStateHandle) : ViewModel() {
    val bookId: Int = handle.get<Int>("bookId") ?: 1
    val focusHadithId: Int = handle.get<Int>("hadith") ?: 0
    val book: StateFlow<HadithBook?> = container.hadithRepository.books()
        .map { list -> list.firstOrNull { it.id == bookId } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
    val hadiths: StateFlow<List<Hadith>?> = container.hadithRepository.hadiths(bookId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun setFavorite(h: Hadith, fav: Boolean) = viewModelScope.launch { container.hadithRepository.setFavorite(h.id, fav) }

    companion object {
        val Factory = appViewModelFactory { c, _, handle -> HadithListViewModel(c, handle) }
    }
}

@Composable
fun HadithBooksScreen(
    onOpenBook: (bookId: Int, hadithId: Int) -> Unit,
    viewModel: HadithBooksViewModel = viewModel(factory = HadithBooksViewModel.Factory),
) {
    val content by viewModel.content.collectAsStateWithLifecycle()
    val books by viewModel.books.collectAsStateWithLifecycle()
    val favorites by viewModel.favorites.collectAsStateWithLifecycle()
    val query by viewModel.query.collectAsStateWithLifecycle()
    val results by viewModel.results.collectAsStateWithLifecycle()
    var showFavorites by rememberSaveable { mutableStateOf(false) }
    val arabic = isArabic(LocalContext.current)

    Scaffold(topBar = { SalatiTopBar(stringResource(R.string.hadith_title)) }) { padding ->
        val c = content
        if (c != ContentState.Ready && books.isEmpty()) {
            Box(Modifier.padding(padding)) {
                ImportProgress((c as? ContentState.Importing)?.progress, c == ContentState.Failed, viewModel::retryImport)
            }
            return@Scaffold
        }
        Column(Modifier.fillMaxSize().padding(padding)) {
            SearchField(
                value = query,
                onValueChange = { viewModel.query.value = it },
                placeholder = stringResource(R.string.search_hadith),
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
            )
            Row(Modifier.padding(horizontal = 16.dp)) {
                FilterChip(
                    selected = showFavorites,
                    onClick = { showFavorites = !showFavorites },
                    label = { Text(stringResource(R.string.favorites)) },
                    leadingIcon = { Icon(Icons.Filled.Favorite, null, Modifier.size(18.dp)) },
                )
            }
            when {
                query.trim().length >= 2 -> HadithCardList(
                    hadiths = results,
                    contentPadding = PaddingValues(16.dp),
                    onFavorite = viewModel::setFavorite,
                    emptyText = stringResource(R.string.no_results),
                )
                showFavorites -> HadithCardList(
                    hadiths = favorites,
                    contentPadding = PaddingValues(16.dp),
                    onFavorite = viewModel::setFavorite,
                    emptyText = stringResource(R.string.no_results),
                )
                else -> LazyColumn(Modifier.fillMaxSize()) {
                    items(books, key = { it.id }) { b ->
                        BookRow(b, arabic) { onOpenBook(b.id, 0) }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.15f))
                    }
                }
            }
        }
    }
}

@Composable
private fun BookRow(book: HadithBook, arabic: Boolean, onClick: () -> Unit) {
    val context = LocalContext.current
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.secondaryContainer),
            contentAlignment = Alignment.Center,
        ) { Text(localizedNumber(context, book.id), style = MaterialTheme.typography.labelLarge) }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(if (arabic) book.titleArabic else book.titleEnglish, style = MaterialTheme.typography.titleMedium)
            Text(
                (if (arabic) book.titleEnglish else book.titleArabic) + " · " + stringResource(R.string.hadith_count, book.hadithCount),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
fun HadithListScreen(
    onBack: () -> Unit,
    viewModel: HadithListViewModel = viewModel(factory = HadithListViewModel.Factory),
) {
    val book by viewModel.book.collectAsStateWithLifecycle()
    val hadiths by viewModel.hadiths.collectAsStateWithLifecycle()
    val arabic = isArabic(LocalContext.current)
    val listState = rememberLazyListState()
    var focused by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(hadiths) {
        val list = hadiths ?: return@LaunchedEffect
        if (!focused && viewModel.focusHadithId > 0) {
            val index = list.indexOfFirst { it.id == viewModel.focusHadithId }
            if (index >= 0) listState.scrollToItem(index)
            focused = true
        }
    }

    Scaffold(topBar = {
        SalatiTopBar(book?.let { if (arabic) it.titleArabic else it.titleEnglish } ?: stringResource(R.string.hadith_title), onBack = onBack)
    }) { padding ->
        val list = hadiths
        if (list == null) {
            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        } else {
            Box(Modifier.padding(padding)) {
                HadithCardList(
                    hadiths = list,
                    contentPadding = PaddingValues(16.dp),
                    onFavorite = viewModel::setFavorite,
                    emptyText = stringResource(R.string.no_results),
                    state = listState,
                )
            }
        }
    }
}

@Composable
private fun HadithCardList(
    hadiths: List<Hadith>,
    contentPadding: PaddingValues,
    onFavorite: (Hadith, Boolean) -> Unit,
    emptyText: String,
    state: androidx.compose.foundation.lazy.LazyListState = rememberLazyListState(),
) {
    LazyColumn(
        state = state,
        modifier = Modifier.fillMaxSize(),
        contentPadding = contentPadding,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (hadiths.isEmpty()) item { Text(emptyText, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        items(hadiths, key = { it.id }) { h -> HadithCard(h, onFavorite) }
    }
}

@Composable
private fun HadithCard(hadith: Hadith, onFavorite: (Hadith, Boolean) -> Unit) {
    val context = LocalContext.current
    val arabicUi = isArabic(context)
    var showEnglish by rememberSaveable(hadith.id) { mutableStateOf(!arabicUi) }
    val hasEnglish = hadith.textEnglish.isNotBlank()
    val copied = stringResource(R.string.copied)
    val reference = "${context.getString(R.string.hadith_title)} ${hadith.number}"
    val shareText = buildString {
        append(hadith.arabic)
        if (hasEnglish) append("\n\n").append(hadith.narratorEnglish).append('\n').append(hadith.textEnglish)
        append("\n— ").append(reference)
    }

    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
    ) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    stringResource(R.string.hadith_number, hadith.number),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.weight(1f),
                )
                if (hasEnglish) {
                    IconButton(onClick = { showEnglish = !showEnglish }) {
                        Icon(Icons.Filled.Translate, contentDescription = stringResource(R.string.show_english),
                            tint = if (showEnglish) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                IconButton(onClick = {
                    context.getSystemService(ClipboardManager::class.java)
                        .setPrimaryClip(ClipData.newPlainText("Hadith", shareText))
                    Toast.makeText(context, copied, Toast.LENGTH_SHORT).show()
                }) { Icon(Icons.Filled.ContentCopy, contentDescription = stringResource(R.string.copy)) }
                IconButton(onClick = {
                    val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, shareText)
                    context.startActivity(Intent.createChooser(send, null))
                }) { Icon(Icons.Filled.Share, contentDescription = stringResource(R.string.share)) }
                IconButton(onClick = { onFavorite(hadith, !hadith.favorite) }) {
                    Icon(
                        if (hadith.favorite) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                        contentDescription = stringResource(if (hadith.favorite) R.string.remove_favorite else R.string.add_favorite),
                        tint = if (hadith.favorite) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Text(hadith.arabic, style = MaterialTheme.typography.bodyLarge.copy(lineHeight = 30.sp))
            if (showEnglish && hasEnglish) {
                HorizontalDivider(Modifier.padding(vertical = 10.dp))
                if (hadith.narratorEnglish.isNotBlank()) {
                    Text(hadith.narratorEnglish, style = MaterialTheme.typography.titleSmall)
                }
                Text(hadith.textEnglish, style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}
