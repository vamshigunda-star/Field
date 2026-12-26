package com.vamshi.field

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.Modifier
import androidx.lifecycle.lifecycleScope
import androidx.navigation.compose.rememberNavController
import com.vamshi.field.domain.repository.TourPreferencesRepository
import com.vamshi.field.domain.repository.SampleDataPreferences
import com.vamshi.field.domain.usecase.tour.DeleteTourPracticeEventUseCase
import com.vamshi.field.ui.navigation.ALearningNavGraph
import com.vamshi.field.ui.navigation.AdaptiveNavigationWrapper
import com.vamshi.field.ui.navigation.handleTourNavRequest
import com.vamshi.field.ui.tour.LocalTourController
import com.vamshi.field.ui.tour.rememberTourController
import kotlinx.coroutines.launch
import javax.inject.Inject
import com.vamshi.field.ui.theme.FieldTheme
import com.vamshi.field.ui.update.InAppUpdateBanner
import com.vamshi.field.ui.update.rememberInAppUpdate
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    @Inject
    lateinit var tourPreferences: TourPreferencesRepository

    @Inject
    lateinit var deleteTourPracticeEvent: DeleteTourPracticeEventUseCase

    @Inject
    lateinit var sampleDataPreferences: SampleDataPreferences

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            FieldTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    val navController = rememberNavController()
                    // Held here, not on a tab, so "Later" and a running download survive navigation.
                    val inAppUpdate = rememberInAppUpdate()
                    // Above the NavHost so the tour's step and spotlight targets survive routes.
                    val tourController = rememberTourController()
                    SideEffect {
                        tourController.navigator = { navController.handleTourNavRequest(it) }
                        tourController.onFinished = {
                            // Seen once is enough: never offer it again, finished or skipped.
                            lifecycleScope.launch {
                                tourPreferences.setTourPromptPending(false)
                                tourPreferences.setTourCompleted(true)
                                deleteTourPracticeEvent()
                            }
                        }
                        tourController.onPracticeEventCreated = { eventId ->
                            lifecycleScope.launch { tourPreferences.setTourPracticeEventId(eventId) }
                        }
                    }
                    // A practice event left by a tour the process died in. A tour restored mid-way
                    // keeps its event until it ends.
                    LaunchedEffect(Unit) {
                        if (!tourController.state.isActive) deleteTourPracticeEvent()
                    }
                    // The tour runs on the sample squads, so it shows them even when the coach has
                    // hidden sample data, from the moment it's asked for until it ends.
                    val tourNeedsSamples = tourController.state.isActive || tourController.isStartRequested
                    LaunchedEffect(tourNeedsSamples) {
                        sampleDataPreferences.setTourOverrideActive(tourNeedsSamples)
                    }
                    CompositionLocalProvider(LocalTourController provides tourController) {
                        AdaptiveNavigationWrapper(
                            navController = navController,
                            mainTabBanner = { InAppUpdateBanner(inAppUpdate) }
                        ) { modifier ->
                            ALearningNavGraph(
                                navController = navController,
                                modifier = modifier
                            )
                        }
                    }
                }
            }
        }
    }
}
