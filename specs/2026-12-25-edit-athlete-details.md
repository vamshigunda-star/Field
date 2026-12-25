# Spec: Edit an athlete's details from the roster

## 0. Decision taken on the coach's behalf (answer changes scope)

**When a coach corrects an athlete's date of birth or sex, their saved results are re-graded.**

Every saved `test_results` row stores `ageAtTime`, `percentile`, `classification` and
`normVariantUsed` from the moment it was recorded. Nothing re-grades them later, and — contrary to
what the docs suggest — almost every screen reads the stored value, reports included (see §2,
*Drift noticed*). So if the stored grades stay as they are, fixing a typo'd birth year changes
nothing a coach can see: the athlete keeps being shown against the wrong age bracket or the wrong
sex's norms on the grid, the dashboard, the session report, the leaderboard and the radar. Leaving
the grades alone would make the edit look broken.

What this spec does instead:

- Only a change to `dateOfBirth` or `sex` triggers re-grading. Name, email and medical alert edits
  leave results untouched.
- Re-grading uses the same rules as recording: age = `athlete.ageOn(event.date)` (whole years, by
  the event's date), norm lookup through `CalculatePercentileUseCase`, and only for tests whose
  `interpretationStrategy == NORM_LOOKUP`. `rawScore`, `side`, `createdAt`, `captureMethod` and ids
  are never touched.
- Consequence to accept: a re-graded athlete is graded against **today's** norm table, while
  everyone else keeps the snapshot from when they were tested. Since v35 the catalog changes are
  re-encodings of the same standards, so this is the right trade, but it is a trade.
- Setting sex to `UNSPECIFIED` matches no norm row, so those results lose their grade (grey). The
  sheet says so before saving.

**The alternative** — keep old grades as they were recorded, re-grade only new results — is one line
to switch: skip step 6 below. Say "keep old grades" and the spec shrinks by one use case.

## 1. Objective & scope

- **As a coach**, I want to fix a wrongly entered detail on an athlete (name, date of birth, sex,
  email, medical alert) so that their record and their grades are correct, without deleting and
  re-registering them and losing their results.
- **In scope:**
  - An "Edit details" option on each athlete card in the roster, opening the existing register sheet
    pre-filled.
  - A safe update path down to Room that does not delete-and-reinsert the row.
  - Re-grading the athlete's saved results when date of birth or sex changes.
  - Making the existing insert path refuse to overwrite an athlete (it currently would cascade-delete
    their results — §3 of *Verified context*).
- **Out of scope:**
  - Editing group membership from this sheet — the roster's existing group flows already do this.
  - A UI toggle for `isRestricted` (no screen sets it today; it is carried through untouched).
  - `isActive` / archive, and editing from the athlete dashboard top bar (easy follow-up: same
    action, different entry point).
  - Editing groups (`insertGroup` has the same REPLACE trap — noted, not fixed here).
  - Re-grading when norms change (DEVELOPMENT_CONTEXT says history is a snapshot; unchanged).

## 2. Verified context

- **Read:**
  - `domain/model/people/Individual.kt` — fields `id, firstName, lastName, dateOfBirth: Long,
    sex: BiologicalSex, medicalAlert: String? = null, isRestricted: Boolean = false,
    email: String? = null, isActive: Boolean = true, notes: String? = null`; `ageOn(epochMillis)`.
  - `domain/usecase/people/` — `RegisterAthleteUseCase` (validation: blank names, `dateOfBirth >
    now` rejected, negative allowed), `ManageRosterUseCase`, `CountAthleteResultsUseCase`,
    `CreateGroupUseCase`, `DeleteGroupUseCase`. **No update use case.**
  - `domain/repository/PeopleRepository.kt` + `data/repository/PeopleRepositoryImpl.kt` — only
    `insertIndividual` / `deleteIndividual`. **No update method.**
  - `data/local/daos/people/PeopleDao.kt` — `insertIndividual` is
    `@Insert(onConflict = OnConflictStrategy.REPLACE)`. **No `@Update` / `@Upsert` for individuals.**
  - `data/local/entities/people/IndividualEntity.kt` — adds `createdAt`, `updatedAt`, `isDeleted`.
  - `data/local/entities/people/GroupMemberCrossRef.kt` and
    `data/local/entities/testing/TestResultEntity.kt` — both have a foreign key to `individuals.id`
    with `onDelete = ForeignKey.CASCADE`.
  - `data/mapper/people/IndividualMapper.kt` — `toEntity(createdAt = System.currentTimeMillis())`
    resets `createdAt` and forces `isDeleted = false` unless the caller passes them.
  - `ui/roster/RosterViewModel.kt`, `RosterDialogs.kt`, `RosterComponents.kt`
    (`SwipeableAthleteCard` → `ModernAthleteCard`; swipe-left deletes, tap opens the detail pane,
    `ModernGroupCard` already has a `MoreVert` + `DropdownMenu` pattern), `RosterScreen.kt`.
  - `ui/components/RegisterAthleteSheet.kt` — `onConfirm: (String, String, Long, BiologicalSex,
    String?, String?) -> Unit`, `rememberDatePickerState(selectableDates = PastOrTodayDates)`.
  - `domain/usecase/testing/RecordTestResultUseCase.kt` — grading rule copied by the re-grade.
  - `domain/usecase/standards/CalculatePercentileUseCase.kt` — `PercentileResult(percentile,
    classification, variant)`.
  - `data/repository/ReportsRepositoryImpl.kt` — reads stored `r.percentile` for session report,
    athlete dashboard, test detail attempts and peer leaderboard.
  - `data/local/daos/testing/TestingDao.kt` — `@Upsert suspend fun insertResults(results:
    List<TestResultEntity>)` already exists (used by restore).
  - `data/repository/BackupRepositoryImpl.kt`, `domain/model/backup/BackupPayload.kt` — backup
    already carries every athlete field including `medicalAlert`, `isRestricted`, `createdAt`,
    `updatedAt`; restore reads them with `?:` fallbacks.
  - `ui/testing/TestingGridViewModel.kt` (records `ageOn(event.date)`),
    `ui/testing/stopwatch/StopwatchViewModel.kt` (correction re-grades with stored `ageAtTime` but
    current `athlete.sex`).
- **Versions in play:** `room = "3.0.0"` (`androidx.room3`); `AppDatabase` `version = 18`.
- **Schema:** **no migration — the database stays at 18.** Every column needed exists. No
  `build_prepackaged_db.py` rerun, no `CATALOG_VERSION` bump, no backup DTO change.

### What an edit does to the database today (the correction this request needs)

There is no edit path, and the only write path cannot be reused for one:

1. `PeopleDao.insertIndividual` uses `REPLACE`. In SQLite, REPLACE resolves a primary-key conflict by
   **deleting** the existing row and inserting a new one. With foreign keys on (Room's default),
   that delete fires `ON DELETE CASCADE` on `group_members` and `test_results`. So "save the edited
   `Individual` through `insertIndividual`" — the obvious implementation — would silently erase the
   athlete's group memberships and **every result they have**. *Verified:* the REPLACE strategy and
   both CASCADE keys are in the code. *Not yet run:* the instrumented test in §7 proves the cascade
   on a device before anything else is written.
2. `Individual.toEntity()` stamps `createdAt = now` and `isDeleted = false`. An update through it
   would rewrite when the athlete was registered (which backup preserves) and would resurrect a
   soft-deleted row.
3. `medicalAlert` and `isRestricted` survive only if the update starts from the stored athlete.
   `isRestricted` has no field in the register sheet at all, so an edit that rebuilds the
   `Individual` from form fields would reset it to `false` every time.

Nothing calls `insertIndividual` on an existing id today: registration uses a fresh UUID and the demo
seed runs only when `getIndividualCount() == 0`. So this is a trap for the edit feature, not a live
bug — but it is the first thing anyone would reach for.

### Drift noticed

- **"Reports re-grade on the fly" is not what the code does.** `ReportsRepositoryImpl` reads the
  stored `percentile` for every headline, delta, flag and peer rank. The only on-the-fly work is the
  norm-band chart in test detail, which uses stored `ageAtTime` with the athlete's **current** sex.
  DEVELOPMENT_CONTEXT §5.2 ("Reports re-grade from the stored `ageAtTime`") and the KDoc on
  `StandardsRepositoryImpl.wholeYears` overstate it. This is why §0 re-grades.
- `StopwatchViewModel` corrections grade with the stored `ageAtTime` and the current `sex` — a mix
  that re-grading makes consistent again.
- The skill notes say Room 15; the code is at 18.
- `RosterViewModel` injects `PeopleRepository` directly and deletes through it; `RosterDialogs`
  does `allAthletes.find { … }` in composition. Existing violations, left alone.
- `PeopleDao.insertGroup` is also `REPLACE`; `testing_events.groupId` is `SET NULL` and
  `group_members` is `CASCADE`, so a future "edit group" has the same trap.
- `Individual.kt` comment "Changed from Long to a proper Date object" is stale — it is a `Long`.
- `RegisterAthleteSheet` labels the medical field "Medical Alert / Restriction" but only writes
  `medicalAlert`; the roster card treats any non-null alert as restricted.

## 3. Files

| Action | Path | Purpose |
|---|---|---|
| MODIFY | `app/src/main/java/com/vamshi/field/data/local/daos/people/PeopleDao.kt` | Add `@Update updateIndividual`; make `insertIndividual` refuse to overwrite |
| MODIFY | `app/src/main/java/com/vamshi/field/domain/repository/PeopleRepository.kt` | Add `updateIndividual` |
| MODIFY | `app/src/main/java/com/vamshi/field/data/repository/PeopleRepositoryImpl.kt` | Implement it, keeping `createdAt` / `isDeleted` |
| MODIFY | `app/src/main/java/com/vamshi/field/domain/repository/TestingRepository.kt` | Add `saveResults(List<TestResult>)` |
| MODIFY | `app/src/main/java/com/vamshi/field/data/repository/TestingRepositoryImpl.kt` | Implement via existing `dao.insertResults` (`@Upsert`) |
| NEW | `app/src/main/java/com/vamshi/field/domain/usecase/testing/RegradeAthleteResultsUseCase.kt` | Re-grade one athlete's saved results |
| NEW | `app/src/main/java/com/vamshi/field/domain/usecase/people/UpdateAthleteUseCase.kt` | Validate, merge onto stored athlete, save, re-grade if needed |
| MODIFY | `app/src/main/java/com/vamshi/field/ui/components/RegisterAthleteSheet.kt` | Optional `initial: Individual?` → edit mode |
| MODIFY | `app/src/main/java/com/vamshi/field/ui/roster/RosterViewModel.kt` | Edit state, actions, handler |
| MODIFY | `app/src/main/java/com/vamshi/field/ui/roster/RosterComponents.kt` | Overflow menu on athlete card with "Edit details" |
| MODIFY | `app/src/main/java/com/vamshi/field/ui/roster/RosterDialogs.kt` | Show the sheet in edit mode |
| MODIFY | `app/src/test/java/com/vamshi/field/domain/usecase/testing/FakePeopleRepository.kt` | Implement `updateIndividual` |
| MODIFY | any other `TestingRepository` fakes under `app/src/test/` | Implement `saveResults` |
| NEW | `app/src/test/java/com/vamshi/field/domain/usecase/people/UpdateAthleteUseCaseTest.kt` | Unit tests |
| NEW | `app/src/test/java/com/vamshi/field/domain/usecase/testing/RegradeAthleteResultsUseCaseTest.kt` | Unit tests |
| NEW | `app/src/androidTest/java/com/vamshi/field/data/local/daos/PeopleDaoUpdateTest.kt` | Proves REPLACE cascades and `@Update` does not |
| MODIFY | `DEVELOPMENT_CONTEXT.md` §5.2 / results section | Correct the "reports re-grade" claim; document edit re-grading |

## 4. Contracts

```kotlin
// data — PeopleDao
@Update
suspend fun updateIndividual(individual: IndividualEntity): Int   // rows changed; 0 = not found

@Insert(onConflict = OnConflictStrategy.ABORT)                    // was REPLACE
suspend fun insertIndividual(individual: IndividualEntity)

// domain — PeopleRepository
/** Updates an existing athlete in place. Never deletes the row, so results and groups stay. */
suspend fun updateIndividual(individual: Individual)

// domain — TestingRepository
suspend fun saveResults(results: List<TestResult>)

// domain — RegradeAthleteResultsUseCase
class RegradeAthleteResultsUseCase @Inject constructor(
    private val testingRepository: TestingRepository,
    private val standardsRepository: StandardsRepository,
    private val calculatePercentile: CalculatePercentileUseCase
) {
    /** Re-grades every saved result of [athlete] with their current DOB and sex. Returns rows rewritten. */
    suspend operator fun invoke(athlete: Individual): Int
}

// domain — UpdateAthleteUseCase
data class AthleteUpdate(val athlete: Individual, val regradedResults: Int)

class UpdateAthleteUseCase @Inject constructor(
    private val peopleRepository: PeopleRepository,
    private val regradeResults: RegradeAthleteResultsUseCase
) {
    suspend operator fun invoke(
        id: String,
        firstName: String,
        lastName: String,
        dateOfBirth: Long,
        sex: BiologicalSex,
        email: String?,
        medicalAlert: String?,
        forceRegrade: Boolean = false       // retry after "Details saved, but … couldn't be re-graded"
    ): Result<AthleteUpdate>
}

// presentation — additions to RosterUiState
val editingAthlete: Individual? = null,
/** Results that would be re-graded if DOB or sex changes; null if unknown. */
val editAthleteResultCount: Int? = null,

// presentation — additions to RosterAction
data class OnEditAthlete(val id: String) : RosterAction
data object OnDismissEditAthlete : RosterAction
data class OnSaveAthleteEdits(
    val id: String,
    val firstName: String,
    val lastName: String,
    val dateOfBirth: Long,
    val sex: BiologicalSex,
    val email: String?,
    val medicalAlert: String?
) : RosterAction

// ui — RegisterAthleteSheet
fun RegisterAthleteSheet(
    onDismiss: () -> Unit,
    onConfirm: (String, String, Long, BiologicalSex, String?, String?) -> Unit,
    initial: Individual? = null,            // null = register; non-null = edit, pre-filled
    resultCount: Int? = null                // edit only: drives the re-grade note
)
```

## 5. Implementation, layer by layer

**Data**

1. `PeopleDao`: add `updateIndividual` (`@Update` issues `UPDATE … WHERE id = ?`, which fires no
   delete and no cascade). Change `insertIndividual` to `ABORT` so a duplicate id throws instead of
   wiping the athlete's results. Safe for both callers: registration uses a fresh UUID; the demo
   seed only runs on an empty table.
2. `PeopleRepositoryImpl.updateIndividual`: read `dao.getIndividualById(id)`; if null, throw
   `IllegalArgumentException("Athlete not found")`. Write
   `individual.toEntity(createdAt = existing.createdAt).copy(isDeleted = existing.isDeleted)`.
   `toEntity` already stamps `updatedAt = now`, which backup carries.
3. `TestingRepositoryImpl.saveResults`: `dao.insertResults(results.map { it.toEntity() })`. That
   method is `@Upsert` (UPDATE then INSERT), so it never deletes a result row, and it is one
   transaction for the whole list.

**Domain**

4. `RegradeAthleteResultsUseCase`:
   - `results = testingRepository.getAllResultsForIndividual(athlete.id).first()`; return 0 if empty.
   - `eventDates = testingRepository.getAllEvents().first().associate { it.id to it.date }`.
   - `tests = results.map { it.testId }.distinct().associateWith { standardsRepository.getTestById(it) }`.
   - For each result: `age = athlete.ageOn(eventDates[r.eventId] ?: r.createdAt).toFloat()`. If the
     test's strategy is `NORM_LOOKUP`, `grade = calculatePercentile(r.testId, r.rawScore,
     age.toDouble(), athlete.sex)` and copy `ageAtTime = age, percentile = grade?.percentile,
     classification = grade?.classification, normVariantUsed = grade?.variant`. Otherwise copy only
     `ageAtTime = age` and keep the row's grade fields.
   - Save the changed rows with one `saveResults` call; return the count.
   - This mirrors `RecordTestResultUseCase`'s `when` deliberately rather than calling it per row: the
     record use case re-validates `validMin`/`validMax` and side rules, and a result that was valid
     when recorded must not fail a correction of the athlete's birthday.
5. `UpdateAthleteUseCase`:
   - Same validation as `RegisterAthleteUseCase`, same messages: blank first/last name rejected;
     `dateOfBirth > System.currentTimeMillis()` rejected; **no** `<= 0` check (pre-1970 is negative).
   - `existing = peopleRepository.getIndividualById(id)` → failure "Athlete not found" if null.
   - `updated = existing.copy(firstName = trim, lastName = trim, dateOfBirth, sex,
     email = email?.trim()?.ifBlank { null }, medicalAlert = medicalAlert?.trim()?.ifBlank { null })`.
     Starting from `existing` is what carries `isRestricted`, `isActive` and `notes` — never build a
     fresh `Individual(...)` here.
   - `peopleRepository.updateIndividual(updated)`.
   - If `updated.dateOfBirth != existing.dateOfBirth || updated.sex != existing.sex`, call
     `regradeResults(updated)`; else 0.
   - Wrap in `runCatching`. If the athlete saved but re-grading threw, still return failure with the
     message "Details saved, but their results couldn't be re-graded. Save again to retry." —
     re-grading is idempotent, so saving the same details again is a correct retry. (Re-saving with
     no DOB/sex difference would skip it, so on that failure the ViewModel keeps the sheet open and
     the use case should re-grade whenever the caller passes `forceRegrade = true`; add that as a
     defaulted `Boolean = false` parameter and set it from the ViewModel on retry.)
   - Medical alert: the coach may clear it on purpose — an empty field saves `null`. That is a
     deliberate edit, not data loss; it is only *rebuilding* the record that must not lose it.

**DI** — none. Both use cases are `@Inject` constructors over repositories already bound in
`RepositoryModule`.

**Presentation**

6. `RosterViewModel`: inject `UpdateAthleteUseCase` (alongside the existing dependencies; don't
   add another repository).
   - `OnEditAthlete(id)`: find the athlete in `allAthletes` (in the ViewModel, not the composable),
     launch `countAthleteResults(id)` like `requestDeleteAthlete` does, then
     `_uiState.update { it.copy(editingAthlete = athlete, editAthleteResultCount = count) }`.
   - `OnDismissEditAthlete`: clear both.
   - `OnSaveAthleteEdits`: call the use case. Success → clear edit state and set `userMessage`
     to `"${athlete.fullName} updated"` plus, when `regradedResults > 0`,
     `" · ${countOf(n, "result")} re-graded"` (`ui/util/Plurals.kt`). Failure → `errorMessage`;
     keep the sheet open.
   - Always `_uiState.update { it.copy(...) }`. No `stateIn`, no Channel. The roster list refreshes
     itself because `getAllIndividuals()` is a Room Flow.

**UI**

7. `RegisterAthleteSheet`: seed the `remember` states from `initial` (`firstName`, `lastName`,
   `sex`, `email.orEmpty()`, `medicalAlert.orEmpty()`), and
   `rememberDatePickerState(initialSelectedDateMillis = initial?.dateOfBirth, selectableDates =
   PastOrTodayDates)`. In edit mode the title and button read "Edit Athlete" / "Save Changes".
   When `initial != null` and the chosen date or sex differs from `initial`, and `resultCount` is
   greater than 0, show a one-line note above the button: "Their ${countOf(resultCount, "recorded
   result")} will be re-graded with the corrected details." If the new sex is `UNSPECIFIED`, say
   instead: "Unspecified has no norms, so their results will show no grade." Plain
   `bodySmall`/`onSurfaceVariant` text, not a performance-zone colour.
8. `ModernAthleteCard` (via `SwipeableAthleteCard`): add a trailing `MoreVert` `IconButton` with a
   `DropdownMenu` holding one item, "Edit details" (`Icons.Default.Edit`), copying the
   `ModernGroupCard` pattern. New parameter `onEdit: () -> Unit`; `AthleteTabContent` passes
   `{ onAction(RosterAction.OnEditAthlete(athlete.id)) }`. `contentDescription = "Athlete options"`.
   Tap-to-open and swipe-to-delete stay as they are.
9. `RosterDialogs`: `uiState.editingAthlete?.let { athlete -> RegisterAthleteSheet(initial =
   athlete, resultCount = uiState.editAthleteResultCount, onDismiss = { onAction(OnDismissEditAthlete) },
   onConfirm = { f, l, dob, sex, email, med -> onAction(OnSaveAthleteEdits(athlete.id, f, l, dob,
   sex, email, med)) }) }`. Use `key(athlete.id)` around it so opening a second athlete re-seeds the
   form.

**Docs**

10. `DEVELOPMENT_CONTEXT.md`: replace "Reports re-grade from the stored `ageAtTime`" with what the
    code does, and add under the results section: "Stored grades are a snapshot, except that
    correcting an athlete's DOB or sex re-grades all their results (`RegradeAthleteResultsUseCase`)."
    Coordinate with the uncommitted catalog edits already in that file — append, don't rewrite.

## 6. Constraints for this change

- **Never save an existing athlete through `insertIndividual`.** REPLACE deletes the row and the
  cascade takes every result and group membership with it. Update goes through `@Update` only.
- **Start from the stored athlete.** `isRestricted` has no form field; `isActive`, `notes`,
  `createdAt` and `isDeleted` aren't in the form either. A rebuilt record silently drops them.
- **Re-grading writes only grade fields and `ageAtTime`.** `rawScore`, `side`, `createdAt`,
  `captureMethod`, `eventId` and ids stay byte-for-byte, so trial order, readings
  (`toReadings`), bilateral headlines and backup ids don't move.
- **Age is whole years by event date** — `Individual.ageOn(event.date)`, never re-derived from millis.
- **Date of birth:** reject future dates; negative is valid (pre-1970). The date picker already uses
  `PastOrTodayDates`; the use case checks again.
- **Backup:** no DTO change, so the nullable-or-nothing rule isn't triggered. Edited athletes back
  up with a new `updatedAt`; re-graded results back up with their new grades. Old backups restore
  unchanged.
- **Group membership:** `@Update` leaves `group_members` alone; this sheet doesn't edit groups.

## 7. Verification

- **Instrumented (write first — it fails today's assumption, not today's code):**
  `PeopleDaoUpdateTest` on an in-memory `AppDatabase`: insert an athlete, a group membership, an
  event and a result.
  1. `insertIndividual` with the same id (strategy set back to REPLACE locally, or via a raw
     `INSERT OR REPLACE`) → `test_results` and `group_members` rows for that athlete are gone. This
     documents why REPLACE is banned.
  2. `updateIndividual` with a new DOB → athlete row changed, result and membership still present,
     `createdAt` unchanged.
  3. `insertIndividual` (now ABORT) with an existing id → throws; result still present.
- **Unit — `UpdateAthleteUseCaseTest`** (with `FakePeopleRepository` and fake testing/standards
  repos):
  - blank first or last name → failure, repository untouched;
  - future DOB → failure; DOB before 1970 (negative millis) → success;
  - existing athlete with `isRestricted = true`, `medicalAlert = "Asthma"`, `notes = "x"` → edit
    the name only → all three preserved;
  - medical alert edited to blank → saved as `null`;
  - name-only edit → `regradedResults == 0`, results untouched;
  - unknown id → failure "Athlete not found".
- **Unit — `RegradeAthleteResultsUseCaseTest`:**
  - athlete aged 12 at the event, DOB corrected to make them 14 → `ageAtTime` 14, percentile and
    classification now come from the 13–19 norm;
  - sex MALE → FEMALE → female norms used;
  - backdated event → age taken from the event date, not today;
  - a `NONE`-strategy test → only `ageAtTime` changes, grade fields kept;
  - bilateral rows → `side` preserved on both, both re-graded;
  - a stored score outside today's `validMax` → re-graded without throwing;
  - sex → `UNSPECIFIED` → percentile null.
- **Build:** `gradlew assembleDebug`, then `gradlew test`, then `gradlew connectedAndroidTest`.
- **Manual (debug build, demo roster):**
  1. Roster → Athletes → on "Alex" tap ⋮ → Edit details. Form shows his current values.
  2. Change only the email → Save → snackbar "Alex … updated", no re-grade note; his groups and
     results unchanged.
  3. Open again → change birth year so he crosses into another bracket. The note "Their N recorded
     results will be re-graded" appears. Save → snackbar includes "N results re-graded". Open his
     athlete dashboard and a past session report: zones reflect the new bracket.
  4. Set a DOB before 1970 → saves. Try a future date → picker won't allow it.
  5. Athlete with a medical alert → edit name → alert icon still on the card and in the testing grid.
  6. Back up to Drive and restore on a **release** build → edited details and new grades survive.
  7. Empty state: no athletes → no menu to show; nothing to verify beyond no crash.

*Why this wasn't caught:* there was never an update path, and every test of athlete writes uses a
fresh id, so the REPLACE-cascade behaviour of `insertIndividual` has never been exercised against a
row that has results.
