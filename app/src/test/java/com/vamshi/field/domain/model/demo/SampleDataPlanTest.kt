package com.vamshi.field.domain.model.demo

import com.vamshi.field.domain.model.people.AgeBracket
import com.vamshi.field.domain.model.people.BiologicalSex
import com.vamshi.field.domain.model.reports.AsymmetryLevel
import com.vamshi.field.domain.model.reports.Classification
import com.vamshi.field.domain.model.reports.PerformanceThresholds
import com.vamshi.field.domain.model.reports.TestReading
import com.vamshi.field.domain.model.reports.toReadings
import com.vamshi.field.domain.model.standards.FitnessTest
import com.vamshi.field.domain.model.standards.InputParadigm
import com.vamshi.field.domain.model.standards.NormReference
import com.vamshi.field.domain.model.standards.StageScore
import com.vamshi.field.domain.model.standards.TestCatalogCsv
import com.vamshi.field.domain.model.testing.BodySide
import com.vamshi.field.domain.model.testing.TestResult
import com.vamshi.field.domain.usecase.standards.CalculatePercentileUseCase
import com.vamshi.field.domain.usecase.standards.FakeStandardsRepository
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId
import kotlin.math.floor

/**
 * The sample season, generated against the shipped catalog and graded by the app's own
 * [CalculatePercentileUseCase] and [toReadings], tells the stories it was written to tell. If a
 * norm or test change quietly flattens one of them, this is where it shows.
 */
class SampleDataPlanTest {

    private val now = 1_798_000_000_000L // a fixed seeding time, so the season is reproducible
    private val catalog: Map<String, FitnessTest> = TestCatalogCsv.fitnessTests().associateBy { it.id }
    private val norms: List<NormReference> = TestCatalogCsv.rawRows("norms.csv").mapIndexed { i, r ->
        NormReference(
            id = "n$i",
            testId = r.getValue("testId"),
            variant = r["variant"],
            sex = BiologicalSex.valueOf(r.getValue("sex").uppercase()),
            ageMin = r.getValue("ageMin").toFloat(),
            ageMax = r.getValue("ageMax").toFloat(),
            minScore = r.getValue("minScore").toDouble(),
            maxScore = r.getValue("maxScore").toDouble(),
            percentile = r.getValue("percentile").toInt(),
            classification = r["classification"],
        )
    }

    /** The direct lookup `StandardsDao.findNormResult` does: whole-year age, score inside a band. */
    private fun directNorm(testId: String, sex: BiologicalSex, age: Double, score: Double): NormReference? {
        val years = floor(age)
        return norms.firstOrNull {
            it.testId == testId && it.sex == sex && years >= it.ageMin && years <= it.ageMax &&
                score >= minOf(it.minScore, it.maxScore) && score <= maxOf(it.minScore, it.maxScore)
        }
    }

    private fun bands(testId: String, sex: BiologicalSex, age: Int) = norms.filter {
        it.testId == testId && it.sex == sex && age >= it.ageMin && age <= it.ageMax
    }

    private val plan = runBlocking {
        SampleDataPlan.build(now, ZoneId.of("UTC"), catalog) { testId, sex, age ->
            bands(testId, sex, age)
                .firstOrNull { PerformanceThresholds.classify(it.percentile) == Classification.HEALTHY }
                ?.let { it.minScore..it.maxScore }
        }
    }

    private val graded: List<TestResult> = runBlocking {
        val repo = FakeStandardsRepository().apply {
            givenTests(*catalog.values.toTypedArray())
            normResolver = ::directNorm
        }
        val grade = CalculatePercentileUseCase(repo)
        plan.scores.mapIndexed { i, s ->
            val g = grade(s.testId, s.rawScore, s.ageAtTime.toDouble(), s.sex)
            TestResult(
                id = "r$i", eventId = s.eventId, individualId = s.athleteId, testId = s.testId,
                rawScore = s.rawScore, ageAtTime = s.ageAtTime.toFloat(), percentile = g?.percentile,
                classification = g?.classification, createdAt = s.createdAt, side = s.side,
            )
        }
    }

