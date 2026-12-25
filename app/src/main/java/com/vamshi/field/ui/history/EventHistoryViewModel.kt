package com.vamshi.field.ui.history

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.vamshi.field.domain.usecase.reports.EventHistoryItem
import com.vamshi.field.domain.usecase.reports.ObserveEventHistoryUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class EventHistoryUiState(
    val events: List<EventHistoryItem> = emptyList(),
    val isLoading: Boolean = true,
    val errorMessage: String? = null
)

sealed interface EventHistoryAction {
    data object OnNavigateBack : EventHistoryAction
    /** Navigation only: the screen routes a group event to its session report, a solo one to the athlete. */
    data class OnEventClick(val event: EventHistoryItem) : EventHistoryAction
    data object OnStartSessionClick : EventHistoryAction
    data object OnDismissError : EventHistoryAction
}

@HiltViewModel
class EventHistoryViewModel @Inject constructor(
    private val observeEventHistory: ObserveEventHistoryUseCase
) : ViewModel() {

    private val _uiState = MutableStateFlow(EventHistoryUiState())
    val uiState: StateFlow<EventHistoryUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            observeEventHistory()
                .catch { e -> _uiState.update { it.copy(isLoading = false, errorMessage = e.message) } }
                .collect { events -> _uiState.update { it.copy(events = events, isLoading = false) } }
        }
    }

    fun onAction(action: EventHistoryAction) {
        when (action) {
            EventHistoryAction.OnDismissError -> _uiState.update { it.copy(errorMessage = null) }
            else -> Unit // navigation, handled by the screen
        }
    }
}
