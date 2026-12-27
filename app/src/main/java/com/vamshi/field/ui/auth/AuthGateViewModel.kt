package com.vamshi.field.ui.auth

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.vamshi.field.domain.repository.WelcomePreferencesRepository
import com.vamshi.field.domain.usecase.auth.ResumeSessionUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import javax.inject.Inject

/**
 * Determines the app's initial destination on launch.
 *
 * Decision logic:
 *  - [AuthGateState.Loading]       — async check in progress; show a spinner.
 *  - [AuthGateState.Authenticated] — a coach account exists on this device → Dashboard.
 *  - [AuthGateState.FirstLaunch]   — no account, Welcome introduction not yet seen → Welcome.
 *  - [AuthGateState.NoAccount]     — no account, introduction already seen → Onboarding.
 *
 * An account always wins over the Welcome flag, so a coach who updates the app is never sent to
 * the introduction; opening an account also records the introduction as seen.
 *
 * There is no lock screen: Field has no password, so an existing account always opens the
 * app ([ResumeSessionUseCase]).
 *
 * This ViewModel is consumed by [com.vamshi.field.ui.navigation.ALearningNavGraph]
 * to determine the [NavHost] start destination. Once the destination is resolved the
 * [NavHost] takes over and this ViewModel is not observed further.
 *
 * Resolution is bounded twice over — by [RESOLUTION_TIMEOUT_MS] and by a catch-all — and both
 * failure paths fall back to onboarding (or to Welcome, on a device that has never seen it — the
 * very first launch is also the slowest, while the catalog seeds). The gate can therefore never strand the app on
 * [AuthGateState.Loading], which is what keeps a slow or corrupt database from looking like a
 * permanent hang. `AuthGateViewModelTest` asserts all three exits.
 */
sealed interface AuthGateState {
    data object Loading : AuthGateState
    data object Authenticated : AuthGateState
    data object FirstLaunch : AuthGateState
    data object NoAccount : AuthGateState
}

@HiltViewModel
class AuthGateViewModel @Inject constructor(
    private val resumeSession: ResumeSessionUseCase,
    private val welcomePreferences: WelcomePreferencesRepository
) : ViewModel() {

    private val _state = MutableStateFlow<AuthGateState>(AuthGateState.Loading)
    val state: StateFlow<AuthGateState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            try {
                val result = withTimeoutOrNull(RESOLUTION_TIMEOUT_MS) {
                    if (resumeSession()) AuthGateState.Authenticated else noAccountState()
                }

                if (result == null) {
                    Log.w(TAG, "Auth resolution timed out after ${RESOLUTION_TIMEOUT_MS}ms; falling back to onboarding.")
                    _state.value = noAccountState()
                } else {
                    _state.value = result
                    if (result == AuthGateState.Authenticated) markWelcomeSeen()
                }
            } catch (e: Exception) {
                Log.e(TAG, "Error resolving auth state", e)
                _state.value = noAccountState()
            }
        }
    }

    /** Welcome on a device that has never seen it, otherwise straight to Onboarding. */
    private suspend fun noAccountState(): AuthGateState {
        val welcomeSeen = try {
            welcomePreferences.isWelcomeCompleted()
        } catch (e: Exception) {
            Log.e(TAG, "Could not read the Welcome flag", e)
            true
        }
        return if (welcomeSeen) AuthGateState.NoAccount else AuthGateState.FirstLaunch
    }

    private suspend fun markWelcomeSeen() {
        try {
            welcomePreferences.setWelcomeCompleted()
        } catch (e: Exception) {
            Log.e(TAG, "Could not record the Welcome flag", e)
        }
    }

    private companion object {
        const val TAG = "AuthGateViewModel"
        const val RESOLUTION_TIMEOUT_MS = 5_000L
    }
}
