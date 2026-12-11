package com.salati.app.ui.qibla

import android.view.HapticFeedbackConstants
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.ViewModel
import com.salati.app.R
import com.salati.app.di.AppContainer
import com.salati.app.domain.calc.QiblaCalculator
import com.salati.app.domain.model.SavedLocation
import com.salati.app.ui.common.InfoCard
import com.salati.app.ui.common.SalatiTopBar
import com.salati.app.ui.common.appViewModelFactory
import com.salati.app.ui.common.isArabic
import com.salati.app.ui.common.localizeDigits
import com.salati.app.ui.theme.Emerald
import com.salati.app.ui.theme.Gold
import kotlinx.coroutines.flow.Flow
import kotlin.math.abs
import kotlin.math.roundToInt

class QiblaViewModel(container: AppContainer) : ViewModel() {
    val settings: Flow<com.salati.app.domain.model.AppSettings> = container.settingsRepository.settings

    companion object {
        val Factory = appViewModelFactory { c, _, _ -> QiblaViewModel(c) }
    }
}

@Composable
fun QiblaScreen(onOpenLocation: () -> Unit, viewModel: QiblaViewModel = viewModel(factory = QiblaViewModel.Factory)) {
    val settings by viewModel.settings.collectAsStateWithLifecycle(initialValue = null)
    Scaffold(topBar = { SalatiTopBar(stringResource(R.string.qibla_title)) }) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
            val location = settings?.location
            if (settings != null && location == null) {
                Box(Modifier.padding(16.dp)) {
                    InfoCard(
                        icon = Icons.Filled.LocationOn,
                        title = stringResource(R.string.no_location_title),
                        body = stringResource(R.string.no_location_body),
                        actionLabel = stringResource(R.string.choose_location),
                        onAction = onOpenLocation,
                    )
                }
            } else if (location != null) {
                QiblaContent(location)
            }
        }
    }
}

private data class TrackedHeading(val reading: CompassReading, val unwrapped: Float)

