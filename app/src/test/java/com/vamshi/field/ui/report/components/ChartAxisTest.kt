package com.vamshi.field.ui.report.components

import com.vamshi.field.domain.model.standards.InputParadigm
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Locale
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.pow

class ChartAxisTest {

    private fun assertNiceStep(step: Double) {
        val mag = 10.0.pow(floor(log10(step)))
        val factor = step / mag
        assertTrue(
            "step $step is not 1/2/2.5/5 × 10^n",
            listOf(1.0, 2.0, 2.5, 5.0, 10.0).any { abs(it - factor) < 1e-9 }
        )
    }

    private fun assertEncloses(scale: AxisScale, values: List<Double>) {
        values.forEach {
            assertTrue("$it outside ${scale.min}..${scale.max}", it >= scale.min && it <= scale.max)
        }
    }

    @Test
    fun `squat history gets round ticks instead of 28_3 53_6 79`() {
        val values = listOf(66.0, 75.0, 118.0, 40.0, 70.0)
        val scale = niceAxis(values)
        assertNiceStep(scale.step)
        assertEncloses(scale, values)
        scale.ticks.forEach { assertEquals(0.0, it % scale.step, 1e-9) }
        assertTrue(scale.ticks.size in 4..7)
    }

    @Test
    fun `axis hugs the data rather than jumping to the next big step`() {
        // 1 km run history on the emulator: 245–599 s with benchmarks 270 / 360.
        val values = listOf(245.0, 250.0, 560.0, 599.0, 362.0, 270.0, 360.0)
        val scale = niceAxis(values)
        assertEncloses(scale, values)
        assertEquals(700.0, scale.max, 1e-9) // was 800, leaving a quarter of the plot empty
    }

    @Test
    fun `lower-is-better seconds stay non-negative and enclosed`() {
        val values = listOf(1.81, 6.91, 6.07, 2.45, 3.30)
        val scale = niceAxis(values)
        assertNiceStep(scale.step)
        assertEncloses(scale, values)
        assertEquals(0.0, scale.min, 1e-9)
        assertEquals(2.0, scale.step, 1e-9) // not 2.5, which labelled every tick "0.0 / 2.5 / 5.0"
    }

    @Test
    fun `negative reach scores are not clamped to zero`() {
        val values = listOf(-4.0, 12.0)
        val scale = niceAxis(values)
        assertTrue("min ${scale.min} should be below -4", scale.min <= -4.0)
        assertEncloses(scale, values)
    }

    @Test
    fun `a single value still gets a usable span`() {
        val scale = niceAxis(listOf(10.0))
        assertTrue(scale.span > 0.0)
        assertTrue(scale.ticks.size >= 2)
        assertEncloses(scale, listOf(10.0))
    }

    @Test
    fun `multi-stage axes tick on whole levels`() {
        val values = listOf(6.05, 8.10)
        val scale = niceAxis(values, integerSteps = true)
        assertTrue(scale.step >= 1.0)
        scale.ticks.forEach { assertEquals(it, Math.rint(it), 1e-9) }
        assertEncloses(scale, values)
    }

    @Test
    fun `last tick is not lost to floating point error`() {
        val scale = niceAxis(listOf(0.1, 0.7))
        assertEquals(scale.max, scale.ticks.last(), 1e-9)
    }

    @Test
    fun `tick labels use only the decimals the step needs`() {
        val previous = Locale.getDefault()
        Locale.setDefault(Locale.US)
        try {
            assertEquals("30", formatTick(30.0, 30.0, InputParadigm.NUMERIC))
            assertEquals("2.5", formatTick(2.5, 2.5, InputParadigm.NUMERIC))
            assertEquals("5.0", formatTick(5.0, 2.5, InputParadigm.NUMERIC))
            assertEquals("0.25", formatTick(0.25, 0.25, InputParadigm.NUMERIC))
            assertEquals("0.3", formatTick(0.30000000000000004, 0.1, InputParadigm.NUMERIC))
            assertEquals("0", formatTick(-1e-12, 2.0, InputParadigm.NUMERIC))
            assertEquals("8", formatTick(8.0, 1.0, InputParadigm.MULTI_STAGE))
            assertEquals("6", formatTick(6.0, 2.0, InputParadigm.CHRONO))
        } finally {
            Locale.setDefault(previous)
        }
    }
}
