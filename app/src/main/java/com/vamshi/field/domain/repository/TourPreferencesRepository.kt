package com.vamshi.field.domain.repository

import kotlinx.coroutines.flow.Flow

/**
 * Whether the coach should be offered the interactive app tour, and whether they have been
 * through it (finished or skipped).
 *
 * Both default to `false`: the prompt is armed only by a fresh onboarding, so a coach who
 * restores a backup or updates the app is never interrupted by it.
 */
interface TourPreferencesRepository {
    fun observeTourPromptPending(): Flow<Boolean>
    suspend fun setTourPromptPending(pending: Boolean)
    fun observeTourCompleted(): Flow<Boolean>
    suspend fun setTourCompleted(completed: Boolean)

    /**
     * The practice testing event the tour created, until it is deleted. Kept on disk so an event
     * left behind by a killed process is still cleaned up on the next launch.
     */
    suspend fun getTourPracticeEventId(): String?
    suspend fun setTourPracticeEventId(eventId: String?)
}
