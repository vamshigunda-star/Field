package com.vamshi.field.ui.navigation

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.navArgument
import com.vamshi.field.ui.athlete.AthleteDashboardScreen
import com.vamshi.field.ui.athlete.AthleteTestDetailScreen
import com.vamshi.field.ui.auth.AuthGateState
import com.vamshi.field.ui.auth.AuthGateViewModel
import com.vamshi.field.ui.auth.onboarding.OnboardingScreen
import com.vamshi.field.ui.auth.restore.RestoreBackupScreen
import com.vamshi.field.ui.auth.welcome.WelcomeScreen
import com.vamshi.field.ui.customtest.CustomTestScreen
import com.vamshi.field.ui.dashboard.DashboardScreen
import com.vamshi.field.ui.history.EventHistoryScreen
import com.vamshi.field.ui.groupoverview.GroupOverviewScreen
import com.vamshi.field.ui.help.HowToUseScreen
import com.vamshi.field.ui.leaderboard.LeaderboardScreen
import com.vamshi.field.ui.quicktest.QuickTestScreen
import com.vamshi.field.ui.recommendations.RecommendationsScreen
import com.vamshi.field.ui.report.ReadingResultsScreen
import com.vamshi.field.ui.report.ReportScreen
import com.vamshi.field.ui.roster.GroupDetailsScreen
import com.vamshi.field.ui.roster.ImportAthletesScreen
import com.vamshi.field.ui.roster.RosterScreen
import com.vamshi.field.ui.session.SessionReportScreen
import com.vamshi.field.ui.settings.SettingsScreen
import com.vamshi.field.ui.testing.CreateEventScreen
import com.vamshi.field.ui.testing.TestingGridScreen
import com.vamshi.field.ui.testing.stopwatch.StopwatchScreen
import com.vamshi.field.ui.testlibrary.TestLibraryScreen
import com.vamshi.field.ui.tour.LocalTourController
import com.vamshi.field.ui.tour.TourNavRequest

private const val OPEN_EVENT_ID = "open_event_id"
private const val OPEN_EVENT_GROUP_ID = "open_event_group_id"
private const val OPEN_ATHLETE_ID = "open_athlete_id"
/** The CSV import's one-line summary, handed back to the screen that opened it. */
private const val IMPORT_SUMMARY = "import_summary"

private val MainTabRoutes = setOf(
    Screen.Dashboard.route,
    Screen.Roster.route,
    Screen.TestLibrary.route,
    Screen.Report.route
)

