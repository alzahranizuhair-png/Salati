package com.salati.app.ui.hifz

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.salati.app.R
import com.salati.app.domain.hifz.RecitationResult
import com.salati.app.domain.hifz.WordVerdict
import com.salati.app.speech.VoskModelManager
import com.salati.app.ui.common.SalatiTopBar
import com.salati.app.ui.common.localizedNumber
import com.salati.app.ui.theme.LocalQuranColors
import com.salati.app.ui.theme.QuranFont

private val Correct = Color(0xFF4CAF7D)
private val Wrong = Color(0xFFE5675C)

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun HifzScreen(
    onBack: (() -> Unit)? = null,
    viewModel: HifzViewModel = viewModel(factory = HifzViewModel.Factory),
) {
    val context = LocalContext.current
    val ui by viewModel.ui.collectAsStateWithLifecycle()
    val surahs by viewModel.surahs.collectAsStateWithLifecycle()
    val scores by viewModel.scores.collectAsStateWithLifecycle()
    val recitation by viewModel.recitation.collectAsStateWithLifecycle()
    val voskState by viewModel.vosk.state.collectAsStateWithLifecycle()
    var pickSurah by remember { mutableStateOf(false) }
    var confirmDownload by remember { mutableStateOf(false) }
    val micLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) viewModel.startListening()
    }
    val surah = surahs.firstOrNull { it.number == ui.surah }
    val memorizedInRange = ui.ayahs.count { (scores[it.id] ?: 0) >= RecitationResult.PASS_SCORE }

    Scaffold(topBar = { SalatiTopBar(stringResource(R.string.hifz_title), onBack = onBack) }) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // Range card
            Card(shape = RoundedCornerShape(24.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { pickSurah = true }.padding(4.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        Text(stringResource(R.string.hifz_surah), style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1f))
                        Text(surah?.nameArabic ?: "", fontFamily = QuranFont, fontSize = 22.sp, color = MaterialTheme.colorScheme.primary)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Stepper(stringResource(R.string.hifz_from), ui.from) { viewModel.setRange(ui.surah, ui.from + it, maxOf(ui.to, ui.from + it)) }
                        Spacer(Modifier.weight(1f))
                        Stepper(stringResource(R.string.hifz_to), ui.to) { viewModel.setRange(ui.surah, ui.from, ui.to + it) }
                    }
                    LinearProgressIndicator(
                        progress = { if (ui.ayahs.isEmpty()) 0f else memorizedInRange.toFloat() / ui.ayahs.size },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Text(stringResource(R.string.hifz_progress, localizedNumber(context, memorizedInRange), localizedNumber(context, ui.ayahs.size)),
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }

            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                SegmentedButton(selected = ui.mode == HifzMode.RECITE, onClick = { viewModel.setMode(HifzMode.RECITE) },
                    shape = SegmentedButtonDefaults.itemShape(0, 2)) { Text(stringResource(R.string.hifz_mode_recite)) }
                SegmentedButton(selected = ui.mode == HifzMode.LISTEN, onClick = { viewModel.setMode(HifzMode.LISTEN) },
                    shape = SegmentedButtonDefaults.itemShape(1, 2)) { Text(stringResource(R.string.hifz_mode_listen)) }
            }

            val ayah = ui.current
            if (ayah != null) {
                Card(shape = RoundedCornerShape(28.dp), colors = CardDefaults.cardColors(containerColor = LocalQuranColors.current.mushafPaper)) {
                    Column(Modifier.fillMaxWidth().padding(18.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(onClick = { viewModel.go(-1) }, enabled = ui.index > 0) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null) }
                            Text(
                                stringResource(R.string.hifz_ayah_x_of_y, localizedNumber(context, ayah.number), localizedNumber(context, ui.to)),
                                style = MaterialTheme.typography.titleSmall, color = LocalQuranColors.current.onMushafPaper,
                            )
                            IconButton(onClick = { viewModel.go(1) }, enabled = ui.index < ui.ayahs.lastIndex) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, null) }
                        }
                        Spacer(Modifier.height(8.dp))
                        val listen = ui.listen
                        val showText = ui.mode == HifzMode.LISTEN || ui.reveal == 2
                        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                            when {
                                listen is ListenState.Done -> CheckedAyah(listen.result)
                                showText -> Text(ayah.textArabic, style = quranStyle(), textAlign = TextAlign.Center)
                                else -> HiddenAyah(ayah.textArabic, hint = ui.reveal == 1)
                            }
                        }
                    }
                }

                if (ui.mode == HifzMode.LISTEN) {
                    Text(stringResource(R.string.hifz_repeat), style = MaterialTheme.typography.labelLarge)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(1, 3, 5, 10).forEach { n ->
                            FilterChip(selected = ui.repeat == n, onClick = { viewModel.setRepeat(n) }, label = { Text("× ${localizedNumber(context, n)}") })
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = { viewModel.playCurrent() }) {
                            Icon(Icons.Filled.Headphones, null); Spacer(Modifier.width(6.dp)); Text(stringResource(R.string.hifz_play_ayah))
                        }
                        OutlinedButton(onClick = { viewModel.playCurrent(wholeRange = true) }) { Text(stringResource(R.string.hifz_play_range)) }
                        if (recitation.active) IconButton(onClick = viewModel::stopAudio) { Icon(Icons.Filled.Stop, null) }
                    }
                } else {
                    val engine = viewModel.engine()
                    if (engine == Engine.NONE) {
                        EngineMissingCard(voskState, onDownload = { confirmDownload = true })
                    } else {
                        ReciteControls(
                            listen = ui.listen,
                            onMic = {
                                val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
                                if (granted) viewModel.startListening() else micLauncher.launch(Manifest.permission.RECORD_AUDIO)
                            },
                            onStop = viewModel::stopListening,
                            onHint = viewModel::reveal,
                            onNext = { viewModel.go(1) },
                            onHearCorrect = { viewModel.playCurrent() },
                            hasNext = ui.index < ui.ayahs.lastIndex,
                        )
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
        }
    }

    if (pickSurah) {
        AlertDialog(
            onDismissRequest = { pickSurah = false },
            title = { Text(stringResource(R.string.hifz_surah)) },
            text = {
                LazyColumn(Modifier.height(420.dp)) {
                    items(surahs, key = { it.number }) { s ->
                        Text("${localizedNumber(context, s.number)}. ${s.nameArabic}", Modifier.fillMaxWidth()
                            .clickable { pickSurah = false; viewModel.setRange(s.number, 1, minOf(s.ayahCount, 5)) }.padding(vertical = 10.dp))
                    }
                }
            },
            confirmButton = { TextButton(onClick = { pickSurah = false }) { Text(stringResource(R.string.cancel)) } },
        )
    }
    if (confirmDownload) {
        AlertDialog(
            onDismissRequest = { confirmDownload = false },
            title = { Text(stringResource(R.string.hifz_engine_download_title)) },
            text = { Text(stringResource(R.string.hifz_engine_download_body)) },
            confirmButton = { TextButton(onClick = { confirmDownload = false; viewModel.downloadVosk() }) { Text(stringResource(R.string.download)) } },
            dismissButton = { TextButton(onClick = { confirmDownload = false }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}

@Composable
private fun quranStyle() = TextStyle(
    fontFamily = QuranFont, fontSize = 26.sp, lineHeight = 52.sp, textDirection = TextDirection.Rtl,
    color = LocalQuranColors.current.onMushafPaper,
)

@Composable
private fun HiddenAyah(text: String, hint: Boolean) {
    val words = text.split(" ").filter { it.isNotBlank() }
    val shown = if (hint) words.first() + " " + words.drop(1).joinToString(" ") { "۔".repeat(it.length.coerceIn(2, 6)) }
    else words.joinToString(" ") { "۔".repeat(it.length.coerceIn(2, 6)) }
    Text(shown, style = quranStyle(), textAlign = TextAlign.Center)
}

@Composable
private fun CheckedAyah(result: RecitationResult) {
    val ink = LocalQuranColors.current.onMushafPaper
    val annotated = androidx.compose.ui.text.buildAnnotatedString {
        result.words.forEachIndexed { i, w ->
            val style = when (w.verdict) {
                WordVerdict.CORRECT -> androidx.compose.ui.text.SpanStyle(color = Correct)
                WordVerdict.WRONG -> androidx.compose.ui.text.SpanStyle(color = Wrong, textDecoration = TextDecoration.Underline)
                WordVerdict.MISSED -> androidx.compose.ui.text.SpanStyle(color = ink.copy(alpha = 0.45f), textDecoration = TextDecoration.LineThrough)
            }
            pushStyle(style)
            append(w.original)
            pop()
            if (i < result.words.lastIndex) append(" ")
        }
    }
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(annotated, style = quranStyle(), textAlign = TextAlign.Center)
        Spacer(Modifier.height(8.dp))
        Text(
            "${result.score}%",
            fontSize = 34.sp,
            color = if (result.passed) Correct else Wrong,
            style = MaterialTheme.typography.displaySmall,
        )
        Text(
            stringResource(if (result.passed) R.string.hifz_passed else R.string.hifz_try_again),
            style = MaterialTheme.typography.bodyMedium, color = ink,
        )
    }
}

@Composable
private fun ReciteControls(
    listen: ListenState,
    onMic: () -> Unit,
    onStop: () -> Unit,
    onHint: () -> Unit,
    onNext: () -> Unit,
    onHearCorrect: () -> Unit,
    hasNext: Boolean,
) {
    val listening = listen is ListenState.Listening || listen is ListenState.Starting
    val pulse = rememberInfiniteTransition(label = "pulse")
    val scale by pulse.animateFloat(1f, 1.12f, infiniteRepeatable(tween(700), RepeatMode.Reverse), label = "scale")
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Box(
            Modifier.size(88.dp).scale(if (listening) scale else 1f).clip(CircleShape)
                .background(if (listening) Wrong else MaterialTheme.colorScheme.primary)
                .border(2.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f), CircleShape)
                .clickable { if (listening) onStop() else onMic() },
            contentAlignment = Alignment.Center,
        ) {
            Icon(if (listening) Icons.Filled.Stop else Icons.Filled.Mic, null, tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(40.dp))
        }
        Text(
            when (listen) {
                ListenState.Idle -> stringResource(R.string.hifz_tap_mic)
                ListenState.Starting -> stringResource(R.string.hifz_preparing)
                is ListenState.Listening -> listen.partial.ifBlank { stringResource(R.string.hifz_listening) }
                is ListenState.Done -> stringResource(R.string.hifz_heard, listen.heard)
                is ListenState.Error -> stringResource(
                    when (listen.reason) {
                        "network" -> R.string.hifz_error_network
                        "no_speech" -> R.string.hifz_error_no_speech
                        else -> R.string.hifz_error_generic
                    },
                )
            },
            style = MaterialTheme.typography.bodyMedium,
            textAlign = TextAlign.Center,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = onHint) { Icon(Icons.Filled.Visibility, null); Spacer(Modifier.width(4.dp)); Text(stringResource(R.string.hifz_hint)) }
            OutlinedButton(onClick = onHearCorrect) { Icon(Icons.Filled.Headphones, null); Spacer(Modifier.width(4.dp)); Text(stringResource(R.string.listen)) }
            if (listen is ListenState.Done && hasNext) Button(onClick = onNext) { Text(stringResource(R.string.next)) }
        }
    }
}

