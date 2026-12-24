package com.vamshi.field.ui.settings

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
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Info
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
    viewModel: SettingsViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsState()

    SettingsContent(
        uiState = uiState,
        onAction = { action ->
            when (action) {
                SettingsAction.NavigateBack -> onNavigateBack()
                SettingsAction.OpenHowToUse -> onNavigateToHowToUse()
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
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = "Data Backup & Restore",
                style = MaterialTheme.typography.headlineMedium,
            )

            Spacer(modifier = Modifier.height(16.dp))

            if (uiState.errorMessage != null) {
                Text(
                    text = uiState.errorMessage,
                    color = if (uiState.errorMessage.contains("successful", ignoreCase = true)) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.error
                    },
                )
            }

            if (uiState.isSyncing) {
                CircularProgressIndicator()
                Text("Syncing in progress...")
            } else {
                if (!uiState.isDriveConnected) {
                    Button(onClick = { onConnectClick() }) {
                        Text("Connect Google Drive")
                    }
                } else {
                    if (uiState.connectedEmail != null) {
                        Text(
                            text = "Connected as: ${uiState.connectedEmail}",
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                    Button(
                        onClick = { onAction(SettingsAction.DisconnectDrive) },
                    ) {
                        Text("Sign Out")
                    }
                }

                Button(
                    onClick = { onAction(SettingsAction.BackupNow) },
                    enabled = uiState.isDriveConnected,
                ) {
                    Text("Backup Now")
                }

                Button(
                    onClick = { onAction(SettingsAction.RequestRestoreData) },
                    enabled = uiState.isDriveConnected,
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                ) {
                    Text("Restore Data (Overwrites Local)")
                }
            }

            HorizontalDivider()

            Spacer(modifier = Modifier.height(16.dp))

            if (uiState.lastBackupTimestamp != null) {
                val dateString = SimpleDateFormat("MMM dd, yyyy HH:mm:ss", LocalLocale.current.platformLocale)
                    .format(Date(uiState.lastBackupTimestamp))
                Text(
                    text = "Last Backup: $dateString",
                    style = MaterialTheme.typography.bodyMedium,
                )
            } else {
                Text(
                    text = "No previous backup found locally.",
                    style = MaterialTheme.typography.bodyMedium,
                )
            }

            HorizontalDivider()

            Text(
                text = "Help",
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.fillMaxWidth(),
            )
            ListItem(
                headlineContent = { Text("How to use Field") },
                supportingContent = { Text("Short guides to adding athletes, recording tests and reading results") },
                leadingContent = {
                    Icon(Icons.AutoMirrored.Filled.HelpOutline, contentDescription = null)
                },
                trailingContent = {
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null)
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onAction(SettingsAction.OpenHowToUse) },
            )

            HorizontalDivider()

            Text(
                text = "Credits",
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.fillMaxWidth(),
            )
            ListItem(
                headlineContent = { Text("Developed by Vamshi Gunda") },
                supportingContent = { Text("Azim Premji University") },
                leadingContent = { Icon(Icons.Filled.Info, contentDescription = null) },
                modifier = Modifier.fillMaxWidth(),
            )
            ListItem(
                headlineContent = { Text("Norms compiled by Ayan Ahmad") },
                supportingContent = { Text("Sports and Fitness Occupational Minor (OM), Azim Premji University") },
                leadingContent = { Icon(Icons.Filled.Info, contentDescription = null) },
                modifier = Modifier.fillMaxWidth(),
            )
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
                    TextButton(
                        onClick = { onAction(SettingsAction.RestoreData) },
                        enabled = uiState.selectedBackupId != null,
                    ) {
                        Text("Restore", color = MaterialTheme.colorScheme.error)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { onAction(SettingsAction.DismissRestoreConfirmation) }) {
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