@Composable
private fun QiblaContent(location: SavedLocation) {
    val context = LocalContext.current
    val view = LocalView.current
    val sensor = remember { CompassSensor(context) }
    val bearing = remember(location) { QiblaCalculator.bearing(location.coordinates) }
    val distance = remember(location) { QiblaCalculator.distanceKm(location.coordinates) }
    // Unwrap the heading so the dial animates the short way round instead of spinning 359°.
    val tracked by produceState<TrackedHeading?>(initialValue = null, location) {
        if (!sensor.isAvailable) return@produceState
        var accumulated = 0.0
        var first = true
        sensor.readings(location.latitude, location.longitude).collect { r ->
            if (first) {
                accumulated = r.azimuthTrue.toDouble()
                first = false
            } else {
                accumulated += QiblaCalculator.angleDelta(accumulated, r.azimuthTrue.toDouble())
            }
            value = TrackedHeading(r, accumulated.toFloat())
        }
    }
    val reading = tracked?.reading
    val heading by animateFloatAsState(tracked?.unwrapped ?: 0f, tween(120), label = "heading")
    val diff = reading?.let { QiblaCalculator.angleDelta(it.azimuthTrue.toDouble(), bearing) } ?: 999.0
    val aligned = abs(diff) <= 3.0

    LaunchedEffect(aligned) {
        if (aligned) {
            val feedback = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.R) {
                HapticFeedbackConstants.CONFIRM
            } else {
                HapticFeedbackConstants.VIRTUAL_KEY
            }
            view.performHapticFeedback(feedback)
        }
    }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(location.displayName(isArabic(context)), style = MaterialTheme.typography.titleMedium)
        Text(
            stringResource(R.string.qibla_bearing, localizeDigits(context, "%.1f".format(java.util.Locale.US, bearing))),
            style = MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.primary,
        )
        Text(
            stringResource(R.string.qibla_distance, localizeDigits(context, distance.roundToInt().toString())),
            style = MaterialTheme.typography.bodyMedium,
        )
        Spacer(Modifier.height(8.dp))

        val dialColor = MaterialTheme.colorScheme.onSurface
        val ringColor = MaterialTheme.colorScheme.outline
        val arrowColor = if (aligned) Gold else Emerald
        Canvas(Modifier.fillMaxWidth(0.85f).aspectRatio(1f)) {
            val r = size.minDimension / 2f
            val c = center
            // Dial rotates opposite to the heading so north on the dial points to real north.
            rotate(-heading, c) {
                drawCircle(ringColor, radius = r, style = Stroke(width = 3.dp.toPx()))
                for (i in 0 until 72) {
                    val major = i % 18 == 0
                    val len = if (major) 18.dp.toPx() else if (i % 2 == 0) 10.dp.toPx() else 5.dp.toPx()
                    rotate(i * 5f, c) {
                        drawLine(
                            if (major) dialColor else ringColor,
                            Offset(c.x, c.y - r + 4.dp.toPx()),
                            Offset(c.x, c.y - r + 4.dp.toPx() + len),
                            strokeWidth = if (major) 3.dp.toPx() else 1.5.dp.toPx(),
                        )
                    }
                }
                // North marker
                val n = Path().apply {
                    moveTo(c.x, c.y - r + 26.dp.toPx())
                    lineTo(c.x - 9.dp.toPx(), c.y - r + 46.dp.toPx())
                    lineTo(c.x + 9.dp.toPx(), c.y - r + 46.dp.toPx())
                    close()
                }
                drawPath(n, Color(0xFFD32F2F))
                // Qibla direction on the dial: arrow + Kaaba marker
                rotate(bearing.toFloat(), c) {
                    val arrow = Path().apply {
                        moveTo(c.x, c.y - r * 0.72f)
                        lineTo(c.x - 16.dp.toPx(), c.y - r * 0.40f)
                        lineTo(c.x - 5.dp.toPx(), c.y - r * 0.44f)
                        lineTo(c.x - 5.dp.toPx(), c.y + r * 0.20f)
                        lineTo(c.x + 5.dp.toPx(), c.y + r * 0.20f)
                        lineTo(c.x + 5.dp.toPx(), c.y - r * 0.44f)
                        lineTo(c.x + 16.dp.toPx(), c.y - r * 0.40f)
                        close()
                    }
                    drawPath(arrow, arrowColor)
                    val k = 22.dp.toPx()
                    val top = c.y - r * 0.92f
                    drawRect(Color(0xFF1B1B1B), topLeft = Offset(c.x - k / 2, top), size = androidx.compose.ui.geometry.Size(k, k))
                    drawRect(Gold, topLeft = Offset(c.x - k / 2, top + k * 0.22f), size = androidx.compose.ui.geometry.Size(k, k * 0.14f))
                }
            }
            drawCircle(arrowColor, radius = 8.dp.toPx(), center = c)
            // Fixed indicator at the top of the screen: where the phone is pointing.
            val tip = Path().apply {
                moveTo(c.x, c.y - r - 2.dp.toPx())
                lineTo(c.x - 10.dp.toPx(), c.y - r - 18.dp.toPx())
                lineTo(c.x + 10.dp.toPx(), c.y - r - 18.dp.toPx())
                close()
            }
            drawPath(tip, arrowColor)
        }

        Spacer(Modifier.height(8.dp))
        when {
            !sensor.isAvailable -> Text(stringResource(R.string.qibla_no_sensor), textAlign = TextAlign.Center)
            aligned -> Text(stringResource(R.string.qibla_aligned), style = MaterialTheme.typography.titleLarge, color = Gold)
            else -> Text(stringResource(R.string.qibla_turn), textAlign = TextAlign.Center)
        }
        if (reading?.lowAccuracy == true) {
            Text(stringResource(R.string.qibla_calibrate), color = MaterialTheme.colorScheme.error, textAlign = TextAlign.Center)
        }
        Text(
            stringResource(R.string.qibla_flat),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}
