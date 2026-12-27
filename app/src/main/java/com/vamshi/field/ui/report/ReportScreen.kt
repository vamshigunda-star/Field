package com.vamshi.field.ui.report

import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Info
import com.vamshi.field.ui.components.FieldTextButton
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Event
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.ListItem
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import com.vamshi.field.domain.model.demo.DemoDataIds
import com.vamshi.field.ui.components.SampleBadge
import com.vamshi.field.ui.components.SampleDataBanner
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.vamshi.field.ui.athlete.AthleteBody
import com.vamshi.field.ui.tour.LocalTourController
import com.vamshi.field.ui.tour.TourStep
import com.vamshi.field.ui.tour.TourTargetId
import com.vamshi.field.ui.tour.tourTarget
import com.vamshi.field.ui.athlete.AthleteDashboardUiState
import com.vamshi.field.ui.components.AppFilterChip
import com.vamshi.field.ui.components.AppTopBar
import com.vamshi.field.ui.components.AppTopBarActionButton
import com.vamshi.field.ui.components.AppTopBarSubtitleColor
import com.vamshi.field.ui.report.components.SessionSwitcherSheet
import com.vamshi.field.ui.session.CoachInsightSheet
import com.vamshi.field.ui.session.SessionReportBody
import com.vamshi.field.ui.session.SessionReportUiState
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import com.vamshi.field.util.CsvExporter
import com.vamshi.field.domain.model.reports.RecentSessionRow
import com.vamshi.field.ui.theme.SportOrange

