package com.vamshi.field.ui.athlete

import com.vamshi.field.ui.theme.primaryText
import com.vamshi.field.ui.components.FieldOutlinedButton
import com.vamshi.field.ui.components.FieldTextButton
import com.vamshi.field.domain.model.testing.BodySide
import com.vamshi.field.ui.components.SidePicker
import com.vamshi.field.domain.model.standards.formatScore
import com.vamshi.field.domain.model.standards.InputParadigm
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.vamshi.field.domain.model.reports.AttemptRow
import com.vamshi.field.domain.model.reports.Classification
import com.vamshi.field.domain.model.reports.LeaderboardRow
import com.vamshi.field.ui.components.AppTopBar
import com.vamshi.field.ui.components.AppTopBarSubtitleColor
import com.vamshi.field.ui.report.components.ChartPoint
import com.vamshi.field.ui.report.components.NormBandLineChart
import com.vamshi.field.ui.tour.TourTargetId
import com.vamshi.field.ui.tour.tourTarget
import com.vamshi.field.ui.report.components.PercentileChip
import com.vamshi.field.ui.report.components.ZoneChip
import com.vamshi.field.ui.report.components.zoneColors
import com.vamshi.field.ui.report.components.zoneLabel
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import com.vamshi.field.ui.theme.ElectricBlue
import java.text.SimpleDateFormat
import java.util.Date
import com.vamshi.field.ui.util.countOf
import java.util.Locale

