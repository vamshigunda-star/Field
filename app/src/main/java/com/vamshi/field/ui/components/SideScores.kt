package com.vamshi.field.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.vamshi.field.domain.model.reports.Asymmetry
import com.vamshi.field.domain.model.reports.AsymmetryLevel
import com.vamshi.field.domain.model.reports.SideBreakdown
import com.vamshi.field.domain.model.reports.describe
import com.vamshi.field.domain.model.standards.InputParadigm
import com.vamshi.field.domain.model.standards.formatScore
import com.vamshi.field.domain.model.testing.BodySide
import com.vamshi.field.domain.model.testing.TestResult
import com.vamshi.field.ui.theme.performanceZoneColors

/**
 * Left/right choice for recording a bilateral test. Right is listed first: it is the
 * conventional start side, and the app suggests alternating from there.
 *
 * [progress] optionally labels each side ("2/3") so the coach can see which side still has
 * trials to run.
 */
@Composable
fun SidePicker(
    selected: BodySide,
    onSelect: (BodySide) -> Unit,
    modifier: Modifier = Modifier,
    progress: Map<BodySide, String> = emptyMap(),
    compact: Boolean = false
) {
    Row(modifier = modifier, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(BodySide.RIGHT, BodySide.LEFT).forEach { side ->
            val suffix = progress[side]?.let { " · $it" }.orEmpty()
            AppFilterChip(
                label = side.label + suffix,
                isSelected = side == selected,
                onClick = { onSelect(side) },
                modifier = Modifier.weight(1f),
                compact = compact
            )
        }
    }
}

/**
 * "L 35 s · R 12 s" — each side coloured by its own percentile, through the shared zone mapping.
 * Shows a dash for a side not recorded yet.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SideScoresLine(
    sides: SideBreakdown,
    unit: String,
    inputParadigm: InputParadigm,
    modifier: Modifier = Modifier
) {
    // FlowRow, not Row: in a narrow leaderboard row "R 14.81 seconds" otherwise wrapped one
    // letter per line. Each side stays on one line and the right side drops below if needed.
    FlowRow(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        SideScore(BodySide.LEFT, sides.left, unit, inputParadigm)
        SideScore(BodySide.RIGHT, sides.right, unit, inputParadigm)
    }
}

@Composable
private fun SideScore(side: BodySide, result: TestResult?, unit: String, inputParadigm: InputParadigm) {
    val text = result?.let { "${formatScore(it.rawScore, inputParadigm)} $unit" } ?: "—"
    val color = if (result?.percentile != null) performanceZoneColors(result.percentile).text
                else MaterialTheme.colorScheme.onSurfaceVariant
    Text(
        text = "${side.shortLabel} $text",
        style = MaterialTheme.typography.labelMedium,
        fontWeight = FontWeight.SemiBold,
        color = color,
        maxLines = 1,
        softWrap = false,
        modifier = Modifier.semantics { contentDescription = "${side.label}: $text" }
    )
}

/**
 * A compact three-column table for a bilateral result: the score used (the weaker side) and each
 * side's best, with the unit said once instead of after every number.
 *
 * ```
 * Score   Left   Right
 * 4.20    4.20   14.81
 * ```
 *
 * [unit] goes into the "Score" label; pass null where the screen already names the unit (the
 * session report's test chip reads "Stork Stand Test (seconds)"). Columns have a minimum width so
 * the numbers line up from one card to the next.
 */
@Composable
fun SideScoreTable(
    score: Double?,
    sides: SideBreakdown,
    inputParadigm: InputParadigm,
    modifier: Modifier = Modifier,
    unit: String? = null
) {
    val scoreLabel = unit?.takeIf { it.isNotBlank() }?.let { "Score ($it)" } ?: "Score"
    Row(modifier = modifier, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        TableCell(
            label = scoreLabel,
            value = score?.let { formatScore(it, inputParadigm) } ?: "—",
            color = MaterialTheme.colorScheme.onSurface,
            bold = true
        )
        listOf(BodySide.LEFT to sides.left, BodySide.RIGHT to sides.right).forEach { (side, result) ->
            TableCell(
                label = side.label,
                value = result?.let { formatScore(it.rawScore, inputParadigm) } ?: "—",
                color = if (result?.percentile != null) performanceZoneColors(result.percentile).text
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                bold = false
            )
        }
    }
}

@Composable
private fun TableCell(label: String, value: String, color: androidx.compose.ui.graphics.Color, bold: Boolean) {
    Column(
        modifier = Modifier
            .widthIn(min = 44.dp)
            .semantics(mergeDescendants = true) { contentDescription = "$label $value" }
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            softWrap = false
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = if (bold) FontWeight.Bold else FontWeight.SemiBold,
            color = color,
            maxLines = 1,
            softWrap = false
        )
    }
}

/**
 * The left/right difference. Deliberately not a performance-zone colour: a gap between legs is a
 * screening note, and green/yellow/red would read as a percentile. Outlined, with the error tone
 * only on the border once the gap reaches the flag threshold.
 */
@Composable
fun AsymmetryChip(asymmetry: Asymmetry, unit: String, modifier: Modifier = Modifier) {
    val border = when (asymmetry.level) {
        AsymmetryLevel.FLAG -> MaterialTheme.colorScheme.error
        AsymmetryLevel.WATCH -> MaterialTheme.colorScheme.tertiary
        else -> MaterialTheme.colorScheme.outline
    }
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, border)
    ) {
        Text(
            text = asymmetry.describe(unit),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
        )
    }
}
