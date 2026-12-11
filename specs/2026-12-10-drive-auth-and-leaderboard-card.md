# Spec: Drive connect fails with "Authorization cancelled or failed" · Event-report leaderboard card text is unbalanced

Two independent defects. They share no files and can ship in either order.

---

## 0. Open question (answer changes scope of Defect 1)

**Which install and which phone showed the Drive error?** Today the app can't tell you: every
non-OK result from Google's consent screen gets the same message, and the reason Google attached
is thrown away (§A3). The likely causes:

| Branch | Install | What's wrong | Fix |
|---|---|---|---|
| **a. Signing key with no OAuth client** | Any build signed with a key the Cloud project "Alearning" has no Android client for: a debug build from another PC (different `~/.android/debug.keystore`), or an APK signed with a key that hasn't been registered | Google closes consent with an error status. The app reads that as "cancelled or failed" | Cloud Console only: add an Android OAuth client for `com.vamshi.field` + that SHA-1. No code |
| **b. Genuine cancel** | Any | The coach backed out of the account picker or consent screen | Nothing is broken. The copy should say "cancelled" |
| **c. Something else in Google's flow** (account without Play Services sign-in, network, consent-screen problem) | Any | Unknown until we can read the status code | Depends on the code (§A3 makes it visible) |

**What I checked:** the emulator (`emulator-5554`, account `vamshi.gunda.31@gmail.com`) has a
**debug** 1.0.3 build installed (`DEBUGGABLE TEST_ONLY`). It's signed by `CN=Android Debug`, SHA-1
`0c:4c:6b:be:…:15:47:5b:0e`. That matches the registered "Field Android Client" (debug), so that
install shouldn't hit branch (a). There has been no auth attempt on it today. The latest ones were
2026-12-07 21:51 and 21:55, both of which opened Google's `AuthorizationActivity`, and the app
logged nothing about how they ended.

**RESOLVED 2026-12-10: branch (a), but for the PLAY key.** The failing phones installed from the
Play Store. Play has never signed Field with the original `27:B4…` key. Play installs since
8 Oct 2026 carry the key Play Console now lists as "previous": SHA-1
`2C:D8:26:98:B4:5B:D6:3D:A3:61:7B:0A:7E:73:C6:D2:AF:3F:1F:AC`. Its newer quantum-ready key has a
classical SHA-1 `0C:8F:…:B3:22` and a post-quantum SHA-1 `41:A3:…:57:1B`. None had an OAuth
client, so Google refused consent and the app showed "Authorization cancelled or failed". Fixed in
Cloud Console by adding an Android client for each of the three. No app update needed, but the
fix is not yet confirmed on a phone (clients can take up to a few hours to take effect).
The GitHub APK and debug builds were never affected. The university-account 401 below is a
separate, account-side refusal.

**UPDATE 2026-12-10 (earlier): the GitHub-key theory was wrong. Kept for the record.**
- Cloud Console already has "Field GitHub Client" (com.vamshi.field, 31:3F…B1:39, created
  2026-12-07), and the consent screen is In production. The OAuth config is correct.
- Reproduced on a Pixel_10 emulator signed in with a **university Workspace account**
  (`…@alumni.apu.edu.in`). The GitHub 1.0.3 APK **and** a debug build fail the same way, so the
  signing key isn't the cause. Consent completes and a token is issued, but Drive rejects it:
  `401 PERMISSION_DENIED, reason authError, "Active session is invalid. Error code: 4"`.
  Field then shows "Connected as: Connected" (email fetch failed) and Backup says "needs to be
  reconnected".
- The same debug build works on emulator-5554 with the personal Gmail account. So the failure
  follows the **account**, not the build. Most likely a Workspace admin policy on the university
  domain (third-party app / Drive API access control or session control). This is inferred,
  not confirmed.
- Open: did the failing phones use apu.edu.in (or other Workspace) accounts? The "cancelled or
  failed" wording they saw is the consent screen being refused, which is consistent with an
  admin block, but those phones' status codes are still unknown.