@Composable
fun ReportScreen(
    showNavigationIcon: Boolean,
    onNavigateBack: () -> Unit,
    /** Opens "Reading the results" from the card under the tabs. */
    onOpenReadingResults: () -> Unit = {},
    onNavigateToGroup: (String) -> Unit,
    onNavigateToSession: (String, String) -> Unit,
    onNavigateToAthlete: (String) -> Unit,
    onNavigateToTest: (String, String) -> Unit = { _, _ -> },
    onStartQuickTest: (String, List<String>) -> Unit = { _, _ -> },
    onResumeTesting: (String, String?, String?, List<String>?) -> Unit = { _, _, _, _ -> },
    // eventId to groupId: open Event Report on this event (set when a coach finishes testing).
    openEventRequest: Pair<String, String>? = null,
    onOpenEventRequestConsumed: () -> Unit = {},
    // Open Athlete Profile on this athlete (set by Home's Athlete Stats card).
    openAthleteRequest: String? = null,
    onOpenAthleteRequestConsumed: () -> Unit = {},
    viewModel: ReportsHubViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsState()

    LaunchedEffect(openEventRequest) {
        openEventRequest?.let { (eventId, groupId) ->
            viewModel.onAction(ReportsHubAction.OpenEvent(eventId, groupId))
            onOpenEventRequestConsumed()
        }
    }

    LaunchedEffect(openAthleteRequest) {
        openAthleteRequest?.let { athleteId ->
            viewModel.onAction(ReportsHubAction.OpenAthlete(athleteId))
            onOpenAthleteRequestConsumed()
        }
    }

    // The app tour's Results steps read the athlete radar and test breakdown: make sure Athlete
    // Profile is showing someone. The tour normally hands over its sample athlete through
    // openAthleteRequest above; this covers a coach who deleted it.
    val onZonesStep = LocalTourController.current?.state
        ?.let { it.isActive && (it.currentStep == TourStep.READ_ZONES || it.currentStep == TourStep.TAP_TEST_ROW) } == true
    LaunchedEffect(onZonesStep, uiState.athleteRoster.isNotEmpty()) {
        if (!onZonesStep) return@LaunchedEffect
        if (uiState.selectedTab != ReportsHubTab.ATHLETE_PROFILE) {
            viewModel.onAction(ReportsHubAction.SelectTab(ReportsHubTab.ATHLETE_PROFILE))
        }
        if (uiState.selectedAthleteId == null && openAthleteRequest == null) {
            uiState.athleteRoster.firstOrNull()?.let { (id, _) -> viewModel.onAction(ReportsHubAction.SelectAthlete(id)) }
        }
    }
    
    val selectedTab = uiState.selectedTab.ordinal
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(uiState.userMessage) {
        val message = uiState.userMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(message)
        viewModel.onAction(ReportsHubAction.DismissUserMessage)
    }

    LaunchedEffect(viewModel.exportEvent) {
        viewModel.exportEvent.collect { request ->
            when (request) {
                is ReportsHubViewModel.ExportRequest.Athlete -> {
                    CsvExporter.exportAthleteResults(context, request.athlete, request.results, request.tests, request.eventDates)
                }
                is ReportsHubViewModel.ExportRequest.Event -> {
                    CsvExporter.exportEventResults(context, request.eventName, request.results, request.tests, request.eventDate)
                }
            }
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            AppTopBar(
                title = {
                    Column {
                        Text("Reports", style = MaterialTheme.typography.headlineMedium)
                        Text("Performance insights", style = MaterialTheme.typography.labelSmall, color = AppTopBarSubtitleColor)
                    }
                },
                navigationIcon = {
                    if (showNavigationIcon) {
                        IconButton(onClick = onNavigateBack) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Back"
                            )
                        }
                    }
                },
                actions = {
                    // Always one tap away; the card under the tabs only appears on the first visit.
                    AppTopBarActionButton(
                        icon = Icons.Outlined.Info,
                        contentDescription = "Reading the results",
                        onClick = onOpenReadingResults
                    )
                    if (selectedTab == 0 && uiState.athleteData != null) {
                        if (uiState.isExporting) {
                            CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.primary)
                        } else {
                            AppTopBarActionButton(
                                icon = Icons.Default.Download,
                                contentDescription = "Export Athlete CSV",
                                onClick = { viewModel.onAction(ReportsHubAction.ExportAthleteCsv) }
                            )
                        }
                    } else if (selectedTab == 1 && uiState.eventData != null) {
                        if (uiState.eventData!!.tests.isNotEmpty()) {
                            AppTopBarActionButton(
                                icon = Icons.Default.Lightbulb,
                                contentDescription = "Coach Insight",
                                onClick = { viewModel.onAction(ReportsHubAction.OnOpenInsight) }
                            )
                        }
                        if (uiState.isExporting) {
                            CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.primary)
                        } else {
                            AppTopBarActionButton(
                                icon = Icons.Default.Download,
                                contentDescription = "Export Event CSV",
                                onClick = { viewModel.onAction(ReportsHubAction.ExportEventCsv) }
                            )
                        }
                        IconButton(onClick = { viewModel.onAction(ReportsHubAction.RequestDeleteEvent) }) {
                            Icon(Icons.Default.Delete, contentDescription = "Delete Event", tint = MaterialTheme.colorScheme.error)
                        }
                    }
                }
            )
        }
    ) { padding ->
        Box(modifier = Modifier.padding(padding).fillMaxSize()) {
            ReportsHubContent(
                uiState = uiState,
                selectedTab = selectedTab,
                onTabSelected = { viewModel.onAction(ReportsHubAction.SelectTab(ReportsHubTab.entries[it])) },
                onAction = { action -> 
                    when (action) {
                        is ReportsHubAction.OnStartQuickTest -> onStartQuickTest(action.athleteId, action.testIds)
                        is ReportsHubAction.OnNavigateToAthleteDashboard -> onNavigateToAthlete(action.athleteId)
                        else -> viewModel.onAction(action)
                    }
                },
                onNavigateToAthlete = onNavigateToAthlete,
                onNavigateToTest = onNavigateToTest,
                onResumeTesting = onResumeTesting,
                onOpenReadingResults = onOpenReadingResults,
                modifier = Modifier.fillMaxSize()
            )
        }

        if (uiState.showDeleteDialog) {
            AlertDialog(
                onDismissRequest = { viewModel.onAction(ReportsHubAction.DismissDeleteEvent) },
                title = { Text("Delete Event?") },
                text = { Text("Are you sure you want to permanently delete this event and all associated test results? This cannot be undone.") },
                confirmButton = {
                    FieldTextButton(onClick = { viewModel.onAction(ReportsHubAction.ConfirmDeleteEvent) }) {
                        Text("Delete", color = MaterialTheme.colorScheme.error)
                    }
                },
                dismissButton = {
                    FieldTextButton(onClick = { viewModel.onAction(ReportsHubAction.DismissDeleteEvent) }) {
                        Text("Cancel")
                    }
                }
            )
        }
        
        if (uiState.isSwitcherOpen && uiState.eventData != null) {
            SessionSwitcherSheet(
                sessions = uiState.eventData!!.groupSessions,
                currentId = uiState.eventData!!.event.id,
                onPick = { viewModel.onAction(ReportsHubAction.OnSwitchSession(it.id)) },
                onDismiss = { viewModel.onAction(ReportsHubAction.OnDismissSwitcher) }
            )
        }

        if (uiState.isInsightSheetOpen && uiState.eventData != null) {
            val activeTestId = uiState.selectedEventTestId ?: uiState.eventData!!.tests.firstOrNull()?.id
            val activeTest = uiState.eventData!!.tests.find { it.id == activeTestId }
            val activeRows = activeTestId?.let { uiState.eventData!!.leaderboardByTest[it] }.orEmpty()
            CoachInsightSheet(
                test = activeTest,
                redZoneAthletes = activeRows.filter {
                    it.percentile != null &&
                        it.percentile < com.vamshi.field.domain.model.reports.PerformanceThresholds.HEALTHY_MIN
                },
                onDismiss = { viewModel.onAction(ReportsHubAction.OnDismissInsight) }
            )
        }
    }
}

