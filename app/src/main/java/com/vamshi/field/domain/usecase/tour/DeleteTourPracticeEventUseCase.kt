package com.vamshi.field.domain.usecase.tour

import com.vamshi.field.domain.repository.TestingRepository
import com.vamshi.field.domain.repository.TourPreferencesRepository
import javax.inject.Inject

/**
 * Deletes the practice testing event the app tour created, then forgets it.
 *
 * Only the id the tour stored when it created the event is ever deleted, so an event the coach
 * made outside the tour can't be touched. Its results and test links cascade with it
 * (`test_results` and `event_test_cross_ref` are `ON DELETE CASCADE` on the event).
 */
class DeleteTourPracticeEventUseCase @Inject constructor(
    private val testingRepository: TestingRepository,
    private val tourPreferences: TourPreferencesRepository,
) {
    suspend operator fun invoke() {
        val eventId = tourPreferences.getTourPracticeEventId() ?: return
        testingRepository.deleteEventById(eventId)
        tourPreferences.setTourPracticeEventId(null)
    }
}