@Composable
fun ALearningNavGraph(navController: NavHostController, modifier: Modifier = Modifier) {
    val authGateViewModel: AuthGateViewModel = hiltViewModel()
    val authGateState by authGateViewModel.state.collectAsState()
    val tourController = LocalTourController.current
    // From How to use Field or Settings: go Home, which starts the tour once its data is loaded.
    val startTourFromAnywhere: () -> Unit = {
        tourController?.requestStart()
        navController.navigateToTab(Screen.Dashboard.route)
    }

    // While the auth gate is resolving, show a full-screen spinner so we never
    // briefly flash the wrong destination.
    if (authGateState == AuthGateState.Loading) {
        Box(
            modifier = modifier.fillMaxSize(),
            contentAlignment = Alignment.Center
        ) {
            // Labelled rather than a bare spinner: a cold start can take several seconds on
            // first launch while the catalog seeds, and an unlabelled indicator reads as a hang.
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                CircularProgressIndicator()
                Spacer(modifier = Modifier.height(16.dp))
                Text(
                    text = "Loading your roster…",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        return
    }

    val startDestination = when (authGateState) {
        AuthGateState.Authenticated -> Screen.Dashboard.route
        AuthGateState.FirstLaunch -> Screen.Welcome.route
        AuthGateState.NoAccount -> Screen.Onboarding.route
        AuthGateState.Loading -> Screen.Onboarding.route // unreachable — handled above
    }

    NavHost(
        navController = navController,
        startDestination = startDestination,
        modifier = modifier,
        enterTransition = {
            if (initialState.destination.route in MainTabRoutes && targetState.destination.route in MainTabRoutes) {
                fadeIn(animationSpec = tween(180))
            } else {
                slideInHorizontally(animationSpec = tween(220, easing = FastOutSlowInEasing)) { fullWidth -> fullWidth / 4 } + fadeIn(animationSpec = tween(220))
            }
        },
        exitTransition = {
            if (initialState.destination.route in MainTabRoutes && targetState.destination.route in MainTabRoutes) {
                fadeOut(animationSpec = tween(180))
            } else {
                slideOutHorizontally(animationSpec = tween(220, easing = FastOutSlowInEasing)) { fullWidth -> -fullWidth / 4 } + fadeOut(animationSpec = tween(220))
            }
        },
        popEnterTransition = {
            if (initialState.destination.route in MainTabRoutes && targetState.destination.route in MainTabRoutes) {
                fadeIn(animationSpec = tween(180))
            } else {
                slideInHorizontally(animationSpec = tween(220, easing = FastOutSlowInEasing)) { fullWidth -> -fullWidth / 4 } + fadeIn(animationSpec = tween(220))
            }
        },
        popExitTransition = {
            if (initialState.destination.route in MainTabRoutes && targetState.destination.route in MainTabRoutes) {
                fadeOut(animationSpec = tween(180))
            } else {
                slideOutHorizontally(animationSpec = tween(220, easing = FastOutSlowInEasing)) { fullWidth -> fullWidth / 4 } + fadeOut(animationSpec = tween(220))
            }
        }
    ) {
        // ───── Auth screens ─────

        composable(Screen.Welcome.route) {
            WelcomeScreen(
                onGetStarted = {
                    // The introduction is recorded as seen, so Back from Onboarding leaves the
                    // app rather than returning to it.
                    navController.navigate(Screen.Onboarding.route) {
                        popUpTo(Screen.Welcome.route) { inclusive = true }
                    }
                }
            )
        }

        composable(Screen.Onboarding.route) {

            OnboardingScreen(
                onOnboardingSuccess = {
                    navController.navigate(Screen.Dashboard.route) {
                        popUpTo(0) { inclusive = true }
                    }
                },
                onNavigateToRestore = {
                    navController.navigate(Screen.RestoreBackup.route)
                }
            )
        }

        composable(Screen.RestoreBackup.route) {

            RestoreBackupScreen(
                onNavigateBack = { navController.popBackStack() },
                onRestoreSuccess = {
                    navController.navigate(Screen.Dashboard.route) {
                        popUpTo(0) { inclusive = true }
                    }
                }
            )
        }

        // ───── Main app screens ─────

        composable(Screen.Dashboard.route) {

            DashboardScreen(
                onNavigateToRoster = { navController.navigateToTab(BottomNavItem.Roster.route) },
                onNavigateToTestLibrary = { navController.navigateToTab(Screen.TestLibrary.route) },
                onNavigateToCreateEvent = { navController.navigate(Screen.CreateEvent.createRoute()) },
                onNavigateToRecommendations = { navController.navigate(Screen.Recommendations.route) },
                onNavigateToQuickTest = { navController.navigate(Screen.QuickTest.createRoute()) },
                onNavigateToIndividualTest = { navController.navigate(Screen.QuickTest.createRoute(mode = "individual")) },
                onNavigateToLeaderboard = { eventId, groupId, mode ->
                    navController.navigate(Screen.Leaderboard.createRoute(eventId, groupId, mode))
                },
                onNavigateToSettings = { navController.navigate(Screen.Settings.route) },
                onNavigateToHowToUse = { navController.navigate(Screen.HowToUse.route) },
                onNavigateToHistory = { navController.navigate(Screen.EventHistory.route) },
                onNavigateToAthleteStats = { athleteId ->
                    // The Reports tab itself, so the bottom bar shows Reports and Back goes Home;
                    // the athlete rides along like the grid's OPEN_EVENT_ID hand-off.
                    navController.navigateToTab(Screen.Report.route)
                    navController.currentBackStackEntry?.savedStateHandle?.set(OPEN_ATHLETE_ID, athleteId)
                }
            )
        }

        composable(Screen.EventHistory.route) {
            EventHistoryScreen(
                onNavigateBack = { navController.popBackStack() },
                onOpenGroupEvent = { groupId, eventId ->
                    navController.navigate(Screen.SessionReport.createRoute(groupId, eventId))
                },
                onOpenSoloEvent = { athleteId, eventId ->
                    navController.navigate(Screen.AthleteDashboard.createRoute(athleteId, eventId))
                },
                onStartSession = { navController.navigate(Screen.CreateEvent.createRoute()) }
            )
        }

        composable(Screen.Roster.route) { entry ->
            val importSummary by entry.savedStateHandle
                .getStateFlow<String?>(IMPORT_SUMMARY, null).collectAsState()

            RosterScreen(
                showNavigationIcon = navController.rememberShowBack(entry),
                onNavigateBack = { navController.popBackStack() },
                onNavigateToAthleteReport = { athleteId ->
                    navController.navigate(Screen.AthleteDashboard.createRoute(athleteId))
                },
                onNavigateToTest = { aId, tId, cId ->
                    navController.navigate(Screen.AthleteTestDetail.createRoute(aId, tId, cId))
                },
                onStartQuickTest = { aId, testIds ->
                    navController.navigate(Screen.QuickTest.createRoute(aId, testIds))
                },
                onNavigateToImportCsv = {
                    navController.navigate(Screen.ImportAthletes.createRoute()) { launchSingleTop = true }
                },
                onNavigateToGroup = { groupId ->
                    navController.navigate(Screen.GroupDetails.createRoute(groupId)) { launchSingleTop = true }
                },
                importSummary = importSummary,
                onImportSummaryConsumed = { entry.savedStateHandle.remove<String>(IMPORT_SUMMARY) }
            )
        }

        composable(
            route = Screen.ImportAthletes.route,
            arguments = listOf(
                navArgument("groupId") { type = NavType.StringType; nullable = true; defaultValue = null }
            )
        ) {
            ImportAthletesScreen(
                onNavigateBack = { navController.popBackStack() },
                onImported = { summary ->
                    navController.previousBackStackEntry?.savedStateHandle?.set(IMPORT_SUMMARY, summary)
                    navController.popBackStack()
                }
            )
        }

        composable(
            route = Screen.GroupDetails.route,
            arguments = listOf(navArgument("groupId") { type = NavType.StringType })
        ) { entry ->
            val importSummary by entry.savedStateHandle
                .getStateFlow<String?>(IMPORT_SUMMARY, null).collectAsState()
            GroupDetailsScreen(
                onNavigateBack = { navController.popBackStack() },
                onUploadCsv = { groupId ->
                    navController.navigate(Screen.ImportAthletes.createRoute(groupId)) { launchSingleTop = true }
                },
                onStartTesting = { groupId ->
                    navController.navigate(Screen.CreateEvent.createRoute(groupId = groupId))
                },
                onViewReport = { groupId ->
                    navController.navigate(Screen.GroupOverview.createRoute(groupId))
                },
                onOpenAthlete = { athleteId ->
                    navController.navigate(Screen.AthleteDashboard.createRoute(athleteId))
                },
                importSummary = importSummary,
                onImportSummaryConsumed = { entry.savedStateHandle.remove<String>(IMPORT_SUMMARY) }
            )
        }



        composable(Screen.TestLibrary.route) { entry ->

            TestLibraryScreen(
                showNavigationIcon = navController.rememberShowBack(entry),
                onNavigateBack = { navController.popBackStack() },
                onNavigateToEditTest = { testId ->
                    navController.navigate(Screen.CustomTest.createRoute(testId))
                },
                onNavigateToCreateTest = {
                    navController.navigate(Screen.CustomTest.createRoute())
                },
                onStartGroupTesting = { testIds ->
                    navController.navigate(Screen.CreateEvent.createRoute(testIds = testIds)) {
                        launchSingleTop = true
                    }
                },
                onStartIndividualTest = { testIds ->
                    navController.navigate(Screen.QuickTest.createRoute(testIds = testIds, mode = "individual")) {
                        launchSingleTop = true
                    }
                }
            )
        }

        composable(
            route = Screen.CustomTest.route,
            arguments = listOf(
                navArgument("testId") { type = NavType.StringType; nullable = true; defaultValue = null }
            )
        ) {
            CustomTestScreen(
                onNavigateBack = { navController.popBackStack() },
                // The new test is already in the catalog by now, so drop the coach into the
                // library to see it rather than back onto the dashboard with no feedback.
                onTestSaved = {
                    navController.navigate(Screen.TestLibrary.route) {
                        popUpTo(Screen.CustomTest.route) { inclusive = true }
                        launchSingleTop = true
                    }
                }
            )
        }

        composable(Screen.Recommendations.route) {

            RecommendationsScreen(
                onNavigateBack = { navController.popBackStack() },
                onApplyAndContinue = { recommendationId ->
                    navController.navigate(Screen.CreateEvent.createRoute(recommendationId)) {
                        // A rapid double-tap on "Apply & Continue" must not push two
                        // CreateEvent instances onto the back stack.
                        launchSingleTop = true
                    }
                }
            )
        }

        composable(
            route = Screen.CreateEvent.route,
            arguments = listOf(
                navArgument("recommendationId") { type = NavType.StringType; nullable = true; defaultValue = null },
                navArgument("testIds") { type = NavType.StringType; nullable = true; defaultValue = null },
                navArgument("groupId") { type = NavType.StringType; nullable = true; defaultValue = null },
                navArgument("eventName") { type = NavType.StringType; nullable = true; defaultValue = null }
            ),
            enterTransition = { slideInHorizontally(animationSpec = tween(200, easing = FastOutSlowInEasing)) { fullWidth -> fullWidth / 4 } + fadeIn(animationSpec = tween(200)) },
            exitTransition = { slideOutHorizontally(animationSpec = tween(200, easing = FastOutSlowInEasing)) { fullWidth -> -fullWidth / 4 } + fadeOut(animationSpec = tween(200)) },
            popEnterTransition = { slideInHorizontally(animationSpec = tween(200, easing = FastOutSlowInEasing)) { fullWidth -> -fullWidth / 4 } + fadeIn(animationSpec = tween(200)) },
            popExitTransition = { slideOutHorizontally(animationSpec = tween(200, easing = FastOutSlowInEasing)) { fullWidth -> fullWidth / 4 } + fadeOut(animationSpec = tween(200)) }
        ) {

            CreateEventScreen(
                onNavigateBack = { navController.popBackStack() },
                onEventCreated = { eventId, groupId ->
                    navController.navigate(Screen.TestingGrid.createRoute(eventId, groupId)) {
                        popUpTo(Screen.Dashboard.route)
                    }
                }
            )
        }

        composable(
            route = Screen.QuickTest.route,
            arguments = listOf(
                navArgument("athleteId") { type = NavType.StringType; nullable = true; defaultValue = null },
                navArgument("testIds") { type = NavType.StringType; nullable = true; defaultValue = null },
                navArgument("eventId") { type = NavType.StringType; nullable = true; defaultValue = null },
                navArgument("mode") { type = NavType.StringType; nullable = true; defaultValue = null }
            )
        ) {
            QuickTestScreen(
                onNavigateBack = { navController.popBackStack() }
            )
        }

        // ───── Reports & Results layer ─────

        composable(Screen.ReadingResults.route) {
            ReadingResultsScreen(onNavigateBack = { navController.popBackStack() })
        }

        composable(Screen.Report.route) { entry ->
            // Set by the testing grid's "View Event Report" exit. Passed through this entry's
            // SavedStateHandle rather than a route argument, because "reports" is also the
            // bottom-nav identity and is compared literally.
            val openEventId by entry.savedStateHandle.getStateFlow<String?>(OPEN_EVENT_ID, null).collectAsState()
            val openEventGroupId by entry.savedStateHandle.getStateFlow<String?>(OPEN_EVENT_GROUP_ID, null).collectAsState()
            val openAthleteId by entry.savedStateHandle.getStateFlow<String?>(OPEN_ATHLETE_ID, null).collectAsState()

            ReportScreen(
                showNavigationIcon = navController.rememberShowBack(entry),
                openEventRequest = openEventId?.let { e -> openEventGroupId?.let { g -> e to g } },
                onOpenEventRequestConsumed = {
                    entry.savedStateHandle.remove<String>(OPEN_EVENT_ID)
                    entry.savedStateHandle.remove<String>(OPEN_EVENT_GROUP_ID)
                },
                openAthleteRequest = openAthleteId,
                onOpenAthleteRequestConsumed = { entry.savedStateHandle.remove<String>(OPEN_ATHLETE_ID) },
                onNavigateBack = { navController.popBackStack() },
                onOpenReadingResults = { navController.navigate(Screen.ReadingResults.route) },
                onNavigateToGroup = { groupId ->
                    navController.navigate(Screen.GroupOverview.createRoute(groupId))
                },
                onNavigateToSession = { groupId, sessionId ->
                    navController.navigate(Screen.SessionReport.createRoute(groupId, sessionId))
                },
                onNavigateToAthlete = { athleteId ->
                    navController.navigate(Screen.AthleteDashboard.createRoute(athleteId))
                },
                onNavigateToTest = { athleteId, testId ->
                    navController.navigate(Screen.AthleteTestDetail.createRoute(athleteId, testId, null))
                },
                onStartQuickTest = { athleteId, testIds ->
                    navController.navigate(Screen.QuickTest.createRoute(athleteId = athleteId, testIds = testIds))
                },
                onResumeTesting = { eventId, groupId, athleteId, testIds ->
                    if (groupId != null) {
                        navController.navigate(Screen.TestingGrid.createRoute(eventId, groupId = groupId))
                    } else {
                        navController.navigate(Screen.QuickTest.createRoute(athleteId = athleteId, testIds = testIds ?: emptyList(), eventId = eventId))
                    }
                }
            )
        }

        composable(
            route = Screen.GroupOverview.route,
            arguments = listOf(navArgument("groupId") { type = NavType.StringType })
        ) {
            GroupOverviewScreen(
                onNavigateBack = { navController.popBackStack() },
                onNavigateToSession = { groupId, sessionId ->
                    navController.navigate(Screen.SessionReport.createRoute(groupId, sessionId))
                },
                onNavigateToCreateSession = { navController.navigate(Screen.CreateEvent.createRoute()) }
            )
        }

        composable(
            route = Screen.SessionReport.route,
            arguments = listOf(
                navArgument("groupId") { type = NavType.StringType },
                navArgument("sessionId") { type = NavType.StringType }
            )
        ) {
            SessionReportScreen(
                onNavigateBack = { navController.popBackStack() },
                onNavigateToAthlete = { individualId, sessionId ->
                    navController.navigate(Screen.AthleteDashboard.createRoute(individualId, sessionId))
                },
                onResumeTesting = { eventId, groupId, athleteId, testIds ->
                    if (groupId != null) {
                        navController.navigate(Screen.TestingGrid.createRoute(eventId, groupId = groupId))
                    } else {
                        navController.navigate(Screen.QuickTest.createRoute(athleteId = athleteId, testIds = testIds ?: emptyList(), eventId = eventId))
                    }
                }
            )
        }

        composable(
            route = Screen.AthleteDashboard.route,
            arguments = listOf(
                navArgument("athleteId") { type = NavType.StringType },
                navArgument("contextSessionId") { type = NavType.StringType; nullable = true; defaultValue = null }
            )
        ) { backStackEntry ->
            val athleteId = backStackEntry.arguments?.getString("athleteId") ?: ""
            val contextSessionId = backStackEntry.arguments?.getString("contextSessionId")
            AthleteDashboardScreen(
                athleteId = athleteId,
                contextSessionId = contextSessionId,
                onNavigateBack = { navController.popBackStack() },
                onNavigateToTest = { aId, tId, cId ->
                    navController.navigate(Screen.AthleteTestDetail.createRoute(aId, tId, cId))
                },
                onStartQuickTest = { aId, testIds ->
                    navController.navigate(Screen.QuickTest.createRoute(aId, testIds))
                }
            )
        }

        composable(
            route = Screen.AthleteTestDetail.route,
            arguments = listOf(
                navArgument("athleteId") { type = NavType.StringType },
                navArgument("testId") { type = NavType.StringType },
                navArgument("contextSessionId") { type = NavType.StringType; nullable = true; defaultValue = null }
            )
        ) { backStackEntry ->
            val athleteId = backStackEntry.arguments?.getString("athleteId") ?: ""
            val testId = backStackEntry.arguments?.getString("testId") ?: ""
            val contextSessionId = backStackEntry.arguments?.getString("contextSessionId")
            AthleteTestDetailScreen(
                athleteId = athleteId,
                testId = testId,
                contextSessionId = contextSessionId,
                onNavigateBack = { navController.popBackStack() }
            )
        }

        // ───── Live Testing layer ─────

        composable(
            route = Screen.TestingGrid.route,
            arguments = listOf(
                navArgument("eventId") { type = NavType.StringType },
                navArgument("groupId") { type = NavType.StringType }
            )
        ) {
            TestingGridScreen(
                onNavigateBack = { navController.popBackStack() },
                onFinishToEventReport = { eventId, groupId ->
                    // Testing is over: drop the grid (and anything between it and Home, such as a
                    // Reports entry it was opened from) so back from the report goes Home.
                    navController.navigate(Screen.Report.route) {
                        popUpTo(Screen.Dashboard.route)
                        launchSingleTop = true
                    }
                    navController.currentBackStackEntry?.savedStateHandle?.apply {
                        set(OPEN_EVENT_ID, eventId)
                        set(OPEN_EVENT_GROUP_ID, groupId)
                    }
                },
                onFinishToHome = { navController.popBackStack(Screen.Dashboard.route, inclusive = false) },
                onNavigateToStopwatch = { eventId, testId, groupId, athleteId, timingMode ->
                    navController.navigate(Screen.Stopwatch.createRoute(eventId, testId, groupId, athleteId, timingMode))
                },
                onNavigateToLeaderboard = { eventId, groupId, mode ->
                    navController.navigate(Screen.Leaderboard.createRoute(eventId, groupId, mode))
                },
                onNavigateToAthleteReport = { athleteId ->
                    navController.navigate(Screen.AthleteDashboard.createRoute(athleteId))
                },
                onNavigateToGroupReport = { eventId, groupId ->
                    navController.navigate(Screen.SessionReport.createRoute(groupId, eventId))
                }
            )
        }

        composable(
            route = Screen.Stopwatch.route,
            arguments = listOf(
                navArgument("eventId") { type = NavType.StringType },
                navArgument("fitnessTestId") { type = NavType.StringType },
                navArgument("groupId") { type = NavType.StringType },
                navArgument("athleteId") { type = NavType.StringType; nullable = true },
                navArgument("timingMode") { type = NavType.StringType; nullable = true }
            )
        ) {
            StopwatchScreen(
                onNavigateBack = { navController.popBackStack() }
            )
        }

        composable(
            route = Screen.Leaderboard.route,
            arguments = listOf(
                navArgument("eventId") { type = NavType.StringType },
                navArgument("groupId") { type = NavType.StringType },
                navArgument("mode") { type = NavType.StringType }
            )
        ) {
            LeaderboardScreen(
                onNavigateBack = { navController.popBackStack() }
            )
        }

        composable(Screen.Settings.route) {
            SettingsScreen(
                onNavigateBack = { navController.popBackStack() },
                onNavigateToHowToUse = { navController.navigate(Screen.HowToUse.route) },
                onStartTour = startTourFromAnywhere
            )
        }

        composable(Screen.HowToUse.route) {
            HowToUseScreen(
                onNavigateBack = { navController.popBackStack() },
                onStartTour = startTourFromAnywhere
            )
        }
    }
}

/**
 * Performs a navigation the interactive tour asks for. Lives here so it can reuse the Reports
 * hand-off key, the same one Home's Athlete Stats card uses.
 */
/** Screens the tour may leave the coach on mid-way; Skip pops them back to Home. */
private val TOUR_DEMO_ROUTES = setOf(
    Screen.CreateEvent.route,
    Screen.TestingGrid.route,
    Screen.AthleteTestDetail.route,
)

fun NavHostController.handleTourNavRequest(request: TourNavRequest) {
    when (request) {
        // A plain pop, not navigateToTab: saving the popped grid's state would keep its
        // ViewModel alive in the background for nothing.
        TourNavRequest.GoHome -> popBackStack(Screen.Dashboard.route, inclusive = false)
        TourNavRequest.OpenRoster -> navigateToTab(Screen.Roster.route)
        is TourNavRequest.OpenCreateEvent -> {
            popBackStack(Screen.Dashboard.route, inclusive = false)
            navigate(Screen.CreateEvent.createRoute(groupId = request.groupId, eventName = request.eventName)) {
                launchSingleTop = true
            }
        }
        is TourNavRequest.OpenTestingGrid -> {
            // Back to the practice event's grid, over Home.
            popBackStack(Screen.Dashboard.route, inclusive = false)
            navigate(Screen.TestingGrid.createRoute(request.eventId, request.groupId)) {
                launchSingleTop = true
            }
        }
        is TourNavRequest.OpenReports -> {
            navigateToTab(Screen.Report.route)
            request.athleteId?.let { currentBackStackEntry?.savedStateHandle?.set(OPEN_ATHLETE_ID, it) }
        }
        is TourNavRequest.OpenTestDetail ->
            navigate(Screen.AthleteTestDetail.createRoute(request.athleteId, request.testId)) {
                launchSingleTop = true
            }
        TourNavRequest.LeaveDemoScreens -> {
            // Popping directly, so the grid's "Leave testing?" dialog never appears.
            if (currentDestination?.route in TOUR_DEMO_ROUTES) {
                popBackStack(Screen.Dashboard.route, inclusive = false)
            }
        }
    }
}

/**
 * Tab screens show Back only when pushed over something other than Home. A tab switch always
 * pops to Home first (see AdaptiveNavigationWrapper), so a tab tap never gets an arrow, and a
 * Home shortcut doesn't either: Back would only reach Home, and the Home tab is already showing.
 *
 * Read once, when the entry first composes as the top destination, so the answer doesn't
 * change while a child screen is pushed over it and popped again.
 */
@Composable
private fun NavHostController.rememberShowBack(entry: NavBackStackEntry): Boolean = remember(entry) {
    val below = previousBackStackEntry?.destination?.route
    below != null && below != Screen.Dashboard.route
}
