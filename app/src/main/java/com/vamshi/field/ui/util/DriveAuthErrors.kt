package com.vamshi.field.ui.util

import android.content.Context
import android.content.Intent
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.ApiException

/**
 * How Google's Drive consent screen ended, as a message a coach can act on.
 *
 * Both Drive sign-in screens used to show one fixed "cancelled or failed" string for every
 * non-OK result. That hid status 10 (DEVELOPER_ERROR: no OAuth client registered for this
 * signing key), which is what broke Drive for every GitHub 1.0.3 install.
 */
sealed interface DriveAuthOutcome {
    data object Cancelled : DriveAuthOutcome
    data class Failed(val statusCode: Int?, val message: String) : DriveAuthOutcome
}

// Values of com.google.android.gms.common.api.CommonStatusCodes, copied so the mapping stays
// testable on the plain JVM.
private const val CANCELED = 16
private const val DEVELOPER_ERROR = 10
private const val NETWORK_ERROR = 7

const val DRIVE_AUTH_CANCELLED_MESSAGE = "Google Drive connection cancelled."

fun driveAuthOutcome(statusCode: Int?): DriveAuthOutcome = when (statusCode) {
    // No status means the consent activity was dismissed without reporting anything.
    null, CANCELED -> DriveAuthOutcome.Cancelled
    DEVELOPER_ERROR -> DriveAuthOutcome.Failed(
        statusCode,
        "This copy of Field isn't registered for Google Drive (code 10). " +
            "Install Field from the Play Store or the official download page."
    )
    NETWORK_ERROR -> DriveAuthOutcome.Failed(
        statusCode,
        "No internet connection. Connect and try again."
    )
    else -> DriveAuthOutcome.Failed(
        statusCode,
        "Google Drive authorization failed (code $statusCode). Please try again."
    )
}

/** Coach-facing message for [statusCode]. */
fun driveAuthMessage(statusCode: Int?): String = when (val outcome = driveAuthOutcome(statusCode)) {
    DriveAuthOutcome.Cancelled -> DRIVE_AUTH_CANCELLED_MESSAGE
    is DriveAuthOutcome.Failed -> outcome.message
}

/**
 * The status Google attached to a consent result that wasn't RESULT_OK, or null if it attached
 * none. getAuthorizationResultFromIntent raises it as an ApiException.
 */
fun consentStatusCode(context: Context, data: Intent?): Int? =
    runCatching { Identity.getAuthorizationClient(context).getAuthorizationResultFromIntent(data) }
        .exceptionOrNull()
        .let { (it as? ApiException)?.statusCode }

/** Status code of a failure from AuthorizationClient.authorize(), if it carries one. */
fun Throwable.driveAuthStatusCode(): Int? = (this as? ApiException)?.statusCode
