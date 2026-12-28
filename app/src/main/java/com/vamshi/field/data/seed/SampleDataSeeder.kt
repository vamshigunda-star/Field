package com.vamshi.field.data.seed

import android.content.Context
import android.util.Log
import com.vamshi.field.data.AppDatabase
import com.vamshi.field.data.local.entities.people.GroupEntity
import com.vamshi.field.data.local.entities.people.GroupMemberCrossRef
import com.vamshi.field.data.local.entities.people.IndividualEntity
import com.vamshi.field.data.local.entities.testing.EventTestCrossRef
import com.vamshi.field.data.local.entities.testing.TestResultEntity
import com.vamshi.field.data.local.entities.testing.TestingEventEntity
import com.vamshi.field.domain.model.demo.DemoDataIds
import com.vamshi.field.domain.model.demo.SampleDataPlan
import com.vamshi.field.domain.model.demo.SampleDataset
import com.vamshi.field.domain.model.reports.Classification
import com.vamshi.field.domain.model.reports.PerformanceThresholds
import com.vamshi.field.domain.model.standards.InputParadigm
import com.vamshi.field.domain.model.standards.InterpretationStrategy
import com.vamshi.field.domain.model.testing.CaptureMethod
import com.vamshi.field.domain.repository.StandardsRepository
import com.vamshi.field.domain.usecase.standards.CalculatePercentileUseCase
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.first
import java.time.ZoneId
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Puts the [SampleDataset] on the device, and keeps it current.
 *
 * Seeds when:
 *  - this is a fresh install (no sample data offered yet, no athletes);
 *  - the first sample set (Varsity Football, `DemoDataIds.LEGACY_*`) is present: an install
 *    upgrading from it, or a restored backup that predates the current set;
 *  - the current set is present but from an older [SampleDataset.VERSION].
 * Each replaces only sample rows, by id ([com.vamshi.field.data.local.daos.demo.SampleDataDao]).
 * A coach's own groups, athletes, events and results are never touched.
 *
 * Every score is graded by [CalculatePercentileUseCase], the lookup a coach's own entry goes
 * through, so the sample percentiles are the app's real output against the shipped norms.
 * Runs after the catalog seed: it needs the tests and norms in place.
 */
