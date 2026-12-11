package com.vamshi.field.domain.model.standards

import java.util.Locale
import kotlin.math.roundToInt

/**
 * Encoding for [InputParadigm.MULTI_STAGE] scores (Beep, Yo-Yo, custom "Levels" tests).
 *
 * A stage result is a level and a shuttle, stored as one Double so it still sorts, ranks
 * and range-checks like any other score: `level + shuttle / 100`. Level 8 shuttle 1 is 8.01,
 * level 8 shuttle 10 is 8.10.
 *
 * It used to be the string "level.shuttle" parsed with toDouble(), so shuttle 10 ("8.10")
 * and shuttle 1 ("8.1") were the same number, and every Beep level has 7–16 shuttles.
 *
 * Coaches read and type the same "level.shuttle" notation ("8.10"), so a stage score must
 * never be shown with plain decimal formatting — use [formatScore], and [parseScore] for text
 * a coach typed. norms.csv and tests.csv encode their Beep/Yo-Yo bounds the same way.
 */
object StageScore {
    const val MAX_SHUTTLE = 99

    fun encode(level: Int, shuttle: Int): Double = (level * 100 + shuttle) / 100.0

    fun level(raw: Double): Int = hundredths(raw) / 100

    fun shuttle(raw: Double): Int = hundredths(raw) % 100

    /** "8.10" — the notation coaches use and the stage picker shows. */
    fun format(raw: Double): String = "${level(raw)}.${shuttle(raw)}"

    /** Unambiguous outside the app, where a spreadsheet would turn "8.10" back into 8.1. */
    fun longLabel(raw: Double): String = "Level ${level(raw)}, Shuttle ${shuttle(raw)}"

    /** "8.10" → 8.10, "8.1" → 8.01, "8" → 8.00. Null when it isn't level[.shuttle]. */
    fun parse(text: String): Double? {
        val parts = text.trim().split(".")
        if (parts.size > 2) return null
        val level = parts[0].toIntOrNull()?.takeIf { it >= 0 } ?: return null
        val shuttleText = parts.getOrNull(1).orEmpty()
        val shuttle = if (shuttleText.isEmpty()) 0 else shuttleText.toIntOrNull() ?: return null
        if (shuttle !in 0..MAX_SHUTTLE) return null
        return encode(level, shuttle)
    }

    // Rounded, not truncated: 8.10 is 8.0999… in binary.
    private fun hundredths(raw: Double): Int = (raw * 100).roundToInt()
}

/**
 * Highest level and shuttle on a published stage test's score sheet, so the picker can't
 * offer Beep shuttle 40. [StageScore.MAX_SHUTTLE] is only the limit of the encoding.
 *
 * One cap per test, not per level: every Beep norm cut point sits on a level boundary, so a
 * wrong shuttle within a level can't change the band, and every Yo-Yo level has 8 shuttles.
 * Must agree with each test's validMax in tests.csv (21.16 and 24.08).
 */
data class StageLimits(val maxLevel: Int, val maxShuttle: Int) {
    companion object {
        fun forTest(testId: String): StageLimits? = when (testId) {
            "test_beep" -> StageLimits(maxLevel = 21, maxShuttle = 16)
            "test_yo_yo" -> StageLimits(maxLevel = 24, maxShuttle = 8)
            else -> null
        }
    }
}

/** Display text for a score: "8.10" for stage tests, "4.87" for timed tests, else "12" or "12.5". */
fun formatScore(raw: Double, paradigm: InputParadigm?): String = when {
    paradigm == InputParadigm.MULTI_STAGE -> StageScore.format(raw)
    // Stopwatch times keep hundredths: "%.1f" showed a 4.87 s sprint as 4.9 everywhere outside the
    // stopwatch screen, which on a 5 m sprint is most of the gap between athletes.
    paradigm == InputParadigm.CHRONO -> String.format(Locale.getDefault(), "%.2f", raw)
    raw % 1.0 == 0.0 -> raw.toInt().toString()
    else -> String.format(Locale.getDefault(), "%.1f", raw)
}

/** Inverse of [formatScore] for text a coach typed or a picker produced. */
fun parseScore(text: String, paradigm: InputParadigm?): Double? =
    if (paradigm == InputParadigm.MULTI_STAGE) StageScore.parse(text) else text.toDoubleOrNull()

/** Editable text for a saved score — the stage notation, or the plain number. */
fun scoreInputText(raw: Double, paradigm: InputParadigm?): String =
    if (paradigm == InputParadigm.MULTI_STAGE) StageScore.format(raw) else raw.toString()

