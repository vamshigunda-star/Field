package com.vamshi.field.domain.usecase.testing

import com.vamshi.field.domain.model.people.Individual
import com.vamshi.field.domain.model.standards.FitnessTest
import com.vamshi.field.domain.model.standards.InterpretationStrategy
import com.vamshi.field.domain.repository.StandardsRepository
import com.vamshi.field.domain.repository.TestingRepository
import com.vamshi.field.domain.usecase.standards.CalculatePercentileUseCase
import kotlinx.coroutines.flow.first
import javax.inject.Inject

/**
 * Grades every saved result of an athlete again from their current date of birth and sex.
 *
 * Saved results keep the age and grade from the moment they were recorded, and nearly every
 * screen (reports included) shows that saved grade. So when a coach corrects a wrong birth date
 * or sex, nothing visible changes unless the results are graded again — this does that.
 *
 * Same rule as [RecordTestResultUseCase]: age in whole years on the event's date, norm lookup
 * only for NORM_LOOKUP tests. It deliberately doesn't call that use case per row: recording
 * re-validates score range and sides, and a result that was valid when recorded must not fail
 * because the athlete's birthday was fixed. Only `ageAtTime` and the grade fields change; the
 * score, side, timestamps and ids are kept, so trial order and readings don't move.
 */
class RegradeAthleteResultsUseCase @Inject constructor(
    private val testingRepository: TestingRepository,
    private val standardsRepository: StandardsRepository,
    private val calculatePercentile: CalculatePercentileUseCase
) {
    /** Returns how many results were rewritten. */
    suspend operator fun invoke(athlete: Individual): Int {
        val results = testingRepository.getAllResultsForIndividual(athlete.id).first()
        if (results.isEmpty()) return 0

        val eventDates = testingRepository.getAllEvents().first().associate { it.id to it.date }
        val tests: Map<String, FitnessTest?> = results.map { it.testId }.distinct()
            .associateWith { standardsRepository.getTestById(it) }

        val regraded = results.map { r ->
            val age = athlete.ageOn(eventDates[r.eventId] ?: r.createdAt).toFloat()
            if (tests[r.testId]?.interpretationStrategy == InterpretationStrategy.NORM_LOOKUP) {
                val grade = calculatePercentile(r.testId, r.rawScore, age.toDouble(), athlete.sex)
                r.copy(
                    ageAtTime = age,
                    percentile = grade?.percentile,
                    classification = grade?.classification,
                    normVariantUsed = grade?.variant
                )
            } else {
                r.copy(ageAtTime = age)
            }
        }
        testingRepository.saveResults(regraded)
        return regraded.size
    }
}