    private val eventDates = plan.events.associate { it.source.id to it.date }
    private val readings: List<TestReading> = graded.toReadings(eventDateOf = eventDates::get) { catalog[it]?.readingRules }

    private fun reading(athlete: String, event: String, test: String): TestReading =
        readings.single { it.individualId == athlete && it.eventId == event && it.testId == test }

    private fun zone(athlete: String, event: String, test: String) =
        PerformanceThresholds.classify(reading(athlete, event, test).percentile)

    @Test
    fun everyScoreIsAValidEntryForItsTest() {
        for (s in plan.scores) {
            val test = catalog.getValue(s.testId)
            test.validMin?.let { assertTrue("${s.testId} ${s.rawScore} < $it", s.rawScore >= it) }
            test.validMax?.let { assertTrue("${s.testId} ${s.rawScore} > $it", s.rawScore <= it) }
            if (test.inputParadigm == InputParadigm.INCREMENTAL) assertEquals(s.rawScore, floor(s.rawScore), 0.0)
            if (test.inputParadigm == InputParadigm.MULTI_STAGE) {
                assertTrue(StageScore.shuttle(s.rawScore) >= 1)
            }
            assertEquals("side on ${s.testId}", test.isBilateral, s.side != null)
        }
    }

    @Test
    fun everyScoreLandsInsideANormBand_soNothingIsGradedByFallback() {
        val misses = plan.scores.filter { directNorm(it.testId, it.sex, it.ageAtTime.toDouble(), it.rawScore) == null }
        assertTrue("Scores in a gap between bands: ${misses.take(5)}", misses.isEmpty())
        assertTrue(graded.all { it.percentile != null })
    }

    @Test
    fun trialCountsMatchTheCatalog_perSideOnBilateralTests() {
        val byReading = plan.scores.groupBy { Triple(it.athleteId, it.eventId, it.testId) }
        for ((key, rows) in byReading) {
            val test = catalog.getValue(key.third)
            val sides = if (test.isBilateral) 2 else 1
            assertEquals("$key", test.trialsPerAthlete * sides, rows.size)
        }
    }

    @Test
    fun oneRepMaxAttempts_climbToTheMax() {
        plan.scores.filter { it.testId == "test_1rm_squat" }
            .groupBy { it.athleteId to it.eventId }
            .forEach { (key, rows) ->
                val loads = rows.sortedBy { it.createdAt }.map { it.rawScore }
                assertEquals("$key $loads", loads.sorted(), loads)
            }
    }

    @Test
    fun rosterIsTwoSquadsOfTen_andAgesStayInsideOneBracketAllSeason() {
        assertEquals(2, SampleDataset.groups.size)
        SampleDataset.groups.forEach { g -> assertEquals(10, SampleDataset.athletes.count { it.groupId == g.id }) }
        for (athlete in SampleDataset.athletes) {
            val ages = plan.scores.filter { it.athleteId == athlete.id }.map { it.ageAtTime }.toSet()
            val brackets = ages.map { AgeBracket.of(it) }.toSet()
            assertEquals("${athlete.firstName} crosses a norm bracket: $ages", 1, brackets.size)
        }
        assertTrue(plan.scores.filter { it.athleteId == "sample_athlete_peter_joshi" }.all { it.ageAtTime in 13..19 })
    }

    @Test
    fun eventsAreInThePast_inOrder_andAbsencesAreRespected() {
        assertTrue(plan.events.all { it.date < now })
        assertTrue(plan.scores.none { it.athleteId == "sample_athlete_thor_lindqvist" && it.eventId == "sample_event_strikers_mid" })
        assertTrue(plan.scores.none { it.athleteId == "sample_athlete_adam_iyer" && it.eventId == "sample_event_comets_baseline" })
        assertTrue(plan.scores.any { it.athleteId == "sample_athlete_adam_iyer" && it.eventId == "sample_event_comets_final" })
    }

    @Test
    fun tony_improvesFromRedToAtLeastYellow() {
        for (test in listOf("test_beep", "test_plank_hold")) {
            assertEquals(test, Classification.NEEDS_IMPROVEMENT, zone("sample_athlete_tony_mehta", "sample_event_strikers_baseline", test))
            val final = zone("sample_athlete_tony_mehta", "sample_event_strikers_final", test)
            assertTrue("$test final $final", final != Classification.NEEDS_IMPROVEMENT)
        }
    }