~~**Answered 2026-12-10: every phone that got the 1.0.3 update fails. This is branch (a).**~~
- `app/release/Field-1.0.3.apk` (the published GitHub APK, built 2026-12-07 21:41) is signed by
  the new upload key `field-upload-2.jks`, SHA-1 **`31:3F:F9:0E:89:10:14:1F:8E:86:D0:11:2A:FA:73:89:98:B7:B1:39`**
  (checked with `apksigner`).
- The only registered Android OAuth clients on record are "Field Android Client" (debug
  `0C:4C…5B:0E`) and "Field Release Client" (old key `27:B4…98:50`). The 2026-12-07 decision
  noted that the new key needs a **third** client. Nothing records that it was created.
- The 2026-12-07 "Drive works" check was on the emulator, whose Google authorization attempts
  (21:51, 21:55) came from a **debug** build. So the new-key APK was never actually tested
  against Drive.

**So the fix for coaches is the Cloud Console step in §A5 step 4, with the SHA-1 above.** It
needs no new build and no reinstall: existing 1.0.3 installs start working as soon as the client
exists. The code change (§A5 steps 1–3) still ships in the next version, so the next missing
client shows up as "code 10" instead of a dead end.

**Caveat:** Play installs are re-signed by Play App Signing with the original `27:B4…` key, which
the Release Client already covers. If a phone that installed **from the Play Store** also fails,
that's a second cause, and it needs that phone's status code once the code fix is in.

---

# Defect 1 — Drive connect: "Authorization cancelled or failed."

## A1. Objective & scope
- **Symptom:** In Settings, tapping Connect Google Drive ends with the snackbar
  *"Authorization cancelled or failed."* Backup and Restore stay unavailable.
- **In scope:** the `Settings` connect flow and the onboarding `RestoreBackupScreen` sign-in,
  which has the same bug: tell cancel and failure apart, show and log Google's status code, and
  name the likely config problem when the code says so.
- **Out of scope:** moving the authorization flow out of the composables into a use case. That
  layering violation is real (see Drift) but it's a refactor, not this fix. Auto-sync (none
  exists: backup runs only from "Backup now"). Changing scopes.

## A2. Verified context
- Read: `ui/settings/SettingsScreen.kt:65-116` (launcher + `authorize()`),
  `ui/auth/restore/RestoreBackupScreen.kt:88-133` (same pattern),
  `ui/settings/SettingsViewModel.kt`, `data/backup/DriveBackupHelper.kt` (backup-time
  `authorize()`, which maps `hasResolution()` to `BackupException.ReauthRequired`).
- Versions: `playServicesAuth = "21.2.0"` (`gradle/libs.versions.toml:22`).
- On device: the installed APK's cert was checked with `apksigner`, and logcat was read (above).
- **No schema change. No migration. The database stays at 17.**
- **Drift noticed:**
  - `SettingsViewModel` imports `com.vamshi.field.data.backup.DriveBackupHelper` (a `data.*`
    import in `ui/`) and injects `BackupRepository` directly. Both existed before this change.
    Leave them alone; note only.
  - The OAuth flow and `fetchEmailFromDrive` (a network call) live in `SettingsContent`, a
    composable. Same note.
  - The skill doc says Room is at v15. `CLAUDE.md` and the code say 17.

## A3. Root cause (verified mechanism; trigger unconfirmed, see §0)

`SettingsScreen.kt:67-71`:
```kotlin
) { result ->
    if (result.resultCode != android.app.Activity.RESULT_OK) {
        onAction(SettingsAction.ConnectDriveError("Authorization cancelled or failed."))
        return@rememberLauncherForActivityResult
    }
```
When Google's consent activity finishes with anything other than `RESULT_OK`, the app shows one
fixed string and **never looks at `result.data`**. Google puts its status in that intent, and
`Identity.getAuthorizationClient(context).getAuthorizationResultFromIntent(result.data)` raises
it as an `ApiException` carrying a `statusCode`. Because the app skips that call, these all look
the same to the coach and to us:
- `CommonStatusCodes.CANCELED` (16): the coach backed out (branch b)
- `CommonStatusCodes.DEVELOPER_ERROR` (10): no OAuth client matches package + SHA-1 (branch a)
- `CommonStatusCodes.NETWORK_ERROR` (7), `INTERNAL_ERROR` (8), `SIGN_IN_REQUIRED` (4), and
  others (branch c)

