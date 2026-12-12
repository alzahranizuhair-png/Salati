package com.salati.app.ui.mushaf

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.outlined.BookmarkAdd
import androidx.compose.material3.AssistChip
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.salati.app.R
import com.salati.app.SalatiApp
import com.salati.app.data.mushaf.MarkerKind
import com.salati.app.data.mushaf.MushafRepository
import com.salati.app.domain.calc.HijriCalendar
import com.salati.app.domain.model.Reciter
import com.salati.app.ui.common.isArabic
import com.salati.app.ui.theme.LocalQuranColors
import com.salati.app.ui.theme.QuranFont
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

fun markerColor(kind: MarkerKind): Color = when (kind) {
    MarkerKind.READING -> Color(0xFFD9B871)
    MarkerKind.HIFZ -> Color(0xFF5FB89F)
    MarkerKind.REVIEW -> Color(0xFF8FA8E0)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MushafScreen(
    onBack: () -> Unit,
    onMemorize: (surah: Int, ayah: Int) -> Unit,
    viewModel: MushafViewModel = viewModel(factory = MushafViewModel.Factory),
) {
    val context = LocalContext.current
    val arabic = isArabic(context)
    val pages by viewModel.pages.collectAsStateWithLifecycle()
    val initialPage by viewModel.initialPage.collectAsStateWithLifecycle()
    val selected by viewModel.selected.collectAsStateWithLifecycle()
    val sheetOpen by viewModel.sheetOpen.collectAsStateWithLifecycle()
    val markers by viewModel.markers.collectAsStateWithLifecycle()
    val recitation by viewModel.recitation.collectAsStateWithLifecycle()
    val reciterId by viewModel.reciterId.collectAsStateWithLifecycle()
    viewModel.surahs.collectAsStateWithLifecycle() // keeps names fresh

    val start = initialPage
    if (pages.isEmpty() || start == null) {
        Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }
        return
    }

    val repo = (context.applicationContext as SalatiApp).container.mushafRepository
    val basmalaFont = remember { FontFamily(repo.basmalaTypeface()) }
    val pagerState = rememberPagerState(initialPage = start - 1) { MushafRepository.PAGE_COUNT }
    val scope = rememberCoroutineScope()
    var chromeVisible by rememberSaveable { mutableStateOf(true) }
    var showReciters by remember { mutableStateOf(false) }
    val markerKeys = remember(markers) { markers.associate { (it.surah * 1000 + it.ayah) to markerColor(it.kind) } }
    val playingKey = if (recitation.active) recitation.surah * 1000 + recitation.ayah else null

    LaunchedEffect(pagerState) {
        snapshotFlow { pagerState.currentPage }.distinctUntilChanged().collect { viewModel.onPageShown(it + 1) }
    }
    // Turn the page with the recitation.
    LaunchedEffect(playingKey) {
        if (playingKey != null) {
            val page = viewModel.pageOf(recitation.surah, recitation.ayah)
            if (page - 1 != pagerState.currentPage) pagerState.animateScrollToPage(page - 1)
        }
    }

    val currentPageNumber = pagerState.currentPage + 1
    val currentPage = pages[pagerState.currentPage]
    val firstToken = currentPage.firstAyah

    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        // The Mushaf always pages right-to-left, whatever the app language.
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
            HorizontalPager(
                state = pagerState,
                beyondViewportPageCount = 1,
                key = { it },
                modifier = Modifier.fillMaxSize().statusBarsPadding().padding(top = 44.dp, bottom = 76.dp),
            ) { index ->
                val page = pages[index]
                val font = remember(page.number) { FontFamily(repo.typeface(page.number)) }
                MushafPageView(
                    page = page,
                    pageFont = font,
                    basmalaFont = basmalaFont,
                    surahName = { viewModel.surahName(it, true) },
                    highlightKeys = selected?.let { setOf(it.key) } ?: emptySet(),
                    playingKey = playingKey,
                    markerKeys = markerKeys,
                    onTokenTap = { viewModel.select(it.surah, it.ayah) },
                    onPageTap = { chromeVisible = !chromeVisible },
                )
            }
        }

        // Top bar
        Row(
            Modifier.fillMaxWidth().statusBarsPadding().height(44.dp).padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, null) }
            Column(Modifier.weight(1f)) {
                Text(
                    firstToken?.let { viewModel.surahName(it.surah, arabic) } ?: "",
                    style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold,
                )
            }
            Text(
                stringResource(R.string.juz, MushafRepository.juzOfPage(currentPageNumber)) + " · " +
                    stringResource(R.string.page, currentPageNumber),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(end = 12.dp),
            )
        }

        // Bottom: playback bar or floating action bar
        Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().navigationBarsPadding().padding(horizontal = 16.dp, vertical = 8.dp)) {
            if (recitation.active) {
                PlaybackStrip(
                    text = "${viewModel.surahName(recitation.surah, arabic)} · ${HijriCalendar.toArabicDigits(recitation.ayah)}",
                    reciter = Reciter.byId(reciterId).let { if (arabic) it.nameArabic else it.nameEnglish },
                    playing = recitation.isPlaying,
                    buffering = recitation.isBuffering,
                    onToggle = viewModel::togglePause,
                    onStop = viewModel::stop,
                )
                Spacer(Modifier.height(6.dp))
            }
            AnimatedVisibility(visible = chromeVisible || recitation.active, enter = fadeIn(), exit = fadeOut()) {
                ActionBar(
                    onTafsir = { firstToken?.let { viewModel.select(it.surah, it.ayah) } },
                    onListen = { viewModel.playPage(currentPageNumber, arabic) },
                    onReciter = { showReciters = true },
                    onMemorize = { firstToken?.let { onMemorize(it.surah, it.ayah) } },
                    markerPage = markers.firstOrNull { it.kind == MarkerKind.READING }?.page,
                    onJumpMarker = { p -> scope.launch { pagerState.animateScrollToPage(p - 1) } },
                )
            }
        }
    }

    val sel = selected
    if (sel != null && sheetOpen) {
        AyahDetailSheet(
            selected = sel,
            surahName = viewModel.surahName(sel.surah, arabic),
            onDismiss = viewModel::closeSheet,
            onPlay = { viewModel.play(continuous = false, arabic = arabic); viewModel.closeSheet() },
            onPlayFromHere = { viewModel.play(continuous = true, arabic = arabic); viewModel.closeSheet() },
            onMarker = { kind ->
                viewModel.setMarker(kind)
                Toast.makeText(context, context.getString(R.string.marker_saved), Toast.LENGTH_SHORT).show()
            },
            onBookmark = viewModel::toggleBookmark,
            onLoadFullTafsir = viewModel::loadFullTafsir,
            onMemorize = { onMemorize(sel.surah, sel.ayah) },
        )
    }

    if (showReciters) {
        ModalBottomSheet(onDismissRequest = { showReciters = false }) {
            Column(Modifier.padding(horizontal = 20.dp).padding(bottom = 24.dp).verticalScroll(rememberScrollState())) {
                Text(stringResource(R.string.reciter), style = MaterialTheme.typography.titleLarge)
                Spacer(Modifier.height(8.dp))
                Reciter.all.forEach { r ->
                    Row(
                        Modifier.fillMaxWidth().selectable(selected = reciterId == r.id, onClick = { viewModel.setReciter(r.id); showReciters = false })
                            .padding(vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = reciterId == r.id, onClick = null)
                        Spacer(Modifier.width(10.dp))
                        Text(if (arabic) r.nameArabic else r.nameEnglish)
                    }
                }
            }
        }
    }
}

