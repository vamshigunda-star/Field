package com.vamshi.field.data.seed

import android.content.Context
import android.util.Log
import com.vamshi.field.data.local.entities.standards.FitnessTestEntity
import com.vamshi.field.data.local.entities.standards.NormReferenceEntity
import com.vamshi.field.data.local.entities.standards.TestCategoryEntity
import com.vamshi.field.data.mapper.standards.toDomain
import com.vamshi.field.domain.model.people.BiologicalSex
import com.vamshi.field.domain.model.standards.RecommendationCategory
import com.vamshi.field.domain.model.standards.RecommendationScope
import com.vamshi.field.domain.model.standards.RecommendationTestLink
import com.vamshi.field.domain.usecase.standards.ImportRecommendationsUseCase
import com.vamshi.field.domain.usecase.standards.ImportStandardsUseCase
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class SeedDataManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val importStandardsUseCase: ImportStandardsUseCase,
    private val importRecommendationsUseCase: ImportRecommendationsUseCase,
    private val database: com.vamshi.field.data.AppDatabase,
    private val sampleDataSeeder: SampleDataSeeder
) {
    companion object {
        private const val TAG = "SeedDataManager"
        private const val PREFS_NAME = "alearning_prefs"

        // Bumping this key re-runs seedIfNeeded() on next launch.
        // This is non-destructive for user data: catalog tests/categories are upserted in place,
        // and norm_references and recommendation tables are safely updated.
        // v30: norms re-encoded so "Needs Improvement" carries a percentile below the Healthy
        // threshold (was 40, which classified as Healthy), top bracket extended to 115, and
        // duplicate legacy age bands removed from wall-sit and shoulder-flexibility.
        // v35: Body Composition (BMI, waist circumference, waist-to-hip) removed from the catalog.
        // v36: six Push-Up rows carried the wrong sex (women 40–49 had only a Superior band, so
        // every score graded Superior); Butterfly Stretch and Ruler Drop marked lower-is-better;
        // BESS replaced with Iverson & Koehle 2013 (both sexes; the old female-only rows graded
        // more errors as better); Rockport ungraded (NONE): its norms were VO₂max, but the test
        // records walk time, so every walk read red. Grade it again once VO₂max is calculated.
        private const val KEY_SEEDED_VERSION = "data_seeded_version_v36"

        // The catalog generation this build expects. Must match the value that
        // tools/build_prepackaged_db.py stamps into `catalog_metadata`, and must be bumped in
        // both places together whenever the CSVs change. Getting it wrong is safe in one
        // direction only: a stamp that does not match simply falls through to the CSV import,
        // which is today's behaviour. A stamp that matches a catalog it should not would keep
        // a stale catalog, so bump the script whenever you bump this.
        private const val CATALOG_VERSION = "v36"
        private const val KEY_CATALOG_VERSION = "catalog_version"

        private const val SEED_SOURCE = "SEED"

        // Catalog rows removed from the CSVs. Upserting can't remove them from an install that
        // already has them, so the CSV import retires them explicitly (StandardsDao.retireSeedCatalog).
        // v35: Body Composition. "Lower is better" made an underweight BMI read Superior, and its
        // norms only covered adults, so it showed no percentile for anyone under 20.
        // Keep ids here even after every install has moved past v35: the cleanup is idempotent,
        // and a restored old database could bring them back.
        private val RETIRED_TEST_IDS = listOf("test_bmi", "test_waist_circumference", "test_waist_to_hip_ratio")
        private val RETIRED_CATEGORY_IDS = listOf("cat_body_composition")
    }

    suspend fun seedIfNeeded() {
        try {
            val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val isAlreadySeeded = try {
                prefs.getBoolean(KEY_SEEDED_VERSION, false)
            } catch (e: Exception) {
                false
            }

            val testCount = try { database.standardsDao().getAllTestsOnce().size } catch (_: Exception) { 0 }
            val normCount = try { database.standardsDao().getNormCount() } catch (_: Exception) { 0 }
            val athleteCount = try { database.peopleDao().getIndividualCount() } catch (_: Exception) { 0 }

            // Null on any database that was not created from a stamped prepackaged asset —
            // including every install that upgraded into the catalog_metadata table.
            val stampedCatalogVersion = try {
                database.standardsDao().getCatalogMetadata(KEY_CATALOG_VERSION)
            } catch (_: Exception) {
                null
            }
            val prepackagedCatalogIsCurrent = stampedCatalogVersion == CATALOG_VERSION

            Log.d(TAG, "seedIfNeeded: isAlreadySeeded=$isAlreadySeeded, stampedCatalog=$stampedCatalogVersion, testCount=$testCount, normCount=$normCount, athleteCount=$athleteCount")

            // Fast path: this build's catalog has already been applied, so the CSV import
            // would rebuild byte-identical data. Two distinct questions, deliberately not
            // conflated:
            //
            //  - "Is this catalog version already applied?" -> [KEY_SEEDED_VERSION] alone can
            //    answer it. A row count cannot: a catalog revision that corrects a percentile
            //    without adding or removing rows leaves every count unchanged.
            //  - "Is a catalog present at all?" -> a presence check (> 0), never a completeness
            //    threshold. The previous `normCount >= 2500` asserted a specific size, and the
            //    v30 de-duplication dropped norms.csv from 2519 to 2453 rows, so the condition
            //    became unsatisfiable and this fast path was dead: every cold start re-parsed
            //    three CSVs and rewrote ~2.4k norm rows to reach identical data.
            //
            // athleteCount is deliberately NOT a condition here: the sample roster is settled
            // separately by [SampleDataSeeder], which keeps its own record of what it seeded.
            // A fresh install reaches this with isAlreadySeeded = false, because the flag can
            // only be set by the very CSV import being avoided. The stamp is the second way in:
            // Room's createFromAsset populated this database from an asset that
            // tools/build_prepackaged_db.py generated from these same CSVs at build time, so a
            // matching stamp means the catalog is current by construction and the import would
            // rewrite identical rows.
            if ((isAlreadySeeded || prepackagedCatalogIsCurrent) && normCount > 0 && testCount > 0) {
                if (!isAlreadySeeded) {
                    Log.d(TAG, "Prepackaged catalog is current ($stampedCatalogVersion): $testCount tests, $normCount norms. Skipping CSV seeding entirely.")
                    // Record it so later launches short-circuit on the flag alone.
                    prefs.edit().putBoolean(KEY_SEEDED_VERSION, true).apply()
                } else {
                    Log.d(TAG, "Catalog already seeded for this version: $testCount tests, $normCount norms. Skipping runtime CSV seeding.")
                }
                seedSampleData()
                return
            }

            Log.d(TAG, "Starting standards and recommendations seeding from CSV...")

            // 1. Seed Test Library from CSV
            try {
                val categoryMaps = com.vamshi.field.util.CsvParser.parse(context.assets.open("test_categories.csv"))
                val testMaps = com.vamshi.field.util.CsvParser.parse(context.assets.open("tests.csv"))
                val normsStream = try {
                    context.assets.open("norms.csv")
                } catch (_: Exception) {
                    context.assets.open("norms_v2.csv")
                }
                val normMaps = com.vamshi.field.util.CsvParser.parse(normsStream)

                Log.d(TAG, "Parsed ${categoryMaps.size} categories, ${testMaps.size} tests, ${normMaps.size} norms")

                    val categories = categoryMaps.map { row ->
                        TestCategoryEntity(
                            id = row["id"]!!,
                            name = row["name"]!!,
                            description = row["description"]?.trim()?.ifEmpty { null },
                            sortOrder = row["sortOrder"]?.toIntOrNull() ?: 0,
                            radarAxis = row["radarAxis"],
                            source = SEED_SOURCE
                        )
                    }

                    val tests = testMaps.map { row ->
                        FitnessTestEntity(
                            id = row["id"]!!,
                            categoryId = row["categoryId"]!!,
                            name = row["name"]!!,
                            unit = row["unit"]?.trim()?.ifEmpty { "units" } ?: "units",
                            isHigherBetter = row["isHigherBetter"]?.lowercase() == "true",
                            description = row["description"],
                            timingMode = row["timingMode"] ?: "MANUAL_ENTRY",
                            inputParadigm = row["inputParadigm"] ?: "NUMERIC",
                            athletesPerHeat = row["athletesPerHeat"]?.toIntOrNull(),
                            trialsPerAthlete = row["trialsPerAthlete"]?.toIntOrNull() ?: 1,
                            validMin = row["validMin"]?.toDoubleOrNull(),
                            validMax = row["validMax"]?.toDoubleOrNull(),
                            interpretationStrategy = row["interpretationStrategy"] ?: "NORM_LOOKUP",
                            calculationConfig = row["calculationConfig"],
                            youtubeId = row["youtube_id"]?.trim()?.takeIf { it.length == 11 },
                            source = SEED_SOURCE,
                            isBilateral = row["isBilateral"]?.trim()?.lowercase() == "true"
                        )
                    }

                    val norms = normMaps.map { row ->
                        NormReferenceEntity(
                            testId = row["testId"]!!,
                            variant = row["variant"] ?: "Default",
                            sex = BiologicalSex.valueOf(row["sex"]?.uppercase() ?: "MALE"),
                            ageMin = row["ageMin"]?.toFloatOrNull() ?: 0f,
                            ageMax = row["ageMax"]?.toFloatOrNull() ?: 99f,
                            minScore = row["minScore"]?.toDoubleOrNull() ?: 0.0,
                            maxScore = row["maxScore"]?.toDoubleOrNull() ?: 999.0,
                            percentile = row["percentile"]?.toIntOrNull() ?: 0,
                            classification = row["classification"],
                            source = SEED_SOURCE
                        )
                    }

                    importStandardsUseCase(
                        categories.map { it.toDomain() },
                        tests.map { it.toDomain() },
                        norms.map { it.toDomain() }
                    )
                    Log.d(TAG, "Successfully seeded ${categories.size} categories, ${tests.size} tests, and ${norms.size} norms")

                    database.standardsDao().retireSeedCatalog(RETIRED_TEST_IDS, RETIRED_CATEGORY_IDS, System.currentTimeMillis())
                    Log.d(TAG, "Retired seed catalog rows: ${RETIRED_TEST_IDS.size} tests, ${RETIRED_CATEGORY_IDS.size} categories")
                } catch (e: Exception) {
                    Log.e(TAG, "Failed to seed standards catalog", e)
                }

                // 2. Seed Recommendations
                try {
                    Log.d(TAG, "Seeding recommendations...")
                    val recCategoryMaps = com.vamshi.field.util.CsvParser.parse(context.assets.open("recommendation_categories.csv"))
                    val recTestMaps = com.vamshi.field.util.CsvParser.parse(context.assets.open("recommendation_tests.csv"))

                    val recCategories = recCategoryMaps.map { row ->
                        RecommendationCategory(
                            id = row["id"]!!,
                            name = row["name"]!!,
                            description = row["description"]?.trim()?.ifEmpty { null },
                            icon = row["icon"]?.trim()?.ifEmpty { null },
                            scope = try { RecommendationScope.valueOf(row["scope"]?.uppercase() ?: "POPULATION") } catch (_: Exception) { RecommendationScope.POPULATION },
                            sortOrder = row["sortOrder"]?.toIntOrNull() ?: 0
                        )
                    }

                    val recTestLinks = recTestMaps.map { row ->
                        RecommendationTestLink(
                            recommendationCategoryId = row["recommendationCategoryId"]!!,
                            testId = row["testId"]!!,
                            sortOrder = row["sortOrder"]?.toIntOrNull() ?: 0,
                            required = row["required"]?.uppercase() == "TRUE"
                        )
                    }

                    importRecommendationsUseCase(
                        categories = recCategories,
                        links = recTestLinks,
                        clearExisting = true
                    )
                    Log.d(TAG, "Successfully seeded ${recCategories.size} recommendation categories and ${recTestLinks.size} test links")
                } catch (e: Exception) {
                    Log.e(TAG, "Failed to seed recommendations", e)
                }

                prefs.edit().putBoolean(KEY_SEEDED_VERSION, true).apply()

            // 3. The sample roster (two squads, Cosmos and Nova, a season of graded events). Needs the catalog.
            seedSampleData()

            Log.d(TAG, "Seeding pipeline finished.")
        } catch (e: Throwable) {
            Log.e(TAG, "Unexpected error in seedIfNeeded", e)
        }
    }

    /** Never lets a sample-data failure take the catalog seed down with it. */
    private suspend fun seedSampleData() {
        try {
            sampleDataSeeder.ensureCurrent()
        } catch (e: Exception) {
            Log.e(TAG, "Failed to seed sample data", e)
        }
    }
}
