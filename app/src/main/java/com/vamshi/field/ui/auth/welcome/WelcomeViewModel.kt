package com.vamshi.field.ui.auth.welcome

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.vamshi.field.domain.repository.WelcomePreferencesRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class WelcomeViewModel @Inject constructor(
    private val welcomePreferences: WelcomePreferencesRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(WelcomeUiState())
    val uiState: StateFlow<WelcomeUiState> = _uiState.asStateFlow()

    fun onAction(action: WelcomeAction) {
        when (action) {
            WelcomeAction.GetStarted -> complete()
            WelcomeAction.NavigationConsumed ->
                _uiState.update { it.copy(isCompleting = false, navigateToRegistration = false) }
        }
    }

    private fun complete() {
        if (_uiState.value.isCompleting) return
        _uiState.update { it.copy(isCompleting = true) }
        viewModelScope.launch {
            try {
                welcomePreferences.setWelcomeCompleted()
            } catch (e: Exception) {
                // Never strand the coach on the introduction: worst case they see it once more.
                Log.e(TAG, "Could not record the Welcome flag", e)
            }
            _uiState.update { it.copy(navigateToRegistration = true) }
        }
    }

    private companion object {
        const val TAG = "WelcomeViewModel"
    }
}
