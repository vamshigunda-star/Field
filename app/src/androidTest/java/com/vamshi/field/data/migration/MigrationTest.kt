package com.vamshi.field.data.migration

import androidx.room3.testing.MigrationTestHelper
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.driver.AndroidSQLiteDriver
import androidx.sqlite.execSQL
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.vamshi.field.data.AppDatabase
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.UUID

/**
 * Schema migration assertions, backed by the exported JSON in `app/schemas`.
 *
 * [MigrationTestHelper.runMigrationsAndValidate] compares the schema the migration
 * actually produced against the one Room generates for that version, so a drift between
 * a hand-written ALTER and the entity definition fails here rather than as an
 * IllegalStateException on a coach's device.
 *
 * `runBlocking` rather than `runTest`: these do real file I/O against a real SQLite
 * database, so virtual time buys nothing and would only add a dependency.
 */
@RunWith(AndroidJUnit4::class)
class MigrationTest {

    // Unique per test method. JUnit builds a fresh instance of this class for each @Test,
    // so this gives every test its own database file. Sharing one file made the tests
    // order-dependent: whichever ran second inherited the other's already-migrated v13
    // database and createDatabase(12) had nothing to do.
    private val testDbName = "migration-test-${UUID.randomUUID()}.db"

    @get:Rule
    val helper = MigrationTestHelper(
        instrumentation = InstrumentationRegistry.getInstrumentation(),
        file = File(
            InstrumentationRegistry.getInstrumentation().targetContext.noBackupFilesDir,
            testDbName
        ),
        driver = AndroidSQLiteDriver(),
        databaseClass = AppDatabase::class
    )

    /**
     * 12 → 13 adds `source` to the three catalog tables.
     *
     * The important assertion is not that the column exists — it's that every pre-existing
     * row reads 'SEED'. Those rows were all written by the CSV seeder, and if they came out
     * as anything else the importer would stop deleting them and stale norms would pile up
     * on every reseed.
     */
    @Test
    fun migrate12To13_addsSourceColumn_andBackfillsExistingRowsAsSeed() = runBlocking {
        helper.createDatabase(12).use { db ->
            db.execSQL(
                """
                INSERT INTO test_categories (id, name, description, sortOrder, radarAxis, createdAt, updatedAt, isDeleted)
                VALUES ('cat_cardio', 'Cardiorespiratory Endurance', NULL, 1, 'ENDURANCE', 0, 0, 0)
                """.trimIndent()
            )
            db.execSQL(
                """
                INSERT INTO fitness_tests (
                    id, categoryId, name, unit, isHigherBetter, description, timingMode,
                    inputParadigm, athletesPerHeat, trialsPerAthlete, validMin, validMax,
                    interpretationStrategy, calculationConfig, createdAt, updatedAt, isDeleted, youtubeId
                ) VALUES (
                    'test_pacer', 'cat_cardio', 'PACER (20m Shuttle Run)', 'laps', 1, NULL, 'MANUAL_ENTRY',
                    'NUMERIC', NULL, 1, 0.0, 250.0,
                    'NORM_LOOKUP', NULL, 0, 0, 0, NULL
                )
                """.trimIndent()
            )
            db.execSQL(
                """
                INSERT INTO norm_references (
                    id, testId, variant, sex, ageMin, ageMax, minScore, maxScore,
                    percentile, classification, createdAt, updatedAt
                ) VALUES (
                    'norm_1', 'test_pacer', 'Default', 'MALE', 10.0, 10.99, 1.0, 14.0,
                    10, 'Needs Improvement', 0, 0
                )
                """.trimIndent()
            )
        }

        // Validates the post-migration schema against 13.json, then we check the backfill.
        helper.runMigrationsAndValidate(13, listOf(AppDatabase.MIGRATION_12_13)).use { db ->
            assertEquals("SEED", db.selectSingleText("SELECT source FROM test_categories WHERE id = 'cat_cardio'"))
            assertEquals("SEED", db.selectSingleText("SELECT source FROM fitness_tests WHERE id = 'test_pacer'"))
            assertEquals("SEED", db.selectSingleText("SELECT source FROM norm_references WHERE id = 'norm_1'"))
        }
    }

