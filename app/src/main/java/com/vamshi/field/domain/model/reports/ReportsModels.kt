package com.vamshi.field.domain.model.reports

import com.vamshi.field.domain.model.testing.BodySide
import com.vamshi.field.domain.model.standards.InputParadigm
import com.vamshi.field.domain.model.people.Group
import com.vamshi.field.domain.model.people.Individual
import com.vamshi.field.domain.model.standards.FitnessTest
import com.vamshi.field.domain.model.testing.TestResult
import com.vamshi.field.domain.model.testing.TestingEvent

data class GroupCardData(
    val group: Group,
    val size: Int,
    val distribution: Distribution
)

data class RecentSessionRow(
    val event: TestingEvent,
    val groupId: String?,
    val groupName: String?,
    val testCount: Int,
    val athleteTestedCount: Int
)

data class ReportsHomeData(
    val totalAthletes: Int,
    val totalHealthy: Int,
    val totalFlagged: Int,
    val sessionsThisMonth: Int,
    val flags: List<AthleteFlag>,
    val groups: List<GroupCardData>,
    val recentSessions: List<RecentSessionRow>,
    val allAthletes: List<Pair<String, String>>
)

data class TestTrendStrip(
    val test: FitnessTest,
    val points: List<Pair<Long, Float>>     // (date, avg pctile)
)

data class SessionRow(
    val event: TestingEvent,
    val testCount: Int,
    val athletesTested: Int,
    val totalAthletes: Int,
    val flagCount: Int
)

data class GroupOverviewData(
    val group: Group,
    val athletes: List<Individual>,
    val distribution: Distribution,
    val sessions: List<SessionRow>,
    val trends: List<TestTrendStrip>
)

data class LeaderboardRow(
    val rank: Int,
    val individualId: String,
    val athleteName: String,
    val rawScore: Double?,
    val unit: String,
    val percentile: Int?,
    val classification: Classification,
    val classificationLabel: String?,
    val deltaPercentile: Int?,    // null if no previous
    val flagged: Boolean,
    val absent: Boolean = false,
    // Needed to print rawScore: stage tests read "8.10", not "8.1" (see StageScore).
    val inputParadigm: InputParadigm = InputParadigm.NUMERIC,
    // Left/right detail for a bilateral test; rawScore/percentile above are the headline (weaker side).
    val sides: SideBreakdown? = null
)

data class SessionReportData(
    val event: TestingEvent,
    val group: Group,
    val groupSessions: List<TestingEvent>,    // for switcher
    val tests: List<FitnessTest>,
    val leaderboardByTest: Map<String, List<LeaderboardRow>>,
    val absentByTest: Map<String, List<LeaderboardRow>>,
    val missingByTest: Map<String, List<String>>, // testId -> athlete names lacking result
    val groupTrendByTest: Map<String, List<Pair<Long, Float>>>,
    val athletesTested: Int,
    val totalAthletes: Int
)

data class AthleteTestTile(
    val test: FitnessTest,
    val latestResult: TestResult?,
    val classification: Classification,
    val sparkline: List<Float>,        // raw scores oldest -> newest, normalized externally
    val rawSparkline: List<Double>,
    val deltaPercentile: Int? = null,  // latest minus previous session's headline; null if < 2 sessions or percentile missing
    // Left/right detail of the latest session for a bilateral test; latestResult is its headline.
    val sides: SideBreakdown? = null
)

data class AthleteDashboardData(
    val athlete: Individual,
    val groups: List<Group>,
    val contextSession: TestingEvent?,
    val athleteSessionAvgPctile: Int?,
    val sessionTestCount: Int,
    val tiles: List<AthleteTestTile>,
    val flags: List<AthleteFlag>,
    val outstandingTests: List<FitnessTest>
)

data class AttemptRow(
    val resultId: String,
    val sessionId: String,
    val sessionName: String,
    val date: Long,
    val rawScore: Double,
    val percentile: Int?,
    val classification: Classification,
    val classificationLabel: String?,
    val deltaRaw: Double?,          // vs the previous trial on the same side
    val deltaPercentile: Int?,
    val side: BodySide? = null,
    /** Which trial this was in its session (per side on a bilateral test), 1-based. */
    val trialNumber: Int = 1,
    /** Trials recorded in that session (per side). Above 1, rows of one session need labelling. */
    val trialCount: Int = 1,
    /** The trial [com.vamshi.field.domain.model.reports.toReadings] scores the session by. */
    val isBestTrial: Boolean = false
)

data class NormBandsForAge(
    val date: Long,
    val ageYears: Float,
    val superiorMin: Double?,    // weakest raw score still graded Superior
    val healthyMin: Double?,     // weakest raw score still graded Healthy
    val needsMax: Double?        // strongest raw score still graded Needs Improvement (informational)
)

data class AthleteTestDetailData(
    val athlete: Individual,
    val test: FitnessTest,
    val attempts: List<AttemptRow>,
    // Bilateral tests: attempts split by side, for charting one side at a time. Empty otherwise.
    val attemptsBySide: Map<BodySide, List<AttemptRow>> = emptyMap(),
    /**
     * The newest session's headline trial ([toReadings]): its best trial, or the weaker side's best
     * on a bilateral test. The "Latest" line shows this, never simply the last trial typed in,
     * which is often a tired one. Null when there are no attempts.
     */
    val latestHeadline: AttemptRow? = null,
    val bandsByDate: List<NormBandsForAge>,
    val peerLeaderboard: List<LeaderboardRow>?,
    val contextSession: TestingEvent?
)
