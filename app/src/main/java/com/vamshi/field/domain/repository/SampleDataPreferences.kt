package com.vamshi.field.domain.repository

import kotlinx.coroutines.flow.Flow

/** Whether the preloaded sample data is shown. Device-local; the rows themselves always stay. */
interface SampleDataPreferences {
    /** The coach's choice. Defaults to true, so updating the app never hides anything. */
    val showSampleData: Flow<Boolean>

    val sampleDataBannerDismissed: Flow<Boolean>

    /** What lists actually use: [showSampleData], or true while the app tour needs the samples. */
    val effectiveShowSampleData: Flow<Boolean>

    suspend fun setShowSampleData(show: Boolean)

    suspend fun setSampleDataBannerDismissed(dismissed: Boolean)

    /** Shows sample data for the app tour without changing the saved choice. */
    fun setTourOverrideActive(active: Boolean)
}
