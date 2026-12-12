package com.salati.app.ui.adhkar

import android.view.HapticFeedbackConstants
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Mosque
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.salati.app.R
import com.salati.app.data.adhkar.AdhkarCategory
import com.salati.app.data.adhkar.AdhkarRepository
import com.salati.app.data.adhkar.AdhkarTrigger
import com.salati.app.data.adhkar.LastTrigger
import com.salati.app.di.AppContainer
import com.salati.app.smart.SmartAdhkarEngine
import com.salati.app.ui.common.SalatiTopBar
import com.salati.app.ui.common.appViewModelFactory
import com.salati.app.ui.common.localizedNumber
import com.salati.app.ui.theme.LocalQuranColors
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class AdhkarHomeViewModel(private val container: AppContainer) : ViewModel() {
    val lastTrigger: StateFlow<LastTrigger?> = container.smartStore.lastTrigger
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
    suspend fun categories(): List<AdhkarCategory> = container.adhkarRepository.categories()
    suspend fun categoryFor(trigger: AdhkarTrigger): AdhkarCategory? = container.adhkarRepository.forTrigger(trigger)

    companion object {
        val Factory = appViewModelFactory { c, _, _ -> AdhkarHomeViewModel(c) }
    }
}

private val quickTriggers = listOf(
    AdhkarTrigger.MORNING, AdhkarTrigger.EVENING, AdhkarTrigger.AFTER_PRAYER, AdhkarTrigger.SLEEP,
    AdhkarTrigger.LEAVE_HOME, AdhkarTrigger.ENTER_MOSQUE, AdhkarTrigger.RIDE_CAR,
)

private fun groupLabel(key: String): Int = when (key) {
    "day" -> R.string.adhkar_group_day
    "prayer" -> R.string.adhkar_group_prayer
    "places" -> R.string.adhkar_group_places
    "travel" -> R.string.adhkar_group_travel
    "food" -> R.string.adhkar_group_food
    "ruqya" -> R.string.adhkar_group_ruqya
    else -> R.string.adhkar_group_other
}