/** How a coach types a timed score in the manual-entry dialog. Storage is always seconds. */
enum class TimeEntryMode { SECONDS, MINUTES_SECONDS }

/**
 * Coach notation for long times: "4:32" or "4:32.15". Input only — the stored score is always
 * seconds, so norms, ranking and range checks never see minutes.
 */
object TimeEntry {
    private val SECOND_UNITS = setOf("s", "sec", "second", "seconds")

    /** Offer the toggle only for seconds-denominated tests that can run past a minute. */
    fun offersMinutes(unit: String, validMax: Double?): Boolean =
        unit.trim().lowercase() in SECOND_UNITS && (validMax == null || validMax > 60.0)

    /** Runs (min ≥ 60 s) open in Min:Sec; holds that can be 5 s open in Sec. */
    fun defaultMode(unit: String, validMin: Double?, validMax: Double?): TimeEntryMode =
        if (offersMinutes(unit, validMax) && (validMin ?: 0.0) >= 60.0)
            TimeEntryMode.MINUTES_SECONDS else TimeEntryMode.SECONDS

    /**
     * "4:32" → 272.0, "4:32.5" → 272.5, "4" or "4:" → 240.0 (whole minutes). Null when the
     * seconds part is ≥ 60, there is more than one ':', the minutes part has a '.', or the text
     * is empty, negative or not numeric.
     */
    fun parse(text: String): Double? {
        val parts = text.trim().split(":")
        if (parts.size > 2) return null
        val minutesText = parts[0]
        if (minutesText.isEmpty() || !minutesText.all { it.isDigit() }) return null
        val minutes = minutesText.toIntOrNull() ?: return null
        val secondsText = parts.getOrNull(1).orEmpty()
        if (secondsText.isEmpty()) return minutes * 60.0
        if (!secondsText.all { it.isDigit() || it == '.' } || secondsText.startsWith(".")) return null
        val seconds = secondsText.toDoubleOrNull() ?: return null
        if (seconds >= 60.0) return null
        // Rounded hundredths so "4:32.15" is exactly what format(272.15) gives back.
        return (minutes * 6000 + (seconds * 100).roundToInt()) / 100.0
    }

    /** 272.0 → "4:32", 272.15 → "4:32.15", 272.5 → "4:32.50", 59.0 → "0:59". Inverse of [parse]. */
    fun format(seconds: Double): String {
        // Integer formatting throughout: "%.2f" would print "4:32,15" in comma-decimal locales.
        val hundredths = (seconds * 100).roundToInt().coerceAtLeast(0)
        val minutes = hundredths / 6000
        val secs = (hundredths % 6000) / 100
        val centis = hundredths % 100
        val base = "$minutes:${secs.toString().padStart(2, '0')}"
        return if (centis == 0) base else "$base.${centis.toString().padStart(2, '0')}"
    }

    /** 272.0 → "272 s", 272.15 → "272.15 s": the value a Min:Sec entry will be saved as. */
    fun secondsLabel(seconds: Double): String {
        val hundredths = (seconds * 100).roundToInt()
        val centis = hundredths % 100
        val whole = (hundredths / 100).toString()
        return if (centis == 0) "$whole s" else "$whole.${centis.toString().padStart(2, '0')} s"
    }
}

private fun usesMinutes(paradigm: InputParadigm?, timeMode: TimeEntryMode) =
    timeMode == TimeEntryMode.MINUTES_SECONDS && paradigm != InputParadigm.MULTI_STAGE

/** [parseScore] that also reads "4:32" when the dialog is in Min:Sec mode. Returns seconds. */
fun parseScore(text: String, paradigm: InputParadigm?, timeMode: TimeEntryMode): Double? =
    if (usesMinutes(paradigm, timeMode)) TimeEntry.parse(text) else parseScore(text, paradigm)

/** [scoreInputText] in the dialog's current notation. */
fun scoreInputText(raw: Double, paradigm: InputParadigm?, timeMode: TimeEntryMode): String =
    if (usesMinutes(paradigm, timeMode)) TimeEntry.format(raw) else scoreInputText(raw, paradigm)

/** A valid-range bound in the notation the coach is typing in. */
fun formatRangeBound(raw: Double, paradigm: InputParadigm?, timeMode: TimeEntryMode): String =
    if (usesMinutes(paradigm, timeMode)) TimeEntry.format(raw) else formatScore(raw, paradigm)
