package com.vamshi.field.domain.usecase.testing

import com.vamshi.field.domain.model.standards.InputParadigm
import com.vamshi.field.domain.model.reports.SideBreakdown
import com.vamshi.field.domain.model.reports.sideBreakdown
import com.vamshi.field.domain.model.reports.toReadings
import com.vamshi.field.domain.repository.PeopleRepository
import com.vamshi.field.domain.repository.StandardsRepository
import com.vamshi.field.domain.repository.TestingRepository
import kotlinx.coroutines.flow.first
import javax.inject.Inject

// --- Output Models ---

data class LeaderboardEntry(
    val rank: Int,
    val individualId: String,
    val athleteName: String,
    val rawScore: Double,
    val unit: String,
    val percentile: Int?,
    val classification: String?,
    val isImproved: Boolean?,        // null if no previous result exists
    val inputParadigm: InputParadigm = InputParadigm.NUMERIC,
    // Left/right detail of a bilateral test; rawScore/percentile above are the weaker side.
    val sides: SideBreakdown? = null
)

data class GroupLeaderboard(
    val eventId: String?, // Optional
    val testId: String,
    val testName: String,
    val isHigherBetter: Boolean,
    val entries: List<LeaderboardEntry>  // ordered rank 1 → last
)

// --- Use Case ---

class GetGroupLeaderboardUseCase @Inject constructor(
    private val testingRepository: TestingRepository,
    private val peopleRepository: PeopleRepository,
    private val standardsRepository: StandardsRepository
) {
    suspend operator fun invoke(
        eventId: String?,
        testId: String,
        groupId: String
    ): GroupLeaderboard? {

        // Step 1: Fetch test metadata
        val test = standardsRepository.getTestById(testId) ?: return null

        // Step 2: Fetch all individuals in this group
        val individuals = peopleRepository
            .getIndividualsInGroup(groupId)
            .first()

        val groupAthleteIds = individuals.map { it.id }.toSet()
        val nameMap = individuals.associate { it.id to it.fullName }

        // Step 3: one reading per athlete (best trial; weaker side of a bilateral test — see
        // TestReading). Every trial used to become a row, and the screen keys rows by athlete id,
        // so a multi-trial test crashed the leaderboard; a side per row would do the same.
        val rules = test.readingRules
        // Readings are dated by their event, so a backdated session counts as "last time" only
        // for sessions that came after it, whenever its scores were typed in.
        val eventDates = testingRepository.getAllEvents().first().associate { it.id to it.date }
        val historyByAthlete = individuals.associate { ind ->
            ind.id to testingRepository.getHistoryForTest(ind.id, testId).first()
                .toReadings(eventDates::get) { rules }
        }
        val readings = if (eventId != null) {
            testingRepository
                .getEventResults(eventId)
                .first()
                .filter { it.testId == testId && it.individualId in groupAthleteIds }
                .toReadings(eventDates::get) { rules }
        } else {
            // "All Time" mode: each athlete's latest session on this test
            historyByAthlete.values.mapNotNull { history -> history.maxByOrNull { it.recordedAt } }
        }

        // Step 4: isImproved compares the headline with the athlete's previous session's headline
        val entries = readings.map { reading ->
            val result = reading.headline
            val previous = historyByAthlete[reading.individualId].orEmpty()
                // Earlier sessions only: another trial from this same session isn't "last time".
                .filter { it.eventId != reading.eventId && it.recordedAt < reading.recordedAt }
                .maxByOrNull { it.recordedAt }?.headline

            val isImproved = previous?.let {
                val delta = result.rawScore - it.rawScore
                if (test.isHigherBetter) delta > 0 else delta < 0
            }

            LeaderboardEntry(
                rank = 0,            // placeholder
                individualId = reading.individualId,
                athleteName = nameMap[reading.individualId] ?: "Unknown",
                rawScore = result.rawScore,
                unit = test.unit,
                percentile = result.percentile,
                classification = result.classification,
                isImproved = isImproved,
                inputParadigm = test.inputParadigm,
                sides = reading.sideBreakdown()
            )
        }

        // Step 6: Sort by rawScore — direction depends on test type
        val sorted = if (test.isHigherBetter) {
            entries.sortedByDescending { it.rawScore }  // PACER: more laps = rank 1
        } else {
            entries.sortedBy { it.rawScore }             // mile run: less time = rank 1
        }

        // Step 7: Assign final rank by position (1-indexed)
        val ranked = sorted.mapIndexed { index, entry ->
            entry.copy(rank = index + 1)
        }

        return GroupLeaderboard(
            eventId = eventId,
            testId = testId,
            testName = test.name,
            isHigherBetter = test.isHigherBetter,
            entries = ranked
        )
    }
}

