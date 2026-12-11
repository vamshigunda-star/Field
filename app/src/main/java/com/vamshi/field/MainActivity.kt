package com.vamshi.field

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.navigation.compose.rememberNavController
import com.vamshi.field.ui.navigation.ALearningNavGraph
import com.vamshi.field.ui.navigation.AdaptiveNavigationWrapper
import com.vamshi.field.ui.theme.FieldTheme
import com.vamshi.field.ui.update.InAppUpdateBanner
import com.vamshi.field.ui.update.rememberInAppUpdate
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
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