Nothing goes to logcat either. That's why the 12-07 attempts on the emulator left no trace of
their outcome. `RestoreBackupScreen.kt:90-94` does the same thing with *"Sign-in cancelled or
failed."*

**Inferred, not verified:** the memory notes say every distinct signing key needs its own
Android OAuth client, matched by package + SHA-1. So far that has been the cause of every
Drive-auth failure in this project. That makes branch (a) the most likely one, but I can't
confirm it without the status code or knowing which install failed.

## A4. Files
| Action | Path | Purpose |
|---|---|---|
| NEW | `app/src/main/java/com/vamshi/field/ui/util/DriveAuthErrors.kt` | Pure function that turns a status code into coach-facing copy. Shared by both screens |
| MODIFY | `app/src/main/java/com/vamshi/field/ui/settings/SettingsScreen.kt` | Read the status from `result.data` when not OK; log it; use the mapper |
| MODIFY | `app/src/main/java/com/vamshi/field/ui/auth/restore/RestoreBackupScreen.kt` | Same change |
| NEW | `app/src/test/java/com/vamshi/field/ui/util/DriveAuthErrorsTest.kt` | Unit test for the mapper |

## A5. Fix

1. **`DriveAuthErrors.kt`** (no Android imports beyond what's needed; keep it a pure mapper):
   ```kotlin
   package com.vamshi.field.ui.util

   /** Outcome of Google's Drive consent screen, as a coach-facing message. */
   sealed interface DriveAuthOutcome {
       data object Cancelled : DriveAuthOutcome
       data class Failed(val statusCode: Int?, val message: String) : DriveAuthOutcome
   }

   // Values of com.google.android.gms.common.api.CommonStatusCodes, so this stays unit-testable.
   private const val CANCELED = 16
   private const val DEVELOPER_ERROR = 10
   private const val NETWORK_ERROR = 7

   fun driveAuthOutcome(statusCode: Int?): DriveAuthOutcome = when (statusCode) {
       CANCELED -> DriveAuthOutcome.Cancelled
       DEVELOPER_ERROR -> DriveAuthOutcome.Failed(statusCode,
           "This copy of Field isn't registered for Google Drive (code 10). " +
           "Install Field from the Play Store or the official download page.")
       NETWORK_ERROR -> DriveAuthOutcome.Failed(statusCode,
           "No internet connection. Connect and try again.")
       null -> DriveAuthOutcome.Cancelled   // no data intent = the activity was dismissed
       else -> DriveAuthOutcome.Failed(statusCode,
           "Google Drive authorization failed (code $statusCode). Please try again.")
   }
   ```
   Using copied constants instead of `CommonStatusCodes` keeps the test on plain JUnit. Put the
   GMS class name in a KDoc so the values can be checked.

2. **`SettingsScreen.kt` launcher callback.** Replace the early return:
   ```kotlin
   if (result.resultCode != Activity.RESULT_OK) {
       val status = runCatching {
           Identity.getAuthorizationClient(context).getAuthorizationResultFromIntent(result.data)
       }.exceptionOrNull().let { (it as? ApiException)?.statusCode }
       Log.w("DriveAuth", "Consent returned resultCode=${result.resultCode} status=$status")
       when (val o = driveAuthOutcome(status)) {
           DriveAuthOutcome.Cancelled -> onAction(SettingsAction.ConnectDriveError("Google Drive connection cancelled."))
           is DriveAuthOutcome.Failed -> onAction(SettingsAction.ConnectDriveError(o.message))
       }
       return@rememberLauncherForActivityResult
   }
   ```
   `getAuthorizationResultFromIntent(null)` throws, which the mapper turns into Cancelled. That
   is correct, because a null intent means the activity was dismissed. Also log in
   `addOnFailureListener` (line 113), and if `e` is an `ApiException`, route it through the
   same mapper. Today that path shows the raw `"Authorization failed: 10: "` text.
   **Why not keep one string?** The coach can't act on "cancelled or failed", and neither can
   we.

3. **`RestoreBackupScreen.kt:90-94` and `:130`.** Make the identical change, with
   `RestoreBackupAction.AuthFailed(...)`.

4. **Configuration (you do this, not the code). Do it now for the GitHub 1.0.3 key:** SHA-1
   `31:3F:F9:0E:89:10:14:1F:8E:86:D0:11:2A:FA:73:89:98:B7:B1:39`. For any other key in future,
   get that install's SHA-1
   (`apksigner verify --print-certs <apk>`, or for a debug build
   `keytool -list -v -keystore %USERPROFILE%\.android\debug.keystore -storepass android`).
   Then go to Cloud Console, project "Alearning", **APIs & Services → Credentials → Create
   credentials → OAuth client ID → Android**. Use package `com.vamshi.field` and that SHA-1.
   It takes effect within minutes. No rebuild needed.

## A6. Constraints for this change
- Don't change the requested scopes (`drive.appdata` + `userinfo.email`). Adding a sensitive
  scope would trigger Google verification of the consent screen, which is currently published
  with non-sensitive scopes only.
- Keep `SettingsAction.ConnectDriveError(String)` as it is. The ViewModel stays untouched.
- `Log.w` only. Don't log tokens or the email.

## A7. Verification
- **Unit (fails today because the file doesn't exist; the point is to pin the mapping):**
  `DriveAuthErrorsTest`: 16 → `Cancelled`, `null` → `Cancelled`, 10 → `Failed` with a message
  containing "registered", 7 → network copy, 8 → generic copy containing "code 8".
- **Build:** `gradlew assembleDebug`, then `gradlew test`.
- **Manual:**
  1. On the emulator debug build: Settings → Connect Google Drive → press Back on the account
     picker. The snackbar reads *"Google Drive connection cancelled."* and logcat shows
     `DriveAuth … status=16`.
  2. Connect and finish consent. Shows connected, and Backup now succeeds.
  3. On the install that failed (from §0): connect, read the code from the snackbar or
     `adb logcat -s DriveAuth`, and act on §A5 step 4 if it's 10.
  4. Release APK: repeat step 2 (CLAUDE.md requires Drive to be verified on release).

*Why this wasn't caught:* every OAuth failure so far was diagnosed from the outside, by
comparing SHA-1s. The app has never surfaced Google's status code, so there was nothing for a
test to assert.

---

# Defect 2 — Event report leaderboard card: text sizes and wrapping are unbalanced

## B1. Objective & scope
- **Symptom (screenshot, dark theme, phone width):** in the event report's Leaderboard section,
  each card shows a large name, a mid-size score, the classification chip *"Needs
  Improvement"* broken mid-word over three lines ("Needs / Improv / ement"), a "→ —"
  placeholder, and a small percentile pill. The proportions look off and the card is taller
  than it needs to be.
- **In scope:** `AthleteLeaderRow` only (its single caller is `SessionReportScreen.kt:380`).
- **Out of scope:** the standalone `ui/leaderboard/LeaderboardScreen.kt` row (it already sets
  `softWrap = false` on its chip), `DeltaArrow` and `PercentileChip` internals, and
  `AbsentAthleteRow`.

## B2. Verified context
- Read: `ui/report/components/AthleteRow.kt` (whole file), `DeltaArrow.kt`,
  `PercentileChip.kt`, `ZoneChip.kt` (`zoneLabel`), `ui/session/SessionReportScreen.kt:340-385`,
  and `ui/leaderboard/LeaderboardScreen.kt:255-330` for comparison.
- Model (`domain/model/reports/ReportsModels.kt:56`), verbatim: `LeaderboardRow(rank: Int,
  individualId: String, athleteName: String, rawScore: Double?, unit: String, percentile: Int?,
  classification: Classification, classificationLabel: String?, deltaPercentile: Int?, flagged:
  Boolean, absent: Boolean = false, inputParadigm: InputParadigm = InputParadigm.NUMERIC)`.
- No domain or data change.
- **Drift noticed:** `AthleteLeaderRow` hard-codes `fontSize = 15.5.sp`, `13.5.sp`, and
  `10.5.sp` on top of theme styles. No other report row does this.

## B3. Root cause
`AthleteRow.kt:118-153`. The second line is a plain `Row` holding the score text, a "•", and
the classification `Surface`. Neither text has `maxLines` or `softWrap = false`, and neither has
a width constraint. The parent `Column` gets `weight(1f)`, but the trailing cluster
(`DeltaArrow` + `PercentileChip`, lines 157-166) is measured first at its full width. At phone
width, "333.00 seconds" takes its full width, and the chip gets what's left, about 45dp. Compose
then wraps "Needs Improvement" inside that width, splitting it **inside words**, because one
word ("Improvement") is wider than the slot. That makes the chip three lines tall. The row grows
to fit, and the name and score end up looking oddly spaced against it.

Two smaller contributors:
- `DeltaArrow(deltaPercentile = null)` still draws an icon plus "—" (`DeltaArrow.kt:30-39`),
  taking about 30dp from the middle column on every first-event row and carrying no
  information.
- The three custom sp sizes (15.5 / 13.5 / 10.5) next to the theme's `labelSmall` percentile
  pill give four type sizes inside one 64dp row.

## B4. Files
| Action | Path | Purpose |
|---|---|---|
| MODIFY | `app/src/main/java/com/vamshi/field/ui/report/components/AthleteRow.kt` | Re-lay out the row |

## B5. Fix (decided on your behalf; adjust if you prefer a different arrangement)

New layout. Two lines on the left, two lines on the right, no wrapping anywhere:

```
[ 1 ]  John Doe •                    20th  ↗+4
       236.00 seconds      Needs Improvement
```

1. **Left column (`weight(1f)`):**
   - Name: `MaterialTheme.typography.titleSmall`, Bold. Drop the `15.5.sp` override.
     `maxLines = 1`, Ellipsis (unchanged). Keep the flagged dot.
   - Score: `MaterialTheme.typography.bodyMedium`, Medium weight. Drop `13.5.sp`. `maxLines =
     1`, Ellipsis. **The "•" separator and the classification chip move out of this line.**
2. **Trailing column** (`horizontalAlignment = Alignment.End`, `verticalArrangement =
   spacedBy(4.dp)`):
   - Top: `Row { PercentileChip(row.percentile); row.deltaPercentile?.let { DeltaArrow(it) } }`.
     Only show the arrow when there is a previous result. Change the call site, not
     `DeltaArrow`, so the null placeholder stays available to any future caller.
   - Bottom: the classification chip, keeping the same `Surface(RoundedCornerShape(5.dp),
     zone.background)` and the same `performanceZoneColors(row.classification, isDark)`. Text
     style is `labelSmall` with **no `fontSize` override**, `maxLines = 1`, `softWrap = false`.
     That's the same setting `LeaderboardScreen.kt:292-294` already uses. Don't ellipsize: the
     trailing column now sizes to its content, and "Needs Improvement" at `labelSmall` is about
     100dp, which fits next to a 38dp badge plus a name column at 360dp width.
3. Typography then comes down to three theme styles: `titleSmall` (name), `bodyMedium`
   (score), and `labelSmall` (chips and rank), plus the badge's `titleMedium` numeral.

**Why not just add `softWrap = false` in place?** On a 360dp phone, "333.00 seconds • Needs
Improvement" plus the trailing cluster is wider than the row, so the chip would get cut off
("Needs Impr…"). That's the one word a coach needs to read. Stacking it under the percentile
gives it its own line.

## B6. Constraints for this change
- Zone colors come only from `performanceZoneColors(...)`. No raw colors, no thresholds.
- Score text comes from `formatScore(row.rawScore, row.inputParadigm)`. Leave the expression
  as it is, so stage tests keep showing "8.10".
- `flagged` (the medical/restriction dot) must stay visible next to the name.

## B7. Verification
- **Build:** `gradlew assembleDebug`, then `gradlew test`.
- **Manual (emulator, both themes, font scale 1.0 and 1.3):** Reports → open an event with
  "Needs Improvement" results → expand Leaderboard. The chip is on one line, the row is two
  text lines tall, the name ellipsizes when long ("Alexandria Montgomery-Smith"), the arrow
  appears only for athletes with a previous event, and a "Superior" row lines up with a "Needs
  Improvement" row. Also check tablet width (`Medium_Tablet`).
- No unit test: the defect is purely about measurement. An optional Compose UI test could assert
  the chip node's `lineCount == 1`, but the instrumented suite is flaky on `Medium_Phone`, so it
  isn't worth gating on.
