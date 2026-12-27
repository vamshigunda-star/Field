package com.vamshi.field.ui.settings

import com.vamshi.field.ui.components.FieldTextButton
import androidx.activity.result.IntentSenderRequest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.outlined.AccountBalance
import androidx.compose.material.icons.outlined.Cloud
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.RateReview
import androidx.compose.material.icons.outlined.Science
import androidx.compose.material.icons.outlined.TouchApp
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.Scope
import com.google.api.client.http.javanet.NetHttpTransport
import com.google.api.client.json.gson.GsonFactory
import com.google.api.services.drive.Drive
import com.google.api.services.drive.DriveScopes
import com.vamshi.field.ui.components.AppTopBar
import com.vamshi.field.ui.util.consentStatusCode
import com.vamshi.field.ui.util.driveAuthMessage
import com.vamshi.field.ui.util.driveAuthStatusCode
import android.util.Log
import android.content.Context
import android.accounts.Account
import com.vamshi.field.ui.util.DRIVE_AUTH_CANCELLED_MESSAGE
import com.vamshi.field.ui.util.rememberGoogleAccountPicker
import com.google.android.gms.auth.GoogleAuthUtil
import com.google.api.client.googleapis.json.GoogleJsonResponseException
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.*
import androidx.compose.ui.platform.LocalLocale