@Composable
private fun ReportsHubContent(
    uiState: ReportsHubUiState,
    selectedTab: Int,
    onTabSelected: (Int) -> Unit,
    onAction: (ReportsHubAction) -> Unit,
    onNavigateToAthlete: (String) -> Unit,
    onNavigateToTest: (String, String) -> Unit,
    onResumeTesting: (String, String?, String?, List<String>?) -> Unit,
    onOpenReadingResults: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tabTitles = listOf("Athlete Profile", "Event Report")

    Column(modifier = modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            tabTitles.forEachIndexed { index, title ->
                AppFilterChip(
                    label = title,
                    isSelected = selectedTab == index,
                    onClick = { onTabSelected(index) }
                )
            }
        }

        if (uiState.showNormsCard) {
            ReadingResultsCard(
                onClick = onOpenReadingResults,
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 8.dp)
            )
        }

        if (uiState.showSampleDataBanner) {
            SampleDataBanner(
                onHideClick = { onAction(ReportsHubAction.HideSampleData) },
                onDismissClick = { onAction(ReportsHubAction.DismissSampleBanner) },
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 8.dp)
            )
        }

        when (selectedTab) {
            0 -> AthleteProfileTab(uiState = uiState, onAction = onAction, onNavigateToTest = onNavigateToTest)
            1 -> EventReportTab(
                uiState = uiState,
                onAction = onAction,
                onNavigateToAthlete = onNavigateToAthlete,
                onResumeTesting = onResumeTesting
            )
        }
    }
}

