package com.vamshi.field.ui.leaderboard

import com.vamshi.field.ui.theme.primaryText
import com.vamshi.field.ui.components.FieldOutlinedButton
import com.vamshi.field.ui.components.AsymmetryChip
import com.vamshi.field.ui.components.SideScoreTable
import com.vamshi.field.domain.model.standards.formatScore
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.TrendingDown
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.vamshi.field.domain.usecase.testing.LeaderboardEntry
import com.vamshi.field.ui.components.AppTopBar
import com.vamshi.field.ui.theme.ElectricBlue
import androidx.compose.foundation.isSystemInDarkTheme
import com.vamshi.field.ui.theme.PerformanceGreenText
import com.vamshi.field.ui.theme.PerformanceGreenTextDark
import com.vamshi.field.ui.theme.PerformanceRedText
import com.vamshi.field.ui.theme.PerformanceRedTextDark
import com.vamshi.field.ui.theme.performanceZoneColors
import com.vamshi.field.ui.components.FieldLoadingState

@Composable
fun LeaderboardScreen(
    onNavigateBack: () -> Unit,
    viewModel: LeaderboardViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsState()

    LeaderboardContent(
        uiState = uiState,
        onAction = { action ->
            when (action) {
                is LeaderboardAction.OnNavigateBack -> onNavigateBack()
                else -> viewModel.onAction(action)
            }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LeaderboardContent(
    uiState: LeaderboardUiState,
    onAction: (LeaderboardAction) -> Unit
) {
    val scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior()

    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            AppTopBar(
                title = if (uiState.mode == "event") "Event Leaderboard" else "All-Time Leaderboard",
                scrollBehavior = scrollBehavior,
                navigationIcon = {
                    IconButton(onClick = { onAction(LeaderboardAction.OnNavigateBack) }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        }
    ) { padding ->
        when {
            uiState.isLoading -> FieldLoadingState("Loading...")
            uiState.errorMessage != null && uiState.tests.isEmpty() -> ErrorState(
                message = uiState.errorMessage,
                onDismiss = { onAction(LeaderboardAction.OnDismissError) }
            )
            uiState.tests.isEmpty() -> {
                Box(
                    modifier = Modifier.fillMaxSize().padding(padding),
                    contentAlignment = Alignment.Center
                ) {
                    Text("No tests available")
                }
            }
            else -> {
                LeaderboardBody(uiState = uiState, onAction = onAction, padding = padding)
            }
        }
    }
}

@Composable
private fun ErrorState(
    message: String,
    onDismiss: () -> Unit
) {
    Box(
        modifier = Modifier.fillMaxSize().padding(32.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(
                Icons.Default.ErrorOutline,
                contentDescription = null,
                modifier = Modifier.size(56.dp),
                tint = MaterialTheme.colorScheme.error
            )
            Text(
                message,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.error,
                textAlign = TextAlign.Center
            )
            FieldOutlinedButton(onClick = onDismiss) {
                Text("Dismiss")
            }
        }
    }
}

@Composable
private fun LeaderboardBody(
    uiState: LeaderboardUiState,
    onAction: (LeaderboardAction) -> Unit,
    padding: PaddingValues
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(padding)
    ) {
        // Test selection tabs
        ScrollableTabRow(
            selectedTabIndex = uiState.tests.indexOfFirst { it.id == uiState.selectedTestId }.coerceAtLeast(0),
            // The selected tab's label takes this colour; `primary` is unreadable on the dark bar.
            contentColor = MaterialTheme.colorScheme.primaryText
        ) {
            uiState.tests.forEach { test ->
                Tab(
                    selected = test.id == uiState.selectedTestId,
                    onClick = { onAction(LeaderboardAction.OnSelectTest(test.id)) },
                    text = { Text(test.name, maxLines = 1) }
                )
            }
        }

        // Leaderboard entries
        val leaderboard = uiState.leaderboard
        if (leaderboard == null) {
            FieldLoadingState("Loading...")
        } else if (leaderboard.entries.isEmpty()) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                Text("No results for this test")
            }
        } else {
            LazyColumn(
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(leaderboard.entries, key = { it.individualId }) { entry ->
                    LeaderboardEntryRow(entry = entry)
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LeaderboardEntryRow(entry: LeaderboardEntry) {
    val isDark = isSystemInDarkTheme()

    val rankBadgeBg = when (entry.rank) {
        1 -> if (isDark) ElectricBlue.copy(alpha = 0.25f) else ElectricBlue.copy(alpha = 0.12f)
        2 -> if (isDark) MaterialTheme.colorScheme.surfaceVariant else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.8f)
        3 -> if (isDark) MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
        else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = if (isDark) 0.4f else 0.4f)
    }

    val rankBadgeFg = when (entry.rank) {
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
        modifier = Modifier.fillMaxWidth()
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
                        text = "${entry.rank}",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = rankBadgeFg
                    )
                }
            }

            // Athlete Info (Bold Name + Subtitle)
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Text(
                    text = entry.athleteName,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                val sides = entry.sides
                if (sides != null) {
                    // Bilateral: Score (the weaker side, which ranks) | Left | Right, unit once.
                    SideScoreTable(score = entry.rawScore, sides = sides, inputParadigm = entry.inputParadigm, unit = entry.unit)
                } else Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    val scoreStr = formatScore(entry.rawScore, entry.inputParadigm)
                    Text(
                        text = "$scoreStr ${entry.unit}",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    if (!entry.classification.isNullOrBlank()) {
                        Text(
                            text = "•",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.outlineVariant
                        )
                        ClassificationTag(entry.classification, entry.percentile)
                    }
                }
            }

            // Trend Arrow
            entry.isImproved?.let { improved ->
                val improveColor = if (isDark) PerformanceGreenTextDark else PerformanceGreenText
                val declineColor = if (isDark) PerformanceRedTextDark else PerformanceRedText
                Icon(
                    imageVector = if (improved) Icons.AutoMirrored.Filled.TrendingUp else Icons.AutoMirrored.Filled.TrendingDown,
                    contentDescription = if (improved) "Improved" else "Declined",
                    tint = if (improved) improveColor else declineColor,
                    modifier = Modifier.size(18.dp)
                )
            }

            // Percentile Pill
            entry.percentile?.let { p ->
                val zone = performanceZoneColors(p)
                val (bgColor, textColor) = zone.background to zone.text
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = bgColor
                ) {
                    Text(
                        text = "$p%",
                        style = MaterialTheme.typography.labelSmall,
                        color = textColor,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }
        }
        // Bilateral: the classification and the left/right note share one line under the table,
        // across the card's full width.
        entry.sides?.let { sides ->
            // FlowRow: if the note doesn't fit beside the classification it takes its own line
            // whole, rather than breaking mid-sentence.
            FlowRow(
                modifier = Modifier.padding(top = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
                itemVerticalAlignment = Alignment.CenterVertically
            ) {
                if (!entry.classification.isNullOrBlank()) ClassificationTag(entry.classification, entry.percentile)
                sides.asymmetry?.let { AsymmetryChip(asymmetry = it, unit = entry.unit) }
            }
        }
      }
    }
}

/** Zone-coloured like every other classification surface; it was a flat blue, so "Needs
 *  Improvement" never read as red here. */
@Composable
private fun ClassificationTag(classification: String, percentile: Int?) {
    val zone = performanceZoneColors(percentile)
    Surface(shape = RoundedCornerShape(5.dp), color = zone.background) {
        Text(
            text = classification,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color = zone.text,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.5.dp)
        )
    }
}