@Composable
fun SettingsScreen(
    onNavigateBack: () -> Unit,
    onNavigateToHowToUse: () -> Unit,
    onStartTour: () -> Unit = {},
    viewModel: SettingsViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsState()

    SettingsContent(
        uiState = uiState,
        onAction = { action ->
            when (action) {
                SettingsAction.NavigateBack -> onNavigateBack()
                SettingsAction.OpenHowToUse -> onNavigateToHowToUse()
                SettingsAction.StartTour -> onStartTour()
                else -> viewModel.onAction(action)
            }
        },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsContent(
    uiState: SettingsUiState,
    onAction: (SettingsAction) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    // The account the coach picked in the chooser, kept across Google's consent screen.
    var pickedAccount by remember { mutableStateOf<Account?>(null) }

    val authorizationLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult(),
    ) { result ->
        if (result.resultCode != android.app.Activity.RESULT_OK) {
            val status = consentStatusCode(context, result.data)
            Log.w("DriveAuth", "Consent returned resultCode=${result.resultCode} status=$status")
            onAction(SettingsAction.ConnectDriveError(driveAuthMessage(status)))
            return@rememberLauncherForActivityResult
        }

        scope.launch {
            try {
                val authResult = Identity.getAuthorizationClient(context)
                    .getAuthorizationResultFromIntent(result.data)

                val accessToken = authResult.accessToken
                val account = pickedAccount
                if (accessToken != null && account != null) {
                    onAction(verifyDriveAccess(context, accessToken, account))
                } else {
                    onAction(SettingsAction.ConnectDriveError("Failed to get access token."))
                }
            } catch (e: Exception) {
                onAction(SettingsAction.ConnectDriveError("Authorization failed: ${e.message}"))
            }
        }
    }

    val authorizeAccount: (Account) -> Unit = { account ->
        pickedAccount = account
        Identity.getAuthorizationClient(context)
            .authorize(driveAuthorizationRequest(account))
            .addOnSuccessListener { result ->
                if (result.hasResolution()) {
                    // Google answers asynchronously. If the coach left Settings (or rotated the
                    // phone) before it did, this launcher is already unregistered and launch()
                    // throws — a Play-reported crash on 1.0.5. Ask them to try again instead.
                    try {
                        authorizationLauncher.launch(
                            IntentSenderRequest.Builder(result.pendingIntent!!.intentSender).build()
                        )
                    } catch (e: IllegalStateException) {
                        Log.w("DriveAuth", "Consent launcher no longer registered", e)
                        onAction(
                            SettingsAction.ConnectDriveError(
                                "Google sign-in was interrupted. Please tap Connect Google Drive again."
                            )
                        )
                    }
                } else {
                    scope.launch {
                        val token = result.accessToken
                        onAction(
                            if (token != null) verifyDriveAccess(context, token, account)
                            else SettingsAction.ConnectDriveError("Failed to get access token.")
                        )
                    }
                }
            }
            .addOnFailureListener { e ->
                val status = e.driveAuthStatusCode()
                Log.w("DriveAuth", "authorize() failed status=$status", e)
                onAction(
                    SettingsAction.ConnectDriveError(
                        if (status != null) driveAuthMessage(status) else "Authorization failed: ${e.message}"
                    )
                )
            }
    }

    val pickAccount = rememberGoogleAccountPicker(
        onPicked = authorizeAccount,
        onCancelled = { onAction(SettingsAction.ConnectDriveError(DRIVE_AUTH_CANCELLED_MESSAGE)) },
    )
    val onConnectClick = { pickAccount() }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            AppTopBar(
                title = "Settings",
                navigationIcon = {
                    IconButton(onClick = { onAction(SettingsAction.NavigateBack) }) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back",
                        )
                    }
                },
            )
        },
    ) { paddingValues ->
        // On tablets one centred column, as wide as Home's (720dp), so cards don't stretch.
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .verticalScroll(rememberScrollState()),
            contentAlignment = Alignment.TopCenter,
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 720.dp)
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                SettingsSectionLabel("Data Backup & Restore", icon = Icons.Outlined.Cloud)
                BackupCard(uiState = uiState, onConnectClick = onConnectClick, onAction = onAction)

                SettingsSectionLabel("Sample Data", modifier = Modifier.padding(top = 12.dp))
                SettingsCard {
                    SettingsSwitchRow(
                        icon = Icons.Outlined.Science,
                        title = "Show sample data",
                        subtitle = "Display preloaded demo athletes, groups, and benchmark events for practice and the app tour.",
                        checked = uiState.showSampleData,
                        onCheckedChange = { onAction(SettingsAction.SetShowSampleData(it)) },
                    )
                }

                SettingsSectionLabel("Help", modifier = Modifier.padding(top = 12.dp))
                SettingsCard {
                    SettingsRow(
                        icon = Icons.AutoMirrored.Filled.HelpOutline,
                        title = "How to use Field",
                        subtitle = "Short guides to adding athletes, recording tests and reading results",
                        onClick = { onAction(SettingsAction.OpenHowToUse) },
                    )
                    SettingsRowDivider()
                    SettingsRow(
                        icon = Icons.Outlined.TouchApp,
                        title = "Replay Interactive Tour",
                        subtitle = "Build a squad, run a practice event and read the results, on the real screens",
                        onClick = { onAction(SettingsAction.StartTour) },
                    )
                }

                SettingsSectionLabel("Credits", modifier = Modifier.padding(top = 12.dp))
                SettingsCard {
                    SettingsRow(
                        icon = Icons.Outlined.AccountBalance,
                        title = "Azim Premji University",
                        subtitle = "For funding the project and all the support along the way",
                    )
                    SettingsRowDivider()
                    SettingsRow(
                        icon = Icons.Outlined.Person,
                        title = "Developed by Vamshi Gunda",
                        subtitle = "Faculty, Azim Premji University",
                    )
                    SettingsRowDivider()
                    SettingsRow(
                        icon = Icons.AutoMirrored.Outlined.MenuBook,
                        title = "Norms compiled by Ayan Ahmad",
                        subtitle = "Student Research Assistant, Sports and Fitness Occupational Minor (OM), Azim Premji University",
                    )
                    SettingsRowDivider()
                    SettingsRow(
                        icon = Icons.Outlined.RateReview,
                        title = "Testers",
                        subtitle = "Thank you to everyone who tried early versions and gave feedback",
                    )
                    SettingsRowDivider()
                    SettingsRow(
                        icon = Icons.Outlined.Groups,
                        title = "Teacher Education group",
                        subtitle = "Azim Premji University",
                    )
                }
            }
        }

        if (uiState.showRestoreConfirmation) {
            AlertDialog(
                onDismissRequest = { onAction(SettingsAction.DismissRestoreConfirmation) },
                title = { Text("Restore from backup?") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text("This replaces every athlete, group, and result on this device with the selected backup. It can't be undone.")
                        when {
                            uiState.isLoadingBackups -> Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.Center
                            ) {
                                CircularProgressIndicator(modifier = Modifier.size(24.dp))
                            }
                            uiState.availableBackups.isEmpty() -> Text(
                                "No backups were found for this Google account.",
                                color = MaterialTheme.colorScheme.error
                            )
                            else -> Column {
                                uiState.availableBackups.forEach { backup ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable { onAction(SettingsAction.SelectBackup(backup.id)) },
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        RadioButton(
                                            selected = uiState.selectedBackupId == backup.id,
                                            onClick = { onAction(SettingsAction.SelectBackup(backup.id)) }
                                        )
                                        Column {
                                            Text(backup.deviceLabel, style = MaterialTheme.typography.bodyLarge)
                                            val dateText = if (backup.lastModified == 0L) {
                                                "Backed up date unknown"
                                            } else {
                                                "Backed up " + SimpleDateFormat("MMM dd, yyyy HH:mm", LocalLocale.current.platformLocale)
                                                    .format(Date(backup.lastModified))
                                            }
                                            Text(
                                                dateText,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                },
                confirmButton = {
                    FieldTextButton(
                        onClick = { onAction(SettingsAction.RestoreData) },
                        enabled = uiState.selectedBackupId != null,
                    ) {
                        Text("Restore", color = MaterialTheme.colorScheme.error)
                    }
                },
                dismissButton = {
                    FieldTextButton(onClick = { onAction(SettingsAction.DismissRestoreConfirmation) }) {
                        Text("Cancel")
                    }
                },
            )
        }
    }
}

/**
 * Confirms Drive actually accepts [accessToken] before calling the coach connected. Play services
 * caches tokens and can hand back one Drive already rejects (401 "Active session is invalid"),
 * which used to show as "Connected as: Connected" followed by every backup failing. On a 401,
 * drop the cached token, get a fresh one silently and try once more.
 */
private suspend fun verifyDriveAccess(context: Context, accessToken: String, account: Account): SettingsAction {
    when (val first = fetchEmailFromDrive(accessToken)) {
        is DriveEmail.Ok -> return SettingsAction.ConnectDriveSuccess(first.email ?: account.name)
        is DriveEmail.Failed -> if (first.statusCode != 401) return driveRefused(first.statusCode)
    }

    Log.w("DriveAuth", "Drive rejected the token (401); clearing it and retrying once")
    withContext(Dispatchers.IO) {
        runCatching { GoogleAuthUtil.clearToken(context, accessToken) }
            .onFailure { Log.w("DriveAuth", "clearToken failed", it) }
    }
    val fresh = runCatching {
        Identity.getAuthorizationClient(context).authorize(driveAuthorizationRequest(account)).await()
    }.getOrNull()?.takeUnless { it.hasResolution() }?.accessToken
        ?: return driveRefused(401)

    return when (val second = fetchEmailFromDrive(fresh)) {
        is DriveEmail.Ok -> SettingsAction.ConnectDriveSuccess(second.email ?: account.name)
        is DriveEmail.Failed -> driveRefused(second.statusCode)
    }
}

private fun driveRefused(statusCode: Int?): SettingsAction = SettingsAction.ConnectDriveError(
    if (statusCode == 401 || statusCode == 403)
        "Google signed you in, but Google Drive refused access for this account (HTTP $statusCode). " +
            "If this is a school or work account, its administrator may block apps from using Drive. " +
            "Try a personal Google account."
    else "Couldn't reach Google Drive. Check your connection and try again."
)

private sealed interface DriveEmail {
    data class Ok(val email: String?) : DriveEmail
    data class Failed(val statusCode: Int?) : DriveEmail
}

private suspend fun fetchEmailFromDrive(accessToken: String): DriveEmail = withContext(Dispatchers.IO) {
    try {
        val drive = Drive.Builder(
            NetHttpTransport(),
            GsonFactory.getDefaultInstance()
        ) { httpRequest ->
            httpRequest.headers.authorization = "Bearer $accessToken"
        }
        .setApplicationName("Field Backup")
        .build()

        val email = drive.about().get().setFields("user(emailAddress)").execute().user?.emailAddress
        DriveEmail.Ok(email)
    } catch (e: GoogleJsonResponseException) {
        Log.w("DriveAuth", "Drive refused the token: ${e.statusCode} ${e.details?.message}", e)
        DriveEmail.Failed(e.statusCode)
    } catch (e: Exception) {
        Log.w("DriveAuth", "Couldn't reach Drive", e)
        DriveEmail.Failed(null)
    }
}

private fun driveAuthorizationRequest(account: Account): AuthorizationRequest = AuthorizationRequest.builder()
    .setAccount(account)
    .setRequestedScopes(listOf(
        Scope(DriveScopes.DRIVE_APPDATA),
        Scope("https://www.googleapis.com/auth/userinfo.email")
    ))
    .build()
