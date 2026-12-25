# Spec: Larger Home section headers, and a card-based Settings screen

## 0. Finding that changes part 1's scope
The coach sees "Testing" and "Insights" as smaller than "Quick Actions". **In the code they are
identical:** all three call the same private `SectionHeader` in
`ui/dashboard/DashboardScreen.kt:285` (`titleMedium`, 16 sp, SemiBold, `onBackground`). Insights
and Quick Actions both pass `Modifier.padding(top = 8.dp)`. Testing passes no padding, but it
follows the Getting Started card, so the grid's 12 dp spacing already separates them.
Quick Actions has no extra features to copy over.

Verified on the emulator with the current build (`installDebug`, 2026-12-25): a crop of "Insights"
and "Quick Actions" side by side shows the same size and weight. The difference is optical:
- "Testing" sits on top of Group Testing, whose title is `headlineSmall` (24 sp Bold). "Insights"
  sits on top of card titles in large text. Next to those, a 16 sp header reads small.
- "Quick Actions" sits on top of small `labelMedium` (12 sp) tile labels, so the same 16 sp reads large.
- "Quick Actions" is two words with two capitals, so it covers more width.

So the fix is to make **all three** headers larger, which is what the coach asked for ("increase
font by a little"). Making "Testing" and "Insights" match "Quick Actions" would change nothing,
because they already match.

## 1. Objective & scope
- **As a coach**, I want Home's section headers to stand out from the cards beneath them. I also
  want Settings to look like the rest of the redesigned app, not a column of plain buttons.
- **In scope:**
  1. `SectionHeader` on Home: larger text, the same for all three headers, with equal top spacing.
  2. Settings screen body rebuilt to match the attached template: uppercase section labels; one
     white rounded card each for Backup, Help and Credits; icon tiles; a status strip.
- **Out of scope:**
  - `SettingsViewModel`, `SettingsContract` and all Drive auth or verification code (lines
    74–153 and 363–432 of `SettingsScreen.kt`). That code carries the 1.0.7 crash fix
    (the `IllegalStateException` guard around `authorizationLauncher.launch`). Leave it exactly as it is.
  - The restore confirmation `AlertDialog`: its look stays the same.
  - The Google Drive logo shown in the template (see §5, decision B).
  - Changing `AppTopBar`. The template's top bar already matches the existing contract.

## 2. Verified context
- Read: `ui/dashboard/DashboardScreen.kt` (`SectionHeader`, `QuickActionCard` card styling,
  `HomeMaxWidth = 720.dp` tablet cap); `ui/settings/SettingsScreen.kt` and `SettingsContract.kt`;
  `ui/theme/Type.kt` (bundled Plus Jakarta Sans: `titleMedium` 16 sp SemiBold, `titleLarge`
  22 sp Bold, `labelLarge` 14 sp Medium); `ui/theme/Color.kt`; `ui/components/AppTopBar.kt`.
- Libraries: `material-icons-extended` is already a dependency (`app/build.gradle.kts:182`), so
  `Icons.Outlined.*` (including `AddToDrive`, `CloudUpload`, `Restore`, `Person`) is available
  without a new dependency. No `Icons.Outlined` is used anywhere yet. This change adds the first ones.
- No schema, backup DTO or catalog change. The database stays at v18.
- **Drift noticed:**
  - Settings tells success from error by string matching: `errorMessage.contains("successful")`.
    This spec keeps that behaviour and doesn't fix it. A separate `statusMessage` / `isError` field would be the proper fix.
  - `SettingsAction` uses `object` rather than `data object`. Not touched.

## 3. Files
| Action | Path | Purpose |
|---|---|---|
| MODIFY | `app/src/main/java/com/vamshi/field/ui/dashboard/DashboardScreen.kt` | `SectionHeader` style; top padding for Testing |
| MODIFY | `app/src/main/java/com/vamshi/field/ui/settings/SettingsScreen.kt` | Replace the `Column { … }` body inside `Scaffold` (lines 170–293) |
| NEW | `app/src/main/java/com/vamshi/field/ui/settings/SettingsComponents.kt` | Private-to-package composables for the section label, card, row and backup card |

## 4. Contracts
`SettingsUiState` and `SettingsAction` don't change. New composables, all `internal` to the settings package:

```kotlin
@Composable internal fun SettingsSectionLabel(text: String, icon: ImageVector? = null)
@Composable internal fun SettingsCard(content: @Composable ColumnScope.() -> Unit)
@Composable internal fun SettingsRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: (() -> Unit)? = null,   // null = not clickable, no chevron
)
@Composable internal fun BackupCard(
    uiState: SettingsUiState,
    onConnectClick: () -> Unit,
    onAction: (SettingsAction) -> Unit,
)
```

## 5. Implementation

### Part 1: Home headers (`DashboardScreen.kt`)
1. In `SectionHeader`, change the style to `MaterialTheme.typography.titleLarge` (22 sp, Bold)
   and drop the `fontWeight` override. **Decision A:** use 22 sp, the next step on the type
   scale, rather than a custom 18 or 20 sp. It stays below Group Testing's 24 sp, so the hero
   card still leads, and it adds no off-scale size.
2. Give the Testing header the same `Modifier.padding(top = 8.dp)` the other two have, so all three sit at equal distances.
3. Change nothing else on Home.

### Part 2: Settings (`SettingsComponents.kt` + `SettingsScreen.kt`)
Visual tokens only. No hex values. Card styling copies `QuickActionCard` so Settings and Home match:
- **Page:** `Scaffold(containerColor = MaterialTheme.colorScheme.background)`. Scrollable
  `Column` with horizontal padding 16 dp, vertical 20 dp, `Arrangement.spacedBy(12.dp)`, start-aligned (no longer centred).
  **On tablets:** `widthIn(max = 720.dp)` inside a `Box(contentAlignment = TopCenter)`,
  following Home's `HomeMaxWidth`.
- **`SettingsSectionLabel`:** `text.uppercase()`, `labelLarge`, `letterSpacing = 1.sp`,
  `onSurfaceVariant`, top padding 12 dp (none for the first label). Optional 18 dp leading icon
  in the same colour. Add `semantics { heading() }`.
- **`SettingsCard`:** `Card`, `RoundedCornerShape(24.dp)`, `containerColor = surface`,
  `BorderStroke(1.dp, outline.copy(alpha = 0.12f))`, elevation 0, `fillMaxWidth()`.
- **`SettingsRow`:** `Row` at least 72 dp tall, padding 16 dp. Leading icon in a 48 dp `CircleShape` tile
  (`primaryContainer` background, `onPrimaryContainer` icon, 24 dp), then 16 dp, then a
  `Column(weight 1f)` holding the title (`titleMedium`, `onSurface`) and subtitle (`bodyMedium`,
  `onSurfaceVariant`). Trailing `KeyboardArrowRight` (`onSurfaceVariant`) appears only when
  `onClick != null`, and the whole row is then `clickable`.
- **`BackupCard`:** padding 20 dp, spacing 16 dp:
  1. Header row: `Icons.Outlined.CloudUpload` (28 dp, `onSurfaceVariant`), then 16 dp, then a
     column: "Cloud Backup & Sync" (`titleMedium`), "Google Drive Connection" (`bodyMedium`,
     `onSurfaceVariant`), "Keep your athletes, tests, and event data safe." (`bodyMedium`, `onSurfaceVariant`).
  2. Connection, depending on state:
     - Not connected and not syncing: full-width `Button` (height 52 dp, `RoundedCornerShape(12.dp)`)
       with `Icons.Outlined.AddToDrive` and the label "Connect Google Drive", calling `onConnectClick`.
     - Connected: a row with a `CheckCircle` icon in `primary`, then "Connected as
       {connectedEmail}" (`bodyMedium`, ellipsised), then a trailing `TextButton("Sign out")` → `DisconnectDrive`.
       If `connectedEmail` is null, show "Connected".
  3. Actions row, two equal `weight(1f)` buttons 64 dp tall with `RoundedCornerShape(12.dp)`, both
     `enabled = isDriveConnected && !isSyncing`:
     - `FilledTonalButton`: `Icons.Outlined.CloudUpload` + "Backup Now" → `BackupNow`.
     - `OutlinedButton` with `contentColor = error` when enabled: `Icons.Outlined.Restore`, then a
       column with "Restore Data" (`labelLarge`) and "Overwrites local" (`labelSmall`) → `RequestRestoreData`.
       Disabled states use Material's defaults, which give the greyed look in the template.
  4. While `isSyncing`: a `LinearProgressIndicator(fillMaxWidth)` and "Syncing in progress…"
     (`bodySmall`) appear above the actions row, which stays visible but disabled. This replaces
     today's centred spinner, so the card doesn't jump in height.
  5. Status strip: `Row` with `RoundedCornerShape(12.dp)`, padding 12 dp, and `Icons.Outlined.Info` (20 dp) followed by text:
     - If `errorMessage != null`: show the message. If it contains "successful", use
       `primaryContainer`/`onPrimaryContainer` and the `CheckCircle` icon; otherwise
       `errorContainer`/`onErrorContainer` and the `ErrorOutline` icon. (This keeps today's
       matching rule; see Drift.)
     - Else: `surfaceVariant`/`onSurfaceVariant` with "Last backup: {MMM d, yyyy · HH:mm}" or
       "No previous backup found locally." Seconds are dropped from today's format.
- **`SettingsScreen.kt` body**, in order:
  `SettingsSectionLabel("Data Backup & Restore", Icons.Outlined.Cloud)` → `BackupCard(...)` →
  `SettingsSectionLabel("Help")` → `SettingsCard { SettingsRow(HelpOutline, "How to use Field",
  "Short guides to adding athletes, recording tests and reading results", onClick = { OpenHowToUse }) }` →
  `SettingsSectionLabel("Credits")` → `SettingsCard { SettingsRow(Icons.Outlined.Person,
  "Developed by Vamshi Gunda", "Azim Premji University"); HorizontalDivider(start inset 80 dp,
  outline at 12 % alpha); SettingsRow(Icons.AutoMirrored.Outlined.MenuBook, "Norms compiled by Ayan Ahmad",
  "Sports and Fitness Occupational Minor (OM), Azim Premji University") }`.
  The credit wording stays word for word as it is today (see the contributor-credit decision).
- Delete the now-unused imports (`Icons.Filled.Info`, etc.). Leave the auth helpers below the composable untouched.

**Decision B (Drive logo):** the template shows Google Drive's coloured logo in the button.
Field doesn't bundle that asset, and the logo comes with Google's brand rules. Use the
Material `AddToDrive` icon instead. If the coach wants the real logo, it's a follow-up: add the official SVG as a vector drawable.

## 6. Constraints for this change
- **The Drive auth flow must not move.** `authorizationLauncher`, `authorizeAccount` and
  `pickAccount` stay registered in `SettingsContent` at the same composition level. If a new
  composable creates its own launcher, the 1.0.5 crash (launch after unregister) comes back. `BackupCard`
  receives `onConnectClick` and calls nothing Google itself.
- **Use tokens only, and check dark theme.** Home was just adapted for dark theme (a2e2082). Every
  colour above is a `colorScheme` role, so Settings adapts too. No `Color.White`.
- Keep the `HorizontalDivider` inside the Credits card. There are no other dividers. The section labels do the separating.

## 7. Verification
- **Build:** `gradlew assembleDebug`, then `gradlew test` (no logic changes, so no new unit tests).
- **Manual (emulator, light and dark, phone and tablet):**
  1. Home: the three headers are the same 22 sp size and sit at equal gaps. Group Testing's title is still the largest text.
  2. Settings, signed out: Connect button is primary, both action buttons are greyed, and the strip reads
     "No previous backup found locally." The page matches the template.
  3. Tap Connect → account picker → connected row shows the email. Backup Now: the progress bar shows,
     then a green "…successful" strip appears, and the last backup time updates in the strip.
  4. Restore Data: the existing dialog opens unchanged. Cancel works.
  5. Turn off network and tap Backup Now: the strip shows the error in the error colours.
  6. Sign out: back to state 2.
  7. Help row opens How to use. Credit rows aren't clickable.
- **Release check:** none needed. No Gson or R8-relevant classes change.
