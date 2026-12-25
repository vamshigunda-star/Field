package com.vamshi.field.ui.update

import com.vamshi.field.ui.components.FieldTextButton
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.vamshi.field.ui.theme.PerformanceGreen
import com.vamshi.field.ui.theme.PerformanceGreenDark
import com.vamshi.field.ui.theme.PerformanceGreenText
import com.vamshi.field.ui.theme.PerformanceGreenTextDark
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.google.android.play.core.appupdate.AppUpdateInfo
import com.google.android.play.core.appupdate.AppUpdateManagerFactory
import com.google.android.play.core.appupdate.AppUpdateOptions
import com.google.android.play.core.install.InstallStateUpdatedListener
import com.google.android.play.core.install.model.AppUpdateType
import com.google.android.play.core.install.model.InstallStatus
import com.google.android.play.core.install.model.UpdateAvailability
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

/** What the update banner shows. Hidden is the normal case: no update, offline, or not a Play install. */
sealed interface UpdateBannerState {
    data object Hidden : UpdateBannerState
    data object Available : UpdateBannerState
    /** [progress] is 0..1, or null before Play reports a size. */
    data class Downloading(val progress: Float?) : UpdateBannerState
    data object ReadyToInstall : UpdateBannerState
}

/**
 * Pure mapping from what Play reports to what the banner shows, kept apart from the Play API so it
 * can be unit-tested. [availability] and [installStatus] are Play's [UpdateAvailability] and
 * [InstallStatus] codes; null means Play hasn't answered (offline, GitHub or debug install).
 */
internal fun bannerStateFor(
    availability: Int?,
    flexibleAllowed: Boolean,
    installStatus: Int?,
    bytesDownloaded: Long,
    totalBytes: Long,
    dismissed: Boolean
): UpdateBannerState = when (installStatus) {
    // A finished download is shown even after "Later": it is already on the phone and only
    // needs a restart, which the coach chooses when to do.
    InstallStatus.DOWNLOADED -> UpdateBannerState.ReadyToInstall
    InstallStatus.PENDING, InstallStatus.DOWNLOADING -> UpdateBannerState.Downloading(
        progress = if (totalBytes > 0) (bytesDownloaded.toFloat() / totalBytes).coerceIn(0f, 1f) else null
    )
    else -> when {
        dismissed -> UpdateBannerState.Hidden
        availability == UpdateAvailability.UPDATE_AVAILABLE && flexibleAllowed -> UpdateBannerState.Available
        else -> UpdateBannerState.Hidden
    }
}

/** Session-long update state and the banner's three actions. Create once with [rememberInAppUpdate]. */
class InAppUpdate internal constructor(
    val state: UpdateBannerState,
    val onUpdate: () -> Unit,
    val onLater: () -> Unit,
    val onRestart: () -> Unit
)

/**
 * Play's flexible in-app update: the download runs in the background while the coach keeps
 * working, then a Restart button installs it.
 *
 * Call this once at the top of the app (MainActivity), not inside a screen: the banner is only
 * drawn on the main tabs, and state remembered there would be thrown away every time the coach
 * opened a testing screen, so "Later" would forget itself.
 *
 * This lives in the UI layer rather than behind a use case because Play's update flow must be
 * started from an Activity; it reads no app data and writes none. It only ever talks to the Play
 * Store app on the phone — no network call of Field's own — and every failure (offline, installed
 * from GitHub, debug build, Play missing) simply leaves the banner hidden.
 */
