package com.vamshi.field.domain.usecase.testing

import com.vamshi.field.domain.logging.AppLogger
import com.vamshi.field.domain.logging.NoOpAppLogger
import com.vamshi.field.domain.model.reports.TestReading
import com.vamshi.field.domain.model.reports.toReadings
import com.vamshi.field.domain.repository.StandardsRepository
import com.vamshi.field.domain.repository.TestingRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import javax.inject.Inject

/** One frame of the radar time-lapse: the athlete's web as it stood after one testing session. */
data class RadarTimelineSnapshot(
    /** The session (event) id this frame was taken at. */
    val id: String,
    val timestampMillis: Long,
    /** "10 Aug", or "10 Aug '25" when the timeline spans more than one calendar year. */
    val dateLabel: String,
    /** The event's title; null when the event row can't be found. */
    val sessionLabel: String? = null,
    val radarData: AthleteRadarData,
    /** Categories that received at least one new scored (percentile-bearing) test in this frame. */
    val updatedCategoryIds: Set<String>
)

data class AthleteRadarTimeline(
    val individualId: String,
    /** Oldest -> newest. Empty when the athlete has no results. */
    val snapshots: List<RadarTimelineSnapshot>
)

/**
 * Builds the time-lapse for the athlete radar: one snapshot per testing session, oldest first.
 *
 * Each snapshot **carries forward**: a test the athlete didn't take in that session keeps its
 * reading from the most recent earlier session, so the web only moves where something was
 * actually re-tested. Readings come from [toReadings] (best trial, weaker side of a bilateral
 * test) and spokes from the same [RadarCatalog.aggregate] as [GetAthleteRadarDataUseCase], so the
 * last snapshot is exactly the live radar.
 *
 * Sessions are ordered by the event's date (falling back to when its first result was saved if
 * the event row is missing), ties broken by that first-result time and then id, so a back-dated
 * event slots into history where the coach dated it.
 */
class GetAthleteRadarTimelineUseCase @Inject constructor(
    private val testingRepository: TestingRepository,
    private val standardsRepository: StandardsRepository,
    private val logger: AppLogger = NoOpAppLogger
) {
    /** Overridable for tests; the app always uses the device's zone and locale. */
    internal var zoneId: ZoneId = ZoneId.systemDefault()
    internal var locale: Locale = Locale.getDefault()

    suspend operator fun invoke(individualId: String): AthleteRadarTimeline = withContext(Dispatchers.IO) {
        val allResults = testingRepository.getAllResultsForIndividual(individualId).first()
        if (allResults.isEmpty()) return@withContext AthleteRadarTimeline(individualId, emptyList())

        val catalog = loadRadarCatalog(standardsRepository, allResults)
        val readings = allResults.toReadings { catalog.testMap[it]?.readingRules }

        val sessions = readings.groupBy { it.eventId }.map { (eventId, sessionReadings) ->
            val event = testingRepository.getEventById(eventId)
            val firstSaved = sessionReadings.minOf { r -> r.allTrials.minOf { it.createdAt } }
            Session(
                eventId = eventId,
                timestamp = event?.date ?: firstSaved,
                firstSaved = firstSaved,
                title = event?.name?.takeIf { it.isNotBlank() },
                readings = sessionReadings
            )
        }.sortedWith(compareBy<Session>({ it.timestamp }, { it.firstSaved }, { it.eventId }))

        val formatter = dateFormatter(sessions.first().timestamp, sessions.last().timestamp)
        val carried = LinkedHashMap<String, TestReading>()
        val snapshots = sessions.map { session ->
            session.readings.forEach { carried[it.testId] = it }
            val updated = session.readings.mapNotNullTo(LinkedHashSet()) { reading ->
                if (reading.percentile == null) null
                else catalog.testMap[reading.testId]?.categoryId
            }
            RadarTimelineSnapshot(
                id = session.eventId,
                timestampMillis = session.timestamp,
                dateLabel = formatter.format(Instant.ofEpochMilli(session.timestamp)),
                sessionLabel = session.title,
                radarData = catalog.aggregate(individualId, carried.values.map { it.headline }, logger),
                updatedCategoryIds = updated
            )
        }
        AthleteRadarTimeline(individualId, snapshots)
    }

    private fun dateFormatter(oldest: Long, newest: Long): DateTimeFormatter {
        val firstYear = Instant.ofEpochMilli(oldest).atZone(zoneId).year
        val lastYear = Instant.ofEpochMilli(newest).atZone(zoneId).year
        val pattern = if (firstYear == lastYear) "d MMM" else "d MMM ''yy"
        return DateTimeFormatter.ofPattern(pattern, locale).withZone(zoneId)
    }

    private class Session(
        val eventId: String,
        val timestamp: Long,
        val firstSaved: Long,
        val title: String?,
        val readings: List<TestReading>
    )
}
