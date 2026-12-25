package com.vamshi.field.domain.usecase.reports

import com.vamshi.field.domain.model.reports.TestReading
import com.vamshi.field.domain.model.reports.toReadings
import com.vamshi.field.domain.model.standards.FitnessTest
import com.vamshi.field.domain.model.standards.formatScore
import com.vamshi.field.domain.model.testing.TestResult
import com.vamshi.field.domain.model.testing.TestingEvent
import com.vamshi.field.domain.repository.PeopleRepository
import com.vamshi.field.domain.repository.StandardsRepository
import com.vamshi.field.domain.repository.TestingRepository
import com.vamshi.field.domain.usecase.testing.GetAthleteRadarDataUseCase
import com.vamshi.field.domain.usecase.testing.RadarAxisScore
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import javax.inject.Inject

/**
 * One athlete's radar for the Home card: the athlete most recently tested with a norm-graded
 * result, built by [GetAthleteRadarDataUseCase] so it is the same chart as their dashboard.
 */
data class AthleteRadarPreview(
    val athleteId: String,
    val athleteName: String,
    /** The session that made them "most recent", for the card's subtitle. */
    val eventName: String,
    val eventDate: Long,
    val axes: List<RadarAxisScore>
) {
    private val tested get() = axes.filter { it.testCount > 0 }
    val testedCount: Int get() = tested.size
    /** The highest tested spoke, or null when nothing was tested. */
    val strongest: RadarAxisScore? get() = tested.maxByOrNull { it.normalizedScore }
}

data class LeaderboardPreviewEntry(
    val rank: Int,
    val athleteId: String,
    val athleteName: String,
    val scoreText: String,
    val unit: String,
    val percentile: Int?
)

/** Top of the leaderboard for the first test of the latest group session. */
data class LeaderboardPreview(
    val eventId: String,
    val groupId: String,
    val eventName: String,
    val testName: String,
    val entries: List<LeaderboardPreviewEntry>
)

data class HomeInsights(
    val athleteRadar: AthleteRadarPreview? = null,
    val leaderboard: LeaderboardPreview? = null
)

/**
 * Real-data insights for Home (design.md §15.9).
 *
 *  - **Athlete radar**: the athlete whose latest norm-graded result belongs to the most recent
 *    session (ties broken by entry time). The spokes come from [GetAthleteRadarDataUseCase], the
 *    athlete dashboard's own rule: latest reading per test, best trial, the weaker side's best on
 *    a bilateral test, average percentile per category, untested categories left empty.
 *  - **Leaderboard**: the top three of the most recent group session that has results, on the
 *    event's first test (the first tab of the full leaderboard), group members only, results
 *    reduced through [toReadings] and ranked by raw score in the test's better direction.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class ObserveHomeInsightsUseCase @Inject constructor(
    private val peopleRepository: PeopleRepository,
    private val testingRepository: TestingRepository,
    private val standardsRepository: StandardsRepository,
    private val getAthleteRadarData: GetAthleteRadarDataUseCase
) {
    private data class Source(
        val event: TestingEvent,
        val eventResults: List<TestResult>,
        val eventDates: Map<String, Long>,
        val testsById: Map<String, FitnessTest>
    )

    operator fun invoke(): Flow<HomeInsights> =
        combine(observeAthleteRadar(), observeLeaderboard()) { radar, board ->
            HomeInsights(athleteRadar = radar, leaderboard = board)
        }

    private fun observeAthleteRadar(): Flow<AthleteRadarPreview?> = combine(
        testingRepository.getAllEvents(),
        testingRepository.getAllResults(),
        peopleRepository.getAllIndividuals()
    ) { events, results, athletes ->
        val eventsById = events.associateBy { it.id }
        val names = athletes.associate { it.id to it.fullName }
        // Graded results only: an athlete whose tests have no norm would draw an empty web.
        val latest = results
            .filter { it.percentile != null && it.individualId in names && it.eventId in eventsById }
            .maxWithOrNull(compareBy<TestResult>({ eventsById.getValue(it.eventId).date }, { it.createdAt }))
            ?: return@combine null
        val event = eventsById.getValue(latest.eventId)
        Triple(latest.individualId, names.getValue(latest.individualId), event)
    }.distinctUntilChanged().mapLatest { pick ->
        val (athleteId, name, event) = pick ?: return@mapLatest null
        val radar = getAthleteRadarData(athleteId)
        AthleteRadarPreview(
            athleteId = athleteId,
            athleteName = name,
            eventName = event.name,
            eventDate = event.date,
            axes = radar.axisScores
        )
    }

    private fun observeLeaderboard(): Flow<LeaderboardPreview?> = combine(
        testingRepository.getAllEvents(),
        testingRepository.getAllResults(),
        standardsRepository.getAllTests()
    ) { events, results, tests ->
        val eventsWithResults = results.mapTo(HashSet()) { it.eventId }
        val event = events
            .filter { it.groupId != null && it.id in eventsWithResults }
            .maxByOrNull { it.date }
            ?: return@combine null
        Source(
            event = event,
            eventResults = results.filter { it.eventId == event.id },
            eventDates = events.associate { it.id to it.date },
            testsById = tests.associateBy { it.id }
        )
    }.flatMapLatest { source ->
        if (source == null) return@flatMapLatest flowOf(null)
        val groupId = source.event.groupId!!
        combine(
            testingRepository.getTestsForEvent(source.event.id),
            peopleRepository.getIndividualsInGroup(groupId)
        ) { eventTests, members ->
            val memberNames = members.associate { it.id to it.fullName }
            val testsById = source.testsById + eventTests.associateBy { it.id }
            val readings = source.eventResults
                .filter { it.individualId in memberNames }
                .toReadings(source.eventDates::get) { testsById[it]?.readingRules }
            leaderboard(source, groupId, readings, eventTests, memberNames)
        }
    }

    private fun leaderboard(
        source: Source,
        groupId: String,
        readings: List<TestReading>,
        eventTests: List<FitnessTest>,
        memberNames: Map<String, String>
    ): LeaderboardPreview? {
        // The full leaderboard opens on the event's first test; fall back to any test with results.
        val test = eventTests.firstOrNull { t -> readings.any { it.testId == t.id } }
            ?: readings.firstOrNull()?.let { r -> source.testsById[r.testId] }
            ?: return null
        val forTest = readings.filter { it.testId == test.id }
        if (forTest.isEmpty()) return null
        val sorted = if (test.isHigherBetter) forTest.sortedByDescending { it.headline.rawScore }
                     else forTest.sortedBy { it.headline.rawScore }
        return LeaderboardPreview(
            eventId = source.event.id,
            groupId = groupId,
            eventName = source.event.name,
            testName = test.name,
            entries = sorted.take(3).mapIndexed { i, r ->
                LeaderboardPreviewEntry(
                    rank = i + 1,
                    athleteId = r.individualId,
                    athleteName = memberNames[r.individualId] ?: "Unknown",
                    scoreText = formatScore(r.headline.rawScore, test.inputParadigm),
                    unit = test.unit,
                    percentile = r.percentile
                )
            }
        )
    }
}
