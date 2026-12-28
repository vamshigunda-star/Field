package com.vamshi.field.ui.testing

import com.vamshi.field.ui.util.countOf

import com.vamshi.field.ui.theme.primaryText
import com.vamshi.field.ui.components.FieldTextButton
import com.vamshi.field.domain.model.testing.BodySide
import com.vamshi.field.ui.components.SidePicker
import com.vamshi.field.domain.model.standards.InputParadigm
import com.vamshi.field.domain.model.standards.scoreInputText
import com.vamshi.field.domain.model.standards.parseScore
import com.vamshi.field.domain.model.standards.formatScore
import com.vamshi.field.domain.model.standards.formatRangeBound
import com.vamshi.field.domain.model.standards.TimeEntry
import com.vamshi.field.domain.model.standards.TimeEntryMode
import com.vamshi.field.ui.components.testing.TimeEntryModeToggle
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.semantics
import com.vamshi.field.domain.model.reports.PerformanceThresholds
import com.vamshi.field.domain.model.reports.Classification
import androidx.compose.ui.semantics.contentDescription
import android.util.Log
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ScrollableTabRow
import com.vamshi.field.ui.tour.TourTargetId
import com.vamshi.field.ui.tour.tourTarget
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vamshi.field.domain.model.people.Individual
import com.vamshi.field.domain.model.standards.FitnessTest
import com.vamshi.field.domain.model.standards.TimingMode
import com.vamshi.field.domain.model.testing.TestResult
import com.vamshi.field.domain.usecase.testing.TestingGridData
import com.vamshi.field.ui.theme.*
import com.vamshi.field.ui.components.testing.TestInputSwitcher
import com.vamshi.field.ui.theme.performanceZoneColors
import com.vamshi.field.ui.components.FieldProgressBar

@Composable
fun TimingChoiceDialog(
    athleteName: String,
    testName: String,
    unit: String,
    suggestedMode: TimingMode? = null,
    onSelectIndividualStopwatch: () -> Unit,
    onSelectGroupStopwatch: () -> Unit,
    onEnterManually: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column {
                Text("Select Timing Mode", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(2.dp))
                Text(
                    "$athleteName • $testName ($unit)",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                TimingOptionCard(
                    title = CaptureMethodCopy.INDIVIDUAL.title,
                    description = CaptureMethodCopy.INDIVIDUAL.description,
                    icon = CaptureMethodCopy.INDIVIDUAL.icon,
                    isSuggested = suggestedMode != TimingMode.GROUP_START,
                    onClick = onSelectIndividualStopwatch
                )
                TimingOptionCard(
                    title = CaptureMethodCopy.GROUP.title,
                    description = CaptureMethodCopy.GROUP.description,
                    icon = CaptureMethodCopy.GROUP.icon,
                    isSuggested = suggestedMode == TimingMode.GROUP_START,
                    onClick = onSelectGroupStopwatch
                )
                TimingOptionCard(
                    title = CaptureMethodCopy.MANUAL.title,
                    description = CaptureMethodCopy.MANUAL.description,
                    icon = CaptureMethodCopy.MANUAL.icon,
                    isSuggested = false,
                    onClick = onEnterManually
                )
            }
        },
        confirmButton = {},
        dismissButton = {
            FieldTextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

@Composable
private fun TimingOptionCard(
    title: String,
    description: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    isSuggested: Boolean,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = if (isSuggested) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
        border = if (isSuggested) BorderStroke(1.dp, MaterialTheme.colorScheme.primary) else BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(if (isSuggested) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = if (isSuggested) Color.White else MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.size(20.dp)
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    if (isSuggested) {
                        Spacer(Modifier.width(6.dp))
                        Surface(
                            shape = RoundedCornerShape(4.dp),
                            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)
                        ) {
                            Text(
                                text = "Default",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primaryText,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                            )
                        }
                    }
                }
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    lineHeight = 14.sp
                )
            }
        }
    }
}

