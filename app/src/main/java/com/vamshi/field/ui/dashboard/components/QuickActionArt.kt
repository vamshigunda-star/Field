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
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** The four Home quick actions, each with its own glyph. */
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

/** A four-point sparkle, filled. */
private fun DrawScope.sparkle(c: Offset, r: Float, color: Color) {
    drawPath(sparklePath(c, r), color)
}

private fun sparklePath(c: Offset, r: Float) = Path().apply {
    moveTo(c.x, c.y - r)
    quadraticTo(c.x, c.y, c.x + r, c.y)
    quadraticTo(c.x, c.y, c.x, c.y + r)
    quadraticTo(c.x, c.y, c.x - r, c.y)
    quadraticTo(c.x, c.y, c.x, c.y - r)
    close()
}
