package com.vamshi.field.domain.model.reports

import com.vamshi.field.domain.model.testing.BodySide
import com.vamshi.field.domain.model.testing.TestResult
import kotlin.math.abs
import kotlin.math.max

/**
 * The single rule for turning trial rows into "this athlete's score on this test".
 *
 * A test produces one `test_results` row per trial, and for a bilateral test one row per trial
 * per side. Every screen used to collapse those rows its own way — the radar, dashboard and
 * session report kept the *latest* trial while the event leaderboard kept the *best*, so one
 * athlete scored differently on two screens, and a third sprint run tired dragged the radar down.
 * Adding sides would have made that worse: a "keep one row per athlete × test" reduction keeps
 * whichever side was saved last.
 *
 * So every consumer goes through [toReadings]:
 *  1. group rows by athlete × test × event;
 *  2. per side, the **best trial** is the score of record (max or min by `isHigherBetter`);
 *  3. the **headline** — the one number used for percentile colour, ranking, averages, flags and
 *     the radar — is the **weaker side** of a bilateral test, so a red leg is never averaged or
 *     hidden into a yellow; for a single-score test it is simply the best trial;
 *  4. [Asymmetry] compares the two sides of the same event.
 *
 * Rows of a bilateral test saved before sides existed (`side == null`) land in [unsided] and are
 * treated the old way: they still produce a headline, but never an asymmetry.
 */
data class SideScore(
    /** The score of record for this side: its best trial. */
    val best: TestResult,
    /** Every trial on this side, oldest first. */
    val trials: List<TestResult>
)

data class TestReading(
    val individualId: String,
    val testId: String,
    val eventId: String,
    /** Drives percentile, colour, rank, averages and the radar. */
    val headline: TestResult,
    val left: SideScore? = null,
    val right: SideScore? = null,
    /** Single-score tests, and pre-v18 rows of bilateral tests. */
    val unsided: SideScore? = null,
    /** Null unless both sides were recorded in this event. */
    val asymmetry: Asymmetry? = null,
    /**
     * The date of the testing event this reading belongs to, when the caller supplied it.
     * An event can be backdated, so its scores may be typed in days after the tests happened.
     */
    val eventDate: Long? = null
) {
    /**
     * When this reading happened, ordering readings across events: the event's date, falling
     * back to its newest trial's save time. Trial `createdAt` is when a score was typed in, which
     * for a backdated event is later than the tests — ordering by it put that session last.
     */
    val recordedAt: Long get() = eventDate ?: allTrials.maxOf { it.createdAt }

    val allTrials: List<TestResult>
        get() = listOfNotNull(left, right, unsided).flatMap { it.trials }.sortedBy { it.createdAt }

    val percentile: Int? get() = headline.percentile

    /** True when this reading carries per-side scores (as opposed to a single score). */
    val isSided: Boolean get() = left != null || right != null

    fun side(side: BodySide): SideScore? = if (side == BodySide.LEFT) left else right
}

enum class AsymmetryLevel { BALANCED, WATCH, FLAG }

/**
 * Difference between the best left and best right score of one event.
 *
 * [percent] is the gap as a share of the larger value: (larger − smaller) ÷ larger × 100. For a
 * higher-is-better test that is (stronger − weaker) ÷ stronger, i.e. 100 − LSI; for a timed test
 * where lower is better it is (slower − faster) ÷ slower, the same quantity with time inverted.
 * It is null — and so is [level] — when a percentage would mislead:
 *  - the scale has no true zero (reach tests record a gap as a negative number), or
 *  - both sides hit the test's ceiling (both legs held the full 120 s), so the gap isn't measured.
 *
 * [absoluteDifference] is always available, in the test's unit.
 */
data class Asymmetry(
    /** Null when both sides scored the same. */
    val weakerSide: BodySide?,
    val percent: Double?,
    val absoluteDifference: Double,
    val level: AsymmetryLevel?,
    /** Both sides reached the test's maximum: no difference can be measured. */
    val atCeiling: Boolean = false
)

/**
 * The thresholds for [AsymmetryLevel]. Common screening conventions, not a diagnosis: hop-test
 * return-to-sport criteria use LSI ≥ 90 %, and 10–15 % is the usual "worth a look" range. Read
 * them from here; never re-type them. Asymmetry is not a performance zone, so it must not reuse
 * the green/yellow/red zone colours either.
 */
object AsymmetryThresholds {
    /** At or above this percentage the gap is worth watching. */
    const val WATCH_PERCENT: Double = 10.0

    /** At or above this percentage the gap is flagged. */
    const val FLAG_PERCENT: Double = 15.0

    fun level(percent: Double): AsymmetryLevel = when {
        percent >= FLAG_PERCENT -> AsymmetryLevel.FLAG
        percent >= WATCH_PERCENT -> AsymmetryLevel.WATCH
        else -> AsymmetryLevel.BALANCED
    }
}

/** The facts about a test that [toReadings] needs. Kept tiny so callers can build it from anything. */
data class ReadingRules(
    val isHigherBetter: Boolean,
    val validMin: Double? = null,
    val validMax: Double? = null
)

