package com.vamshi.field.ui.report

import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Height
import androidx.compose.material.icons.filled.Healing
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.vamshi.field.domain.model.reports.Classification
import com.vamshi.field.domain.model.reports.PerformanceThresholds
import com.vamshi.field.domain.model.reports.ordinal
import com.vamshi.field.ui.components.AppTopBar
import com.vamshi.field.ui.report.components.ZoneChip
import com.vamshi.field.ui.theme.FieldTheme

/**
 * "Reading the results": why the performance zones are a guide for the coach, not a verdict.
 * Opened from the card under the Reports tabs. Static text, so no ViewModel.
 *
 * Field's position is that norms support a coach's judgement and never replace it. Keep that
 * tone here: no "risk", "diagnosis" or prescriptive wording.
 */
@Composable
fun ReadingResultsScreen(onNavigateBack: () -> Unit) {
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            AppTopBar(
                title = "Reading the results",
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
            )
        },
    ) { paddingValues ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            item(key = "intro") {
                Text(
                    text = "Field compares each result with published norms for people of the " +
                        "same age and sex. That shows where someone stands, but it is only one " +
                        "part of the picture.",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.readableWidth(),
                )
            }

            item(key = "zones") {
                SectionCard(title = "What the zones show") {
                    ZoneRow(
                        Classification.SUPERIOR,
                        "${ordinal(PerformanceThresholds.SUPERIOR_MIN)} percentile and above",
                    )
                    ZoneRow(
                        Classification.HEALTHY,
                        "${ordinal(PerformanceThresholds.HEALTHY_MIN)} to " +
                            "${ordinal(PerformanceThresholds.SUPERIOR_MIN - 1)} percentile",
                    )
                    ZoneRow(
                        Classification.NEEDS_IMPROVEMENT,
                        "Below the ${ordinal(PerformanceThresholds.HEALTHY_MIN)} percentile",
                    )
                    ZoneRow(Classification.NO_DATA, "No norm for this test at this age", label = "No norm")
                    Spacer(Modifier.height(4.dp))
                    BodyText(
                        "A percentile is where a result sits compared with the people in the " +
                            "published study. It is not a mark out of 100."
                    )
                }
            }

            item(key = "guide") {
                SectionCard(title = "A guide, not a prescription") {
                    BodyText(
                        "Norms describe groups of people. They don't know the athlete in front " +
                            "of you. A red result is not a diagnosis or a verdict, and a green " +
                            "result doesn't mean there is nothing left to work on."
                    )
                }
            }

            item(key = "cant_see") {
                SectionCard(title = "What norms can't see") {
                    ContextRow(
                        Icons.Filled.Height,
                        "Growth and maturity",
                        "Two athletes of the same age can be years apart in development.",
                    )
                    ContextRow(
                        Icons.Filled.Healing,
                        "Health and recovery",
                        "Recent injury, illness or tiredness changes how someone performs.",
                    )
                    ContextRow(
                        Icons.Filled.Bolt,
                        "Training background",
                        "Experience with the sport, the movement and the test itself.",
                    )
                    ContextRow(
                        Icons.Filled.WbSunny,
                        "Test-day conditions",
                        "Surface, weather, time of day, motivation and how the test was run.",
                    )
                }
            }

            item(key = "judgement") {
                SectionCard(title = "Trust your judgement") {
                    BodyText(
                        "You know your athletes and their circumstances better than any table. " +
                            "Use the zones to spot patterns, follow change over time and start " +
                            "conversations, then decide for yourself what a result means and " +
                            "what to do next."
                    )
                    BodyText(
                        "An athlete's progress against their own earlier results often tells " +
                            "you more than a comparison with a norm."
                    )
                }
            }
        }
    }
}

private fun Modifier.readableWidth(): Modifier = this
    .widthIn(max = 640.dp)
    .fillMaxWidth()

@Composable
private fun SectionCard(title: String, content: @Composable () -> Unit) {
    Card(
        modifier = Modifier.readableWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.semantics { heading() },
            )
            content()
        }
    }
}

@Composable
private fun BodyText(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
private fun ZoneRow(classification: Classification, range: String, label: String? = null) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(modifier = Modifier.width(140.dp)) {
            if (label != null) ZoneChip(classification, label = label) else ZoneChip(classification)
        }
        Text(
            text = range,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}

@Composable
private fun ContextRow(icon: ImageVector, title: String, body: String) {
    Row(verticalAlignment = Alignment.Top) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .background(MaterialTheme.colorScheme.primaryContainer, RoundedCornerShape(10.dp)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.size(20.dp),
            )
        }
        Spacer(Modifier.width(12.dp))
        Column {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = body,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun ReadingResultsScreenPreview() {
    FieldTheme { ReadingResultsScreen(onNavigateBack = {}) }
}
