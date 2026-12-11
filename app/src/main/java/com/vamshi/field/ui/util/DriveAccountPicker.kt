package com.vamshi.field.ui.util

import android.accounts.Account
import android.accounts.AccountManager
import android.app.Activity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable

/** Google account type, as Android's AccountManager names it. */
const val GOOGLE_ACCOUNT_TYPE = "com.google"

/**
 * Android's own account chooser, limited to Google accounts and always shown, with "Add account"
 * at the bottom. Google's AuthorizationClient shows no chooser once one account has been granted;
 * it silently reuses it, so a coach with a work and a personal account could never pick. Asking
 * here first and passing the account to AuthorizationRequest.setAccount fixes that. Needs no
 * GET_ACCOUNTS permission: the system shows the list, and the app only learns the one picked.
 *
 * Returns a function that opens the chooser. [onPicked] gets the chosen account; [onCancelled]
 * runs if the coach backs out.
 */
@Composable
fun rememberGoogleAccountPicker(
    onPicked: (Account) -> Unit,
    onCancelled: () -> Unit,
): () -> Unit {
    val launcher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val name = result.data?.getStringExtra(AccountManager.KEY_ACCOUNT_NAME)
        if (result.resultCode == Activity.RESULT_OK && !name.isNullOrBlank()) {
            onPicked(Account(name, GOOGLE_ACCOUNT_TYPE))
        } else {
            onCancelled()
        }
    }
    return {
        launcher.launch(
            AccountManager.newChooseAccountIntent(
                null,                       // no account preselected
                null,                       // offer every Google account
                arrayOf(GOOGLE_ACCOUNT_TYPE),
                null, null, null, null
            )
        )
    }
}