/** The better of two scores under [rules]; ties go to the newer trial. */
private fun ReadingRules.better(a: TestResult, b: TestResult): TestResult {
    if (a.rawScore == b.rawScore) return if (a.createdAt >= b.createdAt) a else b
    val aWins = if (isHigherBetter) a.rawScore > b.rawScore else a.rawScore < b.rawScore
    return if (aWins) a else b
}

private fun ReadingRules.sideScore(rows: List<TestResult>): SideScore? {
    if (rows.isEmpty()) return null
    val sorted = rows.sortedBy { it.createdAt }
    return SideScore(best = sorted.reduce { acc, r -> better(acc, r) }, trials = sorted)
}

fun ReadingRules.asymmetry(left: TestResult, right: TestResult): Asymmetry {
    val l = left.rawScore
    val r = right.rawScore
    val diff = abs(l - r)
    val weaker = when {
        l == r -> null
        better(left, right) === left -> BodySide.RIGHT
        else -> BodySide.LEFT
    }
    val atCeiling = isHigherBetter && validMax != null && l >= validMax && r >= validMax
    val ratioScale = (validMin == null || validMin >= 0.0) && l > 0.0 && r > 0.0
    val percent = if (atCeiling || !ratioScale) null else diff / max(l, r) * 100.0
    return Asymmetry(
        weakerSide = weaker,
        percent = percent,
        absoluteDifference = diff,
        level = percent?.let(AsymmetryThresholds::level),
        atCeiling = atCeiling
    )
}

/** Builds the reading for rows that all belong to one athlete × test × event. */
fun ReadingRules.readingOf(rows: List<TestResult>): TestReading? {
    if (rows.isEmpty()) return null
    val left = sideScore(rows.filter { it.side == BodySide.LEFT })
    val right = sideScore(rows.filter { it.side == BodySide.RIGHT })
    val unsided = sideScore(rows.filter { it.side == null })

    // Headline: the weaker side when sides exist, else the best unsided trial.
    val headline = when {
        left != null && right != null ->
            if (better(left.best, right.best) === left.best) right.best else left.best
        left != null -> left.best
        right != null -> right.best
        else -> unsided!!.best
    }
    val first = rows.first()
    return TestReading(
        individualId = first.individualId,
        testId = first.testId,
        eventId = first.eventId,
        headline = headline,
        left = left,
        right = right,
        unsided = unsided,
        asymmetry = if (left != null && right != null) asymmetry(left.best, right.best) else null
    )
}

/**
 * Groups [this] into one [TestReading] per athlete × test × event, oldest first.
 * [rulesFor] supplies each test's direction and range; a test it can't resolve is treated as
 * higher-is-better with no range, so its results are still shown rather than dropped.
 * [eventDateOf] dates each reading by its event (see [TestReading.recordedAt]); pass it whenever
 * readings from more than one event are compared or ordered.
 */
fun List<TestResult>.toReadings(
    eventDateOf: (eventId: String) -> Long? = { null },
    rulesFor: (testId: String) -> ReadingRules?
): List<TestReading> =
    groupBy { Triple(it.individualId, it.testId, it.eventId) }
        .mapNotNull { (key, rows) ->
            (rulesFor(key.second) ?: ReadingRules(true)).readingOf(rows)?.copy(eventDate = eventDateOf(key.third))
        }
        .sortedWith(compareBy<TestReading> { it.recordedAt }.thenBy { r -> r.allTrials.maxOf { it.createdAt } })

/** The newest reading per athlete × test. */
fun List<TestReading>.latestPerAthleteAndTest(): List<TestReading> =
    groupBy { it.individualId to it.testId }.map { (_, rs) -> rs.maxBy { it.recordedAt } }

/** The left/right detail a screen shows under a bilateral test's headline. */
data class SideBreakdown(
    val left: TestResult?,
    val right: TestResult?,
    val asymmetry: Asymmetry?
)

/** Null for a single-score reading, so screens can show it only when there is something to show. */
fun TestReading.sideBreakdown(): SideBreakdown? =
    if (!isSided) null else SideBreakdown(left = left?.best, right = right?.best, asymmetry = asymmetry)

/**
 * Plain-English summary for a flag or a chip, e.g. "Left 57% weaker than right".
 * Never "injury risk": Field reports a difference, not a diagnosis.
 */
fun Asymmetry.describe(unit: String): String = when {
    atCeiling -> "Both sides reached the maximum"
    weakerSide == null -> "Left and right equal"
    percent != null -> "${weakerSide.label} ${kotlin.math.round(percent).toInt()}% weaker than ${weakerSide.opposite.label.lowercase()}"
    else -> "${weakerSide.label} weaker by ${formatDifference(absoluteDifference)} $unit"
}

private fun formatDifference(value: Double): String =
    if (value == kotlin.math.floor(value)) value.toLong().toString() else "%.1f".format(java.util.Locale.ROOT, value)
