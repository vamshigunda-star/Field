package com.vamshi.field.ui.auth.welcome

/**
 * UI state for the first-launch Welcome introduction.
 *
 * The current page lives in the screen's `PagerState`: it is pure presentation and survives
 * rotation through `rememberPagerState`. [navigateToRegistration] flips only after the
 * "seen" flag is on disk, so the introduction can't reappear after a killed process.
 */
data class WelcomeUiState(
    val isCompleting: Boolean = false,
    val navigateToRegistration: Boolean = false
)
