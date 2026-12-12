package com.salati.app.ui.mushaf

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.salati.app.data.mushaf.MushafLine
import com.salati.app.data.mushaf.MushafPage
import com.salati.app.data.mushaf.MushafToken
import com.salati.app.domain.calc.HijriCalendar
import com.salati.app.ui.theme.LocalQuranColors
import com.salati.app.ui.theme.QuranFont
import kotlin.math.min

/**
 * One printed Madinah Mushaf page. Each word is a single glyph of that page's QCF font,
 * so the 15 lines break exactly as in print; we only fit the font size to the screen.
 * Must be composed inside a right-to-left layout direction.
 */
@Composable
fun MushafPageView(
    page: MushafPage,
    pageFont: FontFamily,
    basmalaFont: FontFamily,
    surahName: (Int) -> String,
    highlightKeys: Set<Int>,
    playingKey: Int?,
    markerKeys: Map<Int, Color>,
    onTokenTap: (MushafToken) -> Unit,
    onPageTap: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalQuranColors.current
    val ink = colors.onMushafPaper
    val selectedBg = colors.accent.copy(alpha = 0.26f)
    val playingBg = MaterialTheme.colorScheme.tertiary.copy(alpha = 0.22f)
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current

    Box(
        modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .pointerInput(Unit) { detectTapGestures(onTap = { onPageTap() }) }
            .padding(horizontal = 10.dp, vertical = 6.dp),
    ) {
        BoxWithConstraints(
            Modifier
                .fillMaxSize()
                .clip(RoundedCornerShape(6.dp))
                .background(colors.mushafPaper),
        ) {
            val frame = colors.mushafFrame
            // Double rule frame like the printed page.
            Canvas(Modifier.fillMaxSize()) {
                val outer = 1.5.dp.toPx()
                val gap = 4.dp.toPx()
                val m = 4.dp.toPx()
                drawRect(frame, topLeft = Offset(m, m), size = Size(size.width - 2 * m, size.height - 2 * m), style = Stroke(outer))
                val i = m + outer + gap
                drawRect(frame, topLeft = Offset(i, i), size = Size(size.width - 2 * i, size.height - 2 * i), style = Stroke(0.75.dp.toPx()))
                val t = 7.dp.toPx()
                listOf(Offset(i, i) to 1f, Offset(size.width - i, i) to -1f).forEach { (o, dir) ->
                    drawPath(Path().apply { moveTo(o.x, o.y); lineTo(o.x + dir * t, o.y); lineTo(o.x, o.y + t); close() }, frame)
                }
                listOf(Offset(i, size.height - i) to 1f, Offset(size.width - i, size.height - i) to -1f).forEach { (o, dir) ->
                    drawPath(Path().apply { moveTo(o.x, o.y); lineTo(o.x + dir * t, o.y); lineTo(o.x, o.y - t); close() }, frame)
                }
            }

            val innerPadH = 18.dp
            val innerPadV = 16.dp
            val availableWidthPx = with(density) { (maxWidth - innerPadH * 2).toPx() }
            val availableHeightPx = with(density) { (maxHeight - innerPadV * 2 - 26.dp).toPx() }
            val textLines = page.lines.filterIsInstance<MushafLine.Text>()

            // Auto-fit: measure each line at a reference size, scale so the widest fits the width
            // and all lines fit the height.
            val refSp = 20f
            val lineWidths: List<Float> = remember(page.number, pageFont) {
                textLines.map { line ->
                    measurer.measure(
                        line.tokens.joinToString("") { it.glyph },
                        TextStyle(fontFamily = pageFont, fontSize = refSp.sp),
                    ).size.width.toFloat()
                }
            }
            val widest = lineWidths.maxOrNull()?.takeIf { it > 0f } ?: 1f
            val bySizeWidth = refSp * (availableWidthPx * 0.96f / widest)
            val rows = page.lines.size.coerceAtLeast(8)
            val lineHeightPx = availableHeightPx / rows
            val bySizeHeight = lineHeightPx / 1.85f / density.density / density.fontScale
            val fontSp = min(bySizeWidth, bySizeHeight).coerceIn(10f, 40f)
            val centered = page.number <= 2

            Column(
                Modifier.fillMaxSize().padding(horizontal = innerPadH, vertical = innerPadV),
                verticalArrangement = if (centered) Arrangement.Center else Arrangement.SpaceEvenly,
            ) {
                var textIndex = 0
                page.lines.forEach { line ->
                    when (line) {
                        is MushafLine.SurahHeader -> SurahCartouche(surahName(line.surah), frame, ink, fontSp)
                        is MushafLine.Basmala -> Text(
                            line.glyphs,
                            modifier = Modifier.fillMaxWidth(),
                            style = TextStyle(fontFamily = basmalaFont, fontSize = (fontSp * 1.05f).sp, textAlign = TextAlign.Center, color = ink),
                        )
                        is MushafLine.Text -> {
                            val width = lineWidths.getOrElse(textIndex) { widest }
                            textIndex++
                            val shortLine = width < widest * 0.72f
                            Row(
                                Modifier.fillMaxWidth(),
                                horizontalArrangement = if (centered || shortLine) Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally) else Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                line.tokens.forEach { token ->
                                    val key = token.ayahKey
                                    val bg = when {
                                        key in highlightKeys -> selectedBg
                                        key == playingKey -> playingBg
                                        else -> markerKeys[key]?.copy(alpha = 0.18f) ?: Color.Transparent
                                    }
                                    Text(
                                        token.glyph,
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(bg)
                                            .clickable(
                                                interactionSource = remember { MutableInteractionSource() },
                                                indication = null,
                                            ) { onTokenTap(token) },
                                        style = TextStyle(fontFamily = pageFont, fontSize = fontSp.sp, color = ink),
                                        softWrap = false,
                                        maxLines = 1,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Page number medallion.
            Box(Modifier.align(Alignment.BottomCenter).padding(bottom = 6.dp)) {
                PageMedallion(page.number, frame, ink)
            }
        }
    }
}

@Composable
private fun SurahCartouche(name: String, frame: Color, ink: Color, fontSp: Float) {
    val fill = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = if (LocalQuranColors.current.isDark) 0.55f else 0.85f)
    Box(Modifier.fillMaxWidth().height((fontSp * 2.1f).dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize().padding(vertical = 2.dp)) {
            val h = size.height
            val w = size.width
            val tip = h * 0.5f
            val shape = Path().apply {
                moveTo(0f, h / 2); lineTo(tip, 0f); lineTo(w - tip, 0f); lineTo(w, h / 2)
                lineTo(w - tip, h); lineTo(tip, h); close()
            }
            drawPath(shape, fill)
            drawPath(shape, frame, style = Stroke(1.2.dp.toPx()))
            val inset = 3.dp.toPx()
            val inner = Path().apply {
                moveTo(inset * 1.6f, h / 2); lineTo(tip + inset * 0.4f, inset); lineTo(w - tip - inset * 0.4f, inset)
                lineTo(w - inset * 1.6f, h / 2); lineTo(w - tip - inset * 0.4f, h - inset); lineTo(tip + inset * 0.4f, h - inset); close()
            }
            drawPath(inner, frame, style = Stroke(0.6.dp.toPx()))
        }
        Text(name, style = TextStyle(fontFamily = QuranFont, fontSize = (fontSp * 0.95f).coerceAtLeast(14f).sp, color = ink))
    }
}

@Composable
private fun PageMedallion(page: Int, frame: Color, ink: Color) {
    Box(contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(28.dp)) {
            val c = center
            val r = size.minDimension / 2
            for (rot in listOf(0f, 45f)) {
                val rad = Math.toRadians(rot.toDouble())
                val p = Path()
                for (k in 0 until 4) {
                    val a = rad + k * Math.PI / 2 + Math.PI / 4
                    val x = c.x + r * kotlin.math.cos(a).toFloat()
                    val y = c.y + r * kotlin.math.sin(a).toFloat()
                    if (k == 0) p.moveTo(x, y) else p.lineTo(x, y)
                }
                p.close()
                drawPath(p, frame, style = Stroke(1.dp.toPx()))
            }
        }
        Text(HijriCalendar.toArabicDigits(page), fontSize = 10.sp, color = ink)
    }
}