@Composable
fun DeleteResultDialog(
    athleteName: String,
    testName: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Delete result?") },
        text = {
            Text(
                "Permanently delete $athleteName's $testName result? " +
                    "This cannot be undone and will update reports immediately."
            )
        },
        confirmButton = {
            FieldTextButton(onClick = onConfirm) {
                Text("Delete", color = MaterialTheme.colorScheme.error)
            }
        },
        dismissButton = {
            FieldTextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
fun LiveEntryPhase(
    uiState: TestingGridUiState,
    eventId: String,
    groupId: String,
    onAction: (TestingGridAction) -> Unit,
    padding: PaddingValues,
    /** The app tour's highlighted (athleteId, testId) cell, or null outside the tour. */
    tourEntry: Pair<String, String>? = null,
    /** On the tour's "enter a score" step: the highlighted cell always opens the keypad. */
    interceptTourEntry: Boolean = false
) {
    val gridData = uiState.gridData ?: return
    if (gridData.tests.isEmpty()) return

    val selectedTest = gridData.tests.getOrNull(uiState.selectedTestIndex) ?: gridData.tests.first()

    Column(modifier = Modifier.fillMaxSize().padding(padding)) {
        // Progress Banner Header
        val testedAthletesForCurrentTest = remember(gridData.students, gridData.results, selectedTest.id) {
            gridData.students.count { athlete ->
                (athlete.id to selectedTest.id) in gridData.resultByAthleteAndTest
            }
        }
        
        Column(modifier = Modifier.tourTarget(TourTargetId.TESTING_GRID_TABS)) {
        TestingProgressBanner(
            totalAthletes = gridData.students.size,
            testedAthletes = testedAthletesForCurrentTest,
            totalTestsCompleted = gridData.recordedCellCount
        )

        // Test-Centric Tabs
        ScrollableTabRow(
            selectedTabIndex = uiState.selectedTestIndex,
            edgePadding = 16.dp,
            containerColor = MaterialTheme.colorScheme.surface,
            indicator = {},
            divider = {}
        ) {
            gridData.tests.forEachIndexed { index, test ->
                val isSelected = index == uiState.selectedTestIndex
                Tab(
                    selected = isSelected,
                    onClick = { onAction(TestingGridAction.OnSelectTestTab(index)) },
                    text = {
                        Surface(
                            shape = RoundedCornerShape(24.dp),
                            color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                            shadowElevation = if (isSelected) 4.dp else 0.dp,
                            modifier = Modifier.padding(vertical = 6.dp)
                        ) {
                            Text(
                                text = test.name,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                color = if (isSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp)
                            )
                        }
                    }
                )
            }
        }
        }

        // Athlete List for the Selected Test
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
            contentPadding = PaddingValues(top = 16.dp, bottom = 80.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            items(gridData.students, key = { it.id }) { athlete ->
                val savedResult = gridData.resultByAthleteAndTest[athlete.id to selectedTest.id]
                val isFailed = (uiState.failedAction as? FailedGridAction.Save)?.let {
                    it.athlete.id == athlete.id && it.test.id == selectedTest.id
                } == true
                val isTourEntry = tourEntry == (athlete.id to selectedTest.id)

                AthleteRow(
                    athlete = athlete,
                    test = selectedTest,
                    savedResult = savedResult,
                    modifier = if (isTourEntry) Modifier.tourTarget(TourTargetId.TESTING_GRID_ENTRY_ROW) else Modifier,
                    cellModifier = if (isTourEntry) Modifier.tourTarget(TourTargetId.TESTING_GRID_ENTRY_CELL) else Modifier,
                    isFailed = isFailed,
                    sideResults = if (selectedTest.isBilateral) {
                        gridData.resultBySide[Triple(athlete.id, selectedTest.id, BodySide.LEFT)] to
                            gridData.resultBySide[Triple(athlete.id, selectedTest.id, BodySide.RIGHT)]
                    } else null,
                    onSideClick = { testToLog, side ->
                        // A timed test with trials left on that side goes to the stopwatch, which
                        // picks the side with fewer trials and lets the coach switch.
                        val sideTrials = gridData.trialCountBySide[Triple(athlete.id, testToLog.id, side)] ?: 0
                        val manual = uiState.testCapturePreferences[testToLog.id] == CaptureMethodPreference.MANUAL
                        if (testToLog.canUseStopwatch && !manual && sideTrials < testToLog.trialsPerAthlete) {
                            handleCellAction(testToLog, athlete, eventId, groupId, uiState, onAction)
                        } else {
                            onAction(TestingGridAction.OnStartEditing(athlete, testToLog, side))
                        }
                    },
                    onCellClick = { testToLog ->
                        Log.d("TestingGridComponents", "Cell clicked for athlete ${athlete.id}, test ${testToLog.id}")
                        if (isTourEntry && interceptTourEntry) {
                            // The tour never opens the stopwatch: its heats outlive the practice event.
                            onAction(TestingGridAction.OnStartEditing(athlete, testToLog))
                            return@AthleteRow
                        }
                        val trialsLeft = testToLog.canUseStopwatch &&
                            (gridData.trialCount[athlete.id to testToLog.id] ?: 0) < testToLog.trialsPerAthlete
                        if (savedResult != null && !trialsLeft) {
                            // Tapping a saved result directly opens the score editor
                            onAction(TestingGridAction.OnStartEditing(athlete, testToLog))
                        } else {
                            // A timed test with trials still to run goes back to the stopwatch; after
                            // trial 1 it used to open the keypad, so trials 2 and 3 couldn't be timed
                            // from this row. Long-press still edits the saved score.
                            handleCellAction(testToLog, athlete, eventId, groupId, uiState, onAction)
                        }
                    },
                    onCellLongPress = { testToLog ->
                        if (isTourEntry && interceptTourEntry) {
                            onAction(TestingGridAction.OnStartEditing(athlete, testToLog))
                        } else if (savedResult != null) {
                            // Long press to edit logic
                            onAction(TestingGridAction.OnStartEditing(athlete, testToLog))
                        } else if (testToLog.canUseStopwatch) {
                            // Long press on an unsaved timed test allows explicitly choosing mode or manual entry
                            onAction(TestingGridAction.OnRequestTimingChoice(athlete, testToLog))
                        } else {
                            onAction(TestingGridAction.OnStartEditing(athlete, testToLog))
                        }
                    },
                    onAthleteClick = { onAction(TestingGridAction.OnNavigateToAthleteReport(athlete.id)) }
                )
            }
        }
    }
}

private fun handleCellAction(
    test: FitnessTest, 
    athlete: Individual, 
    eventId: String, 
    groupId: String, 
    uiState: TestingGridUiState, 
    onAction: (TestingGridAction) -> Unit
) {
    if (test.canUseStopwatch) {
        when (uiState.testCapturePreferences[test.id]) {
            CaptureMethodPreference.INDIVIDUAL_STOPWATCH -> {
                onAction(TestingGridAction.OnNavigateToStopwatch(eventId, test.id, groupId, athlete.id, TimingMode.INDIVIDUAL.name))
            }
            CaptureMethodPreference.GROUP_STOPWATCH -> {
                onAction(TestingGridAction.OnNavigateToStopwatch(eventId, test.id, groupId, athlete.id, TimingMode.GROUP_START.name))
            }
            CaptureMethodPreference.MANUAL -> {
                onAction(TestingGridAction.OnStartEditing(athlete, test))
            }
            null -> {
                // Automatically preselect and launch the most appropriate timing mode immediately
                val defaultMode = if (test.timingMode == TimingMode.GROUP_START) {
                    TimingMode.GROUP_START
                } else {
                    TimingMode.INDIVIDUAL
                }
                onAction(TestingGridAction.OnNavigateToStopwatch(eventId, test.id, groupId, athlete.id, defaultMode.name))
            }
        }
    } else {
        onAction(TestingGridAction.OnStartEditing(athlete, test))
    }
}

@OptIn(ExperimentalComposeUiApi::class, androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun AthleteRow(
    athlete: Individual,
    test: FitnessTest,
    savedResult: TestResult?,
    modifier: Modifier = Modifier,
    /** Applied to the score area (both halves on a bilateral test): the app tour spotlights it. */
    cellModifier: Modifier = Modifier,
    isFailed: Boolean = false,
    // (left, right) newest score per side for a bilateral test; null draws the single cell.
    sideResults: Pair<TestResult?, TestResult?>? = null,
    onSideClick: (FitnessTest, BodySide) -> Unit = { _, _ -> },
    onCellClick: (FitnessTest) -> Unit,
    onCellLongPress: (FitnessTest) -> Unit,
    onAthleteClick: () -> Unit
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        shape = RoundedCornerShape(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Athlete Info
            Row(
                modifier = Modifier
                    .weight(1f)
                    .combinedClickable(onClick = onAthleteClick),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Initial Circle Avatar
                Box(
                    modifier = Modifier.size(40.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = athlete.firstName.firstOrNull()?.toString() ?: "",
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        fontSize = 18.sp
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (athlete.isRestricted || athlete.medicalAlert != null) {
                            Icon(
                                Icons.Default.Warning,
                                contentDescription = "Restricted or Medical Alert",
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(16.dp).padding(end = 2.dp)
                            )
                        }
                        Text(
                            text = athlete.fullName,
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    Text(
                        text = athlete.sex.name.lowercase().replaceFirstChar { it.uppercase() },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            
            Spacer(modifier = Modifier.width(12.dp))
            
            // Score Input / Display
            if (sideResults != null) {
                // Bilateral: two halves, each coloured by its own side's percentile. Long-press
                // edits that side's saved score.
                Row(modifier = cellModifier.width(150.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(BodySide.LEFT to sideResults.first, BodySide.RIGHT to sideResults.second).forEach { (side, result) ->
                        Box(modifier = Modifier.weight(1f)) {
                            ScoreCell(
                                savedResult = result,
                                inputParadigm = test.inputParadigm,
                                onClick = { onSideClick(test, side) },
                                onLongPress = { onSideClick(test, side) },
                                isFailed = isFailed,
                                sideLabel = side.shortLabel
                            )
                        }
                    }
                }
            } else Box(modifier = cellModifier.width(130.dp)) {
                ScoreCell(
                    savedResult = savedResult,
                    inputParadigm = test.inputParadigm,
                    onClick = { onCellClick(test) },
                    onLongPress = { onCellLongPress(test) },
                    isFailed = isFailed
                )
            }
        }
    }
}

@OptIn(ExperimentalComposeUiApi::class, androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun ScoreCell(
    savedResult: TestResult?,
    inputParadigm: InputParadigm,
    onClick: () -> Unit,
    onLongPress: () -> Unit,
    isFailed: Boolean = false,
    // "L" / "R" on one half of a bilateral cell.
    sideLabel: String? = null
) {
    val isDark = isSystemInDarkTheme()
    // Zone colours come from the shared mapping so the grid agrees with the reports.
    val zone = performanceZoneColors(savedResult?.percentile, alpha = 0.85f)
    val (bgColor, textColor) = when {
        isFailed -> if (isDark) PerformanceRedDark to PerformanceRedTextDark else PerformanceRed.copy(alpha = 0.7f) to PerformanceRedText
        savedResult == null -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f) to MaterialTheme.colorScheme.primary
        else -> zone.background to zone.text
    }

    val cellBorder = when {
        isFailed -> BorderStroke(2.dp, MaterialTheme.colorScheme.error)
        savedResult == null -> BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f))
        else -> null
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .height(64.dp)
            .acceleratorClick(onClick = onClick, onLongClick = onLongPress),
        shape = RoundedCornerShape(8.dp),
        color = bgColor,
        border = cellBorder,
        shadowElevation = if (savedResult != null) 1.dp else 0.dp
    ) {
        Box(
            modifier = Modifier.fillMaxSize().resultEntrance(savedResult?.rawScore),
            contentAlignment = Alignment.Center
        ) {
            if (sideLabel != null) {
                Text(
                    sideLabel,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = textColor.copy(alpha = 0.85f),
                    modifier = Modifier.align(Alignment.TopStart).padding(start = 6.dp, top = 3.dp)
                )
            }
            if (isFailed) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Icon(
                        Icons.Default.ErrorOutline,
                        contentDescription = "Save failed",
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(18.dp)
                    )
                    Text("Failed", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.error)
                }
            } else if (savedResult != null) {
                Box(modifier = Modifier.fillMaxSize().padding(horizontal = 6.dp, vertical = 4.dp)) {
                    Icon(
                        Icons.Default.Edit,
                        contentDescription = "Edit score",
                        tint = textColor.copy(alpha = 0.7f),
                        modifier = Modifier.size(11.dp).align(Alignment.TopEnd)
                    )
                    val scoreText = formatScore(savedResult.rawScore, inputParadigm)
                    // The percentile number meant nothing to a coach mid-testing (it is still stored
                    // and feeds the radar), so the zone shows as colour plus a shape for colour-blind
                    // coaches, and as the zone name for screen readers.
                    Column(
                        modifier = Modifier
                            .align(Alignment.Center)
                            .semantics { contentDescription = "$scoreText, ${zone.label}" },
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(scoreText, fontSize = 20.sp, fontWeight = FontWeight.Bold, color = textColor)
                        zoneGlyph(PerformanceThresholds.classify(savedResult.percentile))?.let { glyph ->
                            // Decorative: the zone name above is what TalkBack reads.
                            Text(glyph, fontSize = 11.sp, lineHeight = 11.sp, color = textColor, modifier = Modifier.clearAndSetSemantics {})
                        }
                    }
                }
            } else {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        Icons.Default.Edit,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        if (sideLabel != null) "Enter" else "Enter Result",
                        color = MaterialTheme.colorScheme.primaryText,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
}

@Composable
fun ScoreEntryDialog(
    athleteName: String,
    testName: String,
    unit: String,
    testDescription: String?,
    inputParadigm: com.vamshi.field.domain.model.standards.InputParadigm,
    currentResult: TestResult?,
    onDismiss: () -> Unit,
    onSave: (Double) -> Unit,
    onDeleteSaved: () -> Unit,
    validMin: Double? = null,
    validMax: Double? = null,
    stageLimits: com.vamshi.field.domain.model.standards.StageLimits? = null,
    // Bilateral tests: the side being recorded, and how to switch it. Null hides the picker.
    side: BodySide? = null,
    onSideChange: (BodySide) -> Unit = {}
) {
    // Long runs can be typed as "4:32"; the score is still saved in seconds.
    val offersMinutes = inputParadigm == InputParadigm.CHRONO && TimeEntry.offersMinutes(unit, validMax)
    var timeMode by rememberSaveable(athleteName, currentResult?.id) {
        mutableStateOf(
            if (offersMinutes) TimeEntry.defaultMode(unit, validMin, validMax) else TimeEntryMode.SECONDS
        )
    }
    // Saveable so half-typed digits survive rotation and the coach switching apps.
    var scoreText by rememberSaveable(athleteName, currentResult?.id, side) {
        mutableStateOf(currentResult?.let { scoreInputText(it.rawScore, inputParadigm, timeMode) } ?: "")
    }
    val scrollState = rememberScrollState()
    val parsedSeconds = parseScore(scoreText, inputParadigm, timeMode)

    val isInRange = if (scoreText.isEmpty()) false else {
        val score = parsedSeconds
        if (score != null) {
            val validMinCheck = validMin?.let { score >= it } ?: true
            val validMaxCheck = validMax?.let { score <= it } ?: true
            validMinCheck && validMaxCheck
        } else false
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = null,
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp)
                    .verticalScroll(scrollState),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(athleteName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text("$testName • $unit", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (side != null) {
                    SidePicker(selected = side, onSelect = onSideChange, modifier = Modifier.fillMaxWidth())
                }
                if (offersMinutes) {
                    TimeEntryModeToggle(
                        mode = timeMode,
                        onModeChange = { newMode ->
                            // Convert what's typed rather than clearing it: 272 ↔ 4:32.
                            scoreText = parsedSeconds?.let { scoreInputText(it, inputParadigm, newMode) } ?: ""
                            timeMode = newMode
                        }
                    )
                }
                    Surface(modifier = Modifier.fillMaxWidth().height(72.dp), shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.surfaceVariant) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(scoreText.ifEmpty { "—" }, style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.Bold)
                        }
                    }
                    if (timeMode == TimeEntryMode.MINUTES_SECONDS && parsedSeconds != null) {
                        // What will actually be saved, so "4:32" is visibly understood as 272 s.
                        Text(
                            "= ${TimeEntry.secondsLabel(parsedSeconds)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (!isInRange && scoreText.isNotEmpty()) {
                        Text(
                            text = buildString {
                                append("Valid range: ")
                                if (validMin != null) append("≥ ${formatRangeBound(validMin, inputParadigm, timeMode)}")
                                if (validMin != null && validMax != null) append(" and ")
                                if (validMax != null) append("≤ ${formatRangeBound(validMax, inputParadigm, timeMode)}")
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                TestInputSwitcher(
                    paradigm = inputParadigm,
                    currentValue = scoreText,
                    onValueChange = { scoreText = it },
                    onSubmit = {
                        if (isInRange) {
                            parsedSeconds?.let { onSave(it) }
                        }
                    },
                    allowNegative = (validMin ?: 0.0) < 0.0,
                    stageLimits = stageLimits,
                    timeMode = timeMode
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (currentResult != null) {
                        FieldTextButton(onClick = onDeleteSaved, modifier = Modifier.weight(1f)) {
                            Text("Delete saved", color = MaterialTheme.colorScheme.error)
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {}
    )
}

@Composable
fun TestingProgressBanner(totalAthletes: Int, testedAthletes: Int, totalTestsCompleted: Int) {
    val progress = if (totalAthletes > 0) testedAthletes.toFloat() / totalAthletes else 0f
    Surface(modifier = Modifier.fillMaxWidth(), color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(), 
                verticalAlignment = Alignment.CenterVertically, 
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("Test Progress", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                Text(
                    "$testedAthletes / $totalAthletes Athletes • $totalTestsCompleted Tests Saved", 
                    style = MaterialTheme.typography.labelMedium, 
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            FieldProgressBar(
                progress = progress,
                modifier = Modifier.fillMaxWidth().height(8.dp).clip(CircleShape),
                color = MaterialTheme.colorScheme.primary
            )
            Text(
                text = "Tap a cell to record or edit a score. Long press a cell to enter data manually.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 4.dp)
            )
        }
    }
}

@Composable
fun ErrorState(message: String, onDismiss: () -> Unit) {
    Box(Modifier.fillMaxSize().padding(32.dp), Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(Icons.Default.ErrorOutline, null, Modifier.size(48.dp), MaterialTheme.colorScheme.error)
            Text(message, textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.error)
            FieldTextButton(onClick = onDismiss) { Text("Dismiss") }
        }
    }
}

@Composable
fun TestingCompleteDialog(
    athleteCount: Int,
    testsRecordedCount: Int,
    athletesWithBlanksCount: Int,
    onViewReport: () -> Unit,
    onBackToDashboard: () -> Unit,
    onContinueTesting: () -> Unit
) {
    val isDark = isSystemInDarkTheme()
    AlertDialog(
        onDismissRequest = onContinueTesting,
        icon = {
            Box(
                modifier = Modifier
                    .size(64.dp)
                    .clip(CircleShape)
                    .background(Color(0xFF16A34A)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.Default.Check,
                    contentDescription = "Success",
                    tint = Color.White,
                    modifier = Modifier.size(36.dp)
                )
            }
        },
        title = {
            Text(
                "Testing Complete",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center
            )
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = if (isDark) PerformanceGreenDark else Color(0xFFF0FDF4),
                    border = BorderStroke(1.dp, if (isDark) PerformanceGreenBorderDark else Color(0xFFBBF7D0)),
                    modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            "$athleteCount ${if (athleteCount == 1) "Athlete" else "Athletes"} Tested",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = if (isDark) PerformanceGreenTextDark else Color(0xFF166534)
                        )
                        Text(
                            "$testsRecordedCount ${if (testsRecordedCount == 1) "Test" else "Tests"} Recorded Successfully",
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (isDark) PerformanceGreenTextDark else Color(0xFF15803D)
                        )
                    }
                }
                Text(
                    "All recorded testing session scores have been saved to athlete records.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
                if (athletesWithBlanksCount > 0) {
                    Text(
                        "${countOf(athletesWithBlanksCount, "athlete")} still ${if (athletesWithBlanksCount == 1) "has" else "have"} " +
                            "blank tests. They'll show as Absent for those tests. Choose Continue Editing to add scores, now or later.",
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        textAlign = TextAlign.Center
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onViewReport,
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
            ) {
                Text("View Event Report")
            }
        },
        dismissButton = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                FieldTextButton(onClick = onContinueTesting) {
                    Text("Continue Editing")
                }
                FieldTextButton(onClick = onBackToDashboard) {
                    Text("Dashboard")
                }
            }
        }
    )
}

/**
 * Shown when the coach presses back on the testing grid. Scores are already stored as they are
 * entered, so this never says "unsaved" — it only stops an accidental exit and, for an event with
 * no scores yet, offers to discard the empty event instead of leaving it in Reports.
 */
@Composable
fun LeaveTestingDialog(
    hasResults: Boolean,
    onKeepTesting: () -> Unit,
    onLeave: () -> Unit,
    onDiscard: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onKeepTesting,
        title = { Text(if (hasResults) "Leave testing?" else "No scores recorded") },
        text = {
            Text(
                if (hasResults) {
                    "Scores are saved as you enter them. You can come back to this event from Reports."
                } else {
                    "This event has no scores yet. Keep it to test later, or discard it."
                }
            )
        },
        confirmButton = {
            Button(onClick = onKeepTesting) { Text("Keep testing") }
        },
        dismissButton = {
            Row {
                if (!hasResults) {
                    FieldTextButton(onClick = onDiscard) {
                        Text("Discard", color = MaterialTheme.colorScheme.error)
                    }
                }
                FieldTextButton(onClick = onLeave) {
                    Text(if (hasResults) "Leave" else "Keep for later")
                }
            }
        }
    )
}

/** Shape cue for the zone, so the grid isn't colour-only for red-green colour-blind coaches. */
private fun zoneGlyph(classification: Classification): String? = when (classification) {
    Classification.SUPERIOR -> "\u25B2"          // ▲
    Classification.HEALTHY -> "\u25CF"           // ●
    Classification.NEEDS_IMPROVEMENT -> "\u25BC" // ▼
    Classification.NO_DATA -> null
}

/**
 * The cell the app tour asks the coach to fill: a test typed on the keypad if the event has one
 * (single-sided before bilateral), on an athlete who isn't restricted and isn't the athlete the
 * tour's Results chapter shows, so that report never carries a practice score.
 */
internal fun tourEntryCell(gridData: TestingGridData, reportAthleteId: String?): Pair<Individual, FitnessTest>? {
    val test = gridData.tests.firstOrNull { !it.canUseStopwatch && !it.isBilateral }
        ?: gridData.tests.firstOrNull { !it.isBilateral }
        ?: gridData.tests.firstOrNull()
        ?: return null
    val eligible = gridData.students.filter { !it.isRestricted }
    val athlete = eligible.firstOrNull { it.id != reportAthleteId } ?: eligible.firstOrNull() ?: return null
    return athlete to test
}
