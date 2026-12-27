package com.vamshi.field.data.storage

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import com.vamshi.field.domain.repository.ReportsHintPreferences
import com.vamshi.field.domain.repository.TourPreferencesRepository
import com.vamshi.field.domain.repository.WelcomePreferencesRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * SharedPreferences-backed reactive store for onboarding state: the Getting Started checklist
 * the interactive tour, the first-launch Welcome introduction, and the one-time Reports norms card.
 */
@Singleton
class OnboardingPreferencesStore @Inject constructor(
    @ApplicationContext private val context: Context
) : TourPreferencesRepository, WelcomePreferencesRepository, ReportsHintPreferences {
    companion object {
        private const val PREFS_NAME = "alearning_prefs"
        private const val KEY_GETTING_STARTED_DISMISSED = "getting_started_dismissed"
        private const val KEY_TOUR_PROMPT_PENDING = "tour_prompt_pending"
        private const val KEY_TOUR_COMPLETED = "tour_completed"
        private const val KEY_TOUR_PRACTICE_EVENT_ID = "tour_practice_event_id"
        private const val KEY_WELCOME_COMPLETED = "welcome_completed"
        private const val KEY_NORMS_CARD_SEEN = "norms_card_seen"
    }

    private val prefs: SharedPreferences by lazy {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    }

    fun observeGettingStartedDismissed(): Flow<Boolean> = observeBoolean(KEY_GETTING_STARTED_DISMISSED)

    suspend fun setGettingStartedDismissed(dismissed: Boolean) = putBoolean(KEY_GETTING_STARTED_DISMISSED, dismissed)

    override fun observeTourPromptPending(): Flow<Boolean> = observeBoolean(KEY_TOUR_PROMPT_PENDING)

    override suspend fun setTourPromptPending(pending: Boolean) = putBoolean(KEY_TOUR_PROMPT_PENDING, pending)

    override fun observeTourCompleted(): Flow<Boolean> = observeBoolean(KEY_TOUR_COMPLETED)

    override suspend fun setTourCompleted(completed: Boolean) = putBoolean(KEY_TOUR_COMPLETED, completed)

    override suspend fun getTourPracticeEventId(): String? =
        withContext(Dispatchers.IO) { prefs.getString(KEY_TOUR_PRACTICE_EVENT_ID, null) }

    override suspend fun setTourPracticeEventId(eventId: String?) {
        withContext(Dispatchers.IO) {
            prefs.edit {
                if (eventId == null) remove(KEY_TOUR_PRACTICE_EVENT_ID) else putString(KEY_TOUR_PRACTICE_EVENT_ID, eventId)
            }
        }
    }

    override suspend fun isWelcomeCompleted(): Boolean =
        withContext(Dispatchers.IO) { prefs.getBoolean(KEY_WELCOME_COMPLETED, false) }

    // Written synchronously: "Get Started" navigates straight on, and a process killed in the
    // next moment must not bring the introduction back.
    override suspend fun setWelcomeCompleted() {
        withContext(Dispatchers.IO) { prefs.edit(commit = true) { putBoolean(KEY_WELCOME_COMPLETED, true) } }
    }

    override suspend fun isNormsCardSeen(): Boolean =
        withContext(Dispatchers.IO) { prefs.getBoolean(KEY_NORMS_CARD_SEEN, false) }

    override suspend fun setNormsCardSeen() = putBoolean(KEY_NORMS_CARD_SEEN, true)

    private fun observeBoolean(key: String): Flow<Boolean> = callbackFlow {
        trySend(prefs.getBoolean(key, false))
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, changedKey ->
            if (changedKey == key) trySend(prefs.getBoolean(key, false))
        }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        awaitClose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }.distinctUntilChanged()

    private suspend fun putBoolean(key: String, value: Boolean) {
        withContext(Dispatchers.IO) { prefs.edit { putBoolean(key, value) } }
    }
}
