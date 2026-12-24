package com.vamshi.field.ui.report.components

import com.vamshi.field.ui.components.AsymmetryChip
import com.vamshi.field.ui.components.SideScoreTable
import com.vamshi.field.domain.model.standards.formatScore
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.vamshi.field.domain.model.reports.LeaderboardRow
import com.vamshi.field.ui.theme.ElectricBlue
import com.vamshi.field.ui.theme.performanceZoneColors

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AthleteLeaderRow(
    row: LeaderboardRow,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isDark = isSystemInDarkTheme()

    val rankBadgeBg = when (row.rank) {
        1 -> if (isDark) ElectricBlue.copy(alpha = 0.25f) else ElectricBlue.copy(alpha = 0.12f)
        2 -> if (isDark) MaterialTheme.colorScheme.surfaceVariant else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.8f)
        3 -> if (isDark) MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
        else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = if (isDark) 0.4f else 0.4f)
    }

    val rankBadgeFg = when (row.rank) {
        1 -> ElectricBlue
        2 -> MaterialTheme.colorScheme.onSurface
        3 -> MaterialTheme.colorScheme.onSurfaceVariant
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = if (isDark) MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f) else MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            width = 1.dp,
            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = if (isDark) 0.40f else 0.65f)
        ),
        shadowElevation = 0.dp,
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
    ) {
      Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Rank Squircle Badge (Clean Numeral, No Trophy)
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = rankBadgeBg,
                modifier = Modifier.size(38.dp)
            ) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "${row.rank}",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = rankBadgeFg
                    )
                }
            }

            // Athlete Info: name over score. The classification chip used to share the score
            // line and got whatever width was left, so "Needs Improvement" broke mid-word
            // over three lines on a phone. It now has its own line in the trailing column.
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = row.athleteName,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (row.flagged) {
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .background(MaterialTheme.colorScheme.error, CircleShape)
                        )
                    }
                }

                val sides = row.sides
                if (sides != null) {
                    // Bilateral: Score (the weaker side, which ranks) | Left | Right. No unit on
                    // each number: the test chip above the leaderboard already names it.
                    SideScoreTable(score = row.rawScore, sides = sides, inputParadigm = row.inputParadigm)
                } else {
                    val scoreText = if (row.rawScore != null) "${formatScore(row.rawScore, row.inputParadigm)} ${row.unit}" else "Absent"
                    Text(
                        text = scoreText,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            // Trailing Section: percentile (+ trend, when there is a previous result) over
            // the classification chip.
            Column(
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (row.percentile != null) {
                        PercentileChip(percentile = row.percentile)
                    }
                    row.deltaPercentile?.let { DeltaArrow(deltaPercentile = it) }
                }

                // A two-sided row needs this width for its Score | Left | Right table, so its
                // classification moves to the line below.
                if (row.sides == null) ClassificationTag(row, isDark)
            }
        }
        // Bilateral: classification and the left/right note on one line across the card's full
        // width, so "Left 72% weaker than right" stays on one line.
        row.sides?.let { sides ->
            // FlowRow: if the note doesn't fit beside the classification it takes its own line
            // whole, rather than breaking mid-sentence.
            FlowRow(
                modifier = Modifier.padding(top = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
                itemVerticalAlignment = Alignment.CenterVertically
            ) {
                ClassificationTag(row, isDark)
                sides.asymmetry?.let { AsymmetryChip(asymmetry = it, unit = row.unit) }
            }
        }
      }
    }
}

@Composable
private fun ClassificationTag(row: LeaderboardRow, isDark: Boolean) {
    val classificationText = row.classificationLabel?.takeIf { it.isNotBlank() }
        ?: zoneLabel(row.classification)
    if (classificationText.isBlank() || classificationText == "—") return
    val zone = performanceZoneColors(row.classification, isDark)
    Surface(shape = RoundedCornerShape(5.dp), color = zone.background) {
        Text(
            text = classificationText,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color = zone.text,
            maxLines = 1,
            softWrap = false,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.5.dp)
        )
    }
}
