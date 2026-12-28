package com.vamshi.field.domain.usecase.testing

import com.vamshi.field.domain.model.people.Individual
import com.vamshi.field.domain.model.standards.FitnessTest
import com.vamshi.field.domain.model.testing.BodySide
import com.vamshi.field.domain.model.testing.TestResult
import com.vamshi.field.domain.repository.PeopleRepository
import com.vamshi.field.domain.repository.TestingRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import javax.inject.Inject

data class TestingGridData(
    val students: List<Individual>,
    val tests: List<FitnessTest>,
    val results: List<TestResult>
) {
    /**
     * First result per (athlete id, test id). The grid reads one per row, and scanning
     * [results] for each row made every recomposition O(rows x results).
     */
    val resultByAthleteAndTest: Map<Pair<String, String>, TestResult> = buildMap {
        for (result in results) {
            val key = result.individualId to result.testId
            if (key !in this) put(key, result)
        }
    }

    /** Trials recorded per (athlete id, test id), built once so the grid never counts during composition. */
    val trialCount: Map<Pair<String, String>, Int> =
        results.groupingBy { it.individualId to it.testId }.eachCount()

    /** Newest result per (athlete id, test id, side), for the two halves of a bilateral cell. */
    val resultBySide: Map<Triple<String, String, BodySide>, TestResult> = buildMap {
        for (result in results) {
            val side = result.side ?: continue
            val key = Triple(result.individualId, result.testId, side)
            if (key !in this) put(key, result)
        }
    }

    /** Trials per side: a bilateral test's `trialsPerAthlete` budget applies to each side. */
    val trialCountBySide: Map<Triple<String, String, BodySide>, Int> =
        results.filter { it.side != null }
            .groupingBy { Triple(it.individualId, it.testId, it.side!!) }.eachCount()

    /** Cells with at least one score — one per athlete × test, however many trials or sides. */
    val recordedCellCount: Int get() = resultByAthleteAndTest.size

    /** Athletes with at least one score in this session. */
    val testedAthleteCount: Int = results.mapTo(HashSet()) { it.individualId }.size

    /**
     * Athletes with at least one blank test. Reports have no separate "absent" record: an
     * athlete with no result for a test is listed as Absent for it, so this is how many will be.
     */
    val athletesWithBlanksCount: Int = students.count { student ->
        tests.any { test -> (student.id to test.id) !in resultByAthleteAndTest }
    }

    /**
     * The side to record next: the one with fewer trials, right on a tie. Alternating sides
     * (R1, L1, R2, L2 …) keeps fatigue and learning from all landing on one leg.
     */
    fun nextSide(athleteId: String, testId: String): BodySide {
        val right = trialCountBySide[Triple(athleteId, testId, BodySide.RIGHT)] ?: 0
        val left = trialCountBySide[Triple(athleteId, testId, BodySide.LEFT)] ?: 0
        return if (left < right) BodySide.LEFT else BodySide.RIGHT
    }
}

class GetTestingGridDataUseCase @Inject constructor(
    private val peopleRepository: PeopleRepository,
    private val testingRepository: TestingRepository
) {
    fun invoke(eventId: String, groupId: String): Flow<TestingGridData> {
        val studentsFlow = peopleRepository.getIndividualsInGroup(groupId)
        val testsFlow = testingRepository.getTestsForEvent(eventId)
        val resultsFlow = testingRepository.getEventResults(eventId)

        return combine(studentsFlow, testsFlow, resultsFlow) { students, tests, results ->
            TestingGridData(
                students = students,
                tests = tests,
                results = results
            )
        }
    }
}
