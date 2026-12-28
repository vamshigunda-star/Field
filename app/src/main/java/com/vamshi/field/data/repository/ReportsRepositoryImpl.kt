package com.vamshi.field.data.repository

import com.vamshi.field.domain.model.people.Group
import com.vamshi.field.domain.model.people.Individual
import com.vamshi.field.domain.model.standards.FitnessTest
import com.vamshi.field.domain.model.standards.NormReference
import com.vamshi.field.domain.model.testing.TestResult
import com.vamshi.field.domain.model.testing.TestingEvent
import com.vamshi.field.domain.repository.PeopleRepository
import com.vamshi.field.domain.repository.ReportsRepository
import com.vamshi.field.domain.repository.StandardsRepository
import com.vamshi.field.domain.repository.TestingRepository
import com.vamshi.field.domain.model.reports.*
import com.vamshi.field.domain.usecase.reports.*
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import javax.inject.Inject
import javax.inject.Singleton
import java.util.Calendar

// ───────────────────────────────────────────────────────────────────
// Repository
// ───────────────────────────────────────────────────────────────────

@Singleton
class ReportsRepositoryImpl @Inject constructor(
    private val people: PeopleRepository,
    private val testing: TestingRepository,
    private val standards: StandardsRepository,
    private val classifyPercentile: ClassifyPercentileUseCase,
    private val calculateAthleteSessionAvg: CalculateAthleteSessionAvgUseCase,
    private val calculateGroupDistribution: CalculateGroupDistributionUseCase,
    private val getAthleteFlags: GetAthleteFlagsUseCase
) : ReportsRepository {

    // ---------- Home ----------

    override fun observeHome(): Flow<ReportsHomeData> = combine(
        people.getAllGroups(),
        people.getAllIndividuals(),
        testing.getAllEvents(),
        testing.getAllResults()
    ) { groups, individuals, events, allResults ->
        val groupMap = groups.associateBy { it.id }
        val allTestsMap = standards.getAllTests().first().associateBy { it.id }
        val allReadings = readingsOf(allResults, allTestsMap.values)
        // Each athlete's newest reading per test, as its headline (best trial; weaker side).
        val latestByAthlete = allReadings.latestPerAthleteAndTest()
            .groupBy({ it.individualId }, { it.headline })
        val allResultsByAthlete = allResults.groupBy { it.individualId }
        val eventsByGroup = events.groupBy { it.groupId }

        // 1. Group Cards
        val groupCards = groups.map { g ->
            val members = people.getIndividualsInGroup(g.id).first()
            val athleteAvgs = members.map { ind ->
                val latest = latestByAthlete[ind.id].orEmpty()
                calculateAthleteSessionAvg(latest)
            }
            val distribution = calculateGroupDistribution(athleteAvgs)
            GroupCardData(g, members.size, distribution)
        }

        // 2. Recent Sessions (in-memory aggregation)
        // Group events only: both consumers (Event Report tab and its auto-select) drop personal
        // sessions, so slicing first let fifteen Individual Tests hide every group event.
        val recent = events.filter { it.groupId != null }.take(15).map { e ->
            val results = allResults.filter { it.eventId == e.id }
            val testCount = results.map { it.testId }.distinct().size
            RecentSessionRow(
                event = e,
                groupId = e.groupId,
                groupName = e.groupId?.let { groupMap[it]?.name },
                testCount = testCount,
                athleteTestedCount = results.map { it.individualId }.distinct().size
            )
        }

        // 3. Flags from groups' latest sessions
        val flags = mutableListOf<AthleteFlag>()
        val primaryGroupByAthlete = mutableMapOf<String, String>()
        val athleteGroupMap = mutableMapOf<String, Set<String>>()
        for (g in groups) {
            val members = people.getIndividualsInGroup(g.id).first()
            for (m in members) {
                primaryGroupByAthlete.putIfAbsent(m.id, g.id)
                athleteGroupMap[m.id] = (athleteGroupMap[m.id] ?: emptySet()) + g.id
            }
            val latestSession = eventsByGroup[g.id]?.firstOrNull()
            if (latestSession != null && members.isNotEmpty()) {
                flags += computeGroupFlagsInMemory(g, members, latestSession, allReadings, allTestsMap)
                    .filter { it.type != FlagType.MISSING_DATA }
            }
        }

        // 4. Group-scoped MISSING_DATA per athlete (only tests conducted by athlete's groups)

        for (ind in individuals) {
            val gids = athleteGroupMap[ind.id].orEmpty()
            if (gids.isEmpty()) continue
            val groupEventIds = events.filter { it.groupId != null && it.groupId in gids }.map { it.id }.toSet()
            if (groupEventIds.isEmpty()) continue
            val groupTestIds = allResults.filter { it.eventId in groupEventIds }.map { it.testId }.toSet()
            if (groupTestIds.isEmpty()) continue

            val takenIds = allResultsByAthlete[ind.id].orEmpty().map { it.testId }.toSet()
            val missedIds = groupTestIds - takenIds
            if (missedIds.isEmpty()) continue

            val gid = primaryGroupByAthlete[ind.id] ?: gids.first()
            val missedTests = missedIds.mapNotNull { allTestsMap[it] }
            if (missedTests.isEmpty()) continue

            flags += AthleteFlag(
                individualId = ind.id,
                athleteName = ind.fullName,
                groupId = gid,
                groupName = groupMap[gid]?.name ?: "",
                type = FlagType.MISSING_DATA,
                message = "Missing ${missedTests.size} expected test${if (missedTests.size == 1) "" else "s"}: ${missedTests.joinToString { it.name }}",
                testIds = missedTests.map { it.id },
                testNames = missedTests.map { it.name }
            )
        }

        val flaggedIds = flags.map { it.individualId }.toSet()
        val flagged = flaggedIds.size

        // 5. Healthy Count
        var healthy = 0
        for (ind in individuals) {
            val latest = latestByAthlete[ind.id].orEmpty()
            val avg = calculateAthleteSessionAvg(latest) ?: continue
            val cls = classifyPercentile(avg)
            if (cls == Classification.HEALTHY || cls == Classification.SUPERIOR) healthy++
        }

        val cal = Calendar.getInstance()
        cal.set(Calendar.DAY_OF_MONTH, 1)
        cal.set(Calendar.HOUR_OF_DAY, 0); cal.set(Calendar.MINUTE, 0)
        cal.set(Calendar.SECOND, 0); cal.set(Calendar.MILLISECOND, 0)
        val monthStart = cal.timeInMillis
        val sessionsThisMonth = events.count { it.date >= monthStart }

        ReportsHomeData(
            totalAthletes = individuals.size,
            totalHealthy = healthy,
            totalFlagged = flagged,
            sessionsThisMonth = sessionsThisMonth,
            flags = flags.distinctBy { it.individualId to it.type },
            groups = groupCards,
            recentSessions = recent,
            allAthletes = individuals.map { it.id to it.fullName }
        )
    }

    // ---------- Group Overview ----------

    override fun observeGroupOverview(groupId: String): Flow<GroupOverviewData?> = combine(
        people.getGroupFlow(groupId),
        people.getIndividualsInGroup(groupId),
        testing.getEventsForGroup(groupId),
        testing.getAllResults(),
        testing.getAllEvents(),
        standards.getAllTests()
    ) { args ->
        val group = args[0] as? Group
        @Suppress("UNCHECKED_CAST")
        val athletes = args[1] as List<Individual>
        @Suppress("UNCHECKED_CAST")
        val sessions = args[2] as List<TestingEvent>
        @Suppress("UNCHECKED_CAST")
        val allResultsInDb = args[3] as List<TestResult>
        @Suppress("UNCHECKED_CAST")
        val allEvents = args[4] as List<TestingEvent>
        @Suppress("UNCHECKED_CAST")
        val allTests = args[5] as List<FitnessTest>

        if (group == null) return@combine null

        val distinctAthletes = athletes.distinctBy { it.id }
        val athleteIds = distinctAthletes.map { it.id }.toSet()
        val distinctSessions = sessions.distinctBy { it.id }
        val sessionIds = distinctSessions.map { it.id }.toSet()
        val testMap = allTests.associateBy { it.id }
        val allEventsMap = allEvents.associateBy { it.id }

        val allReadings = readingsOf(allResultsInDb, allTests)
        val latestReadings = allReadings.latestPerAthleteAndTest()

        // Distribution from each athlete's latest reading per test
        val athleteAvgs = distinctAthletes.map { ind ->
            calculateAthleteSessionAvg(latestReadings.filter { it.individualId == ind.id }.map { it.headline })
        }
        val distribution = calculateGroupDistribution(athleteAvgs)

        val resultsForTheseSessions = allResultsInDb.filter { it.eventId in sessionIds }

        val sessionRows = distinctSessions.map { ev ->
            val results = resultsForTheseSessions.filter { it.eventId == ev.id }
            val testsWithResults = results.map { it.testId }.distinct()
            val tested = results.map { it.individualId }.distinct().size
            val flags = computeSessionFlagCountInMemory(group, distinctAthletes, ev, allReadings, testMap)
            SessionRow(
                event = ev,
                testCount = testsWithResults.size,
                athletesTested = tested,
                totalAthletes = distinctAthletes.size,
                flagCount = flags
            )
        }

        // Per-test trend strips: mean of one reading per athlete per session (it used to average
        // every trial row, so an athlete with three trials counted three times).
        val relevantReadings = allReadings.filter { it.individualId in athleteIds }
        val byTest = relevantReadings.groupBy { it.testId }
        val trends = byTest.mapNotNull { (testId, testReadings) ->
            val test = testMap[testId] ?: return@mapNotNull null
            val groupedByDate = testReadings.groupBy { r -> allEventsMap[r.eventId]?.date }
            val pts = groupedByDate.mapNotNull { (date, items) ->
                if (date == null) return@mapNotNull null
                val pctiles = items.mapNotNull { it.percentile }
                if (pctiles.isEmpty()) null else date to pctiles.average().toFloat()
            }.sortedBy { it.first }

            if (pts.isEmpty()) null else TestTrendStrip(test, pts)
        }.sortedBy { it.test.name }

        GroupOverviewData(
            group = group,
            athletes = distinctAthletes,
            distribution = distribution,
            sessions = sessionRows,
            trends = trends
        )
    }

    // ---------- Session Report ----------

    override fun observeSessionReport(groupId: String, sessionId: String): Flow<SessionReportData?> = combine(
        testing.getEventFlow(sessionId),
        people.getGroupFlow(groupId),
        people.getIndividualsInGroup(groupId),
        testing.getEventsForGroup(groupId),
        combine(
            testing.getTestsForEvent(sessionId),
            testing.getEventResults(sessionId),
            testing.getAllResults()
        ) { tests, results, allResults -> Triple(tests, results, allResults) }
    ) { event, group, athletes, sessions, (tests, sessionResults, allResults) ->
        if (event == null || group == null) return@combine null

        val distinctAthletes = athletes.distinctBy { it.id }
        val distinctSessions = sessions.distinctBy { it.id }.sortedBy { it.date }
        val distinctTests = tests.distinctBy { it.id }

        val athleteIdSet = distinctAthletes.map { it.id }.toSet()
        val testById = distinctTests.associateBy { it.id }
        val allReadings = readingsOf(allResults, distinctTests)
        // One reading per athlete per test in this session: best trial, weaker side.
        val sessionReadings = readingsOf(sessionResults, distinctTests)
            .filter { it.individualId in athleteIdSet }

        val groupFlagsByAthlete = computeGroupFlagsInMemory(group, distinctAthletes, event, allReadings, testById)
            .groupBy { it.individualId }

        // Build leaderboard per test with delta vs prior session for that athlete/test
        val athleteNameById = distinctAthletes.associateBy({ it.id }, { it.fullName })
        val leaderboardByTest = mutableMapOf<String, List<LeaderboardRow>>()
        val absentByTest = mutableMapOf<String, List<LeaderboardRow>>()
        val missingByTest = mutableMapOf<String, List<String>>()

        for (test in distinctTests) {
            val rows = mutableListOf<LeaderboardRow>()
            val testedIds = mutableSetOf<String>()

            val testReadings = sessionReadings.filter { it.testId == test.id }
            for (reading in testReadings) {
                val r = reading.headline
                testedIds += r.individualId
                val curPct = r.percentile
                val prevPct = previousHeadline(allReadings, r.individualId, test.id, event.date)?.percentile
                val delta = if (curPct != null && prevPct != null) curPct - prevPct else null
                rows += LeaderboardRow(
                    rank = 0,
                    individualId = r.individualId,
                    athleteName = athleteNameById[r.individualId] ?: "Unknown",
                    rawScore = r.rawScore,
                    unit = test.unit,
                    percentile = curPct,
                    classification = classifyPercentile(curPct),
                    classificationLabel = r.classification,
                    deltaPercentile = delta,
                    flagged = groupFlagsByAthlete.containsKey(r.individualId),
                    inputParadigm = test.inputParadigm,
                    sides = reading.sideBreakdown()
                )
            }
            val sorted = if (test.isHigherBetter)
                rows.sortedByDescending { it.rawScore ?: Double.NEGATIVE_INFINITY }
            else
                rows.sortedBy { it.rawScore ?: Double.POSITIVE_INFINITY }
            val ranked = sorted.mapIndexed { idx, row -> row.copy(rank = idx + 1) }
            leaderboardByTest[test.id] = ranked

            val absent = distinctAthletes.filter { it.id !in testedIds }.map { ind ->
                LeaderboardRow(
                    rank = 0,
                    individualId = ind.id,
                    athleteName = ind.fullName,
                    rawScore = null,
                    unit = test.unit,
                    percentile = null,
                    classification = Classification.NO_DATA,
                    classificationLabel = null,
                    deltaPercentile = null,
                    flagged = groupFlagsByAthlete.containsKey(ind.id),
                    absent = true,
                    inputParadigm = test.inputParadigm
                )
            }
            absentByTest[test.id] = absent
            missingByTest[test.id] = absent.map { it.athleteName }
        }

        // Group trend per test: using historical results across all group sessions
        val trendByTest = mutableMapOf<String, List<Pair<Long, Float>>>()
        for (test in distinctTests) {
            val byEvent = mutableListOf<Pair<Long, Float>>()
            for (ev in distinctSessions) {
                val pctiles = allReadings
                    .filter { it.eventId == ev.id && it.testId == test.id && it.individualId in athleteIdSet }
                    .mapNotNull { it.percentile }
                if (pctiles.isNotEmpty()) {
                    byEvent += ev.date to pctiles.average().toFloat()
                }
            }
            trendByTest[test.id] = byEvent.sortedBy { it.first }
        }

        SessionReportData(
            event = event,
            group = group,
            groupSessions = distinctSessions.reversed(),
            tests = distinctTests,
            leaderboardByTest = leaderboardByTest,
            absentByTest = absentByTest,
            missingByTest = missingByTest,
            groupTrendByTest = trendByTest,
            athletesTested = sessionReadings.map { it.individualId }.distinct().size,
            totalAthletes = distinctAthletes.size
        )
    }

    // ---------- Athlete Dashboard ----------

    override fun observeAthleteDashboard(athleteId: String, contextSessionId: String?): Flow<AthleteDashboardData?> = combine(
        people.getIndividualFlow(athleteId),
        people.getGroupsForIndividual(athleteId),
        testing.getAllResultsForIndividual(athleteId),
        testing.getAllEvents(),
        standards.getAllTests()
    ) { athlete, groups, allResults, allEvents, allTests ->
        if (athlete == null) return@combine null

        val testMap = allTests.associateBy { it.id }
        val ctxEvent = (contextSessionId?.let { cid -> allEvents.find { it.id == cid } })
            ?: allResults.mapNotNull { r -> allEvents.find { it.id == r.eventId } }.maxByOrNull { it.date }

        // One reading per test per session: best trial, weaker side of a bilateral test.
        val allReadings = readingsOf(allResults, allTests)

        val sessionReadings = if (ctxEvent != null) allReadings.filter { it.eventId == ctxEvent.id } else emptyList()
        val sessionAvg = calculateAthleteSessionAvg(sessionReadings.map { it.headline })

        val readingsByTest = allReadings.groupBy { it.testId }
        val tiles = readingsByTest.mapNotNull { (testId, readings) ->
            val test = testMap[testId] ?: return@mapNotNull null
            val sortedReadings = readings.sortedBy { it.recordedAt }
            val sorted = sortedReadings.map { it.headline }
            val latest = sorted.lastOrNull()
            val previous = if (sorted.size >= 2) sorted[sorted.size - 2] else null
            val latestPct = latest?.percentile
            val previousPct = previous?.percentile
            val deltaPct = if (latestPct != null && previousPct != null) latestPct - previousPct else null
            AthleteTestTile(
                test = test,
                latestResult = latest,
                classification = classifyPercentile(latest?.percentile),
                sparkline = normalizeForSparkline(sorted.map { it.rawScore }, test.isHigherBetter),
                rawSparkline = sorted.map { it.rawScore },
                deltaPercentile = deltaPct,
                sides = sortedReadings.lastOrNull()?.sideBreakdown()
            )
        }.sortedBy { it.test.name }

        val athleteGroupIds = groups.map { it.id }.toSet()
        val athleteGroupEvents = allEvents.filter { it.groupId != null && it.groupId in athleteGroupIds }
        val athleteGroupEventIds = athleteGroupEvents.map { it.id }.toSet()

        // Only tests that were actually performed in the athlete's group testing sessions
        val testsConductedInGroupEvents = if (athleteGroupEventIds.isNotEmpty()) {
            allResults
                .filter { it.eventId in athleteGroupEventIds }
                .map { it.testId }
                .toSet()
        } else {
            emptySet()
        }

        val takenIds = allResults.filter { it.individualId == athleteId }.map { it.testId }.toSet()
        // An athlete only has outstanding tests if their group performed them and this athlete missed them
        val outstanding = if (testsConductedInGroupEvents.isNotEmpty()) {
            val missedIds = testsConductedInGroupEvents - takenIds
            allTests.filter { it.id in missedIds }
        } else {
            emptyList()
        }

        val flags = mutableListOf<AthleteFlag>()
        for (g in groups) {
            val latestSession = allEvents
                .filter { it.groupId == g.id }
                .maxByOrNull { it.date }
            if (latestSession != null) {
                flags += computeSingleAthleteFlagsInMemory(g, athlete, latestSession, allReadings, testMap)
                    .filter { it.type != FlagType.MISSING_DATA }
            }
        }

        if (outstanding.isNotEmpty()) {
            val primaryGroup = groups.firstOrNull()
            flags += AthleteFlag(
                individualId = athleteId,
                athleteName = athlete.fullName,
                groupId = primaryGroup?.id ?: "",
                groupName = primaryGroup?.name ?: "",
                type = FlagType.MISSING_DATA,
                message = "Missing ${outstanding.size} expected test${if (outstanding.size == 1) "" else "s"}: ${outstanding.joinToString { it.name }}",
                testIds = outstanding.map { it.id },
                testNames = outstanding.map { it.name }
            )
        }

        AthleteDashboardData(
            athlete = athlete,
            groups = groups,
            contextSession = ctxEvent,
            athleteSessionAvgPctile = sessionAvg,
            sessionTestCount = sessionReadings.size,
            tiles = tiles,
            flags = flags.distinctBy { it.type to it.message },
            outstandingTests = outstanding
        )
    }

    // ---------- Athlete × Test detail ----------

    override fun observeAthleteTestDetail(
        athleteId: String,
        testId: String,
        contextSessionId: String?
    ): Flow<AthleteTestDetailData?> = combine(
        people.getIndividualFlow(athleteId),
        testing.getHistoryForTest(athleteId, testId),
        testing.getAllEvents(),
        standards.getAllTests()
    ) { athlete, history, allEvents, allTests ->
        val test = allTests.find { it.id == testId } ?: return@combine null
        if (athlete == null) return@combine null

        // Ordered by when the test happened (the event date); save time only orders trials within
        // one event. A backdated event's scores are typed in after later sessions, so sorting by
        // save time put it last and compared it with the wrong "previous" attempt.
        val eventsById = allEvents.associateBy { it.id }
        val dateOf = { r: TestResult -> eventsById[r.eventId]?.date ?: r.createdAt }
        val sortedHistory = history.sortedWith(compareBy(dateOf).thenBy { it.createdAt })

        // Trial position within its session and side, and which trial the session is scored by.
        // Without these, three same-day trials read like one result entered three times.
        val trialGroups = sortedHistory.groupBy { it.eventId to it.side }
        val readings = sortedHistory.toReadings(eventDateOf = { eventsById[it]?.date }) { test.readingRules }
        val bestTrialIds = readings
            .flatMap { listOfNotNull(it.left?.best, it.right?.best, it.unsided?.best) }
            .mapTo(HashSet()) { it.id }
        // toReadings sorts by when the session happened, so the last reading is the newest one.
        val latestHeadlineId = readings.lastOrNull()?.headline?.id

        val attempts = sortedHistory.mapIndexed { idx, r ->
            // Compare like with like: a left trial against the previous left trial, never
            // against the right leg recorded a moment earlier.
            val prev = sortedHistory.subList(0, idx).lastOrNull { it.side == r.side }
            val deltaRaw = prev?.let { r.rawScore - it.rawScore }
            val curPct = r.percentile
            val prevPct = prev?.percentile
            val deltaPct = if (curPct != null && prevPct != null) curPct - prevPct else null
            val ev = eventsById[r.eventId]
            AttemptRow(
                resultId = r.id,
                sessionId = r.eventId,
                sessionName = ev?.name ?: "Session",
                date = dateOf(r),
                rawScore = r.rawScore,
                percentile = curPct,
                classification = classifyPercentile(curPct),
                classificationLabel = r.classification,
                deltaRaw = deltaRaw,
                deltaPercentile = deltaPct,
                side = r.side,
                trialNumber = trialGroups.getValue(r.eventId to r.side).indexOf(r) + 1,
                trialCount = trialGroups.getValue(r.eventId to r.side).size,
                isBestTrial = r.id in bestTrialIds
            )
        }

        // Norm bands: in-memory evaluation using cached norm bands (0 probe sweeps!)
        val bands = try {
            sortedHistory.map { r ->
                val ageYears = if (r.ageAtTime > 0f) r.ageAtTime else athlete.currentAge.toFloat()
                val normBands = try {
                    standards.getNormBandsForAthleteTest(testId, athlete.sex, ageYears.toDouble())
                } catch (_: Exception) {
                    emptyList()
                }
                NormBandsForAge(
                    date = dateOf(r),
                    ageYears = ageYears,
                    superiorMin = bandEntryScore(normBands, Classification.SUPERIOR, test.isHigherBetter),
                    healthyMin = bandEntryScore(normBands, Classification.HEALTHY, test.isHigherBetter),
                    needsMax = bandExitScore(normBands, Classification.NEEDS_IMPROVEMENT, test.isHigherBetter)
                )
            }
        } catch (_: Exception) {
            emptyList()
        }

        val ctxEvent = contextSessionId?.let { cid -> allEvents.find { it.id == cid } }
            ?: sortedHistory.lastOrNull()?.let { r -> allEvents.find { it.id == r.eventId } }
        val peer = try {
            ctxEvent?.let { ev ->
                ev.groupId?.let { gid -> buildPeerLeaderboard(ev.id, gid, test) }
            }
        } catch (_: Exception) {
            null
        }

        AthleteTestDetailData(
            athlete = athlete,
            test = test,
            attempts = attempts,
            attemptsBySide = if (test.isBilateral) {
                attempts.filter { it.side != null }.groupBy { it.side!! }
            } else emptyMap(),
            latestHeadline = attempts.firstOrNull { it.resultId == latestHeadlineId },
            bandsByDate = bands,
            peerLeaderboard = peer,
            contextSession = ctxEvent
        )
    }

    // ───────────────────────── Helpers ─────────────────────────

    private suspend fun expectedTestsForAthlete(athlete: Individual): List<FitnessTest> {
        val ageYears = athlete.currentAge.toDouble()
        val all = standards.getAllTests().first()
        val out = mutableListOf<FitnessTest>()
        for (t in all) {
            val normBands = standards.getNormBandsForAthleteTest(t.id, athlete.sex, ageYears)
            if (normBands.isNotEmpty()) out += t
        }
        return out
    }

    /**
     * Every report reduces trial rows through [toReadings] (domain/model/reports/TestReading.kt):
     * one reading per athlete × test × session, its headline being the best trial — or, for a
     * bilateral test, the weaker side's best. Screens used to pick "latest row" or "best row" each
     * their own way, and with two sides per test either rule silently kept one leg.
     *
     * [knownTests] supplies direction and range; anything it lacks (an archived test) is looked
     * up through getTestById, which doesn't filter archived rows.
     */
    private suspend fun readingsOf(results: List<TestResult>, knownTests: Collection<FitnessTest>): List<TestReading> {
        if (results.isEmpty()) return emptyList()
        val rules = HashMap<String, ReadingRules>()
        knownTests.forEach { rules[it.id] = it.readingRules }
        results.map { it.testId }.distinct().filterNot { it in rules }.forEach { id ->
            standards.getTestById(id)?.let { rules[id] = it.readingRules }
        }
        // Date each reading by its event, so a backdated session orders where it happened.
        val eventDates = testing.getAllEvents().first().associate { it.id to it.date }
        return results.toReadings(eventDates::get) { rules[it] }
    }

    /** Headline of the athlete's most recent reading of [testId] dated before [before] (an event date). */
    private fun previousHeadline(readings: List<TestReading>, athleteId: String, testId: String, before: Long): TestResult? =
        readings.filter { it.individualId == athleteId && it.testId == testId && it.recordedAt < before }
            .maxByOrNull { it.recordedAt }?.headline

    /** One flag per bilateral test whose left/right gap reaches [AsymmetryThresholds.FLAG_PERCENT]. */
    private fun asymmetryFlags(
        group: Group,
        athleteNames: Map<String, String>,
        readings: List<TestReading>,
        tests: Map<String, FitnessTest>
    ): List<AthleteFlag> = readings.mapNotNull { reading ->
        val asym = reading.asymmetry ?: return@mapNotNull null
        if (asym.level != AsymmetryLevel.FLAG) return@mapNotNull null
        val test = tests[reading.testId]
        val testName = test?.name ?: "a test"
        AthleteFlag(
            individualId = reading.individualId,
            athleteName = athleteNames[reading.individualId] ?: "Unknown",
            groupId = group.id,
            groupName = group.name,
            type = FlagType.ASYMMETRY,
            message = "${asym.describe(test?.unit.orEmpty())} on $testName",
            testId = reading.testId,
            testName = testName
        )
    }

    private suspend fun computeSingleAthleteFlagsInMemory(
        group: Group,
        athlete: Individual,
        latestSession: TestingEvent,
        allReadings: List<TestReading>,
        tests: Map<String, FitnessTest>
    ): List<AthleteFlag> {
        val latestReadings = allReadings.filter { it.eventId == latestSession.id && it.individualId == athlete.id }

        if (latestReadings.isEmpty()) {
            return listOf(
                AthleteFlag(
                    individualId = athlete.id,
                    athleteName = athlete.fullName,
                    groupId = group.id,
                    groupName = group.name,
                    type = FlagType.ABSENT,
                    message = "Did not test in latest session"
                )
            )
        }

        val prevMap = mutableMapOf<Pair<String, String>, TestResult>()
        for (r in latestReadings) {
            val prev = previousHeadline(allReadings, athlete.id, r.testId, latestSession.date) ?: continue
            prevMap[athlete.id to r.testId] = prev
        }

        return getAthleteFlags(
            groupId = group.id,
            groupName = group.name,
            latestSessionResults = latestReadings.map { it.headline },
            previousSessionResultsByAthleteAndTest = prevMap,
            athletesInGroup = listOf(athlete.id to athlete.fullName),
            expectedTestsByAthlete = emptyMap()
        ) + asymmetryFlags(group, mapOf(athlete.id to athlete.fullName), latestReadings, tests)
    }

    private suspend fun computeGroupFlagsInMemory(
        group: Group,
        athletes: List<Individual>,
        latestSession: TestingEvent,
        allReadings: List<TestReading>,
        tests: Map<String, FitnessTest>
    ): List<AthleteFlag> {
        if (athletes.isEmpty()) return emptyList()
        val athleteIds = athletes.map { it.id }.toSet()
        val latestReadings = allReadings.filter { it.eventId == latestSession.id && it.individualId in athleteIds }

        val prevMap = mutableMapOf<Pair<String, String>, TestResult>()
        val distinctTestsInEvent = latestReadings.map { it.testId }.distinct()
        for (a in athletes) {
            for (testId in distinctTestsInEvent) {
                val prev = previousHeadline(allReadings, a.id, testId, latestSession.date) ?: continue
                prevMap[a.id to testId] = prev
            }
        }

        val expected = athletes.associate { a ->
            a.id to distinctTestsInEvent.toSet()
        }

        return getAthleteFlags(
            groupId = group.id,
            groupName = group.name,
            latestSessionResults = latestReadings.map { it.headline },
            previousSessionResultsByAthleteAndTest = prevMap,
            athletesInGroup = athletes.map { it.id to it.fullName },
            expectedTestsByAthlete = expected
        ) + asymmetryFlags(group, athletes.associate { it.id to it.fullName }, latestReadings, tests)
    }

    private suspend fun computeSessionFlagCountInMemory(
        group: Group,
        athletes: List<Individual>,
        event: TestingEvent,
        allReadings: List<TestReading>,
        tests: Map<String, FitnessTest>
    ): Int = computeGroupFlagsInMemory(group, athletes, event, allReadings, tests)
        .distinctBy { it.individualId to it.type }.size

    private suspend fun buildPeerLeaderboard(
        sessionId: String,
        groupId: String,
        test: FitnessTest
    ): List<LeaderboardRow> {
        val athletes = people.getIndividualsInGroup(groupId).first()
        // One row per athlete: their reading (best trial, weaker side), the same rule observeSessionReport uses, so
        // the Peers sheet and the Event Report never rank an athlete differently. Without this,
        // every trial or re-entry showed as its own row.
        val readings = readingsOf(
            testing.getEventResults(sessionId).first().filter { it.testId == test.id },
            listOf(test)
        )
        val rows = readings.map { reading ->
            val r = reading.headline
            LeaderboardRow(
                rank = 0,
                individualId = r.individualId,
                athleteName = athletes.firstOrNull { it.id == r.individualId }?.fullName ?: "Unknown",
                rawScore = r.rawScore,
                unit = test.unit,
                percentile = r.percentile,
                classification = classifyPercentile(r.percentile),
                classificationLabel = r.classification,
                deltaPercentile = null,
                flagged = false,
                inputParadigm = test.inputParadigm,
                sides = reading.sideBreakdown()
            )
        }
        val sorted = if (test.isHigherBetter)
            rows.sortedByDescending { it.rawScore ?: Double.NEGATIVE_INFINITY }
        else
            rows.sortedBy { it.rawScore ?: Double.POSITIVE_INFINITY }
        return sorted.mapIndexed { idx, r -> r.copy(rank = idx + 1) }
    }

    private fun normalizeForSparkline(scores: List<Double>, isHigherBetter: Boolean): List<Float> {
        if (scores.isEmpty()) return emptyList()
        if (scores.size == 1) return listOf(0.5f)
        val min = scores.min()
        val max = scores.max()
        if (max == min) return scores.map { 0.5f }
        return scores.map { s ->
            val n = ((s - min) / (max - min)).toFloat()
            if (isHigherBetter) n else 1f - n
        }
    }
}

