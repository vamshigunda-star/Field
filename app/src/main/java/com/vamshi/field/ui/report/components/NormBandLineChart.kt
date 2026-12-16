package com.vamshi.field.ui.report.components

import com.vamshi.field.domain.model.standards.formatScore
import com.vamshi.field.domain.model.standards.InputParadigm
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vamshi.field.domain.model.reports.NormBandsForAge
import com.vamshi.field.domain.model.reports.Classification
import com.vamshi.field.ui.theme.performanceZoneColors
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs

data class ChartPoint(
    val date: Long,
    val rawScore: Double,
    val percentile: Int? = null,
    val classificationLabel: String? = null
)

@Composable
fun NormBandLineChart(
    points: List<ChartPoint>,
    bands: List<NormBandsForAge>,
    modifier: Modifier = Modifier,
    isHigherBetter: Boolean = true,
    unit: String = "",
    inputParadigm: InputParadigm = InputParadigm.NUMERIC,
    lineColor: Color = MaterialTheme.colorScheme.primary,
    superiorColor: Color = performanceZoneColors(Classification.SUPERIOR).text,
    healthyColor: Color = performanceZoneColors(Classification.HEALTHY).text,
    needsColor: Color = performanceZoneColors(Classification.NEEDS_IMPROVEMENT).text
) {
    if (points.isEmpty()) return

    val isDark = isSystemInDarkTheme()
    val onSurface = MaterialTheme.colorScheme.onSurface
    val onSurfaceVariant = MaterialTheme.colorScheme.onSurfaceVariant
    val gridColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = if (isDark) 0.35f else 0.50f)
    val surfaceColor = MaterialTheme.colorScheme.surface
    val outlineColor = MaterialTheme.colorScheme.outlineVariant

    val textMeasurer = rememberTextMeasurer()
    val shortDateFormatter = remember { SimpleDateFormat("MMM d", Locale.getDefault()) }
    val yearDateFormatter = remember { SimpleDateFormat("MMM yy", Locale.getDefault()) }
    val fullDateFormatter = remember { SimpleDateFormat("MMM d, yyyy", Locale.getDefault()) }

    var scrubbedIndex by remember { mutableStateOf<Int?>(null) }

    val avgSuperior = remember(bands) {
        val list = bands.mapNotNull { it.superiorMin }
        if (list.isNotEmpty()) list.average().takeIf { !it.isNaN() } else null
    }
    val avgHealthy = remember(bands) {
        val list = bands.mapNotNull { it.healthyMin }
        if (list.isNotEmpty()) list.average().takeIf { !it.isNaN() } else null
    }

    val axisLabelStyle = remember(onSurfaceVariant) {
        TextStyle(
            color = onSurfaceVariant.copy(alpha = 0.8f),
            fontSize = 10.sp,
            fontWeight = FontWeight.Medium,
            textAlign = TextAlign.End
        )
    }

    val axisCaptionStyle = remember(onSurfaceVariant) {
        TextStyle(
            color = onSurfaceVariant,
            fontSize = 10.sp,
            fontWeight = FontWeight.Medium,
            textAlign = TextAlign.Start
        )
    }

    val dateLabelStyle = remember(onSurfaceVariant) {
        TextStyle(
            color = onSurfaceVariant.copy(alpha = 0.8f),
            fontSize = 10.sp,
            fontWeight = FontWeight.Medium,
            textAlign = TextAlign.Center
        )
    }

    val benchmarkBadgeStyle = remember(isDark) {
        TextStyle(
            color = if (isDark) Color.White else Color.Black,
            fontSize = 9.sp,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Start
        )
    }

    val scrubTooltipStyle = remember(onSurface) {
        TextStyle(
            color = onSurface,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center
        )
    }

    val density = LocalDensity.current

    // Round y-axis (0 / 30 / 60 …) sized once per data change, not per scrub frame. The left
    // gutter fits the widest tick label; it was a fixed 44 dp that "130 kg" overflowed.
    val scale = remember(points, avgSuperior, avgHealthy, inputParadigm) {
        niceAxis(
            values = points.map { it.rawScore } + listOfNotNull(avgSuperior, avgHealthy),
            integerSteps = inputParadigm == InputParadigm.MULTI_STAGE
        )
    }
    val tickLabels = remember(scale, axisLabelStyle) {
        scale.ticks.map { tick ->
            tick to textMeasurer.measure(formatTick(tick, scale.step, inputParadigm), axisLabelStyle)
        }
    }
    // The unit is an axis caption, not glued onto the top tick ("1 seconds"). Timed tests plot
    // with the axis flipped so "up" is still better; say so, or the axis reads upside-down.
    val axisCaption = remember(unit, isHigherBetter, axisCaptionStyle) {
        val text = when {
            unit.isBlank() -> null
            isHigherBetter -> unit
            else -> "$unit · lower is better"
        }
        text?.let { textMeasurer.measure(it, axisCaptionStyle) }
    }
    val leftPaddingPx = with(density) {
        val widest = tickLabels.maxOfOrNull { it.second.size.width } ?: 0
        maxOf(widest + 10.dp.toPx(), 28.dp.toPx())
    }
    val rightPaddingPx = with(density) { 16.dp.toPx() }
    val topPaddingPx = with(density) { (if (axisCaption != null) 28.dp else 16.dp).toPx() }
    val bottomPaddingPx = with(density) { 32.dp.toPx() }
    val dashEffect = remember { PathEffect.dashPathEffect(floatArrayOf(10f, 10f), 0f) }

    fun nearestIndex(touchX: Float, width: Float): Int? {
        val chartWidth = width - leftPaddingPx - rightPaddingPx
        if (chartWidth <= 0f) return null
        return points.indices.minByOrNull { i ->
            val ptX = leftPaddingPx + if (points.size <= 1) {
                chartWidth / 2f
            } else {
                (i.toFloat() / (points.size - 1)) * chartWidth
            }
            abs(ptX - touchX)
        }
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(260.dp)
            .pointerInput(points, leftPaddingPx) {
                detectTapGestures(
                    onPress = { offset ->
                        nearestIndex(offset.x, size.width.toFloat())?.let {
                            scrubbedIndex = it
                            tryAwaitRelease()
                            scrubbedIndex = null
                        }
                    }
                )
            }
            .pointerInput(points, leftPaddingPx) {
                detectDragGestures(
                    onDragStart = { offset ->
                        scrubbedIndex = nearestIndex(offset.x, size.width.toFloat())
                    },
                    onDrag = { change, _ ->
                        change.consume()
                        nearestIndex(change.position.x, size.width.toFloat())?.let { scrubbedIndex = it }
                    },
                    onDragEnd = { scrubbedIndex = null },
                    onDragCancel = { scrubbedIndex = null }
                )
            }
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val totalWidth = size.width
            val totalHeight = size.height
            val chartWidth = totalWidth - leftPaddingPx - rightPaddingPx
            val chartHeight = totalHeight - topPaddingPx - bottomPaddingPx

            if (chartWidth <= 0f || chartHeight <= 0f) return@Canvas

            val span = scale.span.takeIf { it > 0.0 } ?: 1.0

            fun getY(score: Double): Float {
                val ratio = if (isHigherBetter) {
                    ((score - scale.min) / span).toFloat().coerceIn(0f, 1f)
                } else {
                    ((scale.max - score) / span).toFloat().coerceIn(0f, 1f)
                }
                return topPaddingPx + (chartHeight * (1f - ratio))
            }

            fun getX(index: Int): Float {
                return if (points.size <= 1) {
                    leftPaddingPx + chartWidth / 2f
                } else {
                    leftPaddingPx + ((index.toFloat() / (points.size - 1)) * chartWidth)
                }
            }

            // 0. Axis caption (unit) above the tick column.
            axisCaption?.let { caption ->
                drawText(caption, topLeft = Offset(0f, (topPaddingPx - caption.size.height) / 2f - 2.dp.toPx()))
            }

            // 1. Horizontal grid lines & y-axis tick labels.
            tickLabels.forEach { (tick, measured) ->
                val y = getY(tick)
                drawLine(
                    color = gridColor,
                    start = Offset(leftPaddingPx, y),
                    end = Offset(leftPaddingPx + chartWidth, y),
                    strokeWidth = 1.dp.toPx()
                )
                drawText(
                    textLayoutResult = measured,
                    topLeft = Offset(leftPaddingPx - measured.size.width - 6.dp.toPx(), y - measured.size.height / 2f)
                )
            }

            // 2. Benchmark lines (under the data). Their badges are drawn after the data line so
            // the line can't strike through them.
            avgSuperior?.let {
                drawLine(
                    color = superiorColor.copy(alpha = 0.7f),
                    start = Offset(leftPaddingPx, getY(it)),
                    end = Offset(leftPaddingPx + chartWidth, getY(it)),
                    strokeWidth = 1.5.dp.toPx(),
                    pathEffect = dashEffect
                )
            }
            avgHealthy?.let {
                drawLine(
                    color = healthyColor.copy(alpha = 0.7f),
                    start = Offset(leftPaddingPx, getY(it)),
                    end = Offset(leftPaddingPx + chartWidth, getY(it)),
                    strokeWidth = 1.5.dp.toPx(),
                    pathEffect = dashEffect
                )
            }

            // 3. X-axis date ticks & vertical grid. A label equal to the last one drawn is
            // skipped, so three attempts on one day read "Nov 26" once, not three times.
            val timeSpan = (points.last().date - points.first().date).coerceAtLeast(0L)
            val isLongSpan = timeSpan > (180L * 24 * 60 * 60 * 1000)
            val formatter = if (isLongSpan) yearDateFormatter else shortDateFormatter

            val tickIndices = when {
                points.size <= 4 -> points.indices.toList()
                else -> {
                    val n = points.size
                    listOf(0, n / 3, (n * 2) / 3, n - 1).distinct()
                }
            }

            var lastDateLabel: String? = null
            tickIndices.forEach { idx ->
                val dateStr = formatter.format(Date(points[idx].date))
                if (dateStr == lastDateLabel) return@forEach
                lastDateLabel = dateStr

                val x = getX(idx)
                drawLine(
                    color = gridColor,
                    start = Offset(x, topPaddingPx),
                    end = Offset(x, topPaddingPx + chartHeight),
                    strokeWidth = 1.dp.toPx()
                )

                val measuredDate = textMeasurer.measure(dateStr, dateLabelStyle)
                val labelY = topPaddingPx + chartHeight + 8.dp.toPx()
                var labelX = x - measuredDate.size.width / 2f
                if (idx == 0) {
                    labelX = labelX.coerceAtLeast(leftPaddingPx - 4.dp.toPx())
                } else if (idx == points.lastIndex) {
                    labelX = labelX.coerceAtMost(leftPaddingPx + chartWidth - measuredDate.size.width + 4.dp.toPx())
                }
                drawText(measuredDate, topLeft = Offset(labelX, labelY))
            }

            // 4. Data line & gradient area fill.
            val linePath = Path()
            val fillPath = Path()
            points.forEachIndexed { index, point ->
                val x = getX(index)
                val y = getY(point.rawScore)
                if (index == 0) {
                    linePath.moveTo(x, y)
                    fillPath.moveTo(x, topPaddingPx + chartHeight)
                    fillPath.lineTo(x, y)
                } else {
                    val prevX = getX(index - 1)
                    val prevY = getY(points[index - 1].rawScore)
                    val ctrlX = prevX + (x - prevX) / 2f
                    linePath.cubicTo(ctrlX, prevY, ctrlX, y, x, y)
                    fillPath.cubicTo(ctrlX, prevY, ctrlX, y, x, y)
                }
            }
            fillPath.lineTo(getX(points.lastIndex), topPaddingPx + chartHeight)
            fillPath.close()

            drawPath(
                path = fillPath,
                brush = Brush.verticalGradient(
                    colors = listOf(
                        lineColor.copy(alpha = if (isDark) 0.35f else 0.22f),
                        lineColor.copy(alpha = 0.02f)
                    ),
                    startY = topPaddingPx,
                    endY = topPaddingPx + chartHeight
                )
            )
            drawPath(
                path = linePath,
                color = lineColor,
                style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round)
            )

            // 5. Data points, density-aware.
            val pointCount = points.size
            points.forEachIndexed { index, point ->
                val x = getX(index)
                val y = getY(point.rawScore)
                val isLatest = index == points.lastIndex

                when {
                    pointCount <= 20 -> {
                        drawCircle(color = lineColor.copy(alpha = 0.30f), radius = 7.dp.toPx(), center = Offset(x, y))
                        drawCircle(color = lineColor, radius = 4.5.dp.toPx(), center = Offset(x, y))
                        drawCircle(color = Color.White, radius = 2.dp.toPx(), center = Offset(x, y))
                    }
                    pointCount in 21..45 -> {
                        drawCircle(color = lineColor, radius = 3.dp.toPx(), center = Offset(x, y))
                        if (isLatest) {
                            drawCircle(color = Color.White, radius = 1.5.dp.toPx(), center = Offset(x, y))
                        }
                    }
                    else -> {
                        // High density (>45 points): only highlight the latest point
                        if (isLatest) {
                            drawCircle(color = lineColor.copy(alpha = 0.35f), radius = 6.dp.toPx(), center = Offset(x, y))
                            drawCircle(color = lineColor, radius = 4.dp.toPx(), center = Offset(x, y))
                            drawCircle(color = Color.White, radius = 2.dp.toPx(), center = Offset(x, y))
                        }
                    }
                }
            }

            // 6. Benchmark badges, above the data so they stay legible.
            avgSuperior?.let {
                val supY = getY(it)
                val badge = textMeasurer.measure(
                    "Superior (${formatScore(it, inputParadigm)})",
                    benchmarkBadgeStyle.copy(color = superiorColor)
                )
                val pillHeight = badge.size.height + 4.dp.toPx()
                drawBenchmarkBadge(
                    badge = badge,
                    x = leftPaddingPx + 8.dp.toPx(),
                    y = (supY - pillHeight - 2.dp.toPx()).coerceAtLeast(topPaddingPx),
                    background = surfaceColor
                )
            }
            avgHealthy?.let {
                val healthyY = getY(it)
                val badge = textMeasurer.measure(
                    "Healthy (${formatScore(it, inputParadigm)})",
                    benchmarkBadgeStyle.copy(color = healthyColor)
                )
                val pillHeight = badge.size.height + 4.dp.toPx()
                drawBenchmarkBadge(
                    badge = badge,
                    x = leftPaddingPx + 8.dp.toPx(),
                    y = (healthyY + 2.dp.toPx()).coerceAtMost(topPaddingPx + chartHeight - pillHeight),
                    background = surfaceColor
                )
            }

            // 7. Interactive touch scrubbing & callout.
            scrubbedIndex?.let { idx ->
                if (idx in points.indices) {
                    val activePt = points[idx]
                    val scrubX = getX(idx)
                    val scrubY = getY(activePt.rawScore)

                    drawLine(
                        color = lineColor.copy(alpha = 0.8f),
                        start = Offset(scrubX, topPaddingPx),
                        end = Offset(scrubX, topPaddingPx + chartHeight),
                        strokeWidth = 1.5.dp.toPx(),
                        pathEffect = dashEffect
                    )

                    drawCircle(color = lineColor.copy(alpha = 0.40f), radius = 9.dp.toPx(), center = Offset(scrubX, scrubY))
                    drawCircle(color = lineColor, radius = 5.5.dp.toPx(), center = Offset(scrubX, scrubY))
                    drawCircle(color = Color.White, radius = 2.5.dp.toPx(), center = Offset(scrubX, scrubY))

                    val scoreStr = formatScore(activePt.rawScore, inputParadigm)
                    val dateFormatted = fullDateFormatter.format(Date(activePt.date))
                    val pctStr = activePt.percentile?.let { " · p$it" } ?: ""
                    val tooltipText = "$dateFormatted · $scoreStr $unit$pctStr"

                    val measuredTooltip = textMeasurer.measure(tooltipText, scrubTooltipStyle)
                    val tipPaddingH = 8.dp.toPx()
                    val tipPaddingV = 4.dp.toPx()
                    val tipWidth = measuredTooltip.size.width + (tipPaddingH * 2)
                    val tipHeight = measuredTooltip.size.height + (tipPaddingV * 2)

                    var tipX = scrubX - tipWidth / 2f
                    tipX = tipX.coerceIn(leftPaddingPx, (leftPaddingPx + chartWidth - tipWidth).coerceAtLeast(leftPaddingPx))
                    val tipY = (scrubY - tipHeight - 10.dp.toPx()).coerceAtLeast(topPaddingPx)

                    drawRoundRect(
                        color = surfaceColor,
                        topLeft = Offset(tipX, tipY),
                        size = Size(tipWidth, tipHeight),
                        cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx())
                    )
                    drawRoundRect(
                        color = outlineColor.copy(alpha = 0.6f),
                        topLeft = Offset(tipX, tipY),
                        size = Size(tipWidth, tipHeight),
                        cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx()),
                        style = Stroke(width = 1.dp.toPx())
                    )
                    drawText(
                        textLayoutResult = measuredTooltip,
                        topLeft = Offset(tipX + tipPaddingH, tipY + tipPaddingV)
                    )
                }
            }
        }
    }
}

private fun DrawScope.drawBenchmarkBadge(badge: TextLayoutResult, x: Float, y: Float, background: Color) {
    drawRoundRect(
        color = background.copy(alpha = 0.9f),
        topLeft = Offset(x, y),
        size = Size(badge.size.width + 10.dp.toPx(), badge.size.height + 4.dp.toPx()),
        cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
    )
    drawText(badge, topLeft = Offset(x + 5.dp.toPx(), y + 2.dp.toPx()))
}
