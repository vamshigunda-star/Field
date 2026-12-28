package com.vamshi.field.ui.testing

import com.vamshi.field.ui.theme.primaryText
import android.util.Log
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Assessment
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Leaderboard
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.vamshi.field.ui.components.AppTopBar
import com.vamshi.field.ui.components.AppTopBarSubtitleColor
import com.vamshi.field.ui.components.InlineErrorBanner
import kotlinx.coroutines.delay
import com.vamshi.field.ui.components.FieldLoadingState
import com.vamshi.field.ui.tour.LocalTourController
import com.vamshi.field.ui.tour.TourSignal
import com.vamshi.field.ui.tour.TourStep
import com.vamshi.field.ui.tour.TourTargetId
import com.vamshi.field.ui.tour.tourTarget

@Composable
fun TestingGridScreen(
    onNavigateBack: () -> Unit,
    onNavigateToAthleteReport: (String) -> Unit,
    onNavigateToLeaderboard: (String, String, String) -> Unit,
    onNavigateToGroupReport: (String, String) -> Unit,
    onNavigateToStopwatch: (String, String, String, String?, String?) -> Unit = { _, _, _, _, _ -> },
    // Finish Testing exits: both leave the grid for good, unlike the top-bar report icon.
    onFinishToEventReport: (eventId: String, groupId: String) -> Unit = { _, _ -> },
    onFinishToHome: () -> Unit = onNavigateBack,
    viewModel: TestingGridViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsState()

    // System back asks first, same as the top-bar arrow. Dialogs shown over the grid consume
    // back themselves, so this only fires from the bare grid. Off while the app tour shows this
    // sample session: the tour's own Back steps out without a "Leave testing?" dialog.
    val tourController = LocalTourController.current
    val tourActive = tourController?.state?.isActive == true
    BackHandler(enabled = !tourActive) { viewModel.onAction(TestingGridAction.OnRequestLeave) }

    // App tour, on the practice event: pick the cell to fill, show its test, and report the save.
    val tourStep = tourController?.state?.takeIf { it.isActive }?.currentStep
    val reportAthleteId = tourController?.state?.demoTargets?.athleteId
    val tourEntry = remember(uiState.gridData, reportAthleteId, tourActive) {
        uiState.gridData?.takeIf { tourActive }?.let { tourEntryCell(it, reportAthleteId) }
    }
    val showsTourEntry = tourStep == TourStep.GRID_CAPTURE || tourStep == TourStep.ENTER_SCORE
    LaunchedEffect(showsTourEntry, tourEntry?.second?.id) {
        val testIndex = tourEntry?.let { (_, test) -> uiState.gridData?.tests?.indexOfFirst { it.id == test.id } } ?: -1
        if (showsTourEntry && testIndex >= 0) viewModel.onAction(TestingGridAction.OnSelectTestTab(testIndex))
    }
    val entryResult = tourEntry?.let { (athlete, test) -> uiState.gridData?.resultByAthleteAndTest?.get(athlete.id to test.id) }
    LaunchedEffect(entryResult) {
        if (entryResult != null) tourController?.onSignal(TourSignal.ScoreSaved)
    }
    val keypadOpenOnTour = tourStep == TourStep.ENTER_SCORE && uiState.editingCell != null
    LaunchedEffect(keypadOpenOnTour) { tourController?.onBlockingDialogShown(keypadOpenOnTour) }

    LaunchedEffect(uiState.leaveConfirmed) {
        if (uiState.leaveConfirmed) {
            viewModel.onAction(TestingGridAction.OnLeaveConsumed)
            onNavigateBack()
        }
    }

    TestingGridContent(
        uiState = uiState,
        eventId = viewModel.eventId,
        groupId = viewModel.groupId,
        tourEntry = tourEntry?.takeIf { showsTourEntry }?.let { (athlete, test) -> athlete.id to test.id },
        interceptTourEntry = tourStep == TourStep.ENTER_SCORE,
        onAction = { action ->
            Log.d("TestingGridScreen", "onAction triggered: $action")
            when (action) {
                is TestingGridAction.OnNavigateBack -> onNavigateBack()
                is TestingGridAction.OnNavigateToAthleteReport -> onNavigateToAthleteReport(action.individualId)
                is TestingGridAction.OnNavigateToLeaderboard -> onNavigateToLeaderboard(action.eventId, action.groupId, action.mode)
                is TestingGridAction.OnNavigateToGroupReport -> onNavigateToGroupReport(action.eventId, action.groupId)
                is TestingGridAction.OnNavigateToStopwatch -> onNavigateToStopwatch(action.eventId, action.fitnessTestId, action.groupId, action.individualId, action.timingMode)
                else -> viewModel.onAction(action)
            }
        }
    )

    if (uiState.showCompletionDialog) {
        val uniqueAthletesTested = uiState.gridData?.testedAthleteCount ?: 0
        val totalResults = uiState.gridData?.recordedCellCount ?: 0

        TestingCompleteDialog(
            athleteCount = uniqueAthletesTested,
            testsRecordedCount = totalResults,
            athletesWithBlanksCount = uiState.gridData?.athletesWithBlanksCount ?: 0,
            onViewReport = {
                viewModel.onAction(TestingGridAction.OnDismissCompletionDialog)
                onFinishToEventReport(viewModel.eventId, viewModel.groupId)
            },
            onBackToDashboard = {
                viewModel.onAction(TestingGridAction.OnDismissCompletionDialog)
                onFinishToHome()
            },
            onContinueTesting = {
                viewModel.onAction(TestingGridAction.OnDismissCompletionDialog)
            }
        )
    }

    if (uiState.showLeaveDialog) {
        LeaveTestingDialog(
            hasResults = !uiState.gridData?.results.isNullOrEmpty(),
            onKeepTesting = { viewModel.onAction(TestingGridAction.OnDismissLeave) },
            onLeave = { viewModel.onAction(TestingGridAction.OnConfirmLeave) },
            onDiscard = { viewModel.onAction(TestingGridAction.OnDiscardAndLeave) }
        )
    }

    uiState.deleteCandidate?.let { candidate ->
        DeleteResultDialog(
            athleteName = "${candidate.athlete.firstName} ${candidate.athlete.lastName}",
            testName = candidate.test.name,
            onConfirm = { viewModel.onAction(TestingGridAction.OnConfirmDelete) },
            onDismiss = { viewModel.onAction(TestingGridAction.OnDismissDelete) }
        )
    }

    uiState.timingChoiceCell?.let { choice ->
        TimingChoiceDialog(
            athleteName = "${choice.athlete.firstName} ${choice.athlete.lastName}",
            testName = choice.test.name,
            unit = choice.test.unit,
            suggestedMode = choice.test.timingMode,
            onSelectIndividualStopwatch = {
                viewModel.onAction(TestingGridAction.OnSelectTimingMethod(choice.test.id, CaptureMethodPreference.INDIVIDUAL_STOPWATCH))
                viewModel.onAction(TestingGridAction.OnDismissTimingChoice)
                onNavigateToStopwatch(viewModel.eventId, choice.test.id, viewModel.groupId, choice.athlete.id, com.vamshi.field.domain.model.standards.TimingMode.INDIVIDUAL.name)
            },
            onSelectGroupStopwatch = {
                viewModel.onAction(TestingGridAction.OnSelectTimingMethod(choice.test.id, CaptureMethodPreference.GROUP_STOPWATCH))
                viewModel.onAction(TestingGridAction.OnDismissTimingChoice)
                onNavigateToStopwatch(viewModel.eventId, choice.test.id, viewModel.groupId, choice.athlete.id, com.vamshi.field.domain.model.standards.TimingMode.GROUP_START.name)
            },
            onEnterManually = {
                viewModel.onAction(TestingGridAction.OnSelectTimingMethod(choice.test.id, CaptureMethodPreference.MANUAL))
                viewModel.onAction(TestingGridAction.OnDismissTimingChoice)
                viewModel.onAction(TestingGridAction.OnStartEditing(choice.athlete, choice.test))
            },
            onDismiss = { viewModel.onAction(TestingGridAction.OnDismissTimingChoice) }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TestingGridContent(
    uiState: TestingGridUiState,
    eventId: String,
    groupId: String,
    tourEntry: Pair<String, String>? = null,
    interceptTourEntry: Boolean = false,
    onAction: (TestingGridAction) -> Unit
) {
    var sessionSeconds by rememberSaveable { mutableIntStateOf(0) }

    LaunchedEffect(Unit) {
        while (true) {
            delay(1000L)
            sessionSeconds++
        }
    }

    Scaffold(
        topBar = {
            AppTopBar(
                title = {
                    Column {
                        Text(uiState.event?.name ?: "Live Testing", style = MaterialTheme.typography.titleLarge)
                        // Read the ticking state here, not in the function body, so only the
                        // title recomposes each second rather than the whole screen.
                        Text("%d:%02d".format(sessionSeconds / 60, sessionSeconds % 60), style = MaterialTheme.typography.labelSmall, color = AppTopBarSubtitleColor)
                    }
                },
                navigationIcon = {
                    IconButton(onClick = { onAction(TestingGridAction.OnRequestLeave) }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    Row(modifier = Modifier.tourTarget(TourTargetId.TESTING_GRID_TOOLBAR)) {
                        IconButton(onClick = { onAction(TestingGridAction.OnNavigateToLeaderboard(eventId, groupId, "event")) }) {
                            Icon(Icons.Default.Leaderboard, contentDescription = "Leaderboard")
                        }
                        IconButton(onClick = { onAction(TestingGridAction.OnNavigateToGroupReport(eventId, groupId)) }) {
                            Icon(Icons.Default.Assessment, contentDescription = "Session Report")
                        }
                    }
                }
            )
        },
        bottomBar = {
            val totalResults = uiState.gridData?.recordedCellCount ?: 0
            val hasResults = totalResults > 0
            val totalAthletes = uiState.gridData?.students?.size ?: 0
            val uniqueAthletesTested = uiState.gridData?.testedAthleteCount ?: 0

            Surface(
                modifier = Modifier.fillMaxWidth(),
                tonalElevation = 0.dp,
                shadowElevation = 0.dp,
                color = MaterialTheme.colorScheme.background
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (hasResults) "Session in Progress" else "No Results Entered Yet",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = if (hasResults) "$uniqueAthletesTested/$totalAthletes Athletes • $totalResults Recorded" else "Tap score field to record",
                            style = MaterialTheme.typography.labelMedium,
                            color = if (hasResults) MaterialTheme.colorScheme.primaryText else MaterialTheme.colorScheme.onSurfaceVariant,
                            fontWeight = FontWeight.SemiBold
                        )
                    }

                    // Reports have no separate "absent" record: a blank cell is how an absence
                    // is stored. Coaches couldn't know that, so say it where they enter scores.
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            Icons.Outlined.Info,
                            contentDescription = null,
                            modifier = Modifier.size(14.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "Absent? Leave it blank. It shows as Absent in reports.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    Button(
                        onClick = { onAction(TestingGridAction.OnRequestSaveSession) },
                        modifier = Modifier
                            .tourTarget(TourTargetId.TESTING_GRID_FINISH)
                            .fillMaxWidth()
                            .height(52.dp),
                        enabled = hasResults,
                        shape = RoundedCornerShape(16.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            disabledContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                            disabledContentColor = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    ) {
                        Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "Finish Testing",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    ) { padding ->
        Column(modifier = Modifier.padding(padding)) {
            if (uiState.errorMessage != null && uiState.gridData != null) {
                InlineErrorBanner(
                    message = uiState.errorMessage,
                    onDismiss = { onAction(TestingGridAction.OnDismissError) },
                    retryLabel = if (uiState.failedAction != null) "Retry" else null,
                    onRetry = if (uiState.failedAction != null) {
                        { onAction(TestingGridAction.OnRetryFailedAction) }
                    } else null
                )
            }

            when {
                uiState.isLoading -> FieldLoadingState()
                uiState.errorMessage != null && uiState.gridData == null -> ErrorState(
                    message = uiState.errorMessage,
                    onDismiss = { onAction(TestingGridAction.OnDismissError) }
                )
                else -> LiveEntryPhase(uiState, eventId, groupId, onAction, PaddingValues(0.dp), tourEntry, interceptTourEntry)
            }
        }
    }

    uiState.editingCell?.let { cell ->
        ScoreEntryDialog(
            athleteName = "${cell.athlete.firstName} ${cell.athlete.lastName}",
            testName = cell.test.name,
            unit = cell.test.unit,
            testDescription = cell.test.description,
            inputParadigm = cell.test.inputParadigm,
            validMin = cell.test.validMin,
            validMax = cell.test.validMax,
            stageLimits = com.vamshi.field.domain.model.standards.StageLimits.forTest(cell.test.id),
            currentResult = cell.currentResult,
            side = cell.side,
            onSideChange = { onAction(TestingGridAction.OnSelectEditingSide(it)) },
            onDismiss = { onAction(TestingGridAction.OnDismissEditing) },
            onSave = { score -> onAction(TestingGridAction.OnSaveScore(score)) },
            onDeleteSaved = {
                cell.currentResult?.let { result ->
                    onAction(TestingGridAction.OnRequestDelete(cell.athlete, cell.test, result.id))
                }
            }
        )
    }
}