@Composable
private fun EngineMissingCard(state: VoskModelManager.State, onDownload: () -> Unit) {
    Card(shape = RoundedCornerShape(20.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.hifz_engine_missing_title), style = MaterialTheme.typography.titleSmall)
            Text(stringResource(R.string.hifz_engine_missing_body), style = MaterialTheme.typography.bodySmall)
            when (state) {
                is VoskModelManager.State.Downloading -> {
                    LinearProgressIndicator(progress = { state.progress }, modifier = Modifier.fillMaxWidth())
                    Text("${(state.progress * 100).toInt()}%", style = MaterialTheme.typography.labelMedium)
                }
                is VoskModelManager.State.Failed -> {
                    Text(stringResource(R.string.hifz_engine_failed), color = MaterialTheme.colorScheme.error)
                    Button(onClick = onDownload) { Text(stringResource(R.string.retry)) }
                }
                else -> Button(onClick = onDownload) {
                    Icon(Icons.Filled.CloudDownload, null); Spacer(Modifier.width(6.dp)); Text(stringResource(R.string.hifz_engine_download))
                }
            }
        }
    }
}

@Composable
private fun Stepper(label: String, value: Int, onDelta: (Int) -> Unit) {
    val context = LocalContext.current
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.labelLarge)
        IconButton(onClick = { onDelta(-1) }) { Icon(Icons.Filled.Remove, null) }
        Text(localizedNumber(context, value), style = MaterialTheme.typography.titleMedium)
        IconButton(onClick = { onDelta(1) }) { Icon(Icons.Filled.Add, null) }
    }
}
