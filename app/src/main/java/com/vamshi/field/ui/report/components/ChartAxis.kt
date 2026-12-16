package com.vamshi.field.ui.report.components

import com.vamshi.field.domain.model.standards.InputParadigm
import java.math.BigDecimal
import java.util.Locale
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.roundToLong

/** A y-axis with round bounds and an even step, e.g. 0 / 30 / 60 / 90 / 120. */
internal data class AxisScale(val min: Double, val max: Double, val step: Double) {
    val span: Double get() = max - min

    /** min, min + step, … max. Built from an index so repeated addition can't drift. */
    val ticks: List<Double>
        get() {
            val count = ((max - min) / step + 1e-9).roundToLong().toInt()
            return (0..count).map { min + it * step }
        }
}

private val NICE_FACTORS = doubleArrayOf(1.0, 2.0, 2.5, 5.0, 10.0)

/**
 * Round axis bounds that enclose [values] in roughly [targetTicks] intervals, with a step of
 * 1, 2, 2.5 or 5 × 10ⁿ. The old axis split the padded data range into four equal parts and
 * printed whatever fell out (28.3 / 53.6 / 79 / 104 / 130).
 *
 * The range is padded by 8% each side so no point sits on the frame. The minimum is clamped at 0
 * only when every value is ≥ 0 — reach tests record negative scores, and the old blanket clamp
 * pinned those to the bottom edge.
 *
 * [integerSteps] keeps every tick on a whole number (multi-stage tests, where a tick is a level).
 */
internal fun niceAxis(
    values: List<Double>,
    targetTicks: Int = 4,
    integerSteps: Boolean = false
): AxisScale {
    val finite = values.filter { it.isFinite() }
    if (finite.isEmpty()) return AxisScale(0.0, 10.0, if (integerSteps) 5.0 else 2.5)

    var lo = finite.min()
    var hi = finite.max()
    if (hi - lo < 1e-9) {
        val widen = max(abs(hi) * 0.1, 1.0)
        lo -= widen
        hi += widen
    }
    val pad = (hi - lo) * 0.08
    val allNonNegative = finite.all { it >= 0.0 }
    lo -= pad
    hi += pad
    if (allNonNegative && lo < 0.0) lo = 0.0

    // Try every nice step near the rough one and keep the tightest fit with 3–6 intervals.
    // Taking the first step ≥ rough alone stretched a 245–599 s history to a 200–800 axis.
    val target = targetTicks.coerceAtLeast(1)
    val rough = (hi - lo) / target
    val magnitude = 10.0.pow(floor(log10(rough)))
    val candidates = (listOf(magnitude / 10, magnitude, magnitude * 10))
        .flatMap { m -> NICE_FACTORS.map { it * m } }
        .map { if (integerSteps) max(1.0, ceil(it)) else it }
        .distinct()
        .map { step -> AxisScale(floor(lo / step + 1e-9) * step, ceil(hi / step - 1e-9) * step, step) }
    return candidates
        .filter { (it.span / it.step).let { n -> n >= 3 - 1e-9 && n <= target + 2 + 1e-9 } }
        .minWithOrNull(compareBy<AxisScale> { it.span * stepPenalty(it.step) }.thenBy { it.span / it.step })
        ?: candidates.minBy { abs(it.span / it.step - target) }
}

/**
 * Label for a y-axis tick: only as many decimals as [step] needs ("30", "2.5", "0.25").
 * Multi-stage ticks are whole levels (see [niceAxis] with integerSteps), printed as the level.
 * Ticks are axis positions, not recorded scores, so this deliberately isn't [formatScore] —
 * that would print a chrono tick as "6.00".
 */
internal fun formatTick(value: Double, step: Double, paradigm: InputParadigm?): String {
    if (paradigm == InputParadigm.MULTI_STAGE) return value.roundToLong().toString()
    val decimals = BigDecimal(step.toString()).stripTrailingZeros().scale().coerceAtLeast(0)
    // Snap away float noise (0.30000000000000004) and avoid printing "-0".
    val snapped = if (abs(value) < step * 1e-6) 0.0 else value
    return String.format(Locale.getDefault(), "%.${decimals}f", snapped)
}

/**
 * 2.5-steps put a decimal on every label (0.0 / 2.5 / 5.0), so they only win when they're clearly
 * tighter than a 1/2/5 step: a 0–8 s axis reads better as 0 / 2 / 4 / 6 / 8.
 */
private fun stepPenalty(step: Double): Double {
    val mantissa = step / 10.0.pow(floor(log10(step)))
    return if (abs(mantissa - 2.5) < 1e-9) 1.15 else 1.0
}
