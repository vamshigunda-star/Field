package com.vamshi.field.domain.usecase.testing

import com.vamshi.field.domain.logging.AppLogger
import com.vamshi.field.domain.logging.NoOpAppLogger
import com.vamshi.field.domain.model.reports.latestPerAthleteAndTest
import com.vamshi.field.domain.model.reports.toReadings
import com.vamshi.field.domain.model.standards.RadarAxis
import com.vamshi.field.domain.repository.StandardsRepository
import com.vamshi.field.domain.repository.TestingRepository
import kotlinx.coroutines.flow.first
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * One spoke on the radar chart.
 *
 * - `axis` is the legacy domain enum (used by Analytics aggregations).
 * - `label` is the display string the chart should render at the spoke (defaults
 *   to a title-cased version of `axis.name` so Analytics keeps working).
 * - `normalizedScore` is in [0f, 1f] — derived from average percentile (0–100).
 * - `categoryId` lets the Athlete radar identify which category this spoke
 *   represents (Analytics leaves it null since it aggregates by axis).
 */
data class RadarAxisScore(
    val axis: RadarAxis,
    val normalizedScore: Float,
    val testCount: Int,
    val label: String = axis.name.lowercase().replaceFirstChar { it.uppercase() },
    val categoryId: String? = null
)

data class AthleteRadarData(
    val individualId: String,
    val axisScores: List<RadarAxisScore>
)

class GetAthleteRadarDataUseCase @Inject constructor(
    private val testingRepository: TestingRepository,
    private val standardsRepository: StandardsRepository,
    private val logger: AppLogger = NoOpAppLogger
) {
    /**
     * Builds the radar-chart payload for a single athlete.
     *
     * Per CLAUDE.md the radar must have **one spoke per fitness category** (6
     * total). We iterate categories — not `RadarAxis.values()` — so that:
     *   • the spoke set always matches the seeded categories (no phantom
     *     SPEED/BALANCE spokes that the seed data never populates), and
     *   • categories with no data still render a 0-length spoke instead of
     *     being silently dropped from the chart.
     *
     * Score = average percentile of the athlete's latest **reading** per test in
     * that category (see [toReadings]): the best trial of the latest session, and for
     * a bilateral test the weaker side's best — so a two-sided test counts once, and a
     * red leg isn't hidden behind a green one. It used to take the latest *row*, which
     * meant the last (often tired) trial, and with sides would have kept whichever leg
     * was saved last. Tests with a null percentile (no matching norm) are skipped so
     * they don't drag the average toward zero.
     *
     * Categories and tests are read fresh on every call. They used to be memoised for the
     * life of the ViewModel, so a custom test created afterwards was missing from the map and
     * its results were dropped from the radar.
     */
    suspend operator fun invoke(individualId: String): AthleteRadarData = withContext(Dispatchers.IO) {
        val allResults = testingRepository.getAllResultsForIndividual(individualId).first()
        val catalog = loadRadarCatalog(standardsRepository, allResults)
        // "Latest" means the most recent event date, not the most recently typed scores.
        val eventDates = testingRepository.getAllEvents().first().associate { it.id to it.date }
        val latestHeadlines = allResults
            .toReadings(eventDates::get) { catalog.testMap[it]?.readingRules }
            .latestPerAthleteAndTest()
            .map { it.headline }
        catalog.aggregate(individualId, latestHeadlines, logger)
    }
}
