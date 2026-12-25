package com.vamshi.field.ui.dashboard.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.FormatListBulleted
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.automirrored.outlined.Assignment
import androidx.compose.material.icons.filled.Checklist
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Recommend
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.vamshi.field.ui.theme.readableAccentText
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** The four Home quick actions, each with its own glyph and corner line art. */
enum class QuickAction { ROSTER, TESTS_LIBRARY, RECOMMENDATIONS, HISTORY }

/**
 * The glyph in a quick action's tinted circle: a main icon with a small badge that says what
 * the action holds (a roster with its checklist, a test sheet with its stopwatch, a
 * recommendation that's trending up, history as a log). The badge sits on a disc of the circle's
 * own colour, so it reads as cut out of the main icon rather than pasted over it.
 */
@Composable
fun QuickActionGlyph(action: QuickAction, tint: Color, circle: Color, size: Dp = 30.dp) {
    Box(Modifier.size(size)) {
        when (action) {
            QuickAction.ROSTER -> {
                Icon(Icons.Default.Groups, null, tint = tint, modifier = Modifier.matchParentSize())
                Badge(size, Alignment.BottomEnd, x = 0.18f, y = 0.16f) {
                    Box(
                        Modifier
                            .matchParentSize()
                            .background(tint, RoundedCornerShape(size * 0.1f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Default.Checklist, null, tint = circle, modifier = Modifier.size(size * 0.36f))
                    }
                }
            }
            QuickAction.TESTS_LIBRARY -> {
                Icon(Icons.AutoMirrored.Outlined.Assignment, null, tint = tint, modifier = Modifier.matchParentSize())
                Badge(size, Alignment.BottomEnd, x = 0.2f, y = 0.18f, disc = circle) {
                    Icon(Icons.Default.Timer, null, tint = tint, modifier = Modifier.matchParentSize())
                }
            }
            QuickAction.RECOMMENDATIONS -> {
                Icon(Icons.Default.Recommend, null, tint = tint, modifier = Modifier.matchParentSize())
                Badge(size, Alignment.TopEnd, x = 0.24f, y = -0.2f, disc = circle) {
                    Icon(Icons.AutoMirrored.Filled.TrendingUp, null, tint = tint, modifier = Modifier.matchParentSize())
                }
                Canvas(
                    Modifier
                        .align(Alignment.TopStart)
                        .offset(x = -size * 0.16f, y = -size * 0.1f)
                        .size(size * 0.3f)
                ) { sparkle(center, this.size.minDimension / 2f, tint) }
            }
            QuickAction.HISTORY -> {
                Icon(Icons.Default.History, null, tint = tint, modifier = Modifier.matchParentSize())
                Badge(size, Alignment.BottomEnd, x = 0.2f, y = 0.16f, disc = circle) {
                    Icon(Icons.AutoMirrored.Filled.FormatListBulleted, null, tint = tint, modifier = Modifier.matchParentSize())
                }
            }
        }
    }
}

/** A badge [fraction] of the glyph's size, nudged past its corner by x/y glyph-widths. */
@Composable
private fun BoxScope.Badge(
    glyph: Dp,
    alignment: Alignment,
    x: Float,
    y: Float,
    disc: Color? = null,
    fraction: Float = 0.52f,
    content: @Composable BoxScope.() -> Unit
) {
    val modifier = Modifier
        .align(alignment)
        .offset(x = glyph * x, y = glyph * y)
        .size(glyph * fraction)
    Box(
        if (disc != null) modifier.background(disc, CircleShape) else modifier,
        contentAlignment = Alignment.Center
    ) {
        Box(Modifier.size(glyph * fraction * if (disc != null) 0.82f else 1f), content = content)
    }
}

/**
 * A small line drawing for a quick action card's corner, kept inside its 64-unit grid:
 * a squad on its track lanes, a sprinter over a measuring tape, a rising trend hitting a target,
 * a clock over a session timeline. Drawn on a 64-unit grid in the card's own accent.
 */
@Composable
fun QuickActionCornerArt(action: QuickAction, accent: Color, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    val dark = scheme.surface.luminance() < 0.5f
    // Lifted in dark mode like text is, or the blue disappears into the card.
    val line = scheme.readableAccentText(accent).copy(alpha = if (dark) 0.55f else 0.50f)
    Canvas(modifier) {
        val u = size.minDimension / 64f
        val stroke = Stroke(width = 1.3.dp.toPx(), cap = StrokeCap.Round)
        fun p(x: Float, y: Float) = Offset(x * u, y * u)
        fun seg(x1: Float, y1: Float, x2: Float, y2: Float) =
            drawLine(line, p(x1, y1), p(x2, y2), stroke.width, StrokeCap.Round)

        when (action) {
            QuickAction.ROSTER -> {
                // Track lanes sweeping up from the bottom-left.
                for (r in listOf(18f, 26f, 34f)) {
                    drawArc(line, 180f, 90f, false, p(62f - r, 64f - r), Size(2 * r * u, 2 * r * u), style = stroke)
                }
                // Three athletes behind them: head and shoulders.
                for ((cx, cy) in listOf(24f to 13f, 37f to 9f, 50f to 13f)) {
                    drawCircle(line, 4.2f * u, p(cx, cy), style = stroke)
                    drawArc(line, 180f, 180f, false, p(cx - 7f, cy + 5.5f), Size(14f * u, 12f * u), style = stroke)
                }
                // A checklist beside the lanes.
                for (row in 0..2) {
                    val y = 40f + row * 8f
                    seg(42f, y, 44f, y + 2f); seg(44f, y + 2f, 47.5f, y - 2f)
                    seg(51f, y, 61f, y)
                }
            }
            QuickAction.TESTS_LIBRARY -> {
                // A sprinter mid-stride.
                drawCircle(line, 4.5f * u, p(46f, 9f), style = stroke)
                seg(43f, 15f, 36f, 31f)                                 // torso
                seg(41f, 19f, 48f, 24f); seg(48f, 24f, 55f, 20f)       // front arm
                seg(41f, 19f, 33f, 21f); seg(33f, 21f, 29f, 16f)       // back arm
                seg(36f, 31f, 45f, 39f); seg(45f, 39f, 43f, 50f)       // front leg
                seg(36f, 31f, 29f, 41f); seg(29f, 41f, 18f, 42f)       // back leg
                // Speed lines.
                seg(6f, 22f, 20f, 22f); seg(2f, 28f, 16f, 28f); seg(8f, 34f, 22f, 34f)
                // Measuring tape along the ground.
                seg(6f, 58f, 64f, 58f)
                for (k in 0..11) {
                    val x = 8f + k * 5f
                    seg(x, 58f, x, if (k % 2 == 0) 53f else 55.5f)
                }
            }
            QuickAction.RECOMMENDATIONS -> {
                // Bars and a trend line rising to the top right.
                seg(8f, 60f, 8f, 52f); seg(16f, 60f, 16f, 48f); seg(24f, 60f, 24f, 50f)
                val trend = Path().apply {
                    moveTo(4f * u, 50f * u); lineTo(16f * u, 40f * u); lineTo(26f * u, 44f * u); lineTo(48f * u, 18f * u)
                }
                drawPath(trend, line, style = stroke)
                seg(48f, 18f, 40f, 19f); seg(48f, 18f, 47f, 26f)
                // A target with a dart in it.
                for (r in listOf(11f, 6.5f, 2.2f)) drawCircle(line, r * u, p(48f, 50f), style = stroke)
                seg(48f, 50f, 60f, 40f); seg(60f, 40f, 63f, 41f); seg(60f, 40f, 61f, 37f)
                // Sparkles.
                sparkleOutline(p(34f, 10f), 6f * u, line, stroke)
                sparkleOutline(p(22f, 22f), 3.5f * u, line, stroke)
            }
            QuickAction.HISTORY -> {
                // A clock with a rewind arrow.
                val c = p(34f, 22f)
                drawArc(line, -60f, 300f, false, Offset(c.x - 14f * u, c.y - 14f * u), Size(28f * u, 28f * u), style = stroke)
                val a = -60.0 * PI / 180
                val tip = Offset(c.x + (14f * u * cos(a)).toFloat(), c.y + (14f * u * sin(a)).toFloat())
                drawLine(line, tip, tip + Offset(-4.5f * u, -1f * u), stroke.width, StrokeCap.Round)
                drawLine(line, tip, tip + Offset(0.5f * u, -5f * u), stroke.width, StrokeCap.Round)
                seg(34f, 22f, 34f, 13f); seg(34f, 22f, 40f, 27f)
                // A session timeline with notes above and below it.
                seg(0f, 46f, 64f, 46f)
                for (x in listOf(12f, 32f, 52f)) drawCircle(line, 2.4f * u, p(x, 46f), style = stroke)
                for ((x, y) in listOf(6f to 51f, 46f to 51f, 46f to 30f)) {
                    drawRoundRect(line, p(x, y), Size(12f * u, 9f * u), CornerRadius(2f * u), style = stroke)
                    seg(x + 3f, y + 3.5f, x + 9f, y + 3.5f); seg(x + 3f, y + 6f, x + 7f, y + 6f)
                }
            }
        }
    }
}

/** The two solo testing modes on Home, each with its own corner drawing. */
enum class TestModeArt { INDIVIDUAL, QUICK }

/**
 * The corner drawing for the Individual and Quick Test cards, on the same 64-unit grid, line
 * weight and colour rules as [QuickActionCornerArt]. Individual: one athlete measured against
 * a norm curve. Quick: a stopwatch at speed with a bolt, nothing to set up first.
 */
@Composable
fun TestModeCornerArt(mode: TestModeArt, accent: Color, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    val dark = scheme.surface.luminance() < 0.5f
    val line = scheme.readableAccentText(accent).copy(alpha = if (dark) 0.55f else 0.50f)
    Canvas(modifier) {
        val u = size.minDimension / 64f
        val stroke = Stroke(width = 1.3.dp.toPx(), cap = StrokeCap.Round)
        fun p(x: Float, y: Float) = Offset(x * u, y * u)
        fun seg(x1: Float, y1: Float, x2: Float, y2: Float) =
            drawLine(line, p(x1, y1), p(x2, y2), stroke.width, StrokeCap.Round)

        when (mode) {
            TestModeArt.INDIVIDUAL -> {
                // One athlete, top-left.
                drawCircle(line, 5.5f * u, p(16f, 11f), style = stroke)
                drawArc(line, 180f, 180f, false, p(6f, 19f), Size(20f * u, 16f * u), style = stroke)
                // A norm curve on a baseline, with their score marked on it.
                seg(4f, 60f, 62f, 60f)
                val curve = Path().apply {
                    moveTo(4f * u, 59f * u)
                    cubicTo(20f * u, 58f * u, 24f * u, 30f * u, 36f * u, 30f * u)
                    cubicTo(48f * u, 30f * u, 52f * u, 58f * u, 62f * u, 59f * u)
                }
                drawPath(curve, line, style = stroke)
                seg(46f, 60f, 46f, 26f)
                drawCircle(line, 2.6f * u, p(46f, 37.5f))
                // A small flag at the top of the marker: their percentile.
                val flag = Path().apply {
                    moveTo(46f * u, 26f * u); lineTo(56f * u, 29f * u); lineTo(46f * u, 32f * u); close()
                }
                drawPath(flag, line, style = stroke)
            }
            TestModeArt.QUICK -> {
                // Stopwatch: crown, button, face, ticks, hand.
                val c = p(38f, 36f)
                val r = 17f * u
                drawCircle(line, r, c, style = stroke)
                seg(38f, 19f, 38f, 15f); seg(33f, 13.5f, 43f, 13.5f)
                seg(50f, 22f, 53f, 19f)
                for (k in 0 until 4) {
                    val a = PI / 2 * k
                    drawLine(
                        line,
                        Offset(c.x + (r * 0.72f * sin(a)).toFloat(), c.y - (r * 0.72f * cos(a)).toFloat()),
                        Offset(c.x + (r * 0.88f * sin(a)).toFloat(), c.y - (r * 0.88f * cos(a)).toFloat()),
                        stroke.width, StrokeCap.Round
                    )
                }
                seg(38f, 36f, 45f, 28f)
                drawCircle(line, 1.8f * u, c)
                // Speed lines trailing it.
                seg(2f, 30f, 15f, 30f); seg(5f, 38f, 17f, 38f); seg(2f, 46f, 15f, 46f)
                // A bolt over its shoulder.
                val bolt = Path().apply {
                    moveTo(58f * u, 2f * u); lineTo(51f * u, 12f * u); lineTo(56f * u, 12f * u)
                    lineTo(52f * u, 21f * u); lineTo(61f * u, 9f * u); lineTo(56f * u, 9f * u); close()
                }
                drawPath(bolt, line, style = stroke)
            }
        }
    }
}

/** A four-point sparkle, filled. */
private fun DrawScope.sparkle(c: Offset, r: Float, color: Color) {
    drawPath(sparklePath(c, r), color)
}

private fun DrawScope.sparkleOutline(c: Offset, r: Float, color: Color, stroke: Stroke) {
    drawPath(sparklePath(c, r), color, style = stroke)
}

private fun sparklePath(c: Offset, r: Float) = Path().apply {
    moveTo(c.x, c.y - r)
    quadraticTo(c.x, c.y, c.x + r, c.y)
    quadraticTo(c.x, c.y, c.x, c.y + r)
    quadraticTo(c.x, c.y, c.x - r, c.y)
    quadraticTo(c.x, c.y, c.x, c.y - r)
    close()
}
