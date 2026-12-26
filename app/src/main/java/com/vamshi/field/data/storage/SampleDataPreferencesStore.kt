package com.vamshi.field.data.storage

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import com.vamshi.field.domain.repository.SampleDataPreferences
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

/** SharedPreferences-backed [SampleDataPreferences], in the app's shared `alearning_prefs` file. */
@Singleton
class SampleDataPreferencesStore @Inject constructor(
    @ApplicationContext private val context: Context
) : SampleDataPreferences {
    companion object {
        private const val PREFS_NAME = "alearning_prefs"
        private const val KEY_SHOW_SAMPLE_DATA = "show_sample_data"
        private const val KEY_SAMPLE_BANNER_DISMISSED = "sample_data_banner_dismissed"
    }

    private val prefs: SharedPreferences by lazy {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    }

    // In memory only: a tour interrupted by the app being killed must not leave samples forced on.
    private val tourOverride = MutableStateFlow(false)

    override val showSampleData: Flow<Boolean> = observeBoolean(KEY_SHOW_SAMPLE_DATA, default = true)

    override val sampleDataBannerDismissed: Flow<Boolean> =
        observeBoolean(KEY_SAMPLE_BANNER_DISMISSED, default = false)

    override val effectiveShowSampleData: Flow<Boolean> =
        combine(showSampleData, tourOverride) { show, tour -> show || tour }.distinctUntilChanged()

    override suspend fun setShowSampleData(show: Boolean) = putBoolean(KEY_SHOW_SAMPLE_DATA, show)

    override suspend fun setSampleDataBannerDismissed(dismissed: Boolean) =
        putBoolean(KEY_SAMPLE_BANNER_DISMISSED, dismissed)

    override fun setTourOverrideActive(active: Boolean) {
        tourOverride.value = active
    }

    private fun observeBoolean(key: String, default: Boolean): Flow<Boolean> = callbackFlow {
        trySend(prefs.getBoolean(key, default))
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, changedKey ->
            if (changedKey == key) trySend(prefs.getBoolean(key, default))
        }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        awaitClose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }.distinctUntilChanged()

    private suspend fun putBoolean(key: String, value: Boolean) {
        withContext(Dispatchers.IO) { prefs.edit { putBoolean(key, value) } }
    }
}
