package com.vamshi.field.domain.model.demo

import com.vamshi.field.domain.model.demo.SampleDataset.BatteryTest
import com.vamshi.field.domain.model.demo.SampleDataset.Quality
import com.vamshi.field.domain.model.demo.SampleDataset.SampleAthlete
import com.vamshi.field.domain.model.demo.SampleDataset.SampleEvent
import com.vamshi.field.domain.model.people.BiologicalSex
import com.vamshi.field.domain.model.standards.FitnessTest
import com.vamshi.field.domain.model.standards.InputParadigm
import com.vamshi.field.domain.model.standards.StageLimits
import com.vamshi.field.domain.model.standards.StageScore
import com.vamshi.field.domain.model.testing.BodySide
import java.time.Instant
import java.time.ZoneId
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.roundToInt
import kotlin.math.roundToLong
import kotlin.math.sqrt
import kotlin.random.Random

/**
 * [SampleDataset] turned into rows: dates resolved against the day it is seeded (so "two weeks
 * ago" is two weeks ago on every install), and every trial of every test scored. Grading is left
 * to the caller, which runs each score through the app's own norm lookup exactly as a coach's
 * entry would be.
 *
 * Deterministic: the same seeding time gives the same scores, trial for trial.
 */
object SampleDataPlan {

    data class PlannedAthlete(val source: SampleAthlete, val dateOfBirth: Long)
    data class PlannedMembership(val groupId: String, val athleteId: String, val dateJoined: Long)
    data class PlannedEvent(val source: SampleEvent, val date: Long, val testIds: List<String>)
    data class PlannedScore(
        val eventId: String,
        val athleteId: String,
        val testId: String,
        val rawScore: Double,
        val side: BodySide?,
        /** Whole years on the event date, the age the norm lookup grades by. */
        val ageAtTime: Int,
        val sex: BiologicalSex,
        val createdAt: Long,
    )

    data class Plan(
        val athletes: List<PlannedAthlete>,
        val memberships: List<PlannedMembership>,
        val events: List<PlannedEvent>,
        val scores: List<PlannedScore>,
    )

    /** The same year length [com.vamshi.field.domain.model.people.Individual.ageOn] divides by. */
    private const val YEAR_MS = 31_557_600_000L
    private const val DAY_MS = 86_400_000L
    private const val SEED = 0x5EED_F1E1DL

    /**
     * @param catalog the live tests by id. A battery test missing from it (retired) is skipped.
     * @param healthyBand the Healthy Fitness Zone score range for a test, sex and whole-year age,
     *   or null when no norm covers them (that test is then skipped for that athlete).
     */
    suspend fun build(
        now: Long,
        zone: ZoneId,
        catalog: Map<String, FitnessTest>,
        healthyBand: suspend (testId: String, sex: BiologicalSex, age: Int) -> ClosedFloatingPointRange<Double>?,
    ): Plan {
        val athletes = SampleDataset.athletes.map { PlannedAthlete(it, dateOfBirth(it, now)) }
        val dobById = athletes.associate { it.source.id to it.dateOfBirth }

        val memberships = SampleDataset.athletes.map { a ->
            val joined = a.joinedDaysAgo?.let { now - it * DAY_MS }
                ?: (now - (SampleDataset.events.maxOf { it.daysAgo } + 7) * DAY_MS)
            PlannedMembership(a.groupId, a.id, joined)
        }

        val events = SampleDataset.events.map { e ->
            PlannedEvent(
                source = e,
                date = morningOf(now, e.daysAgo, zone),
                testIds = e.battery.map { it.testId }.filter { it in catalog },
            )
        }

        val scores = mutableListOf<PlannedScore>()
        for (event in events) {
            val squad = SampleDataset.athletes.filter { it.groupId == event.source.groupId }
            for ((athleteIndex, athlete) in squad.withIndex()) {
                if (event.source.id in athlete.absentFrom) continue
                val age = ((event.date - dobById.getValue(athlete.id)) / YEAR_MS).toInt()
                for ((testIndex, battery) in event.source.battery.withIndex()) {
                    val test = catalog[battery.testId] ?: continue
                    val band = healthyBand(test.id, athlete.sex, age) ?: continue
                    val trials = scoreTrials(athlete, event.source, battery, test, band)
                    // Tests run one after another; athletes go through each in roster order.
                    val testStart = event.date + testIndex * 20 * 60_000L + athleteIndex * 60_000L
                    trials.forEachIndexed { i, (raw, side) ->
                        scores += PlannedScore(
                            eventId = event.source.id,
                            athleteId = athlete.id,
                            testId = test.id,
                            rawScore = raw,
                            side = side,
                            ageAtTime = age,
                            sex = athlete.sex,
                            createdAt = testStart + i * 5_000L,
                        )
                    }
                }
            }
        }
        return Plan(athletes, memberships, events, scores)
    }

    /**
     * Born so the athlete is [SampleAthlete.age] today, with a birthday somewhere in the season,
     * so a few of them are a year younger at the first event, as real squads are.
     */
    internal fun dateOfBirth(athlete: SampleAthlete, now: Long): Long {
        val daysPastBirthday = 20 + floorMod(athlete.id.hashCode(), 300)
        return now - athlete.age * YEAR_MS - daysPastBirthday * DAY_MS
    }

    private fun morningOf(now: Long, daysAgo: Int, zone: ZoneId): Long =
        Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
            .minusDays(daysAgo.toLong())
            .atTime(9, 30)
            .atZone(zone)
            .toInstant()
            .toEpochMilli()

