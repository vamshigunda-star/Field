package com.vamshi.field.domain.usecase.testing

import com.vamshi.field.domain.logging.AppLogger
import com.vamshi.field.domain.logging.NoOpAppLogger
import com.vamshi.field.domain.model.people.BiologicalSex
import com.vamshi.field.domain.model.standards.InterpretationStrategy
import com.vamshi.field.domain.model.testing.BodySide
import com.vamshi.field.domain.model.testing.CaptureMethod
import com.vamshi.field.domain.model.testing.TestResult
import com.vamshi.field.domain.repository.StandardsRepository
import com.vamshi.field.domain.repository.TestingRepository
import com.vamshi.field.domain.usecase.standards.CalculatePercentileUseCase
import java.util.UUID
import javax.inject.Inject

class RecordTestResultUseCase @Inject constructor(
    private val repository: TestingRepository,
    private val calculatePercentile: CalculatePercentileUseCase,
    private val standardsRepository: StandardsRepository,
    private val logger: AppLogger = NoOpAppLogger
) {
    suspend operator fun invoke(
        eventId: String,
        individualId: String,
        testId: String,
        rawScore: Double,
        ageAtTime: Float,
        sex: BiologicalSex,
        captureMethod: CaptureMethod = CaptureMethod.MANUAL_ENTRY,
        // Pass an existing result's id and createdAt to correct it in place: saveResult replaces
        // by primary key, so the trial keeps its position and the percentile is recomputed.
        // Deleting and re-recording instead lost the trial when the new score failed validation.
        // Null = a new trial. A correction passes the existing row's id (see above).
        resultId: String? = null,
        createdAt: Long = System.currentTimeMillis(),
        // LEFT/RIGHT for a bilateral test. Required for a new trial of one; forbidden on a
        // single-score test. A correction may keep null: that is a result recorded before
        // sides existed (DB v18), and nothing should guess which leg it was.
        side: BodySide? = null
    ): TestResult {
        val test = standardsRepository.getTestById(testId)
        if (test == null) {
            // FK on test_results.testId would reject a save anyway, but a missing
            // test here also means we have no isHigherBetter / interpretation hint.
            // Loud warning so it shows up in logcat instead of failing opaquely on insert.
            logger.warn("RecordTestResult", "Unknown testId=$testId — proceeding without interpretation")
        } else {
            if (test.validMin != null && rawScore < test.validMin) {
                throw IllegalArgumentException("Score $rawScore is below minimum valid value (${test.validMin}) for ${test.name}")
            }
            if (test.validMax != null && rawScore > test.validMax) {
                throw IllegalArgumentException("Score $rawScore exceeds maximum valid value (${test.validMax}) for ${test.name}")
            }
            if (test.isBilateral && side == null && resultId == null) {
                throw IllegalArgumentException("Choose left or right for ${test.name}")
            }
            if (!test.isBilateral && side != null) {
                throw IllegalArgumentException("${test.name} is a single-score test and has no side")
            }
        }

        val percentileResult = when (test?.interpretationStrategy) {
            InterpretationStrategy.NORM_LOOKUP ->
                calculatePercentile(testId, rawScore, ageAtTime.toDouble(), sex)
            InterpretationStrategy.CALCULATED ->
                null // placeholder until CalculationEngine is built
            InterpretationStrategy.NONE, null ->
                null
        }

        val result = TestResult(
            id = resultId ?: UUID.randomUUID().toString(),
            eventId = eventId,
            individualId = individualId,
            testId = testId,
            rawScore = rawScore,
            ageAtTime = ageAtTime,
            percentile = percentileResult?.percentile,
            classification = percentileResult?.classification,
            normVariantUsed = percentileResult?.variant,
            captureMethod = captureMethod,
            createdAt = createdAt,
            side = side
        )
        try {
            repository.saveResult(result)
        } catch (e: Exception) {
            // FK violation, IO failure, etc. Log loudly so submit-loop callers can
            // correlate which (event, athlete, test) failed instead of seeing a bare
            // "Submit failed" toast.
            logger.error(
                "RecordTestResult",
                "saveResult FAILED eventId=$eventId individualId=$individualId testId=$testId rawScore=$rawScore",
                e
            )
            throw e
        }
        return result
    }
}
