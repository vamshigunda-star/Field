package com.vamshi.field.domain.usecase.testing

import com.vamshi.field.domain.logging.AppLogger
import com.vamshi.field.domain.model.standards.FitnessTest
import com.vamshi.field.domain.model.standards.RadarAxis
import com.vamshi.field.domain.model.standards.TestCategory
import com.vamshi.field.domain.model.testing.TestResult
import com.vamshi.field.domain.repository.StandardsRepository
import kotlinx.coroutines.flow.first

/**
 * The categories (spokes, in sort order) and every test an athlete's results refer to.
 * Shared by [GetAthleteRadarDataUseCase] and [GetAthleteRadarTimelineUseCase] so the live
 * radar and every frame of the time-lapse are built by the same rule.
 */
internal class RadarCatalog(
    val categories: List<TestCategory>,
    val testMap: Map<String, FitnessTest>
) {
    /**
     * One spoke per category: the average percentile of [headlines] (one reading headline per
     * test) in that category. A headline with no percentile (no norm matched) is skipped so it
     * doesn't drag the average toward zero; a category with no data renders a 0-length spoke.
     */
    fun aggregate(individualId: String, headlines: List<TestResult>, logger: AppLogger): AthleteRadarData {
        val testsByCategory = mutableMapOf<String, MutableList<Int>>()
        for (result in headlines) {
            val test = testMap[result.testId]
            if (test == null) {
                logger.warn("GetAthleteRadarData", "Test not found: ${result.testId}")
                continue
            }
            val percentile = result.percentile ?: continue
            testsByCategory.getOrPut(test.categoryId) { mutableListOf() }.add(percentile)
        }

        val axisScores = categories.map { category ->
            val percentiles = testsByCategory[category.id].orEmpty()
            val score = if (percentiles.isEmpty()) 0f
                        else (percentiles.average().toFloat() / 100f).coerceIn(0f, 1f)
            RadarAxisScore(
                axis = category.radarAxis ?: RadarAxis.STRENGTH,
                normalizedScore = score,
                testCount = percentiles.size,
                label = category.name,
                categoryId = category.id
            )
        }
        return AthleteRadarData(individualId = individualId, axisScores = axisScores)
    }
}

/**
 * Categories and tests are read fresh on every call. They used to be memoised for the life of the
 * ViewModel, so a custom test created afterwards was missing from the map and its results were
 * dropped from the radar. getAllTests() hides archived tests; their results still belong on the
 * radar, so any id it misses is resolved through getTestById, which doesn't filter archived rows.
 */
internal suspend fun loadRadarCatalog(
    standardsRepository: StandardsRepository,
    results: List<TestResult>
): RadarCatalog {
    val categories = standardsRepository.getAllCategories().first().sortedBy { it.sortOrder }
    val testMap: Map<String, FitnessTest> = standardsRepository.getAllTests().first()
        .associateBy { it.id }
        .let { live ->
            val missing = results.map { it.testId }.distinct().filterNot { it in live }
            live + missing.mapNotNull { id -> standardsRepository.getTestById(id)?.let { id to it } }
        }
    return RadarCatalog(categories, testMap)
}
