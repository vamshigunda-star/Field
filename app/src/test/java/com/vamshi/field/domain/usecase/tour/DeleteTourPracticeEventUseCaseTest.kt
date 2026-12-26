package com.vamshi.field.domain.usecase.tour

import com.vamshi.field.domain.model.testing.TestingEvent
import com.vamshi.field.domain.repository.TourPreferencesRepository
import com.vamshi.field.domain.usecase.testing.FakeTestingRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DeleteTourPracticeEventUseCaseTest {

    private class FakeTourPreferences(var practiceEventId: String? = null) : TourPreferencesRepository {
        override fun observeTourPromptPending(): Flow<Boolean> = flowOf(false)
        override suspend fun setTourPromptPending(pending: Boolean) = Unit
        override fun observeTourCompleted(): Flow<Boolean> = flowOf(false)
        override suspend fun setTourCompleted(completed: Boolean) = Unit
        override suspend fun getTourPracticeEventId(): String? = practiceEventId
        override suspend fun setTourPracticeEventId(eventId: String?) { practiceEventId = eventId }
    }

    private val repo = FakeTestingRepository().apply {
        givenEvent(TestingEvent(id = "practice", groupId = "g", name = "Tour practice", date = 2L), emptyList())
        givenEvent(TestingEvent(id = "coach_event", groupId = "g", name = "Term 1", date = 1L), emptyList())
    }

    @Test
    fun deletesOnlyTheStoredPracticeEvent_andForgetsIt() = runTest {
        val prefs = FakeTourPreferences("practice")
        DeleteTourPracticeEventUseCase(repo, prefs)()
        assertEquals(listOf("coach_event"), repo.getAllEvents().first().map { it.id })
        assertNull(prefs.practiceEventId)
    }

    @Test
    fun withNothingStored_deletesNothing() = runTest {
        DeleteTourPracticeEventUseCase(repo, FakeTourPreferences())()
        assertEquals(setOf("practice", "coach_event"), repo.getAllEvents().first().map { it.id }.toSet())
    }
}