@Composable
private fun ActionBar(
    onTafsir: () -> Unit,
    onListen: () -> Unit,
    onReciter: () -> Unit,
    onMemorize: () -> Unit,
    markerPage: Int?,
    onJumpMarker: (Int) -> Unit,
) {
    val dark = LocalQuranColors.current.isDark
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = if (dark) MaterialTheme.colorScheme.surfaceContainerHigh else MaterialTheme.colorScheme.primary,
        contentColor = if (dark) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onPrimary,
        modifier = Modifier.fillMaxWidth().height(64.dp),
    ) {
        Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
            BarItem(Icons.AutoMirrored.Filled.MenuBook, stringResource(R.string.tafsir_short), onTafsir)
            BarItem(Icons.Filled.PlayArrow, stringResource(R.string.listen), onListen)
            BarItem(Icons.Filled.Headphones, stringResource(R.string.reciter), onReciter)
            BarItem(Icons.Filled.RecordVoiceOver, stringResource(R.string.nav_hifz), onMemorize)
            BarItem(Icons.Filled.Bookmark, stringResource(R.string.my_marker), { markerPage?.let(onJumpMarker) }, enabled = markerPage != null)
        }
    }
}

@Composable
private fun BarItem(icon: ImageVector, label: String, onClick: () -> Unit, enabled: Boolean = true) {
    Column(
        Modifier.clickable(enabled = enabled, onClick = onClick).padding(horizontal = 6.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(icon, null, modifier = Modifier.size(22.dp), tint = if (enabled) androidx.compose.material3.LocalContentColor.current else androidx.compose.material3.LocalContentColor.current.copy(alpha = 0.4f))
        Text(label, style = MaterialTheme.typography.labelSmall)
    }
}

@Composable
private fun PlaybackStrip(text: String, reciter: String, playing: Boolean, buffering: Boolean, onToggle: () -> Unit, onStop: () -> Unit) {
    Surface(shape = RoundedCornerShape(18.dp), color = MaterialTheme.colorScheme.primaryContainer, modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.padding(horizontal = 14.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(text, style = MaterialTheme.typography.titleSmall)
                Text(reciter, style = MaterialTheme.typography.labelSmall)
            }
            if (buffering) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
            IconButton(onClick = onToggle) { Icon(if (playing) Icons.Filled.Pause else Icons.Filled.PlayArrow, null) }
            IconButton(onClick = onStop) { Icon(Icons.Filled.Stop, null) }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun AyahDetailSheet(
    selected: SelectedAyah,
    surahName: String,
    onDismiss: () -> Unit,
    onPlay: () -> Unit,
    onPlayFromHere: () -> Unit,
    onMarker: (MarkerKind) -> Unit,
    onBookmark: () -> Unit,
    onLoadFullTafsir: () -> Unit,
    onMemorize: () -> Unit,
) {
    val context = LocalContext.current
    var tab by rememberSaveable(selected.key) { mutableIntStateOf(0) }
    var markerMenu by remember { mutableStateOf(false) }
    val detail = selected.detail
    val reference = "($surahName ${selected.ayah})"
    LaunchedEffect(tab, selected.key) { if (tab == 1) onLoadFullTafsir() }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = false)) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(stringResource(R.string.surah_ayah, surahName, selected.ayah), style = MaterialTheme.typography.titleLarge)
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                Text(detail?.textArabic ?: "", modifier = Modifier.fillMaxWidth(),
                    style = TextStyle(fontFamily = QuranFont, fontSize = 24.sp, lineHeight = 48.sp, textDirection = TextDirection.Rtl))
            }
            androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AssistChip(onClick = onPlay, label = { Text(stringResource(R.string.play_ayah)) }, leadingIcon = { Icon(Icons.Filled.PlayArrow, null) })
                AssistChip(onClick = onPlayFromHere, label = { Text(stringResource(R.string.play_from_here)) }, leadingIcon = { Icon(Icons.Filled.Headphones, null) })
                Box {
                    AssistChip(onClick = { markerMenu = true }, label = { Text(stringResource(R.string.reached_here)) }, leadingIcon = { Icon(Icons.Outlined.BookmarkAdd, null) })
                    DropdownMenu(expanded = markerMenu, onDismissRequest = { markerMenu = false }) {
                        listOf(MarkerKind.READING to R.string.marker_reading, MarkerKind.HIFZ to R.string.marker_hifz, MarkerKind.REVIEW to R.string.marker_review).forEach { (k, label) ->
                            DropdownMenuItem(
                                text = { Text(stringResource(label)) },
                                leadingIcon = { Box(Modifier.size(14.dp).background(markerColor(k), RoundedCornerShape(3.dp))) },
                                onClick = { markerMenu = false; onMarker(k) },
                            )
                        }
                    }
                }
                AssistChip(onClick = onBookmark, label = { Text(stringResource(if (detail?.bookmarked == true) R.string.remove_bookmark else R.string.bookmark)) },
                    leadingIcon = { Icon(if (detail?.bookmarked == true) Icons.Filled.Bookmark else Icons.Filled.BookmarkBorder, null) })
                AssistChip(onClick = onMemorize, label = { Text(stringResource(R.string.memorize_this)) }, leadingIcon = { Icon(Icons.Filled.RecordVoiceOver, null) })
                AssistChip(onClick = {
                    context.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("Quran", "${detail?.textArabic ?: ""} $reference"))
                    Toast.makeText(context, context.getString(R.string.copied), Toast.LENGTH_SHORT).show()
                }, label = { Text(stringResource(R.string.copy)) }, leadingIcon = { Icon(Icons.Filled.ContentCopy, null) })
                AssistChip(onClick = {
                    val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, "${detail?.textArabic ?: ""}\n$reference")
                    context.startActivity(Intent.createChooser(send, null))
                }, label = { Text(stringResource(R.string.share)) }, leadingIcon = { Icon(Icons.Filled.Share, null) })
            }
            HorizontalDivider()
            TabRow(selectedTabIndex = tab) {
                Tab(selected = tab == 0, onClick = { tab = 0 }, text = { Text(stringResource(R.string.tafsir_short_full)) })
                Tab(selected = tab == 1, onClick = { tab = 1 }, text = { Text(stringResource(R.string.tafsir_ibn_kathir)) })
                Tab(selected = tab == 2, onClick = { tab = 2 }, text = { Text(stringResource(R.string.translation)) })
            }
            CompositionLocalProvider(LocalLayoutDirection provides if (tab == 2) LayoutDirection.Ltr else LayoutDirection.Rtl) {
                when (tab) {
                    0 -> Text(detail?.tafsir ?: "", style = MaterialTheme.typography.bodyLarge.copy(lineHeight = 32.sp, textDirection = TextDirection.Rtl))
                    1 -> when (val t = selected.fullTafsir) {
                        is FullTafsirState.Ready -> Text(t.text, style = MaterialTheme.typography.bodyLarge.copy(lineHeight = 32.sp, textDirection = TextDirection.Rtl))
                        FullTafsirState.Failed -> Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                            Text(stringResource(R.string.tafsir_download_failed))
                            TextButton(onClick = onLoadFullTafsir) { Text(stringResource(R.string.retry)) }
                        }
                        else -> Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth().padding(16.dp)) {
                            CircularProgressIndicator()
                            Spacer(Modifier.height(8.dp))
                            Text(stringResource(R.string.tafsir_downloading), style = MaterialTheme.typography.bodySmall)
                        }
                    }
                    else -> Text(detail?.translation ?: "", style = MaterialTheme.typography.bodyLarge.copy(textDirection = TextDirection.Ltr))
                }
            }
        }
    }
}