@Composable
fun AdhkarHomeScreen(
    onOpenCategory: (Int) -> Unit,
    onOpenSmartSettings: () -> Unit,
    viewModel: AdhkarHomeViewModel = viewModel(factory = AdhkarHomeViewModel.Factory),
) {
    val categories by produceState<List<AdhkarCategory>>(emptyList()) { value = viewModel.categories() }
    val last by viewModel.lastTrigger.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val context = LocalContext.current

    Scaffold(topBar = {
        SalatiTopBar(stringResource(R.string.nav_adhkar), actions = {
            IconButton(onClick = onOpenSmartSettings) { Icon(Icons.Filled.Settings, stringResource(R.string.smart_adhkar_title)) }
        })
    }) { padding ->
        if (categories.isEmpty()) {
            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            return@Scaffold
        }
        LazyColumn(Modifier.fillMaxSize().padding(padding), contentPadding = PaddingValues(bottom = 24.dp)) {
            // Smart banner: shown for 45 minutes after an automatic trigger.
            val recent = last?.takeIf { System.currentTimeMillis() - it.atMillis < 45 * 60_000L }
            item {
                if (recent != null) {
                    SmartBanner(
                        title = stringResource(SmartAdhkarEngine.titleRes(recent.trigger)),
                        subtitle = stringResource(R.string.smart_banner_sub),
                        icon = triggerIcon(recent.trigger),
                        onStart = { scope.launch { viewModel.categoryFor(recent.trigger)?.let { onOpenCategory(it.id) } } },
                    )
                } else {
                    SmartBanner(
                        title = stringResource(R.string.smart_adhkar_title),
                        subtitle = stringResource(R.string.smart_adhkar_promo),
                        icon = Icons.Filled.AutoAwesome,
                        onStart = onOpenSmartSettings,
                        action = stringResource(R.string.setup_now),
                    )
                }
            }
            item {
                LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(quickTriggers) { t ->
                        FilterChip(
                            selected = false,
                            onClick = { scope.launch { viewModel.categoryFor(t)?.let { onOpenCategory(it.id) } } },
                            label = { Text(stringResource(SmartAdhkarEngine.titleRes(t)).substringBefore(" —")) },
                            shape = RoundedCornerShape(10.dp),
                            colors = FilterChipDefaults.filterChipColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
            }
            AdhkarRepository.GROUP_ORDER.forEach { group ->
                val inGroup = categories.filter { it.g == group }
                if (inGroup.isEmpty()) return@forEach
                item(key = "g_$group") {
                    Text(stringResource(groupLabel(group)), style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 6.dp))
                }
                item(key = "c_$group") {
                    Card(Modifier.fillMaxWidth().padding(horizontal = 16.dp), shape = RoundedCornerShape(24.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
                        inGroup.forEachIndexed { index, cat ->
                            Row(Modifier.fillMaxWidth().clickable { onOpenCategory(cat.id) }.padding(horizontal = 16.dp, vertical = 14.dp),
                                verticalAlignment = Alignment.CenterVertically) {
                                Text(cat.n, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f),
                                    maxLines = 2, overflow = TextOverflow.Ellipsis)
                                Text(localizedNumber(context, cat.i.size), style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            if (index < inGroup.lastIndex) HorizontalDivider(Modifier.padding(start = 16.dp), color = MaterialTheme.colorScheme.outlineVariant)
                        }
                    }
                }
            }
        }
    }
}

private fun triggerIcon(t: AdhkarTrigger) = when (t) {
    AdhkarTrigger.LEAVE_HOME, AdhkarTrigger.ENTER_HOME -> Icons.Filled.Home
    AdhkarTrigger.GO_TO_MOSQUE, AdhkarTrigger.ENTER_MOSQUE, AdhkarTrigger.LEAVE_MOSQUE -> Icons.Filled.Mosque
    AdhkarTrigger.RIDE_CAR, AdhkarTrigger.TRAVEL -> Icons.Filled.DirectionsCar
    else -> Icons.Filled.AutoAwesome
}

@Composable
private fun SmartBanner(
    title: String,
    subtitle: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onStart: () -> Unit,
    action: String = stringResource(R.string.start),
) {
    Card(
        onClick = onStart,
        modifier = Modifier.fillMaxWidth().padding(16.dp),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
    ) {
        Row(Modifier.padding(horizontal = 14.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(40.dp).clip(RoundedCornerShape(14.dp)).background(MaterialTheme.colorScheme.surfaceContainerHigh)
                    .border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f), RoundedCornerShape(14.dp)),
                contentAlignment = Alignment.Center,
            ) { Icon(icon, null, tint = MaterialTheme.colorScheme.primary) }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                Text(subtitle, style = MaterialTheme.typography.bodySmall)
            }
            TextButton(onClick = onStart) { Text(action, color = MaterialTheme.colorScheme.primary) }
        }
    }
}

// ---------------------------------------------------------------- Counter screen

class AdhkarCategoryViewModel(private val container: AppContainer, handle: SavedStateHandle) : ViewModel() {
    val categoryId: Int = handle.get<Int>("id") ?: 1
    suspend fun category(): AdhkarCategory? = container.adhkarRepository.category(categoryId)

    companion object {
        val Factory = appViewModelFactory { c, _, h -> AdhkarCategoryViewModel(c, h) }
    }
}

