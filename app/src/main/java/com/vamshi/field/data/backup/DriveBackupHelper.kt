package com.vamshi.field.data.backup

import android.accounts.Account
import android.content.Context
import android.util.Log
import com.google.android.gms.auth.GoogleAuthUtil
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.Scope
import com.google.api.client.googleapis.extensions.android.gms.auth.UserRecoverableAuthIOException
import com.google.api.client.googleapis.json.GoogleJsonResponseException
import com.google.api.client.http.FileContent
import com.google.api.client.http.javanet.NetHttpTransport
import com.google.api.client.json.gson.GsonFactory
import com.google.api.services.drive.Drive
import com.google.api.services.drive.DriveScopes
import com.vamshi.field.domain.model.backup.BackupException
import com.vamshi.field.domain.model.backup.DriveBackupSummary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import javax.inject.Inject


class DriveBackupHelper @Inject constructor(
    private val deviceIdentifier: DeviceIdentifier
) {

    companion object {
        private const val BACKUP_FILE_NAME_PREFIX = "field_backup_"
        private const val BACKUP_FILE_MIME_TYPE = "application/json"
        private const val PREFS = "app_prefs"
        // Also read and written by SettingsViewModel as the "Connected as" account.
        private const val KEY_ACCOUNT = "google_account_name"
    }

    /**
     * Runs [block] against Drive. If Drive answers 401, the token Play services handed out was
     * already dead (it caches tokens, and a revoked or session-invalidated one keeps coming back
     * until it's cleared), so clear it and try once more with a fresh one.
     */
    private suspend fun <T> withDrive(context: Context, block: (Drive) -> T): T {
        val (drive, token) = getDriveService(context)
        return try {
            block(drive)
        } catch (e: GoogleJsonResponseException) {
            if (e.statusCode != 401) throw e
            Log.w("DriveBackup", "Drive rejected the cached token (401); clearing it and retrying once")
            clearCachedToken(context, token)
            block(getDriveService(context).first)
        }
    }

    /**
     * Saves the account the coach picked. Same key Settings shows as "Connected as", so the two
     * can't disagree about which account backups go to.
     */
    fun rememberAccount(context: Context, accountName: String) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString(KEY_ACCOUNT, accountName).apply()
    }

    /** The picked account, or null. Old installs could store the placeholder "Connected". */
    private fun savedAccount(context: Context): Account? =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY_ACCOUNT, null)
            ?.takeIf { it.contains('@') }
            ?.let { Account(it, "com.google") }

    private suspend fun getDriveService(context: Context): Pair<Drive, String> {
        val request = AuthorizationRequest.builder()
            .setRequestedScopes(listOf(Scope(DriveScopes.DRIVE_APPDATA)))
            .apply { savedAccount(context)?.let { setAccount(it) } }
            .build()

        val result = try {
            Identity.getAuthorizationClient(context)
                .authorize(request)
                .await()
        } catch (e: Exception) {
            throw translate(e)
        }

        if (result.hasResolution()) {
            Log.w("DriveBackup", "authorize() needs user consent again; granted=${result.grantedScopes}")
            throw BackupException.ReauthRequired
        }

        val accessToken = result.accessToken ?: throw BackupException.NotSignedIn

        return driveFor(accessToken) to accessToken
    }

    suspend fun uploadToDrive(context: Context, localBackupFile: File): Unit = withContext(Dispatchers.IO) {
        runCatching { withDrive(context) { driveService ->
            val fileName = deviceIdentifier.backupFileName

            // This device's own backup, if it already uploaded one before — re-backing-up
            // from the same device updates it in place instead of creating a duplicate.
            val fileList = driveService.files().list()
                .setSpaces("appDataFolder")
                .setQ("name='$fileName'")
                .setFields("files(id, name)")
                .execute()

            val existingFile = fileList.files.firstOrNull()

            val fileMetadata = com.google.api.services.drive.model.File().apply {
                name = fileName
                description = deviceIdentifier.deviceLabel
                mimeType = BACKUP_FILE_MIME_TYPE
                parents = listOf("appDataFolder")
            }

            val fileContent = FileContent(BACKUP_FILE_MIME_TYPE, localBackupFile)

            if (existingFile != null) {
                // Update existing file
                fileMetadata.parents = null // Cannot change parents on update
                driveService.files().update(existingFile.id, fileMetadata, fileContent).execute()
            } else {
                // Create new file
                driveService.files().create(fileMetadata, fileContent).execute()
            }
            Unit
        } }.getOrElse { throw translate(it) }
    }

    /** Every backup currently on Drive for this account, newest first. */
    suspend fun listBackups(context: Context): List<DriveBackupSummary> = withContext(Dispatchers.IO) {
        runCatching { withDrive(context) { driveService ->
            val fileList = driveService.files().list()
                .setSpaces("appDataFolder")
                .setQ("name contains '$BACKUP_FILE_NAME_PREFIX'")
                .setFields("files(id, name, description, modifiedTime)")
                .execute()

            fileList.files.orEmpty().map { file ->
                DriveBackupSummary(
                    id = file.id,
                    deviceLabel = file.description?.takeIf { it.isNotBlank() } ?: file.name,
                    lastModified = file.modifiedTime?.value ?: 0L
                )
            }.sortedByDescending { it.lastModified }
        } }.getOrElse { throw translate(it) }
    }

    suspend fun downloadFromDrive(context: Context, targetLocalFile: File, backupId: String): Unit =
        withContext(Dispatchers.IO) {
            runCatching { withDrive(context) { driveService ->
                FileOutputStream(targetLocalFile).use { outputStream ->
                    driveService.files().get(backupId).executeMediaAndDownloadTo(outputStream)
                }
            } }.getOrElse { throw translate(it) }
        }

    /** Maps SDK-level failures to a [BackupException] the UI can show directly. */
    private fun translate(error: Throwable): BackupException {
        if (error !is BackupException) Log.w("DriveBackup", "Drive call failed", error)
        return translateQuietly(error)
    }

    private fun translateQuietly(error: Throwable): BackupException = when (error) {
        is BackupException -> error
        is UserRecoverableAuthIOException -> BackupException.ReauthRequired
        is GoogleJsonResponseException -> when {
            error.statusCode == 401 -> BackupException.ReauthRequired
            error.statusCode == 403 && error.details?.errors.orEmpty()
                .any { it.reason == "storageQuotaExceeded" } -> BackupException.StorageQuotaExceeded
            else -> BackupException.Unknown(error)
        }
        is IOException -> BackupException.NoNetwork
        else -> BackupException.Unknown(error)
    }

    private fun driveFor(accessToken: String): Drive = Drive.Builder(
        NetHttpTransport(),
        GsonFactory.getDefaultInstance()
    ) { httpRequest ->
        httpRequest.headers.authorization = "Bearer $accessToken"
    }
        .setApplicationName("Field Backup")
        .build()

    /** Drops [token] from Play services' cache so the next authorize() mints a new one. */
    private fun clearCachedToken(context: Context, token: String) {
        runCatching { GoogleAuthUtil.clearToken(context, token) }
            .onFailure { Log.w("DriveBackup", "clearToken failed", it) }
    }

    suspend fun signOut(context: Context): Unit = withContext(Dispatchers.IO) {
        val credentialManager = CredentialManager.create(context)
        try {
            credentialManager.clearCredentialState(ClearCredentialStateRequest())
        } catch (_: Exception) {
            // Ignore sign out errors
        }
    }
}
