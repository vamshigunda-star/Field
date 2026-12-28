package com.vamshi.field.ui.roster

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import com.vamshi.field.ui.components.FieldOutlinedButton
import com.vamshi.field.ui.util.countOf
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.adaptive.ExperimentalMaterial3AdaptiveApi
import androidx.compose.material3.adaptive.layout.AnimatedPane
import androidx.compose.material3.adaptive.layout.ListDetailPaneScaffoldRole
import androidx.compose.material3.adaptive.navigation.NavigableListDetailPaneScaffold
import androidx.compose.material3.adaptive.navigation.rememberListDetailPaneScaffoldNavigator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.vamshi.field.ui.athlete.AthleteDashboardScreen
import com.vamshi.field.ui.components.AppTopBar
import com.vamshi.field.ui.components.FieldLoadingState
import androidx.compose.material3.adaptive.currentWindowAdaptiveInfo
import androidx.compose.material3.adaptive.layout.PaneScaffoldDirective
import androidx.compose.material3.adaptive.layout.calculatePaneScaffoldDirective
import com.vamshi.field.ui.tour.LocalTourController
import com.vamshi.field.ui.tour.TourSignal
import com.vamshi.field.ui.tour.TourStep
import com.vamshi.field.ui.tour.TourTargetId
import com.vamshi.field.ui.tour.tourTarget
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue

@OptIn(ExperimentalMaterial3AdaptiveApi::class)
@Composable
fun RosterScreen(
    showNavigationIcon: Boolean,
    onNavigateBack: () -> Unit,
    onNavigateToAthleteReport: (String) -> Unit, // no longer invoked for athlete clicks
    onNavigateToTest: (String, String, String?) -> Unit,
    onStartQuickTest: (athleteId: String, testIds: List<String>) -> Unit,
    onNavigateToImportCsv: () -> Unit,
    onNavigateToGroup: (groupId: String) -> Unit = {},
    importSummary: String? = null,
    onImportSummaryConsumed: () -> Unit = {},
    viewModel: RosterViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsState()

    // The CSV import pops back here with its summary; report it in the roster's own snackbar.
    LaunchedEffect(importSummary) {
        importSummary?.let { summary ->
            viewModel.onAction(RosterAction.OnShowUserMessage(summary))
            onImportSummaryConsumed()
        }
    }
    // adaptive 1.3 auto-focuses the destination pane on every navigation. Back from the athlete
    // detail that lands on the list's first focusable, the search field, and pops the keyboard
    // over the bottom nav. Same directive as the default, minus the auto-focus.
    val defaultDirective = calculatePaneScaffoldDirective(currentWindowAdaptiveInfo())
    val navigator = rememberListDetailPaneScaffoldNavigator<Any>(
        scaffoldDirective = PaneScaffoldDirective(
            maxHorizontalPartitions = defaultDirective.maxHorizontalPartitions,
            horizontalPartitionSpacerSize = defaultDirective.horizontalPartitionSpacerSize,
            maxVerticalPartitions = defaultDirective.maxVerticalPartitions,
            verticalPartitionSpacerSize = defaultDirective.verticalPartitionSpacerSize,
            defaultPanePreferredWidth = defaultDirective.defaultPanePreferredWidth,
            defaultPanePreferredHeight = defaultDirective.defaultPanePreferredHeight,
            excludedBounds = defaultDirective.excludedBounds,
            shouldAutoFocusCurrentDestination = false
        )
    )
    val scope = rememberCoroutineScope()

    // The tour's Roster chapter: the athlete steps (add, tick, add to group) on the Athletes tab,
    // then the Groups tab with the sample squad open so its members are visible.
    val tourController = LocalTourController.current
    val tourStep = tourController?.state?.takeIf { it.isActive }?.currentStep
    val onSquadsStep = tourStep == TourStep.SQUADS
    val onAthleteStep = tourStep == TourStep.ADD_ATHLETE || tourStep == TourStep.SELECT_ATHLETE ||
        tourStep == TourStep.ADD_TO_GROUP
    val tourAthleteId = if (onAthleteStep) uiState.filteredAthletes.firstOrNull()?.id else null
    // True while the selection on screen is one the tour made, so it is cleared when the tour moves
    // on or ends. Saved: the tour itself survives rotation.
    var tourOwnsSelection by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(onAthleteStep) {
        if (onAthleteStep && uiState.currentTab != RosterTab.ATHLETES) {
            viewModel.onAction(RosterAction.OnTabSelected(RosterTab.ATHLETES))
        }
    }
    LaunchedEffect(tourStep, tourAthleteId) {
        val selected = viewModel.uiState.value.selectedAthleteIds
        when (tourStep) {
            // Selecting hides the + button, and the tick step must start from an empty selection.
            TourStep.ADD_ATHLETE -> {
                if (selected.isNotEmpty()) viewModel.onAction(RosterAction.OnClearAthleteSelection)
                tourOwnsSelection = false
            }
            TourStep.SELECT_ATHLETE -> {
                if (selected.isNotEmpty()) viewModel.onAction(RosterAction.OnClearAthleteSelection)
                tourOwnsSelection = true
                // The coach's tick moves the tour on.
                viewModel.uiState.first { it.selectedAthleteIds.isNotEmpty() }
                tourController?.onSignal(TourSignal.AthleteSelected)
            }
            // Coming back from Squads: show the bar again with the athlete the coach ticked.
            TourStep.ADD_TO_GROUP -> if (selected.isEmpty() && tourAthleteId != null) {
                viewModel.onAction(RosterAction.OnToggleAthleteSelection(tourAthleteId))
                tourOwnsSelection = true
            }
            else -> if (tourOwnsSelection) {
                viewModel.onAction(RosterAction.OnClearAthleteSelection)
                tourOwnsSelection = false
            }
        }
    }
    // The tour can leave Roster from an athlete step (Home, or skipping from the bottom bar).
    DisposableEffect(Unit) {
        onDispose {
            if (tourOwnsSelection) {
                viewModel.onAction(RosterAction.OnClearAthleteSelection)
                tourOwnsSelection = false
            }
        }
    }
    val tourGroupId = if (onSquadsStep) {
        val preferred = tourController?.state?.demoTargets?.groupId
        uiState.filteredGroups.firstOrNull { it.id == preferred }?.id ?: uiState.filteredGroups.firstOrNull()?.id
    } else null
    LaunchedEffect(onSquadsStep) {
        if (onSquadsStep && uiState.currentTab != RosterTab.GROUPS) {
            viewModel.onAction(RosterAction.OnTabSelected(RosterTab.GROUPS))
        }
    }
    LaunchedEffect(onSquadsStep, tourGroupId) {
        // Expand only — toggling an already-open card would close it.
        if (tourGroupId != null && tourGroupId !in viewModel.uiState.value.expandedGroupIds) {
            viewModel.onAction(RosterAction.OnToggleGroupExpansion(tourGroupId))
        }
    }

    BackHandler(navigator.canNavigateBack()) {
        scope.launch { navigator.navigateBack() }
    }

    NavigableListDetailPaneScaffold(
        navigator = navigator,
        listPane = {
            AnimatedPane {
                RosterContent(
                    uiState = uiState,
                    showNavigationIcon = showNavigationIcon,
                    tourGroupId = tourGroupId,
                    tourAthleteId = tourAthleteId,
                    onAction = { action ->
                        when (action) {
                            is RosterAction.OnNavigateBack -> {
                                if (navigator.canNavigateBack()) {
                                    scope.launch { navigator.navigateBack() }
                                } else {
                                    onNavigateBack()
                                }
                            }
                            is RosterAction.OnNavigateToAthleteReport ->
                                scope.launch { navigator.navigateTo(ListDetailPaneScaffoldRole.Detail, action.individualId as Any) }
                            is RosterAction.OnUploadCsv -> onNavigateToImportCsv()
                            is RosterAction.OnOpenGroup -> onNavigateToGroup(action.groupId)
                            else -> viewModel.onAction(action)
                        }
                    }
                )

                RosterDialogs(uiState = uiState, onAction = { action ->
                    when (action) {
                        is RosterAction.OnNavigateToAthleteReport ->
                            scope.launch { navigator.navigateTo(ListDetailPaneScaffoldRole.Detail, action.individualId as Any) }
                        else -> viewModel.onAction(action)
                    }
                })
            }
        },
        detailPane = {
            AnimatedPane {
                val athleteId = navigator.currentDestination?.contentKey as? String
                if (athleteId != null) {
                    AthleteDashboardScreen(
                        athleteId = athleteId,
                        contextSessionId = null,
                        onNavigateBack = { scope.launch { navigator.navigateBack() } },
                        onNavigateToTest = onNavigateToTest,
                        onStartQuickTest = onStartQuickTest
                    )
                } else {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text("Select an item to view details", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RosterContent(
    uiState: RosterUiState,
    showNavigationIcon: Boolean = true,
    /** The group the app tour spotlights (step 2), or null when no tour is on that step. */
    tourGroupId: String? = null,
    /** The athlete whose checkbox the app tour spotlights, or null when no tour step needs it. */
    tourAthleteId: String? = null,
    onAction: (RosterAction) -> Unit
) {
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(uiState.userMessage) {
        uiState.userMessage?.let { msg ->
            snackbarHostState.showSnackbar(
                message = msg,
                duration = SnackbarDuration.Short,
                withDismissAction = true
            )
            onAction(RosterAction.OnDismissUserMessage)
        }
    }

    LaunchedEffect(uiState.errorMessage) {
        uiState.errorMessage?.let { error ->
            snackbarHostState.showSnackbar(
                message = error,
                duration = SnackbarDuration.Short,
                withDismissAction = true
            )
            onAction(RosterAction.OnDismissError)
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            AppTopBar(
                title = "Roster",
                navigationIcon = {
                    if (showNavigationIcon) {
                        IconButton(onClick = { onAction(RosterAction.OnNavigateBack) }) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                        }
                    }
                },
                actions = {
                    FieldOutlinedButton(
                        onClick = { onAction(RosterAction.OnUploadCsv) },
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        modifier = Modifier.padding(end = 8.dp)
                    ) {
                        Icon(Icons.Default.UploadFile, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Upload a CSV")
                    }
                }
            )
        },
        floatingActionButton = {
            if (uiState.selectedAthleteIds.isEmpty()) {
                FloatingActionButton(
                    modifier = Modifier.tourTarget(TourTargetId.ROSTER_ADD_ATHLETE),
                    onClick = {
                        if (uiState.currentTab == RosterTab.ATHLETES) {
                            onAction(RosterAction.OnShowRegisterAthleteDialog)
                        } else {
                            onAction(RosterAction.OnShowAddGroupDialog)
                        }
                    },
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = Color.White,
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Icon(Icons.Default.Add, contentDescription = "Add")
                }
            }
        }
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
        ) {
            RosterTabRow(
                currentTab = uiState.currentTab,
                onTabSelected = { onAction(RosterAction.OnTabSelected(it)) },
                athleteCount = uiState.allAthletes.size,
                groupCount = uiState.groups.size
            )

            Box(modifier = Modifier.weight(1f)) {
                when {
                    uiState.isLoading -> FieldLoadingState()
                    uiState.errorMessage != null && uiState.allAthletes.isEmpty() -> ErrorState(
                        message = uiState.errorMessage,
                        onDismiss = { onAction(RosterAction.OnDismissError) }
                    )
                    uiState.currentTab == RosterTab.ATHLETES -> AthleteTabContent(uiState, onAction, tourAthleteId)
                    uiState.currentTab == RosterTab.GROUPS -> GroupsTabContent(uiState, onAction, tourGroupId)
                }
                
                // Contextual Action Bar
                this@Column.AnimatedVisibility(
                    visible = uiState.selectedAthleteIds.isNotEmpty(),
                    enter = slideInVertically(initialOffsetY = { it }) + fadeIn(),
                    exit = slideOutVertically(targetOffsetY = { it }) + fadeOut(),
                    modifier = Modifier.align(Alignment.BottomCenter).padding(16.dp)
                ) {
                    ContextualActionBar(
                        selectedCount = uiState.selectedAthleteIds.size,
                        onAddToGroup = { onAction(RosterAction.OnShowAddToGroupDialog) },
                        modifier = Modifier.tourTarget(TourTargetId.ROSTER_ADD_TO_GROUP)
                    )
                }
            }
        }
    }
}