@Composable
fun AdhkarCategoryScreen(
    onBack: () -> Unit,
    viewModel: AdhkarCategoryViewModel = viewModel(factory = AdhkarCategoryViewModel.Factory),
) {
    val category by produceState<AdhkarCategory?>(null) { value = viewModel.category() }
    val counts = remember { mutableStateMapOf<Int, Int>() }
    val view = LocalView.current
    val context = LocalContext.current
    val cat = category

    Scaffold(topBar = { SalatiTopBar(cat?.n ?: "", onBack = onBack) }) { padding ->
        if (cat == null) {
            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            return@Scaffold
        }
        val pager = rememberPagerState { cat.i.size }
        Column(Modifier.fillMaxSize().padding(padding)) {
            HorizontalPager(state = pager, modifier = Modifier.weight(1f), key = { it }) { index ->
                val dhikr = cat.i[index]
                val done = counts[index] ?: 0
                val finished = done >= dhikr.c
                val progress by animateFloatAsState((done.toFloat() / dhikr.c).coerceIn(0f, 1f), label = "progress")
                LaunchedEffect(finished) {
                    if (finished && done > 0) {
                        view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                        delay(600)
                        if (pager.currentPage == index && index < cat.i.lastIndex) pager.animateScrollToPage(index + 1)
                    }
                }
                Card(
                    Modifier.fillMaxSize().padding(16.dp),
                    shape = RoundedCornerShape(28.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                ) {
                    Column(Modifier.fillMaxSize().padding(18.dp)) {
                        Row {
                            Text(cat.n, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(stringResource(R.string.x_of_y, localizedNumber(context, index + 1), localizedNumber(context, cat.i.size)),
                                style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                        }
                        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(vertical = 12.dp),
                            horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                dhikr.t,
                                style = MaterialTheme.typography.bodyLarge.copy(fontSize = 21.sp, lineHeight = 40.sp, fontWeight = FontWeight.Medium),
                                textAlign = TextAlign.Center,
                                color = if (LocalQuranColors.current.isDark) androidx.compose.ui.graphics.Color(0xFFF2E6C6) else MaterialTheme.colorScheme.onSurface,
                            )
                            if (dhikr.r.isNotBlank()) {
                                Spacer(Modifier.height(8.dp))
                                Text(dhikr.r, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
                            }
                            if (dhikr.d.isNotBlank()) {
                                Spacer(Modifier.height(10.dp))
                                Text(
                                    dhikr.d,
                                    style = MaterialTheme.typography.bodySmall,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.clip(RoundedCornerShape(12.dp))
                                        .background(MaterialTheme.colorScheme.secondary.copy(alpha = 0.08f)).padding(12.dp),
                                )
                            }
                        }
                        // Counter ring — the main tap target.
                        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                            CounterRing(
                                count = done,
                                target = dhikr.c,
                                progress = progress,
                                onTap = {
                                    if (!finished) {
                                        counts[index] = done + 1
                                        view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                                    }
                                },
                            )
                        }
                        Spacer(Modifier.height(10.dp))
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                            OutlinedButton(onClick = { counts[index] = 0 }, shape = RoundedCornerShape(19.dp)) {
                                Icon(Icons.Filled.Refresh, null, Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(stringResource(R.string.reset))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CounterRing(count: Int, target: Int, progress: Float, onTap: () -> Unit) {
    val context = LocalContext.current
    val track = MaterialTheme.colorScheme.secondaryContainer
    val ring = MaterialTheme.colorScheme.primary
    Box(
        Modifier.size(170.dp).clip(CircleShape).clickable(
            interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onTap,
        ),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val stroke = 6.dp.toPx()
            val inset = stroke / 2
            drawArc(track, 0f, 360f, false, topLeft = Offset(inset, inset), size = Size(size.width - stroke, size.height - stroke), style = Stroke(stroke))
            drawArc(ring, -90f, 360f * progress, false, topLeft = Offset(inset, inset), size = Size(size.width - stroke, size.height - stroke),
                style = Stroke(stroke, cap = StrokeCap.Round))
        }
        Box(
            Modifier.size(132.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceContainerHigh)
                .border(1.dp, ring.copy(alpha = 0.28f), CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(localizedNumber(context, count), fontSize = 46.sp, fontWeight = FontWeight.Bold, color = ring)
                Text(stringResource(R.string.of_n, localizedNumber(context, target)), style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}
