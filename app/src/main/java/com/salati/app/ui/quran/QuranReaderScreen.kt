package com.salati.app.ui.quran

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PlaylistPlay
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.AssistChip
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.salati.app.R
import com.salati.app.domain.calc.HijriCalendar
import com.salati.app.domain.model.Ayah
import com.salati.app.domain.model.QuranReaderPrefs
import com.salati.app.domain.model.Reciter
import com.salati.app.ui.common.SalatiTopBar
import com.salati.app.ui.common.isArabic
import com.salati.app.ui.common.localizedNumber
import com.salati.app.ui.theme.Gold
import com.salati.app.ui.theme.QuranFont
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter

private const val BASMALA = "بِسۡمِ ٱللَّهِ ٱلرَّحۡمَٰنِ ٱلرَّحِيمِ"

/** Text colour presets; 0 = theme default. */
private val colorPresets = listOf(
    0L, 0xFF0F5C4DL, 0xFF5D4037L, 0xFF1A237EL, 0xFF7B1F2AL, 0xFF212121L,
    0xFFE8CB8AL, 0xFFA5D6A7L, 0xFFFFFFFFL,
)

@OptIn(ExperimentalMaterial3Api::class, kotlinx.coroutines.FlowPreview::class)
@Composable
fun QuranReaderScreen(
    onBack: () -> Unit,
    onNavigateSurah: (Int) -> Unit,
    viewModel: QuranReaderViewModel = viewModel(factory = QuranReaderViewModel.Factory),
) {
    val surah by viewModel.surah.collectAsStateWithLifecycle()
    val ayahs by viewModel.ayahs.collectAsStateWithLifecycle()
    val prefs by viewModel.prefs.collectAsStateWithLifecycle()
    val recitation by viewModel.recitation.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val arabicUi = isArabic(context)
    val listState = rememberLazyListState()
    var selected by remember { mutableStateOf<Ayah?>(null) }
    var showSettings by rememberSaveable { mutableStateOf(false) }
    val snackbar = remember { SnackbarHostState() }
    val showBasmala = viewModel.surahNumber != 1 && viewModel.surahNumber != 9
    val headerCount = if (showBasmala) 1 else 0

    // Initial position: requested ayah, else last read position in this surah.
    var positioned by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(ayahs.size) {
        if (!positioned && ayahs.isNotEmpty()) {
            val target = when {
                viewModel.initialAyah > 0 -> viewModel.initialAyah
                prefs.lastReadSurah == viewModel.surahNumber -> prefs.lastReadAyah
                else -> 0
            }
            if (target > 1) listState.scrollToItem((target - 1 + headerCount).coerceAtMost(ayahs.size - 1 + headerCount))
            positioned = true
        }
    }
    // Remember reading position.
    LaunchedEffect(listState, ayahs.size) {
        snapshotFlow { listState.firstVisibleItemIndex }
            .debounce(800)
            .distinctUntilChanged()
            .filter { ayahs.isNotEmpty() && positioned }
            .collect { idx -> viewModel.saveLastRead((idx - headerCount + 1).coerceIn(1, ayahs.size)) }
    }
    // Follow the recitation.
    LaunchedEffect(recitation.ayah, recitation.surah) {
        if (recitation.active && recitation.surah == viewModel.surahNumber && recitation.ayah > 0) {
            val index = recitation.ayah - 1 + headerCount
            val visible = listState.layoutInfo.visibleItemsInfo.map { it.index }
            if (index !in visible.drop(1).dropLast(1)) listState.animateScrollToItem(index)
        }
    }
    val audioError = stringResource(R.string.audio_error)
    LaunchedEffect(recitation.error) {
        if (recitation.error) {
            snackbar.showSnackbar(audioError)
            viewModel.clearError()
        }
    }

    Scaffold(
        topBar = {
            SalatiTopBar(
                title = surah?.let { if (arabicUi) it.nameArabic else "${it.number}. ${it.nameEnglish}" } ?: "",
                onBack = onBack,
                actions = {
                    IconButton(onClick = { viewModel.play(1, continuous = true) }) {
                        Icon(Icons.Filled.PlaylistPlay, contentDescription = stringResource(R.string.play_from_here))
                    }
                    IconButton(onClick = { showSettings = true }) {
                        Icon(Icons.Filled.Tune, contentDescription = stringResource(R.string.reader_settings))
                    }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
        bottomBar = {
            if (recitation.active && recitation.surah == viewModel.surahNumber) {
                PlaybackBar(
                    ayah = recitation.ayah,
                    playing = recitation.isPlaying,
                    buffering = recitation.isBuffering,
                    reciter = Reciter.byId(prefs.reciterId),
                    arabicUi = arabicUi,
                    onToggle = viewModel::togglePause,
                    onStop = viewModel::stop,
                )
            }
        },
    ) { padding ->
        if (ayahs.isEmpty()) {
            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            return@Scaffold
        }
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize().padding(padding),
        ) {
            if (showBasmala) {
                item(key = "basmala") {
                    Text(
                        BASMALA,
                        modifier = Modifier.fillMaxWidth().padding(vertical = 20.dp),
                        style = TextStyle(fontFamily = QuranFont, fontSize = (prefs.fontSizeSp + 2).sp, textAlign = TextAlign.Center),
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
            itemsIndexed(ayahs, key = { _, a -> a.id }) { _, ayah ->
                AyahItem(
                    ayah = ayah,
                    prefs = prefs,
                    playing = recitation.active && recitation.surah == ayah.surah && recitation.ayah == ayah.number,
                    onClick = { selected = ayah },
                )
            }
            item(key = "nav") {
                Row(Modifier.fillMaxWidth().padding(16.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                    if (viewModel.surahNumber > 1) {
                        TextButton(onClick = { onNavigateSurah(viewModel.surahNumber - 1) }) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, null)
                            Text(" ${localizedNumber(context, viewModel.surahNumber - 1)}")
                        }
                    } else Spacer(Modifier.width(1.dp))
                    if (viewModel.surahNumber < 114) {
                        TextButton(onClick = { onNavigateSurah(viewModel.surahNumber + 1) }) {
                            Text("${localizedNumber(context, viewModel.surahNumber + 1)} ")
                            Icon(Icons.AutoMirrored.Filled.ArrowForward, null)
                        }
                    }
                }
            }
        }
    }

    selected?.let { ayah ->
        // Re-read the latest version (bookmark state may change while the sheet is open).
        val current = ayahs.firstOrNull { it.id == ayah.id } ?: ayah
        AyahSheet(
            ayah = current,
            surahName = surah?.let { if (arabicUi) it.nameArabic else it.nameEnglish } ?: "",
            onDismiss = { selected = null },
            onPlay = { viewModel.play(current.number, continuous = false); selected = null },
            onPlayFromHere = { viewModel.play(current.number, continuous = true); selected = null },
            onBookmark = { viewModel.toggleBookmark(current) },
        )
    }

    if (showSettings) {
        ReaderSettingsSheet(
            prefs = prefs,
            arabicUi = arabicUi,
            onDismiss = { showSettings = false },
            onFontSize = viewModel::setFontSize,
            onColor = viewModel::setTextColor,
            onTranslation = viewModel::setShowTranslation,
            onReciter = viewModel::setReciter,
        )
    }
}

@Composable
private fun AyahItem(ayah: Ayah, prefs: QuranReaderPrefs, playing: Boolean, onClick: () -> Unit) {
    val textColor = if (prefs.textColorArgb == 0L) MaterialTheme.colorScheme.onSurface else Color(prefs.textColorArgb.toInt())
    val marker = "﴿${HijriCalendar.toArabicDigits(ayah.number)}﴾"
    Column(
        Modifier
            .fillMaxWidth()
            .background(if (playing) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f) else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (ayah.bookmarked) Icon(Icons.Filled.Bookmark, null, tint = Gold, modifier = Modifier.size(18.dp))
            if (ayah.sajda) {
                Text(
                    "۩ ${stringResource(R.string.sajda)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        }
        // Quran text is always laid out right-to-left, whatever the UI language.
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
            Text(
                "${ayah.textArabic} $marker",
                modifier = Modifier.fillMaxWidth(),
                style = TextStyle(
                    fontFamily = QuranFont,
                    fontSize = prefs.fontSizeSp.sp,
                    lineHeight = (prefs.fontSizeSp * 2.0f).sp,
                    textAlign = TextAlign.Start,
                    textDirection = TextDirection.Rtl,
                ),
                color = textColor,
            )
        }
        if (prefs.showTranslation) {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                Text(
                    "${ayah.number}. ${ayah.translation}",
                    modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                    style = MaterialTheme.typography.bodyMedium.copy(textDirection = TextDirection.Ltr),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.15f))
}

@Composable
private fun PlaybackBar(
    ayah: Int,
    playing: Boolean,
    buffering: Boolean,
    reciter: Reciter,
    arabicUi: Boolean,
    onToggle: () -> Unit,
    onStop: () -> Unit,
) {
    val context = LocalContext.current
    Surface(tonalElevation = 6.dp, shadowElevation = 6.dp) {
        Row(
            Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(if (arabicUi) reciter.nameArabic else reciter.nameEnglish, style = MaterialTheme.typography.titleSmall)
                Text("﴿${localizedNumber(context, ayah)}﴾", style = MaterialTheme.typography.bodySmall)
            }
            if (buffering) CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.dp)
            IconButton(onClick = onToggle) {
                Icon(
                    if (playing) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                    contentDescription = stringResource(if (playing) R.string.pause else R.string.resume),
                )
            }
            IconButton(onClick = onStop) { Icon(Icons.Filled.Stop, contentDescription = stringResource(R.string.stop)) }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun AyahSheet(
    ayah: Ayah,
    surahName: String,
    onDismiss: () -> Unit,
    onPlay: () -> Unit,
    onPlayFromHere: () -> Unit,
    onBookmark: () -> Unit,
) {
    val context = LocalContext.current
    val copiedText = stringResource(R.string.copied)
    val reference = "($surahName ${ayah.number})"
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = false)) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                stringResource(R.string.surah_ayah, surahName, ayah.number),
                style = MaterialTheme.typography.titleMedium,
            )
            Text(
                stringResource(R.string.juz, ayah.juz) + " · " + stringResource(R.string.page, ayah.page),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                AssistChip(onClick = onPlay, label = { Text(stringResource(R.string.play_ayah)) },
                    leadingIcon = { Icon(Icons.Filled.PlayArrow, null) })
                AssistChip(onClick = onPlayFromHere, label = { Text(stringResource(R.string.play_from_here)) },
                    leadingIcon = { Icon(Icons.Filled.PlaylistPlay, null) })
                AssistChip(
                    onClick = onBookmark,
                    label = { Text(stringResource(if (ayah.bookmarked) R.string.remove_bookmark else R.string.bookmark)) },
                    leadingIcon = { Icon(if (ayah.bookmarked) Icons.Filled.Bookmark else Icons.Filled.BookmarkBorder, null) },
                )
                AssistChip(
                    onClick = {
                        copyToClipboard(context, "${ayah.textArabic} $reference")
                        Toast.makeText(context, copiedText, Toast.LENGTH_SHORT).show()
                    },
                    label = { Text(stringResource(R.string.copy)) },
                    leadingIcon = { Icon(Icons.Filled.ContentCopy, null) },
                )
                AssistChip(
                    onClick = {
                        val send = Intent(Intent.ACTION_SEND).setType("text/plain")
                            .putExtra(Intent.EXTRA_TEXT, "${ayah.textArabic}\n$reference\n\n${ayah.translation}")
                        context.startActivity(Intent.createChooser(send, null))
                    },
                    label = { Text(stringResource(R.string.share)) },
                    leadingIcon = { Icon(Icons.Filled.Share, null) },
                )
            }
            Text(stringResource(R.string.audio_needs_internet), style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            HorizontalDivider()
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                Text(
                    ayah.textArabic,
                    modifier = Modifier.fillMaxWidth(),
                    style = TextStyle(fontFamily = QuranFont, fontSize = 24.sp, lineHeight = 46.sp, textDirection = TextDirection.Rtl),
                )
            }
            Text(stringResource(R.string.tafsir), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                Text(
                    ayah.tafsir,
                    modifier = Modifier.fillMaxWidth(),
                    style = MaterialTheme.typography.bodyLarge.copy(textDirection = TextDirection.Rtl, lineHeight = 30.sp),
                )
            }
            Text(stringResource(R.string.translation), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                Text(
                    ayah.translation,
                    modifier = Modifier.fillMaxWidth(),
                    style = MaterialTheme.typography.bodyLarge.copy(textDirection = TextDirection.Ltr),
                )
            }
            Spacer(Modifier.height(8.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun ReaderSettingsSheet(
    prefs: QuranReaderPrefs,
    arabicUi: Boolean,
    onDismiss: () -> Unit,
    onFontSize: (Float) -> Unit,
    onColor: (Long) -> Unit,
    onTranslation: (Boolean) -> Unit,
    onReciter: (String) -> Unit,
) {
    var size by remember(prefs.fontSizeSp) { mutableStateOf(prefs.fontSizeSp) }
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(stringResource(R.string.reader_settings), style = MaterialTheme.typography.titleLarge)

            Text(stringResource(R.string.font_size), style = MaterialTheme.typography.titleSmall)
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                Text(
                    BASMALA,
                    modifier = Modifier.fillMaxWidth(),
                    style = TextStyle(fontFamily = QuranFont, fontSize = size.sp, textAlign = TextAlign.Center),
                    color = if (prefs.textColorArgb == 0L) MaterialTheme.colorScheme.onSurface else Color(prefs.textColorArgb.toInt()),
                )
            }
            Slider(value = size, onValueChange = { size = it }, onValueChangeFinished = { onFontSize(size) }, valueRange = 16f..56f, steps = 19)

            Text(stringResource(R.string.text_color), style = MaterialTheme.typography.titleSmall)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                colorPresets.forEach { argb ->
                    val color = if (argb == 0L) MaterialTheme.colorScheme.onSurface else Color(argb.toInt())
                    val isSelected = prefs.textColorArgb == argb
                    Box(
                        Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(color)
                            .border(if (isSelected) 3.dp else 1.dp, if (isSelected) Gold else MaterialTheme.colorScheme.outline, CircleShape)
                            .clickable { onColor(argb) },
                        contentAlignment = Alignment.Center,
                    ) {
                        if (isSelected) Icon(Icons.Filled.Check, null, tint = if (argb == 0xFFFFFFFFL || argb == 0xFFE8CB8AL || argb == 0xFFA5D6A7L) Color.Black else Color.White)
                    }
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.show_translation), modifier = Modifier.weight(1f))
                Switch(checked = prefs.showTranslation, onCheckedChange = onTranslation)
            }

            Text(stringResource(R.string.reciter), style = MaterialTheme.typography.titleSmall)
            Reciter.all.forEach { r ->
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                        .selectable(selected = prefs.reciterId == r.id, onClick = { onReciter(r.id) })
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    RadioButton(selected = prefs.reciterId == r.id, onClick = null)
                    Spacer(Modifier.width(8.dp))
                    Text(if (arabicUi) r.nameArabic else r.nameEnglish)
                }
            }
        }
    }
}

private fun copyToClipboard(context: Context, text: String) {
    val cm = context.getSystemService(ClipboardManager::class.java)
    cm.setPrimaryClip(ClipData.newPlainText("Quran", text))
}
