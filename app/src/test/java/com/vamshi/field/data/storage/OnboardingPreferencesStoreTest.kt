package com.vamshi.field.data.storage

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class OnboardingPreferencesStoreTest {

    private lateinit var store: OnboardingPreferencesStore

    @Before
    fun setup() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        // Clear prefs before each test
        context.getSharedPreferences("alearning_prefs", Context.MODE_PRIVATE).edit().clear().commit()
        store = OnboardingPreferencesStore(context)
    }

    @Test
    fun gettingStartedDismissed_defaultsToFalse_andUpdatesCorrectly() = runTest {
        assertFalse(store.observeGettingStartedDismissed().first())
        store.setGettingStartedDismissed(true)
        assertTrue(store.observeGettingStartedDismissed().first())
    }

    @Test
    fun tourFlags_defaultToFalse_soUpdatesAndRestoresAreNeverPrompted() = runTest {
        assertFalse(store.observeTourPromptPending().first())
        assertFalse(store.observeTourCompleted().first())
    }

    @Test
    fun tourFlags_updateIndependently() = runTest {
        store.setTourPromptPending(true)
        assertTrue(store.observeTourPromptPending().first())
        assertFalse(store.observeTourCompleted().first())

        store.setTourPromptPending(false)
        store.setTourCompleted(true)
        assertFalse(store.observeTourPromptPending().first())
        assertTrue(store.observeTourCompleted().first())
        assertFalse("checklist flag untouched", store.observeGettingStartedDismissed().first())
    }

    @Test
    fun practiceEventId_isStored_andClearedByNull() = runTest {
        assertNull(store.getTourPracticeEventId())
        store.setTourPracticeEventId("practice_1")
        assertEquals("practice_1", store.getTourPracticeEventId())
        store.setTourPracticeEventId(null)
        assertNull(store.getTourPracticeEventId())
    }
}
