package com.vamshi.field.ui.auth.welcome

import com.vamshi.field.domain.repository.WelcomePreferencesRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Runs under Robolectric because the failure path logs through `android.util.Log`. */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class WelcomeViewModelTest {

    private val dispatcher = StandardTestDispatcher()

    @Before
    fun setUp() = Dispatchers.setMain(dispatcher)

    @After
    fun tearDown() = Dispatchers.resetMain()

    private class FakeWelcomePreferences(private val fail: Boolean = false) : WelcomePreferencesRepository {
        var writes = 0
        override suspend fun isWelcomeCompleted(): Boolean = writes > 0
        override suspend fun setWelcomeCompleted() {
            if (fail) throw IllegalStateException("disk full")
            writes++
        }
    }

    @Test
    fun getStarted_recordsWelcomeSeenBeforeNavigating() = runTest(dispatcher) {
        val prefs = FakeWelcomePreferences()
        val viewModel = WelcomeViewModel(prefs)

        viewModel.onAction(WelcomeAction.GetStarted)
        assertTrue(viewModel.uiState.value.isCompleting)
        assertFalse(viewModel.uiState.value.navigateToRegistration)

        advanceUntilIdle()

        assertEquals(1, prefs.writes)
        assertTrue(viewModel.uiState.value.navigateToRegistration)
    }

    @Test
    fun getStarted_tappedTwice_writesOnce() = runTest(dispatcher) {
        val prefs = FakeWelcomePreferences()
        val viewModel = WelcomeViewModel(prefs)

        viewModel.onAction(WelcomeAction.GetStarted)
        viewModel.onAction(WelcomeAction.GetStarted)
        advanceUntilIdle()

        assertEquals(1, prefs.writes)
    }

    @Test
    fun getStarted_whenWriteFails_stillNavigates() = runTest(dispatcher) {
        val viewModel = WelcomeViewModel(FakeWelcomePreferences(fail = true))

        viewModel.onAction(WelcomeAction.GetStarted)
        advanceUntilIdle()

        assertTrue(viewModel.uiState.value.navigateToRegistration)
    }

    @Test
    fun navigationConsumed_clearsTheEvent() = runTest(dispatcher) {
        val viewModel = WelcomeViewModel(FakeWelcomePreferences())

        viewModel.onAction(WelcomeAction.GetStarted)
        advanceUntilIdle()
        viewModel.onAction(WelcomeAction.NavigationConsumed)

        assertEquals(WelcomeUiState(), viewModel.uiState.value)
    }
}