@Singleton
class SampleDataSeeder @Inject constructor(
    @ApplicationContext private val context: Context,
    private val database: AppDatabase,
    private val standardsRepository: StandardsRepository,
    private val calculatePercentile: CalculatePercentileUseCase,
) {
    companion object {
        private const val TAG = "SampleDataSeeder"
        private const val PREFS_NAME = "alearning_prefs"

        /** The [SampleDataset.VERSION] last seeded, or settled as not wanted. 0 = never. */
        private const val KEY_SAMPLE_DATA_VERSION = "sample_data_version"

        /** Set by builds before sample data v2 once the first demo roster had been offered. */
        private const val KEY_LEGACY_DEMO_SEEDED = "demo_data_seeded"
    }

    suspend fun ensureCurrent(now: Long = System.currentTimeMillis()) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val dao = database.sampleDataDao()

        val storedVersion = prefs.getInt(KEY_SAMPLE_DATA_VERSION, 0)
        val legacyPresent = dao.countGroups(DemoDataIds.LEGACY_GROUPS.toList()) > 0 ||
            dao.countIndividuals(DemoDataIds.LEGACY_ATHLETES.toList()) > 0 ||
            dao.countEvents(DemoDataIds.LEGACY_EVENTS.toList()) > 0
        val currentPresent = dao.countGroups(SampleDataset.groupIds.toList()) > 0 ||
            dao.countIndividuals(SampleDataset.athleteIds.toList()) > 0
        val freshInstall = storedVersion == 0 &&
            !prefs.getBoolean(KEY_LEGACY_DEMO_SEEDED, false) &&
            database.peopleDao().getIndividualCount() == 0
        val outdated = currentPresent && storedVersion < SampleDataset.VERSION

        if (!legacyPresent && !freshInstall && !outdated) {
            if (storedVersion < SampleDataset.VERSION) {
                // Nothing to replace and not a fresh install (e.g. a restore that carried no
                // sample data): settle it, so a later empty roster doesn't bring samples back.
                prefs.edit().putInt(KEY_SAMPLE_DATA_VERSION, SampleDataset.VERSION).apply()
            }
            return
        }

        val started = System.currentTimeMillis()
        val catalog = standardsRepository.getAllTests().first().associateBy { it.id }
        if (catalog.isEmpty()) {
            Log.w(TAG, "No test catalog yet; sample data will be seeded on the next launch.")
            return
        }

        val plan = SampleDataPlan.build(now, ZoneId.systemDefault(), catalog) { testId, sex, age ->
            standardsRepository.getNormBandsForAthleteTest(testId, sex, age.toDouble())
                .firstOrNull { PerformanceThresholds.classify(it.percentile) == Classification.HEALTHY }
                ?.let { minOf(it.minScore, it.maxScore)..maxOf(it.minScore, it.maxScore) }
        }

        val groups = SampleDataset.groups.map {
            GroupEntity(
                id = it.id, name = it.name, location = it.location, cycle = it.cycle, category = "TEAM",
                createdAt = now, updatedAt = now,
            )
        }
        val individuals = plan.athletes.map { (a, dob) ->
            IndividualEntity(
                id = a.id, firstName = a.firstName, lastName = a.lastName, dateOfBirth = dob, sex = a.sex,
                medicalAlert = a.medicalAlert, notes = a.notes, createdAt = now, updatedAt = now,
            )
        }
        val memberships = plan.memberships.map { GroupMemberCrossRef(it.groupId, it.athleteId, it.dateJoined) }
        val events = plan.events.map {
            TestingEventEntity(
                id = it.source.id, groupId = it.source.groupId, name = it.source.name, date = it.date,
                location = it.source.location, notes = it.source.notes, createdAt = it.date,
            )
        }
        val eventTests = plan.events.flatMap { e ->
            e.testIds.mapIndexed { i, testId -> EventTestCrossRef(e.source.id, testId, sortOrder = i) }
        }
        val results = plan.scores.mapIndexed { index, s ->
            val test = catalog.getValue(s.testId)
            val grade = if (test.interpretationStrategy == InterpretationStrategy.NORM_LOOKUP) {
                calculatePercentile(s.testId, s.rawScore, s.ageAtTime.toDouble(), s.sex)
            } else null
            TestResultEntity(
                id = "sample_result_$index",
                eventId = s.eventId,
                individualId = s.athleteId,
                testId = s.testId,
                rawScore = s.rawScore,
                ageAtTime = s.ageAtTime.toFloat(),
                percentile = grade?.percentile,
                classification = grade?.classification,
                normVariantUsed = grade?.variant,
                captureMethod = (if (test.inputParadigm == InputParadigm.CHRONO) CaptureMethod.STOPWATCH
                    else CaptureMethod.MANUAL_ENTRY).name,
                createdAt = s.createdAt,
                side = s.side?.name,
            )
        }

        dao.replaceSampleData(
            removeGroupIds = DemoDataIds.GROUPS.toList(),
            removeAthleteIds = DemoDataIds.ATHLETES.toList(),
            removeEventIds = DemoDataIds.EVENTS.toList(),
            groups = groups,
            individuals = individuals,
            memberships = memberships,
            events = events,
            eventTests = eventTests,
            results = results,
        )
        prefs.edit().putInt(KEY_SAMPLE_DATA_VERSION, SampleDataset.VERSION).apply()
        Log.d(
            TAG,
            "Seeded sample data v${SampleDataset.VERSION} (legacy=$legacyPresent, fresh=$freshInstall, " +
                "outdated=$outdated): ${individuals.size} athletes, ${events.size} events, " +
                "${results.size} results in ${System.currentTimeMillis() - started} ms",
        )
    }
}
