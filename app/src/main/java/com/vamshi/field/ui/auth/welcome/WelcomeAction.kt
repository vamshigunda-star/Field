package com.vamshi.field.ui.auth.welcome

/** All user-initiated events from the Welcome introduction. */
sealed interface WelcomeAction {
    /** "Get Started" (last page) or "Skip" (any page): records the introduction as seen. */
    data object GetStarted : WelcomeAction
    /** Called by the screen after consuming [WelcomeUiState.navigateToRegistration]. */
    data object NavigationConsumed : WelcomeAction
}
