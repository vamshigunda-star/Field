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
import com.vamshi.field.ui.tour.TourStep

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

    // Tour step 2: show the Groups tab with the sample squad open, so its members are visible.
    val tourController = LocalTourController.current
    val onSquadsStep = tourController?.state?.let { it.isActive && it.currentStep == TourStep.SQUADS } == true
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
                    uiState.currentTab == RosterTab.ATHLETES -> AthleteTabContent(uiState, onAction)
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
                        onAddToGroup = { onAction(RosterAction.OnShowAddToGroupDialog) }
                    )
                }
            }
        }
    }
}