@Composable
fun rememberInAppUpdate(): InAppUpdate {
    val context = LocalContext.current
    val activity = remember(context) { context.findComponentActivity() }
        ?: return InAppUpdate(UpdateBannerState.Hidden, {}, {}, {})
    val manager = remember(activity) { AppUpdateManagerFactory.create(activity.applicationContext) }
    val scope = rememberCoroutineScope()

    var updateInfo by remember { mutableStateOf<AppUpdateInfo?>(null) }
    var installStatus by remember { mutableStateOf<Int?>(null) }
    var bytesDownloaded by remember { mutableStateOf(0L) }
    var totalBytes by remember { mutableStateOf(0L) }
    // "Later" lasts until Field is closed, so the coach isn't nagged on every tab switch.
    var dismissed by rememberSaveable { mutableStateOf(false) }

    val launcher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        // The coach backed out of Play's confirmation: treat it like "Later".
        if (result.resultCode != Activity.RESULT_OK) dismissed = true
    }

    DisposableEffect(manager) {
        val listener = InstallStateUpdatedListener { state ->
            installStatus = state.installStatus()
            bytesDownloaded = state.bytesDownloaded()
            totalBytes = state.totalBytesToDownload()
        }
        manager.registerListener(listener)
        onDispose { manager.unregisterListener(listener) }
    }

    // Re-check on every resume: picks up a release published while Field was in the background,
    // and a download that finished while it was closed.
    DisposableEffect(activity, manager) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                scope.launch {
                    val info = runCatching { manager.appUpdateInfo.await() }.getOrNull()
                    updateInfo = info
                    if (info != null) installStatus = info.installStatus()
                }
            }
        }
        activity.lifecycle.addObserver(observer)
        onDispose { activity.lifecycle.removeObserver(observer) }
    }

    return InAppUpdate(
        state = bannerStateFor(
            availability = updateInfo?.updateAvailability(),
            flexibleAllowed = updateInfo?.isUpdateTypeAllowed(AppUpdateType.FLEXIBLE) == true,
            installStatus = installStatus,
            bytesDownloaded = bytesDownloaded,
            totalBytes = totalBytes,
            dismissed = dismissed
        ),
        onUpdate = {
            updateInfo?.let { info ->
                runCatching {
                    manager.startUpdateFlowForResult(
                        info,
                        launcher,
                        AppUpdateOptions.newBuilder(AppUpdateType.FLEXIBLE).build()
                    )
                }
            }
        },
        onLater = { dismissed = true },
        onRestart = { manager.completeUpdate() }
    )
}

/**
 * "A new version of Field is available" bar. Shown on the main tabs only (see
 * AdaptiveNavigationWrapper), so it never covers the testing grid or the stopwatch.
 */
@Composable
fun InAppUpdateBanner(update: InAppUpdate, modifier: Modifier = Modifier) {
    UpdateBannerContent(
        state = update.state,
        onUpdate = update.onUpdate,
        onLater = update.onLater,
        onRestart = update.onRestart,
        modifier = modifier
    )
}

@Composable
private fun UpdateBannerContent(
    state: UpdateBannerState,
    onUpdate: () -> Unit,
    onLater: () -> Unit,
    onRestart: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (state == UpdateBannerState.Hidden) return

    // Green, not the theme's orange secondary: in dark mode that container is a brown-red
    // that read as an error. Reuses Field's existing greens rather than adding a new shade.
    val dark = isSystemInDarkTheme()
    val background = if (dark) PerformanceGreenDark else PerformanceGreen
    val foreground = if (dark) PerformanceGreenTextDark else PerformanceGreenText
    val buttonColors = ButtonDefaults.buttonColors(
        containerColor = foreground,
        contentColor = if (dark) PerformanceGreenDark else Color.White
    )

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .widthIn(max = 560.dp)
            .padding(horizontal = 16.dp, vertical = 4.dp),
        shape = RoundedCornerShape(16.dp),
        color = background,
        contentColor = foreground,
        tonalElevation = 2.dp
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Icon(Icons.Default.SystemUpdate, contentDescription = null)
                Text(
                    text = when (state) {
                        UpdateBannerState.Available -> "A new version of Field is available"
                        is UpdateBannerState.Downloading -> "Downloading update…"
                        UpdateBannerState.ReadyToInstall -> "Update downloaded. Restart Field to finish."
                        UpdateBannerState.Hidden -> ""
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.weight(1f)
                )
                when (state) {
                    UpdateBannerState.Available -> {
                        FieldTextButton(
                            onClick = onLater,
                            colors = ButtonDefaults.textButtonColors(contentColor = foreground)
                        ) { Text("Later") }
                        Button(onClick = onUpdate, colors = buttonColors) { Text("Update") }
                    }
                    UpdateBannerState.ReadyToInstall ->
                        Button(onClick = onRestart, colors = buttonColors) { Text("Restart") }
                    else -> Unit
                }
            }
            if (state is UpdateBannerState.Downloading) {
                if (state.progress != null) {
                    LinearProgressIndicator(
                        progress = { state.progress },
                        modifier = Modifier.fillMaxWidth(),
                        color = foreground,
                        trackColor = foreground.copy(alpha = 0.24f)
                    )
                } else {
                    LinearProgressIndicator(
                        modifier = Modifier.fillMaxWidth(),
                        color = foreground,
                        trackColor = foreground.copy(alpha = 0.24f)
                    )
                }
            }
        }
    }
}

private tailrec fun Context.findComponentActivity(): ComponentActivity? = when (this) {
    is ComponentActivity -> this
    is ContextWrapper -> baseContext.findComponentActivity()
    else -> null
}
