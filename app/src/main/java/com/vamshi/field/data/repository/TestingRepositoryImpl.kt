package com.vamshi.field.data.repository

import com.vamshi.field.data.local.daos.testing.TestingDao
import com.vamshi.field.data.local.entities.testing.EventTestCrossRef
import com.vamshi.field.data.mapper.people.toDomain
import com.vamshi.field.data.mapper.standards.toDomain
import com.vamshi.field.data.mapper.testing.toDomain
import com.vamshi.field.data.mapper.testing.toEntity
import com.vamshi.field.data.local.entities.testing.TestResultEntity
import com.vamshi.field.data.local.entities.testing.TestingEventEntity
import com.vamshi.field.domain.model.demo.DemoDataIds
import com.vamshi.field.domain.model.demo.SampleDataLockedException
import com.vamshi.field.domain.model.people.Individual
import com.vamshi.field.domain.model.standards.FitnessTest
import com.vamshi.field.domain.model.testing.TestResult
import com.vamshi.field.domain.model.testing.TestingEvent
import com.vamshi.field.domain.repository.SampleDataPreferences
import com.vamshi.field.domain.repository.TestingRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import javax.inject.Inject

/**
 * List streams drop sample events and results while sample data is hidden
 * ([SampleDataPreferences.effectiveShowSampleData]): the benchmark events, practice events on a
 * sample group, and solo events scored only for sample athletes ([DemoDataIds.isSampleEvent]).
 * Lookups by event id never filter, so an open grid or report keeps working. Practice scores and
 * practice events may be written freely; only the preloaded benchmark events can't be deleted.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class TestingRepositoryImpl @Inject constructor(
    private val dao: TestingDao,
    private val sampleData: SampleDataPreferences
) : TestingRepository {

    private fun sampleEventIds(events: List<TestingEventEntity>, results: List<TestResultEntity>): Set<String> {
        val athletesByEvent = results.groupBy({ it.eventId }, { it.individualId })
        return events
            .filter { DemoDataIds.isSampleEvent(it.id, it.groupId, athletesByEvent[it.id].orEmpty()) }
            .mapTo(mutableSetOf()) { it.id }
    }

    // --- EVENTS ---
    override fun getAllEvents(): Flow<List<TestingEvent>> {
        return sampleData.effectiveShowSampleData.flatMapLatest { show ->
            if (show) {
                dao.getAllEvents()
            } else {
                // Reads results only while hidden: a solo event is sample data by whom it scored.
                combine(dao.getAllEvents(), dao.getAllResults()) { events, results ->
                    val hidden = sampleEventIds(events, results)
                    events.filterNot { it.id in hidden }
                }
            }
        }.map { list -> list.map { it.toDomain() } }
    }

    override fun getEventsForGroup(groupId: String): Flow<List<TestingEvent>> {
        return dao.getEventsForGroup(groupId).combine(sampleData.effectiveShowSampleData) { list, show ->
            when {
                show -> list
                DemoDataIds.isSampleGroup(groupId) -> emptyList()
                else -> list.filterNot { DemoDataIds.isPreloadedEvent(it.id) }
            }
        }.map { list -> list.map { it.toDomain() } }
    }

    override fun getEventFlow(id: String): Flow<TestingEvent?> {
        return dao.getEventByIdFlow(id).map { it?.toDomain() }
    }

    override suspend fun getEventById(eventId: String): TestingEvent? {
        return dao.getEventById(eventId)?.toDomain()
    }

    override suspend fun deleteEventById(eventId: String) {
        if (DemoDataIds.isPreloadedEvent(eventId)) throw SampleDataLockedException()
        dao.deleteEventById(eventId)
    }

    override suspend fun createEvent(event: TestingEvent, testIds: List<String>) {
        // 1. Save the event details
        dao.insertEvent(event.toEntity())

        // 2. Loop through the test IDs and link them to this event
        testIds.forEachIndexed { index, testId ->
            val crossRef = EventTestCrossRef(
                eventId = event.id,
                testId = testId,
                sortOrder = index
            )
            dao.addTestToEvent(crossRef)
        }
    }

    // --- MENU ---
    override fun getTestsForEvent(eventId: String): Flow<List<FitnessTest>> {
        return dao.getTestsForEvent(eventId).map { list -> list.map { it.toDomain() } }
    }

    // --- RESULTS ---
    override suspend fun saveResult(result: TestResult) {
        dao.insertResult(result.toEntity())
    }

    override suspend fun saveResults(results: List<TestResult>) {
        if (results.isEmpty()) return
        dao.insertResults(results.map { it.toEntity() })
    }

    override fun getHistoryForTest(individualId: String, testId: String): Flow<List<TestResult>> {
        return dao.getHistoryForTest(individualId, testId).map { list -> list.map { it.toDomain() } }
    }

    override fun getEventResults(eventId: String): Flow<List<TestResult>> {
        return dao.getEventResults(eventId).map { list -> list.map { it.toDomain() } }
    }

    override fun getAllResults(): Flow<List<TestResult>> {
        return sampleData.effectiveShowSampleData.flatMapLatest { show ->
            if (show) {
                dao.getAllResults()
            } else {
                combine(dao.getAllEvents(), dao.getAllResults()) { events, results ->
                    val sampleEvents = sampleEventIds(events, results)
                    results.filterNot { DemoDataIds.isSampleResult(it.eventId, it.individualId, sampleEvents) }
                }
            }
        }.map { list -> list.map { it.toDomain() } }
    }

    override fun getAllResultsForIndividual(individualId: String): Flow<List<TestResult>> {
        return dao.getAllResultsForIndividual(individualId).combine(sampleData.effectiveShowSampleData) { list, show ->
            when {
                show -> list
                DemoDataIds.isSampleAthlete(individualId) -> emptyList()
                else -> list.filterNot { DemoDataIds.isPreloadedEvent(it.eventId) }
            }
        }.map { list -> list.map { it.toDomain() } }
    }

    // --- STOPWATCH SUPPORT ---
    override suspend fun getAthletesInGroupOrdered(groupId: String): List<Individual> {
        return dao.getAthletesInGroupOrdered(groupId).map { it.toDomain() }
    }

    override suspend fun getTrialCountForAthlete(eventId: String, individualId: String, testId: String): Int {
        return dao.getTrialCountForAthlete(eventId, individualId, testId)
    }

    override suspend fun deleteResultById(resultId: String) {
        dao.deleteResultById(resultId)
    }
}
