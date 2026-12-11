package com.salati.app.ui.home

import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DoNotDisturbOn
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material.icons.outlined.WbSunny
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.salati.app.R
import com.salati.app.domain.calc.HijriCalendar
import com.salati.app.domain.model.AdhanMode
import com.salati.app.domain.model.Hadith
import com.salati.app.domain.model.Prayer
import com.salati.app.domain.schedule.PrayerEventPlanner
import com.salati.app.ui.common.InfoCard
import com.salati.app.ui.common.formatCountdown
import com.salati.app.ui.common.formatGregorianDate
import com.salati.app.ui.common.formatTime
import com.salati.app.ui.common.isArabic
import com.salati.app.ui.common.prayerLabelRes
import com.salati.app.ui.common.rememberPermissionStatus
import com.salati.app.ui.theme.Emerald
import com.salati.app.ui.theme.Gold
import kotlinx.coroutines.delay
import java.time.Duration
import java.time.Instant

@Composable
fun HomeScreen(
    onOpenPrayer: (Prayer) -> Unit,
    onOpenLocation: () -> Unit,
    onOpenPermissions: () -> Unit,
    onOpenHadith: (Hadith) -> Unit,
    viewModel: HomeViewModel = viewModel(factory = HomeViewModel.Factory),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val hadith by viewModel.hadithOfTheDay.collectAsStateWithLifecycle()
    val permissions = rememberPermissionStatus()

    Scaffold(contentWindowInsets = WindowInsets(0, 0, 0, 0)) { padding ->
        if (state.loading) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            return@Scaffold
        }
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item { Header(state, onOpenLocation) }

            if (state.needsLocation) {
                item {
                    Box(Modifier.padding(horizontal = 16.dp)) {
                        InfoCard(
                            icon = Icons.Filled.LocationOn,
                            title = stringResource(R.string.no_location_title),
                            body = stringResource(R.string.no_location_body),
                            actionLabel = stringResource(R.string.choose_location),
                            onAction = onOpenLocation,
                        )
                    }
                }
            }

            state.silence?.let { session ->
                item {
                    Box(Modifier.padding(horizontal = 16.dp)) {
                        InfoCard(
                            icon = Icons.Filled.DoNotDisturbOn,
                            title = stringResource(R.string.silent_active_title),
                            body = stringResource(
                                R.string.silent_active_body,
                                formatTime(LocalContext.current, Instant.ofEpochMilli(session.restoreAtEpochMillis), state.zone),
                            ),
                            actionLabel = stringResource(R.string.restore_now),
                            onAction = viewModel::restoreSoundNow,
                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                        )
                    }
                }
            }

            if (permissions.essentialMissing && !state.needsLocation) {
                item {
                    Box(Modifier.padding(horizontal = 16.dp)) {
                        InfoCard(
                            icon = Icons.Filled.WarningAmber,
                            title = stringResource(R.string.permissions_needed),
                            body = listOfNotNull(
                                stringResource(R.string.perm_notifications).takeIf { !permissions.notifications },
                                stringResource(R.string.perm_exact_alarm).takeIf { !permissions.exactAlarms },
                                stringResource(R.string.perm_dnd).takeIf { !permissions.dndAccess },
                            ).joinToString(" · "),
                            actionLabel = stringResource(R.string.review),
                            onAction = onOpenPermissions,
                        )
                    }
                }
            }

            items(state.rows, key = { it.prayer.name }) { row ->
                PrayerRowItem(row, state, onClick = { if (row.prayer.isObligatory) onOpenPrayer(row.prayer) })
            }

            hadith?.let { h -> item { HadithOfTheDayCard(h, onClick = { onOpenHadith(h) }) } }

            item {
                Text(
                    stringResource(R.string.calc_method_label),
                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

@Composable
private fun Header(state: HomeUiState, onOpenLocation: () -> Unit) {
    val context = LocalContext.current
    val arabic = isArabic(context)
    var now by remember { mutableStateOf(Instant.now()) }
    LaunchedEffect(Unit) {
        while (true) {
            now = Instant.now()
            delay(1_000 - System.currentTimeMillis() % 1_000)
        }
    }
    val next = PrayerEventPlanner.nextPrayer(state.days, now)
    val nextFriday = next != null && next.first == Prayer.DHUHR &&
        next.second.atZone(state.zone).dayOfWeek == java.time.DayOfWeek.FRIDAY

    Box(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(bottomStart = 32.dp, bottomEnd = 32.dp))
            .background(Brush.verticalGradient(listOf(Emerald, Color(0xFF0A3F35))))
            .statusBarsPadding()
            .padding(horizontal = 20.dp, vertical = 16.dp),
    ) {
        Column(Modifier.fillMaxWidth()) {
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable(onClick = onOpenLocation).padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Filled.LocationOn, null, tint = Gold, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(
                    state.settings?.location?.displayName(arabic) ?: stringResource(R.string.choose_location),
                    color = Color.White,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.height(4.dp))
            Text(
                formatGregorianDate(context, now, state.zone),
                color = Color.White.copy(alpha = 0.85f),
                style = MaterialTheme.typography.bodyMedium,
            )
            state.hijri?.let {
                Text(HijriCalendar.format(it, arabic), color = Gold, style = MaterialTheme.typography.titleMedium)
            }

            if (next != null) {
                Spacer(Modifier.height(20.dp))
                Text(stringResource(R.string.next_prayer), color = Color.White.copy(alpha = 0.8f), style = MaterialTheme.typography.labelLarge)
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(
                        stringResource(prayerLabelRes(next.first, nextFriday)),
                        color = Color.White,
                        style = MaterialTheme.typography.displaySmall,
                    )
                    Spacer(Modifier.width(12.dp))
                    Text(
                        formatTime(context, next.second, state.zone),
                        color = Color.White,
                        style = MaterialTheme.typography.headlineSmall,
                        modifier = Modifier.padding(bottom = 4.dp),
                    )
                }
                Spacer(Modifier.height(8.dp))
                Box(
                    Modifier
                        .clip(RoundedCornerShape(50))
                        .background(Color.White.copy(alpha = 0.12f))
                        .padding(horizontal = 14.dp, vertical = 6.dp),
                ) {
                    Text(
                        "${stringResource(R.string.time_remaining)}  ${formatCountdown(context, Duration.between(now, next.second))}",
                        color = Color.White,
                        style = MaterialTheme.typography.titleSmall,
                    )
                }
                val cfg = state.settings?.configFor(next.first)
                if (next.first.isObligatory && cfg != null && cfg.iqamaDelayMinutes > 0) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        stringResource(R.string.iqama_in, formatTime(context, next.second.plusSeconds(cfg.iqamaDelayMinutes * 60L), state.zone)),
                        color = Color.White.copy(alpha = 0.8f),
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
        }
    }
}

@Composable
private fun PrayerRowItem(row: PrayerRow, state: HomeUiState, onClick: () -> Unit) {
    val context = LocalContext.current
    val highlight = row.isNext
    val container = if (highlight) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainer
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .then(if (highlight) Modifier.border(1.5.dp, Gold, RoundedCornerShape(20.dp)) else Modifier),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = container),
        onClick = onClick,
        enabled = row.prayer.isObligatory,
    ) {
        Row(Modifier.padding(horizontal = 18.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(36.dp).clip(CircleShape)
                    .background(if (highlight) Emerald else MaterialTheme.colorScheme.surfaceVariant),
                contentAlignment = Alignment.Center,
            ) {
                val icon = when {
                    row.prayer == Prayer.SUNRISE -> Icons.Outlined.WbSunny
                    row.config?.adhanMode == AdhanMode.FULL_ADHAN -> Icons.Filled.VolumeUp
                    row.config?.adhanMode == AdhanMode.NOTIFICATION -> Icons.Filled.NotificationsActive
                    else -> Icons.Filled.NotificationsOff
                }
                Icon(icon, null, tint = if (highlight) Color.White else MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
            }
            Spacer(Modifier.width(14.dp))
            Text(
                stringResource(prayerLabelRes(row.prayer, row.isFriday)),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = if (highlight) FontWeight.Bold else FontWeight.Medium,
                modifier = Modifier.weight(1f),
            )
            if (row.config?.silentEnabled == true) {
                Icon(Icons.Filled.DoNotDisturbOn, null, modifier = Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.width(10.dp))
            }
            Text(
                formatTime(context, row.time, state.zone),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = if (highlight) FontWeight.Bold else FontWeight.Normal,
            )
        }
    }
}

@Composable
private fun HadithOfTheDayCard(hadith: Hadith, onClick: () -> Unit) {
    val context = LocalContext.current
    val arabic = isArabic(context)
    val shareText = if (arabic) hadith.arabic else "${hadith.narratorEnglish}\n${hadith.textEnglish}"
    Card(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
        onClick = onClick,
    ) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.hadith_of_the_day), style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                IconButton(onClick = {
                    val send = Intent(Intent.ACTION_SEND).setType("text/plain")
                        .putExtra(Intent.EXTRA_TEXT, "$shareText\n— ${context.getString(R.string.hadith_title)} ${hadith.number}")
                    context.startActivity(Intent.createChooser(send, null))
                }) { Icon(Icons.Filled.Share, contentDescription = stringResource(R.string.share)) }
            }
            Text(
                if (arabic) hadith.arabic else hadith.textEnglish,
                style = MaterialTheme.typography.bodyLarge,
                maxLines = 8,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                "${stringResource(R.string.hadith_title)} · ${stringResource(R.string.hadith_number, hadith.number)}",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.8f),
            )
        }
    }
}