    /** Every trial (and, on a bilateral test, every side) the athlete records for [battery] at [event]. */
    internal fun scoreTrials(
        athlete: SampleAthlete,
        event: SampleEvent,
        battery: BatteryTest,
        test: FitnessTest,
        healthyBand: ClosedFloatingPointRange<Double>,
    ): List<Pair<Double, BodySide?>> {
        // Fixed per athlete × test: how this test sits against the athlete's general quality, and
        // their natural left/right difference. Stable across events, so trends stay coherent.
        val trait = Random(seedOf(athlete.id, test.id))
        val idiosyncrasy = trait.gaussian() * 0.2
        val naturalGap = 0.01 + trait.nextDouble() * 0.05
        val naturalWeaker = if (trait.nextBoolean()) BodySide.LEFT else BodySide.RIGHT

        val session = Random(seedOf(athlete.id, test.id, event.id))
        val quality = battery.quality
        val z = (athlete.ability[quality] ?: 0.0) +
            (athlete.trend[quality] ?: 0.0) * event.progress +
            (athlete.testOffsets[test.id] ?: 0.0) +
            idiosyncrasy +
            session.gaussian() * athlete.consistency

        val low = minOf(healthyBand.start, healthyBand.endInclusive)
        val high = maxOf(healthyBand.start, healthyBand.endInclusive)
        val mid = (low + high) / 2
        val half = (high - low) / 2
        val direction = if (test.isHigherBetter) 1.0 else -1.0
        val best = mid + direction * z * half

        val sides: List<BodySide?> = if (test.isBilateral) listOf(BodySide.LEFT, BodySide.RIGHT) else listOf(null)
        val trialCount = test.trialsPerAthlete.coerceAtLeast(1)
        return sides.flatMap { side ->
            val sideBest = if (side == null) best else {
                val gap = athlete.sideGap
                    ?.let { g ->
                        val percent = g.startPercent + (g.endPercent - g.startPercent) * event.progress
                        // A knee shows most in a hop; balance reach hides about half of it.
                        val weight = if (quality == Quality.POWER) 1.0 else 0.5
                        if (side == g.weakerSide) percent / 100 * weight else 0.0
                    }
                    ?: if (side == naturalWeaker) naturalGap else 0.0
                if (test.isHigherBetter) best * (1 - gap) else best * (1 + gap)
            }
            // Trials scatter below the session's best, never above it: one trial is the best.
            val shortfalls = List(trialCount) { abs(session.gaussian()) * 0.12 * half }
            val bestTrial = shortfalls.min()
            // Two trials may round to the same score, as in real testing; the attempts list labels
            // each one "Trial n of N", so a repeat reads as a trial, not a duplicate entry.
            // A 1RM test climbs to the max: lighter attempts first, the heaviest last.
            val ordered = if (test.id == "test_1rm_squat") shortfalls.sortedDescending() else shortfalls
            ordered.map { shortfall ->
                val value = sideBest - direction * (shortfall - bestTrial)
                record(value, battery, test) to side
            }
        }
    }

    /** A raw value as a coach would write it down: to the test's precision, inside its valid range. */
    internal fun record(value: Double, battery: BatteryTest, test: FitnessTest): Double {
        val clamped = value
            .coerceAtLeast(test.validMin ?: Double.NEGATIVE_INFINITY)
            .coerceAtMost(test.validMax ?: Double.POSITIVE_INFINITY)
        if (test.inputParadigm == InputParadigm.MULTI_STAGE) return stage(clamped, test)
        val stepped = (clamped / battery.step).roundToLong() * battery.step
        val rounded = (stepped * 100).roundToLong() / 100.0
        return rounded
            .coerceAtLeast(test.validMin ?: Double.NEGATIVE_INFINITY)
            .coerceAtMost(test.validMax ?: Double.POSITIVE_INFINITY)
    }

    /**
     * A continuous level (8.5 = halfway through level 8) as the level and shuttle reached,
     * encoded `level + shuttle / 100` ([StageScore]).
     */
    private fun stage(value: Double, test: FitnessTest): Double {
        val limits = StageLimits.forTest(test.id)
        val maxLevel = limits?.maxLevel ?: 24
        val level = floor(value).toInt().coerceIn(1, maxLevel)
        val shuttles = if (test.id == "test_beep") beepShuttles(level) else (limits?.maxShuttle ?: 8)
        val shuttle = ((value - level) * shuttles).roundToInt().coerceIn(1, shuttles)
        return StageScore.encode(level, shuttle)
    }

    /** Shuttles in each level of the 20 m multi-stage fitness test. */
    private fun beepShuttles(level: Int): Int = when (level) {
        1 -> 7
        2, 3 -> 8
        4, 5 -> 9
        6, 7 -> 10
        8, 9, 10 -> 11
        11, 12 -> 12
        13, 14, 15 -> 13
        16, 17 -> 14
        18, 19 -> 15
        else -> 16
    }

    private fun seedOf(vararg parts: String): Long =
        parts.fold(SEED) { acc, part -> acc * 31 + part.hashCode() }

    private fun floorMod(x: Int, m: Int): Int = ((x % m) + m) % m

    private fun Random.gaussian(): Double {
        val u1 = nextDouble().coerceAtLeast(1e-12)
        val u2 = nextDouble()
        return sqrt(-2.0 * ln(u1)) * cos(2.0 * Math.PI * u2)
    }
}
