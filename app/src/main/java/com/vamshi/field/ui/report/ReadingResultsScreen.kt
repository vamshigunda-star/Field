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

            item(key = "looking_at") {
                SectionCard(title = "What am I looking at?") {
                    BodyText(
                        "When you record a score, Field doesn't just save the number. It also " +
                            "tells you how good that score is for an athlete of that age and sex."
                    )
                }
            }

            item(key = "why_not_number") {
                SectionCard(title = "Why not just look at the number?") {
                    BodyText(
                        "The same number means different things for different people. Thirty " +
                            "sit-ups is a great score for a 10-year-old and an ordinary one for " +
                            "a 17-year-old. A 12-second sprint is good for one age group and slow " +
                            "for another."
                    )
                    BodyText(
                        "So a score on its own can't tell you whether an athlete is doing well."
                    )
                }
            }

            item(key = "what_is_norm") {
                SectionCard(title = "What is a norm?") {
                    BodyText(
                        "Researchers have tested large numbers of people and written down what " +
                            "typical scores look like at each age, separately for males and " +
                            "females. These published results are called norms."
                    )
                    BodyText(
                        "Field compares your athlete's score with the norms for their age and sex."
                    )
                }
            }

            item(key = "norm_sources") {
                SectionCard(title = "Where do Field's norms come from?") {
                    BodyText(
                        "Field's norms come from several published sources, not from one single " +
                            "study. Many of these sources split results into five or six " +
                            "categories for each age and sex, such as Superior, Above Average, " +
                            "Average, Below Average and Poor."
                    )
                    BodyText(
                        "That level of detail is useful for research. On the field it's harder " +
                            "to act on: when you plan a session, you don't need to know whether a " +
                            "score is Average or Above Average. You need to know who is doing " +
                            "well, who is fine and who needs help."
                    )
                    BodyText(
                        "So Field merges those categories into three simple groups. Each " +
                            "source's categories are mapped onto these three, so every test in " +
                            "the app is judged the same way, whichever study it came from."
                    )
                }
            }

            item(key = "colours") {
                SectionCard(title = "What do the colours mean?") {
                    ZoneExplainRow(
                        Classification.SUPERIOR,
                        "Better than most people their age. Most of the study group scored lower.",
                    )
                    ZoneExplainRow(
                        Classification.HEALTHY,
                        "In the normal, healthy range for their age.",
                    )
                    ZoneExplainRow(
                        Classification.NEEDS_IMPROVEMENT,
                        "Below what is expected for their age. This area needs attention.",
                    )
                    ZoneExplainRow(
                        Classification.NO_DATA,
                        "There is no published standard for this test at this age, so Field " +
                            "can't judge it. It doesn't mean the score is bad.",
                        label = "No norm",
                    )
                }
            }

            item(key = "percentile") {
                val example = PerformanceThresholds.ENCODE_HEALTHY
                SectionCard(title = "What is the percentile number?") {
                    BodyText(
                        "A percentile tells you how many people out of 100 the athlete did " +
                            "better than. \"${ordinal(example)} percentile\" roughly means they " +
                            "did better than $example out of 100 people of their age in the study."
                    )
                    BodyText(
                        "It is not a mark out of 100. A $example doesn't mean the athlete " +
                            "got $example%."
                    )
                    BodyText(
                        "Because Field uses three groups, this number mostly tells you which " +
                            "colour group the athlete is in:"
                    )
                    ZoneRow(Classification.SUPERIOR, "About ${PerformanceThresholds.ENCODE_SUPERIOR}")
                    ZoneRow(Classification.HEALTHY, "About ${PerformanceThresholds.ENCODE_HEALTHY}")
                    ZoneRow(
                        Classification.NEEDS_IMPROVEMENT,
                        "About ${PerformanceThresholds.ENCODE_NEEDS_IMPROVEMENT}",
                    )
                    BodyText(
                        "So read the colour first. Don't worry about small differences in the " +
                            "number."
                    )
                }
            }

            item(key = "how_to_use") {
                SectionCard(title = "How should I use this?") {
                    BulletText(
                        "Use the colours to spot which athletes, and which fitness areas, need " +
                            "more work."
                    )
                    BulletText(
                        "Test again later in the year and see if athletes move from red to " +
                            "yellow, or yellow to green. That is progress."
                    )
                    BulletText(
                        "Norms are a guide, not a judgement. An athlete in red isn't failing. " +
                            "It shows where they are today, so you know where to help."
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
private fun BulletText(text: String) {
    Row(verticalAlignment = Alignment.Top) {
        Text(
            text = "•",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.width(16.dp),
        )
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** Zone chip with a full sentence under it: the sentence is too long to sit beside the chip. */
@Composable
private fun ZoneExplainRow(classification: Classification, body: String, label: String? = null) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        if (label != null) ZoneChip(classification, label = label) else ZoneChip(classification)
        BodyText(body)
    }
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