    /** An empty v12 database must still migrate cleanly — this is the fresh-install-then-update path. */
    @Test
    fun migrate12To13_onEmptyDatabase_validatesSchema() = runBlocking {
        helper.createDatabase(12).use { /* no rows */ }
        helper.runMigrationsAndValidate(13, listOf(AppDatabase.MIGRATION_12_13)).use { db ->
            assertEquals(0, db.selectSingleLong("SELECT COUNT(*) FROM fitness_tests").toInt())
        }
    }

    /**
     * 15 → 16 drops `pending_test_entries` and the three security-question columns on `users`.
     *
     * The assertion that matters is that the `users` rebuild is lossless: the migration
     * copies rows into a new table and renames it, so a mistake there silently deletes
     * every coach account and the app would send the coach back to Onboarding with an
     * empty roster. The unique index on `username` has to survive too — without it
     * `signUp` stops mapping duplicate usernames to `AuthError.UsernameTaken`.
     */
    @Test
    fun migrate15To16_dropsPendingTable_andPreservesUsers() = runBlocking {
        helper.createDatabase(15).use { db ->
            db.execSQL(
                """
                INSERT INTO users (
                    id, firstName, lastName, username, email, passwordHash, passwordSalt,
                    securityQuestion, securityAnswerHash, securityAnswerSalt, createdAt
                ) VALUES (
                    'user_1', 'Asha', '', 'asha', 'asha@example.com', X'0102', X'0304',
                    'First school?', X'0506', X'0708', 1700000000000
                )
                """.trimIndent()
            )
            db.execSQL(
                """
                INSERT INTO testing_events (id, groupId, name, date, location, notes, createdAt)
                VALUES ('event_1', NULL, 'Baseline', 1700000000000, NULL, NULL, 1700000000000)
                """.trimIndent()
            )
            db.execSQL(
                """
                INSERT INTO pending_test_entries (eventId, individualId, testId, rawScore, stagedAt)
                VALUES ('event_1', 'ind_1', 'test_1', 12.5, 1700000000000)
                """.trimIndent()
            )
        }

        helper.runMigrationsAndValidate(16, listOf(AppDatabase.MIGRATION_15_16)).use { db ->
            assertEquals(1, db.selectSingleLong("SELECT COUNT(*) FROM users").toInt())
            assertEquals("asha", db.selectSingleText("SELECT username FROM users WHERE id = 'user_1'"))
            assertEquals("Asha", db.selectSingleText("SELECT firstName FROM users WHERE id = 'user_1'"))
            assertEquals(
                1700000000000L,
                db.selectSingleLong("SELECT createdAt FROM users WHERE id = 'user_1'")
            )
            assertEquals(
                0,
                db.selectSingleLong(
                    "SELECT COUNT(*) FROM sqlite_master WHERE type = 'table' AND name = 'pending_test_entries'"
                ).toInt()
            )
            assertEquals(
                1,
                db.selectSingleLong(
                    "SELECT COUNT(*) FROM sqlite_master WHERE type = 'index' AND name = 'index_users_username'"
                ).toInt()
            )
        }
    }

    /** An empty v15 database must still migrate cleanly — the fresh-install-then-update path. */
    @Test
    fun migrate15To16_onEmptyDatabase_validatesSchema() = runBlocking {
        helper.createDatabase(15).use { /* no rows */ }
        helper.runMigrationsAndValidate(16, listOf(AppDatabase.MIGRATION_15_16)).use { db ->
            assertEquals(0, db.selectSingleLong("SELECT COUNT(*) FROM users").toInt())
        }
    }