@Composable
private fun AthleteProfileTab(
    uiState: ReportsHubUiState,
    onAction: (ReportsHubAction) -> Unit,
    onNavigateToTest: (String, String) -> Unit
) {
    val data = uiState.homeData

    if (uiState.isLoadingHome) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        return
    }

    val allAthletes = uiState.athleteRoster.ifEmpty { data?.allAthletes ?: emptyList() }

    if (allAthletes.isEmpty()) {
        EmptyState(
            icon = "👤",
            title = "No Athletes Yet",
            subtitle = "Register athletes or add them to a group using the Roster tab to see their performance profiles here."
        )
        return
    }

    Column(modifier = Modifier.fillMaxSize()) {
        if (uiState.selectedAthleteId == null) {
            Box(modifier = Modifier.padding(16.dp)) {
                AthletePickerRow(
                    athletes = allAthletes,
                    selectedId = uiState.selectedAthleteId,
                    athleteData = null,
                    onSelect = { onAction(ReportsHubAction.SelectAthlete(it)) }
                )
            }
        }

        if (uiState.selectedAthleteId != null && uiState.athleteData != null) {
            val athleteState = AthleteDashboardUiState(
                data = uiState.athleteData,
                radarData = uiState.athleteRadarData,
                radarTimeline = uiState.athleteRadarTimeline,
                isLoading = false,
                errorMessage = uiState.errorMessage,
                isExporting = uiState.isExporting
            )
            val tourController = LocalTourController.current
            val tourStep = tourController?.state?.takeIf { it.isActive }?.currentStep
            Box(Modifier.fillMaxSize()) {
                AthleteBody(
                    uiState = athleteState,
                    padding = PaddingValues(0.dp),
                    radarModifier = Modifier.tourTarget(TourTargetId.REPORTS_ATHLETE_RADAR),
                    breakdownModifier = Modifier.tourTarget(TourTargetId.REPORTS_TEST_BREAKDOWN),
                    scrollTo = when (tourStep) {
                        TourStep.READ_ZONES -> com.vamshi.field.ui.athlete.AthleteBodyScrollTarget.RADAR
                        TourStep.TAP_TEST_ROW -> com.vamshi.field.ui.athlete.AthleteBodyScrollTarget.BREAKDOWN
                        else -> null
                    },
                    onAction = { action ->
                        when (action) {
                            is com.vamshi.field.ui.athlete.AthleteDashboardAction.OnStartQuickTest -> {
                                onAction(ReportsHubAction.OnStartQuickTest(uiState.selectedAthleteId, action.testIds))
                            }
                            is com.vamshi.field.ui.athlete.AthleteDashboardAction.OnNavigateToTest -> {
                                val athleteId = uiState.selectedAthleteId
                                // On the tour's breakdown step the tour opens the test itself.
                                if (tourController?.onTargetTapped(TourTargetId.REPORTS_TEST_ROW, action.testId) == true) {
                                    Unit
                                } else if (!athleteId.isNullOrBlank() && action.testId.isNotBlank()) {
                                    onNavigateToTest(athleteId, action.testId)
                                }
                            }
                            is com.vamshi.field.ui.athlete.AthleteDashboardAction.OnExportCsv -> {
                                onAction(ReportsHubAction.ExportAthleteCsv)
                            }
                            is com.vamshi.field.ui.athlete.AthleteDashboardAction.OnDismissError -> {
                                onAction(ReportsHubAction.DismissError)
                            }
                            is com.vamshi.field.ui.athlete.AthleteDashboardAction.OnTimelineScrub -> {
                                onAction(ReportsHubAction.OnTimelineScrub(action.index))
                            }
                            is com.vamshi.field.ui.athlete.AthleteDashboardAction.OnTimelinePlayPause -> {
                                onAction(ReportsHubAction.OnTimelinePlayPause)
                            }
                            is com.vamshi.field.ui.athlete.AthleteDashboardAction.OnGhostModeChange -> {
                                onAction(ReportsHubAction.OnGhostModeChange(action.mode))
                            }
                            else -> {}
                        }
                    },
                    headerContent = {
                        Column {
                            if (uiState.isLoadingAthlete) {
                                androidx.compose.material3.LinearProgressIndicator(
                                    modifier = Modifier.fillMaxWidth().height(3.dp),
                                    color = SportOrange
                                )
                            }
                            AthletePickerRow(
                                athletes = allAthletes,
                                selectedId = uiState.selectedAthleteId,
                                athleteData = uiState.athleteData,
                                onSelect = { onAction(ReportsHubAction.SelectAthlete(it)) }
                            )
                        }
                    }
                )
            }
        } else if (uiState.isLoadingAthlete) {
            Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
        } else {
            Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                Text("Tap an athlete above to view their profile.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun EventReportTab(
    uiState: ReportsHubUiState,
    onAction: (ReportsHubAction) -> Unit,
    onNavigateToAthlete: (String) -> Unit,
    onResumeTesting: (String, String?, String?, List<String>?) -> Unit
) {
    val data = uiState.homeData

    if (uiState.isLoadingHome) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        return
    }

    // Only show sessions that are associated with a group, as Event Report requires a leaderboard
    val sessions = data?.recentSessions?.filter { it.groupId != null } ?: emptyList()
    if (sessions.isEmpty()) {
        EmptyState(
            icon = "📋",
            title = "No Testing Events",
            subtitle = "Create a testing event from the Home screen, record results, and they'll appear here for analysis."
        )
        return
    }

    Column(modifier = Modifier.fillMaxSize()) {
        if (uiState.selectedEventId == null) {
            Box(modifier = Modifier.padding(16.dp)) {
                EventPickerRow(
                    sessions = sessions,
                    selectedEventId = uiState.selectedEventId,
                    eventData = null,
                    onSelect = { row ->
                        val gid = row.groupId ?: return@EventPickerRow
                        onAction(ReportsHubAction.SelectEvent(row.event.id, gid))
                    }
                )
            }
        }

        if (uiState.selectedEventId != null && uiState.eventData != null) {
            val sessionState = SessionReportUiState(
                data = uiState.eventData,
                selectedTestId = uiState.selectedEventTestId,
                isSwitcherOpen = uiState.isSwitcherOpen,
                isLoading = false,
                isExporting = uiState.isExporting,
                errorMessage = uiState.errorMessage,
                showDeleteDialog = uiState.showDeleteDialog,
                isDeleted = uiState.isEventDeleted
            )
            SessionReportBody(
                uiState = sessionState,
                padding = PaddingValues(0.dp),
                onAction = { sessionAction ->
                    when (sessionAction) {
                        is com.vamshi.field.ui.session.SessionReportAction.OnSelectTest -> onAction(ReportsHubAction.SelectEventTest(sessionAction.testId))
                        is com.vamshi.field.ui.session.SessionReportAction.OnOpenSwitcher -> onAction(ReportsHubAction.OnOpenSwitcher)
                        is com.vamshi.field.ui.session.SessionReportAction.OnNavigateToAthlete -> onNavigateToAthlete(sessionAction.individualId)
                        is com.vamshi.field.ui.session.SessionReportAction.OnResumeTesting -> {
                            val eventId = uiState.selectedEventId
                            val groupId = uiState.selectedEventGroupId ?: uiState.eventData?.group?.id
                            val allRows = uiState.eventData?.leaderboardByTest?.values?.flatten().orEmpty() + uiState.eventData?.absentByTest?.values?.flatten().orEmpty()
                            val athleteId = allRows.firstOrNull()?.individualId
                            val testIds = uiState.eventData?.tests?.map { it.id }
                            onResumeTesting(eventId, groupId, athleteId, testIds)
                        }
                        else -> {}
                    }
                },
                headerContent = {
                    Column {
                        if (uiState.isLoadingEvent) {
                            androidx.compose.material3.LinearProgressIndicator(
                                modifier = Modifier.fillMaxWidth().height(3.dp),
                                color = SportOrange
                            )
                        }
                        EventPickerRow(
                            sessions = sessions,
                            selectedEventId = uiState.selectedEventId,
                            eventData = uiState.eventData,
                            onSelect = { row ->
                                val gid = row.groupId ?: return@EventPickerRow
                                onAction(ReportsHubAction.SelectEvent(row.event.id, gid))
                            },
                            onEdit = {
                                val eventId = uiState.selectedEventId ?: return@EventPickerRow
                                onResumeTesting(eventId, uiState.selectedEventGroupId ?: uiState.eventData?.group?.id, null, null)
                            }
                        )
                    }
                }
            )
        } else if (uiState.isLoadingEvent) {
            Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
        } else if (uiState.selectedEventId != null && uiState.eventData == null) {
            Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                Text("Unable to load report for the selected event.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        } else {
            Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                Text("Select an event above to view the report.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AthletePickerRow(
    athletes: List<Pair<String, String>>,
    selectedId: String?,
    athleteData: com.vamshi.field.domain.model.reports.AthleteDashboardData?,
    onSelect: (String) -> Unit
) {
    var showSheet by remember { mutableStateOf(false) }
    val selectedName = athletes.firstOrNull { it.first == selectedId }?.second ?: "Select Athlete"

    Surface(
        modifier = Modifier.fillMaxWidth().clickable { showSheet = true },
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        shadowElevation = 2.dp,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Default.Person, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(selectedName, modifier = Modifier.weight(1f, fill = false), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    if (selectedId != null && DemoDataIds.isSampleAthlete(selectedId)) {
                        Spacer(Modifier.width(8.dp))
                        SampleBadge()
                    }
                    if (athleteData != null && (athleteData.athlete.medicalAlert != null || athleteData.athlete.isRestricted)) {
                        Spacer(Modifier.width(8.dp))
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.errorContainer
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    Icons.Default.Warning,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.size(12.dp)
                                )
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    text = athleteData.athlete.medicalAlert ?: "Restricted",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
                if (athleteData != null) {
                    Text(
                        text = com.vamshi.field.ui.report.components.lastEventSummary(
                            athleteData.athleteSessionAvgPctile,
                            athleteData.sessionTestCount
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                    )
                }
            }
            Icon(Icons.Default.ArrowDropDown, contentDescription = "Change")
        }
    }

    if (showSheet) {
        ModalBottomSheet(onDismissRequest = { showSheet = false }) {
            var searchQuery by remember { mutableStateOf("") }
            val filteredAthletes = remember(searchQuery, athletes) {
                if (searchQuery.isBlank()) athletes
                else athletes.filter { it.second.contains(searchQuery, ignoreCase = true) }
            }

            Column(modifier = Modifier.fillMaxWidth().padding(bottom = 32.dp)) {
                Text(
                    "Select Athlete",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 16.dp)
                )

                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp)
                        .height(56.dp),
                    placeholder = { Text("Search athletes...", color = MaterialTheme.colorScheme.onSurfaceVariant) },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant) },
                    shape = RoundedCornerShape(16.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                        focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                        unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
                        focusedBorderColor = MaterialTheme.colorScheme.primary,
                        unfocusedPlaceholderColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        focusedPlaceholderColor = MaterialTheme.colorScheme.onSurfaceVariant
                    ),
                    singleLine = true
                )

                Spacer(Modifier.height(16.dp))

                if (filteredAthletes.isEmpty()) {
                    Box(
                        modifier = Modifier.fillMaxWidth().padding(32.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            "No athletes found matching \"$searchQuery\"",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                    }
                } else {
                    LazyColumn(modifier = Modifier.weight(1f, fill = false)) {
                        items(filteredAthletes, key = { it.first }) { (id, name) ->
                            ListItem(
                                headlineContent = {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(name, modifier = Modifier.weight(1f, fill = false), fontWeight = if (id == selectedId) FontWeight.Bold else FontWeight.Normal)
                                        if (DemoDataIds.isSampleAthlete(id)) {
                                            Spacer(Modifier.width(8.dp))
                                            SampleBadge()
                                        }
                                    }
                                },
                                modifier = Modifier.clickable {
                                    onSelect(id)
                                    showSheet = false
                                },
                                trailingContent = {
                                    if (id == selectedId) {
                                        Icon(Icons.Default.Check, contentDescription = "Selected", tint = SportOrange)
                                    }
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EventPickerRow(
    sessions: List<RecentSessionRow>,
    selectedEventId: String?,
    eventData: com.vamshi.field.domain.model.reports.SessionReportData?,
    onSelect: (RecentSessionRow) -> Unit,
    // Opens the event's testing grid, where tapping a filled cell edits that score.
    // Null hides the pencil (the picker shown before any event is loaded).
    onEdit: (() -> Unit)? = null
) {
    val df = remember { SimpleDateFormat("MMM d, yyyy", Locale.getDefault()) }
    var showSheet by remember { mutableStateOf(false) }
    val selectedRow = sessions.firstOrNull { it.event.id == selectedEventId }
    val displayText = selectedRow?.event?.name ?: "Select Testing Event"
    
    val subtitleText = if (eventData != null) {
        val dateStr = df.format(Date(eventData.event.date))
        val testCount = eventData.tests.size
        val flaggedCount = eventData.leaderboardByTest.values.flatten().count { it.flagged } + 
                           eventData.absentByTest.values.flatten().count { it.flagged }
        
        "$dateStr • $testCount Tests" + if (flaggedCount > 0) " • $flaggedCount Flagged" else ""
    } else {
        selectedRow?.let { "${it.groupName ?: ""} · ${df.format(Date(it.event.date))}" } ?: "Select an event to view report"
    }

    Surface(
        modifier = Modifier.fillMaxWidth().clickable { showSheet = true },
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        shadowElevation = 2.dp,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Default.Event, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        displayText,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (selectedRow != null && selectedRow.isSample()) {
                        Spacer(Modifier.width(8.dp))
                        SampleBadge()
                    }
                }
                Text(subtitleText, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (onEdit != null) {
                // Its own touch target: the pencil edits, the rest of the card opens the picker.
                IconButton(
                    onClick = onEdit,
                    colors = IconButtonDefaults.iconButtonColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                ) {
                    Icon(Icons.Default.Edit, contentDescription = "Edit results")
                }
                Spacer(Modifier.width(4.dp))
            }
            Icon(Icons.Default.ArrowDropDown, contentDescription = "Change")
        }
    }

    if (showSheet) {
        ModalBottomSheet(onDismissRequest = { showSheet = false }) {
            Column(modifier = Modifier.fillMaxWidth().padding(bottom = 32.dp)) {
                Text(
                    "Select Testing Event",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 16.dp)
                )
                LazyColumn {
                    items(sessions, key = { it.event.id }) { row ->
                        val isSelected = row.event.id == selectedEventId
                        ListItem(
                            headlineContent = {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(row.event.name, modifier = Modifier.weight(1f, fill = false), fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal)
                                    if (row.isSample()) {
                                        Spacer(Modifier.width(8.dp))
                                        SampleBadge()
                                    }
                                }
                            },
                            supportingContent = { Text("${row.groupName ?: ""} · ${df.format(Date(row.event.date))}") },
                            modifier = Modifier.clickable {
                                onSelect(row)
                                showSheet = false
                            },
                            trailingContent = {
                                if (isSelected) {
                                    Icon(Icons.Default.Check, contentDescription = "Selected", tint = SportOrange)
                                }
                            }
                        )
                    }
                }
            }
        }
    }
}

/** A benchmark event or practice on a sample group. Event Report lists group events only. */
private fun RecentSessionRow.isSample(): Boolean =
    DemoDataIds.isPreloadedEvent(event.id) || DemoDataIds.isSampleGroup(groupId)

@Composable
private fun EmptyState(icon: String, title: String, subtitle: String) {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp),
            modifier = Modifier.padding(32.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(80.dp)
                    .background(MaterialTheme.colorScheme.primaryContainer, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Text(icon, style = MaterialTheme.typography.displayMedium)
            }
            Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.Center)
            Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
        }
    }
}

/**
 * First-visit reminder under the tabs that the zones are a guide (see
 * [ReportsHubUiState.showNormsCard]). The full explanation is on [ReadingResultsScreen], also
 * reachable from the header's info button.
 */
@Composable
private fun ReadingResultsCard(onClick: () -> Unit, modifier: Modifier = Modifier) {
    androidx.compose.material3.Surface(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.primaryContainer,
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Outlined.Info,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.size(20.dp)
            )
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    "Norms are a guide, not a prescription",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
                Text(
                    "Your knowledge of the athlete comes first",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                )
            }
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onPrimaryContainer
            )
        }
    }
}
