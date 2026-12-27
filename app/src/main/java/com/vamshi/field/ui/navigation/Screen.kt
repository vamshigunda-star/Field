package com.vamshi.field.ui.navigation

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.LibraryBooks
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Groups
import androidx.compose.ui.graphics.vector.ImageVector

sealed class Screen(val route: String) {
    data object Dashboard : Screen("dashboard")
    data object Roster : Screen("roster")
    data object TestLibrary : Screen("test_library")
    data object Recommendations : Screen("recommendations")
    data object CreateEvent : Screen("create_event?recommendationId={recommendationId}&testIds={testIds}&groupId={groupId}&eventName={eventName}") {
        /**
         * [testIds] are pre-checked on arrival (the Tests Library's "Start Testing"); [groupId] and
         * [eventName] pre-fill those fields (the app tour's practice event).
         */
        fun createRoute(
            recommendationId: String? = null,
            testIds: List<String> = emptyList(),
            groupId: String? = null,
            eventName: String? = null,
        ): String {
            val params = buildList {
                if (recommendationId != null) add("recommendationId=$recommendationId")
                if (testIds.isNotEmpty()) add("testIds=${testIds.joinToString(",")}")
                if (groupId != null) add("groupId=${android.net.Uri.encode(groupId)}")
                if (eventName != null) add("eventName=${android.net.Uri.encode(eventName)}")
            }
            return "create_event" + if (params.isEmpty()) "" else "?" + params.joinToString("&")
        }
    }
    data object QuickTest : Screen("quick_test?athleteId={athleteId}&testIds={testIds}&eventId={eventId}&mode={mode}") {
        fun createRoute(athleteId: String? = null, testIds: List<String> = emptyList(), eventId: String? = null, mode: String? = null): String {
            val params = buildList {
                if (athleteId != null) add("athleteId=$athleteId")
                if (testIds.isNotEmpty()) add("testIds=${testIds.joinToString(",")}")
                if (eventId != null) add("eventId=$eventId")
                if (mode != null) add("mode=$mode")
            }
            return "quick_test" + if (params.isEmpty()) "" else "?" + params.joinToString("&")
        }
    }
    data object Report : Screen("reports")
    /** Why the zones are a guide, not a verdict. Opened from the card under the Reports tabs. */
    data object ReadingResults : Screen("reports/reading_results")
    data object Leaderboard : Screen("leaderboard/{eventId}/{groupId}/{mode}") {
        fun createRoute(eventId: String, groupId: String, mode: String) =
            "leaderboard/$eventId/$groupId/$mode"
    }

    data object TestingGrid : Screen("testing_grid/{eventId}/{groupId}") {
        fun createRoute(eventId: String, groupId: String) = "testing_grid/$eventId/$groupId"
    }

    data object Stopwatch : Screen("stopwatch/{eventId}/{fitnessTestId}/{groupId}?athleteId={athleteId}&timingMode={timingMode}") {
        fun createRoute(
            eventId: String,
            fitnessTestId: String,
            groupId: String,
            athleteId: String? = null,
            timingMode: String? = null
        ): String {
            val params = mutableListOf<String>()
            if (athleteId != null) params.add("athleteId=$athleteId")
            if (timingMode != null) params.add("timingMode=$timingMode")
            val query = if (params.isNotEmpty()) "?" + params.joinToString("&") else ""
            return "stopwatch/$eventId/$fitnessTestId/$groupId$query"
        }
    }

    /** Custom Test Builder. No `testId` = create; with one = edit that coach-authored test. */
    data object CustomTest : Screen("custom_test?testId={testId}") {
        fun createRoute(testId: String? = null): String =
            "custom_test" + if (testId != null) "?testId=$testId" else ""
    }
    
    // Reports & Results layer
    data object GroupOverview : Screen("group/{groupId}") {
        fun createRoute(groupId: String) = "group/$groupId"
    }

    data object SessionReport : Screen("group/{groupId}/session/{sessionId}") {
        fun createRoute(groupId: String, sessionId: String) = "group/$groupId/session/$sessionId"
    }

    data object AthleteDashboard : Screen("athlete/{athleteId}?contextSessionId={contextSessionId}") {
        fun createRoute(athleteId: String, contextSessionId: String? = null) =
            "athlete/${android.net.Uri.encode(athleteId)}" + if (contextSessionId != null) "?contextSessionId=${android.net.Uri.encode(contextSessionId)}" else ""
    }

    data object AthleteTestDetail : Screen("athlete/{athleteId}/test/{testId}?contextSessionId={contextSessionId}") {
        fun createRoute(athleteId: String, testId: String, contextSessionId: String? = null) =
            "athlete/${android.net.Uri.encode(athleteId)}/test/${android.net.Uri.encode(testId)}" + if (contextSessionId != null) "?contextSessionId=${android.net.Uri.encode(contextSessionId)}" else ""
    }

    // ----- Auth screens -----
    /** First-launch introduction, before Onboarding. Shown once, and only to a device with no account. */
    data object Welcome : Screen("welcome")
    /** First-launch account creation: Coach Name (+ optional Email). No password, no lock screen. */
    data object Onboarding : Screen("onboarding")
    /** Pre-auth Google Drive restore, reachable from Onboarding. */
    data object RestoreBackup : Screen("restore_backup")
    data object Settings : Screen("settings")
    /** Every testing event, newest first. Opened from Home → Quick Actions → History. */
    data object EventHistory : Screen("event_history")
    /** Static "How to use Field" help page. Opened from Home and Settings; never forced. */
    data object HowToUse : Screen("how_to_use")
    /**
     * Upload a CSV: bulk-add athletes. Opened from the Roster header (no [groupId]; the file's
     * `group` column places athletes) or from Group Details (every athlete goes into that group).
     */
    data object ImportAthletes : Screen("roster/import_csv?groupId={groupId}") {
        fun createRoute(groupId: String? = null): String =
            "roster/import_csv" + if (groupId != null) "?groupId=${android.net.Uri.encode(groupId)}" else ""
    }
    /** Group Details: one group's roster, with its own Upload a CSV. Opened from the Roster's Groups tab. */
    data object GroupDetails : Screen("roster/group/{groupId}") {
        fun createRoute(groupId: String) = "roster/group/${android.net.Uri.encode(groupId)}"
    }
}

sealed class BottomNavItem(
    val route: String,
    val title: String,
    val icon: ImageVector
) {
    data object Home : BottomNavItem(
        route = Screen.Dashboard.route,
        title = "Home",
        icon = Icons.Default.Home
    )

    data object Roster : BottomNavItem(
        route = Screen.Roster.route,
        title = "Roster",
        icon = Icons.Default.Groups
    )

    data object Tests : BottomNavItem(
        route = Screen.TestLibrary.route,
        title = "Tests",
        icon = Icons.AutoMirrored.Filled.LibraryBooks
    )

    data object Reports : BottomNavItem(
        route = Screen.Report.route,
        title = "Reports",
        icon = Icons.AutoMirrored.Filled.TrendingUp
    )
}