@Composable
fun AthleteTestDetailScreen(
    athleteId: String,
    testId: String,
    contextSessionId: String? = null,
    onNavigateBack: () -> Unit,
    viewModel: AthleteTestDetailViewModel = hiltViewModel()
) {
    LaunchedEffect(athleteId, testId, contextSessionId) {
        if (athleteId.isNotBlank() && testId.isNotBlank()) {
            viewModel.loadDetail(athleteId, testId, contextSessionId)
        }
    }

    val uiState by viewModel.uiState.collectAsState()
    AthleteTestDetailContent(
        uiState = uiState,
        onAction = { action ->
            when (action) {
                AthleteTestDetailAction.OnNavigateBack -> onNavigateBack()
                else -> viewModel.onAction(action)
            }
        }
    )
    
    uiState.deleteCandidate?.let { attempt ->
        val df = remember { SimpleDateFormat("MMM d, yyyy", Locale.getDefault()) }
        AlertDialog(
            onDismissRequest = { viewModel.onAction(AthleteTestDetailAction.OnDismissDelete) },
            title = { Text("Delete Test Result?") },
            text = { 
                val scoreStr = formatScore(attempt.rawScore, uiState.data?.test?.inputParadigm)
                Text("This will permanently remove the score of $scoreStr recorded on ${df.format(Date(attempt.date))}. This action cannot be undone.")
            },
            confirmButton = {
                Button(
                    onClick = { viewModel.onAction(AthleteTestDetailAction.OnConfirmDelete) },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) {
                    Text("Delete")
                }
            },
            dismissButton = {
                FieldTextButton(onClick = { viewModel.onAction(AthleteTestDetailAction.OnDismissDelete) }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AthleteTestDetailContent(
    uiState: AthleteTestDetailUiState,
    onAction: (AthleteTestDetailAction) -> Unit
) {
    val data = uiState.data
    Scaffold(
        topBar = {
            AppTopBar(
                title = {
                    Column {
                        Text(data?.test?.name ?: "Test", style = MaterialTheme.typography.titleLarge)
                        data?.athlete?.fullName?.let {
                            Text(it, style = MaterialTheme.typography.labelSmall, color = AppTopBarSubtitleColor)
                        }
                    }
                },
                navigationIcon = {
                    IconButton(onClick = { onAction(AthleteTestDetailAction.OnNavigateBack) }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        }
    ) { padding ->
        when {
            uiState.isLoading -> Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
            data == null -> Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                Text("No data", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            else -> DetailBody(uiState = uiState, padding = padding, onAction = onAction)
        }

        if (uiState.showPeerSheet && data != null) {
            ModalBottomSheet(onDismissRequest = { onAction(AthleteTestDetailAction.OnDismissPeerSheet) }) {
                PeerSheet(
                    rows = data.peerLeaderboard.orEmpty(),
                    highlightId = data.athlete.id,
                    inputParadigm = data.test.inputParadigm,
                    title = "${data.test.name} · peers"
                )
            }
        }
    }
}

@Composable
private fun DetailBody(
    uiState: AthleteTestDetailUiState,
    padding: PaddingValues,
    onAction: (AthleteTestDetailAction) -> Unit
) {
    val data = uiState.data!!
    val latest = data.latestHeadline
    val df = remember { SimpleDateFormat("MMM d, yyyy", Locale.getDefault()) }
    val isDark = isSystemInDarkTheme()
    var attemptsExpanded by remember { mutableStateOf(true) }
    // Bilateral: chart one side at a time (both lines on one chart would cross and confuse).
    var chartSide by remember { mutableStateOf(BodySide.RIGHT) }
    val chartAttempts = if (data.test.isBilateral) data.attemptsBySide[chartSide].orEmpty() else data.attempts

    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(padding),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // 1. Top: History / Progression Chart Card (85% Chart / 15% Header)
        item {
            Card(
                modifier = Modifier.tourTarget(TourTargetId.TEST_DETAIL_TREND_CHART).fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                shape = RoundedCornerShape(20.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // Header: title + attempt count. The Last 10 / Last 25 / 1 Year range chips
                    // were removed: at realistic attempt counts they barely changed the chart, and
                    // "1 Year" wrapped one letter per line at larger font sizes.
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            "History",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )

                        if (data.attempts.isNotEmpty()) {
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = if (isDark) ElectricBlue.copy(alpha = 0.20f) else ElectricBlue.copy(alpha = 0.12f)
                            ) {
                                Text(
                                    text = countOf(data.attempts.size, "attempt"),
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primaryText,
                                    maxLines = 1,
                                    softWrap = false,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                        }
                    }

                    if (data.test.isBilateral) {
                        SidePicker(
                            selected = chartSide,
                            onSelect = { chartSide = it },
                            compact = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    // Chart Canvas Area (~85% space)
                    if (chartAttempts.size < 2) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(160.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                if (data.test.isBilateral) "Record 2 or more ${chartSide.label.lowercase()}-side attempts to chart progress over time."
                                else "Record 2 or more attempts to chart progress over time.",
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                style = MaterialTheme.typography.bodyMedium,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.padding(horizontal = 24.dp)
                            )
                        }
                    } else {
                        NormBandLineChart(
                            points = chartAttempts.map {
                                ChartPoint(
                                    date = it.date,
                                    rawScore = it.rawScore,
                                    percentile = it.percentile,
                                    classificationLabel = it.classificationLabel
                                )
                            },
                            bands = data.bandsByDate,
                            isHigherBetter = data.test.isHigherBetter,
                            unit = data.test.unit,
                            inputParadigm = data.test.inputParadigm,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(280.dp)
                        )
                    }

                    // Latest result: one quiet line, not a zone-tinted card. It is the newest
                    // session's headline (best trial; weaker side on a bilateral test), not the
                    // last trial typed in, so it matches the zone and rank shown everywhere else.
                    if (latest != null) {
                        LatestResultLine(
                            latest = latest,
                            dateText = df.format(Date(latest.date)),
                            unit = data.test.unit,
                            inputParadigm = data.test.inputParadigm
                        )
                    }
                }
            }
        }

        // 3. Bottom: Attempts Accordion with Dynamic Dot & Discrete Sub-Cards
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    // Accordion Header
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { attemptsExpanded = !attemptsExpanded }
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // Dynamic Indicator Dot
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(if (data.attempts.isNotEmpty()) ElectricBlue else MaterialTheme.colorScheme.outlineVariant)
                        )
                        Spacer(Modifier.width(10.dp))

                        Text(
                            text = "Attempts (${data.attempts.size})",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f)
                        )

                        if (data.peerLeaderboard != null) {
                            FieldOutlinedButton(
                                onClick = { onAction(AthleteTestDetailAction.OnOpenPeerSheet) },
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                modifier = Modifier.height(32.dp)
                            ) {
                                Icon(Icons.Default.Groups, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Peers", style = MaterialTheme.typography.labelSmall)
                            }
                            Spacer(Modifier.width(8.dp))
                        }

                        val chevronRotation by animateFloatAsState(
                            targetValue = if (attemptsExpanded) 180f else 0f,
                            animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                            label = "attemptsChevron"
                        )
                        Box(
                            modifier = Modifier
                                .size(30.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.ExpandMore,
                                contentDescription = if (attemptsExpanded) "Collapse" else "Expand",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier
                                    .size(18.dp)
                                    .rotate(chevronRotation)
                            )
                        }
                    }

                    if (attemptsExpanded) {
                        HorizontalDivider(
                            modifier = Modifier.fillMaxWidth(),
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)
                        )

                        if (data.attempts.isEmpty()) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(20.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text("No attempts yet.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        } else {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                data.attempts.reversed().forEach { row ->
                                    AttemptRowView(
                                        row = row,
                                        unit = data.test.unit,
                                        inputParadigm = data.test.inputParadigm,
                                        onDelete = { onAction(AthleteTestDetailAction.OnRequestDelete(row)) }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * "Latest" footer inside the History card, sized like a leaderboard row: date over score on the
 * left, percentile over a small zone tag on the right. It replaced a zone-tinted card with a
 * headline-sized score that out-shouted the chart above it.
 */
@Composable
private fun LatestResultLine(
    latest: AttemptRow,
    dateText: String,
    unit: String,
    inputParadigm: InputParadigm
) {
    val zone = zoneColors(latest.classification, isSystemInDarkTheme())
    val zoneText = latest.classificationLabel?.takeIf { it.isNotBlank() } ?: zoneLabel(latest.classification)

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = latest.side?.let { "Latest · ${it.label} · $dateText" } ?: "Latest · $dateText",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                )
                Text(
                    text = "${formatScore(latest.rawScore, inputParadigm)} $unit".trim(),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                )
            }
            Column(
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                PercentileChip(percentile = latest.percentile)
                if (latest.classification != Classification.NO_DATA) {
                    Surface(shape = RoundedCornerShape(5.dp), color = zone.bg) {
                        Text(
                            text = zoneText,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = zone.fg,
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.5.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AttemptRowView(row: AttemptRow, unit: String, inputParadigm: InputParadigm, onDelete: () -> Unit) {
    val df = remember { SimpleDateFormat("MMM d, yyyy", Locale.getDefault()) }
    val isDark = isSystemInDarkTheme()

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = if (isDark) MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f) else MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            width = 1.dp,
            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = if (isDark) 0.40f else 0.65f)
        ),
        shadowElevation = 0.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            // 1. Left: Date & Classification
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                // Line 1: when and which session. The date keeps its bold title style and is never
                // cut; the session name sits beside it, smaller and quieter, and is the part
                // that ellipsizes. Wrapping it made trials of one session different heights.
                Row {
                    Text(
                        text = df.format(Date(row.date)),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.alignByBaseline()
                    )
                    // Smaller than the date: the date is what a coach scans for.
                    Text(
                        text = " · ${row.sessionName}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false).alignByBaseline()
                    )
                }
                // Line 2: the zone, then which trial (and side) and whether it is the one the
                // session is scored by. Chip first so its colour lines up down the list; the
                // trial text gives way (ellipsizes) before the chip on a narrow screen.
                Row(verticalAlignment = Alignment.CenterVertically) {
                    // Short zone name ("Healthy", as on the breakdown cards), not the norm's full
                    // label ("Healthy Fitness Zone"), which left no room for "Best" beside it.
                    // The Latest line above keeps the full label.
                    ZoneChip(classification = row.classification, label = zoneLabel(row.classification))
                    attemptTrialLabel(row)?.let { trial ->
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = trial,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                    }
                }
            }

            Spacer(Modifier.width(10.dp))

            // 2. Right: Score + Unit & Delete Action
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    // Same size as the date: titleLarge out-shouted the rest of the card.
                    Text(
                        text = formatScore(row.rawScore, inputParadigm),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primaryText
                    )
                    Text(
                        text = unit,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(bottom = 2.dp)
                    )
                }

                IconButton(
                    onClick = onDelete,
                    modifier = Modifier.size(28.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Delete,
                        contentDescription = "Delete attempt",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.50f),
                        modifier = Modifier.size(17.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun PeerSheet(rows: List<LeaderboardRow>, highlightId: String, inputParadigm: InputParadigm, title: String) {
    Column(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
        Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(8.dp))
        if (rows.isEmpty()) {
            Text("No peer results for this session.", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
        }
        rows.forEach { r ->
            val highlight = r.individualId == highlightId
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(if (highlight) MaterialTheme.colorScheme.primaryContainer else Color.Transparent, RoundedCornerShape(6.dp))
                .padding(vertical = 8.dp, horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("${r.rank}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.width(28.dp))
                Text(r.athleteName, modifier = Modifier.weight(1f), fontWeight = if (highlight) FontWeight.Bold else FontWeight.Normal)
                Text(r.rawScore?.let { formatScore(it, inputParadigm) } ?: "—", style = MaterialTheme.typography.bodyMedium)
                Spacer(Modifier.width(8.dp))
                val peerLabel = r.classificationLabel?.takeIf { it.isNotBlank() }
                    ?: zoneLabel(r.classification)
                ZoneChip(classification = r.classification, label = peerLabel)
            }
        }
        Spacer(Modifier.height(8.dp))
    }
}

/**
 * Second line of an attempt card, beside the zone chip: "Right · Trial 2/3 · Best". Without it,
 * a session's trials were rows with the same date and often the same score, and read like one
 * result entered several times. Null for a single-trial, single-sided session: nothing to tell
 * apart.
 */
internal fun attemptTrialLabel(row: AttemptRow): String? = listOfNotNull(
    row.side?.label,
    "Trial ${row.trialNumber}/${row.trialCount}".takeIf { row.trialCount > 1 },
    "Best".takeIf { row.trialCount > 1 && row.isBestTrial },
).takeIf { it.isNotEmpty() }?.joinToString(" · ")