    /**
     * 16 → 17 adds `catalog_metadata`, the stamp a fresh install uses to skip CSV seeding.
     *
     * The assertion that matters is that the table arrives **empty** on an upgrade. An
     * existing install's catalog came from whatever CSVs seeded it, not from this build's
     * prepackaged asset, so it must read a null stamp, fail SeedDataManager's
     * "already current" check, and still run the CSV import. A migration that helpfully
     * backfilled the current version here would strand every upgrading coach on a stale
     * catalog — no percentile correction would ever reach them again.
     */
    @Test
    fun migrate16To17_addsCatalogMetadata_emptySoUpgradesStillSeed() = runBlocking {
        helper.createDatabase(16).use { db ->
            db.execSQL(
                """
                INSERT INTO test_categories (id, name, description, sortOrder, radarAxis, createdAt, updatedAt, isDeleted, source)
                VALUES ('cat_cardio', 'Cardiorespiratory Endurance', NULL, 1, 'ENDURANCE', 0, 0, 0, 'SEED')
                """.trimIndent()
            )
        }

        helper.runMigrationsAndValidate(17, listOf(AppDatabase.MIGRATION_16_17)).use { db ->
            assertEquals(
                1,
                db.selectSingleLong(
                    "SELECT COUNT(*) FROM sqlite_master WHERE type = 'table' AND name = 'catalog_metadata'"
                ).toInt()
            )
            // No stamp on an upgraded database — this is what keeps CSV seeding running.
            assertEquals(0, db.selectSingleLong("SELECT COUNT(*) FROM catalog_metadata").toInt())
            // And the existing catalog row survives the migration untouched.
            assertEquals(
                "SEED",
                db.selectSingleText("SELECT source FROM test_categories WHERE id = 'cat_cardio'")
            )
        }
    }

    /** An empty v16 database must still migrate cleanly — the fresh-install-then-update path. */
    @Test
    fun migrate16To17_onEmptyDatabase_validatesSchema() = runBlocking {
        helper.createDatabase(16).use { /* no rows */ }
        helper.runMigrationsAndValidate(17, listOf(AppDatabase.MIGRATION_16_17)).use { db ->
            assertEquals(0, db.selectSingleLong("SELECT COUNT(*) FROM catalog_metadata").toInt())
        }
    }

    /**
     * 17 → 18 adds left/right support. Existing tests must read as single-score
     * (`isBilateral = 0`) and existing results must keep `side = NULL` — the domain reads NULL as
     * "side not recorded", so a coach's history is never silently assigned to a leg.
     */
    @Test
    fun migrate17To18_addsSideColumns_existingRowsStaySingleScore() = runBlocking {
        helper.createDatabase(17).use { db ->
            // Only the columns under test matter here; FKs are off so the fixture stays minimal.
            db.execSQL("PRAGMA foreign_keys = OFF")
            db.execSQL(
                """
                INSERT INTO fitness_tests (id, categoryId, name, unit, isHigherBetter, description, timingMode,
                    inputParadigm, athletesPerHeat, trialsPerAthlete, validMin, validMax, interpretationStrategy,
                    calculationConfig, createdAt, updatedAt, isDeleted, youtubeId, source)
                VALUES ('test_single_leg_stand', 'cat_balance', 'Single-Leg Stand', 'seconds', 1, NULL, 'INDIVIDUAL',
                    'CHRONO', 1, 3, 1, 120, 'NORM_LOOKUP', NULL, 0, 0, 0, NULL, 'SEED')
                """.trimIndent()
            )
            db.execSQL(
                """
                INSERT INTO test_results (id, eventId, individualId, testId, rawScore, ageAtTime, weightAtTime,
                    bodyWeightKg, percentile, classification, normVariantUsed, captureMethod, createdAt)
                VALUES ('r1', 'e1', 'a1', 'test_single_leg_stand', 30.0, 15.0, NULL, NULL, 60, 'Healthy Fitness Zone',
                    NULL, 'STOPWATCH', 0)
                """.trimIndent()
            )
        }

        helper.runMigrationsAndValidate(18, listOf(AppDatabase.MIGRATION_17_18)).use { db ->
            assertEquals(0L, db.selectSingleLong("SELECT isBilateral FROM fitness_tests WHERE id = 'test_single_leg_stand'"))
            assertEquals(1L, db.selectSingleLong("SELECT COUNT(*) FROM test_results WHERE id = 'r1' AND side IS NULL"))
            assertEquals(1L, db.selectSingleLong("SELECT COUNT(*) FROM test_results"))
        }
    }

    private fun SQLiteConnection.selectSingleText(sql: String): String? =
        prepare(sql).use { stmt -> if (stmt.step()) stmt.getText(0) else null }

    private fun SQLiteConnection.selectSingleLong(sql: String): Long =
        prepare(sql).use { stmt -> if (stmt.step()) stmt.getLong(0) else 0L }
}