/**
 * The weakest raw score still graded [zone] — where a coach's athlete crosses *into* that zone.
 * Null when no band for this athlete's sex/age classifies to [zone].
 *
 * Bands are matched by classification, not by nearest percentile. Norm rows store a
 * representative percentile per band (20 / 60 / 90), and the nearest-percentile lookup this
 * replaced asked for p35 as "Healthy" — which is nearer 20 than 60, so the Healthy benchmark line
 * was drawn at the Needs Improvement floor.
 */
internal fun bandEntryScore(bands: List<NormReference>, zone: Classification, isHigherBetter: Boolean): Double? {
    val band = bands.firstOrNull { PerformanceThresholds.classify(it.percentile) == zone } ?: return null
    val lo = minOf(band.minScore, band.maxScore)
    val hi = maxOf(band.minScore, band.maxScore)
    return if (isHigherBetter) lo else hi
}

/** The strongest raw score still graded [zone] — the edge an athlete leaves it by. */
internal fun bandExitScore(bands: List<NormReference>, zone: Classification, isHigherBetter: Boolean): Double? {
    val band = bands.firstOrNull { PerformanceThresholds.classify(it.percentile) == zone } ?: return null
    val lo = minOf(band.minScore, band.maxScore)
    val hi = maxOf(band.minScore, band.maxScore)
    return if (isHigherBetter) hi else lo
}