    @Test
    fun clint_declinesInEndurance() {
        val base = reading("sample_athlete_clint_fernandes", "sample_event_strikers_baseline", "test_beep").headline.rawScore
        val final = reading("sample_athlete_clint_fernandes", "sample_event_strikers_final", "test_beep").headline.rawScore
        assertTrue("beep $base -> $final", final < base)
        assertEquals(Classification.NEEDS_IMPROVEMENT, zone("sample_athlete_clint_fernandes", "sample_event_strikers_final", "test_beep"))
        assertEquals(Classification.SUPERIOR, zone("sample_athlete_clint_fernandes", "sample_event_strikers_final", "test_ruler_drop"))
    }

    @Test
    fun bucky_rightLegGapFlagsAtBaselineAndClosesBySeasonEnd() {
        val base = reading("sample_athlete_bucky_rao", "sample_event_strikers_baseline", "test_single_leg_hop").asymmetry
        val final = reading("sample_athlete_bucky_rao", "sample_event_strikers_final", "test_single_leg_hop").asymmetry
        assertNotNull(base); assertNotNull(final)
        assertEquals(BodySide.RIGHT, base!!.weakerSide)
        assertEquals(AsymmetryLevel.FLAG, base.level)
        assertEquals(AsymmetryLevel.BALANCED, final!!.level)
    }

    @Test
    fun groot_agilityGrowsFromRedToGreen() {
        assertEquals(Classification.NEEDS_IMPROVEMENT, zone("sample_athlete_groot_thomas", "sample_event_comets_baseline", "test_t"))
        assertEquals(Classification.SUPERIOR, zone("sample_athlete_groot_thomas", "sample_event_comets_final", "test_t"))
    }

    @Test
    fun steadyAthletes_stayInTheirZone() {
        val gamoraZones = SampleDataset.events.filter { it.groupId == SampleDataset.COMETS && it.battery.any { b -> b.testId == "test_t" } }
            .map { zone("sample_athlete_gamora_pereira", it.id, "test_t") }
        assertTrue(gamoraZones.all { it == Classification.SUPERIOR })
        assertEquals(Classification.SUPERIOR, zone("sample_athlete_steve_carter", "sample_event_strikers_final", "test_1rm_squat"))
    }

    @Test
    fun profilesAreMixed_notOneColourPerAthlete() {
        // Every athlete is good at something and short of something at the final event (except
        // the captain and Gamora, who set the bar): the radar has a shape to read.
        val finals = setOf("sample_event_strikers_final", "sample_event_comets_final")
        val allRounders = setOf("sample_athlete_steve_carter", "sample_athlete_gamora_pereira", "sample_athlete_natasha_ivanova")
        for (athlete in SampleDataset.athletes.filter { it.id !in allRounders }) {
            val zones = readings.filter { it.individualId == athlete.id && it.eventId in finals }
                .map { PerformanceThresholds.classify(it.percentile) }.toSet()
            assertTrue("${athlete.firstName} ${athlete.lastName}: $zones", zones.size >= 2)
        }
    }

    @Test
    fun eachFullEvent_showsAllThreeZonesAcrossTheSquad() {
        for (event in SampleDataset.events.filter { it.battery.size > 10 }) {
            val zones = readings.filter { it.eventId == event.id }.map { PerformanceThresholds.classify(it.percentile) }.toSet()
            assertEquals(event.name, setOf(Classification.SUPERIOR, Classification.HEALTHY, Classification.NEEDS_IMPROVEMENT), zones)
        }
    }

    @Test
    fun deterministic() {
        val again = runBlocking {
            SampleDataPlan.build(now, ZoneId.of("UTC"), catalog) { testId, sex, age ->
                bands(testId, sex, age)
                    .firstOrNull { PerformanceThresholds.classify(it.percentile) == Classification.HEALTHY }
                    ?.let { it.minScore..it.maxScore }
            }
        }
        assertEquals(plan.scores, again.scores)
    }
}
