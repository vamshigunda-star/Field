package com.vamshi.field.ui.athlete

import com.vamshi.field.domain.usecase.testing.AthleteRadarData
import com.vamshi.field.domain.usecase.testing.AthleteRadarTimeline
import com.vamshi.field.domain.usecase.testing.RadarTimelineSnapshot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RadarTimelineStateTest {

    private fun timeline(n: Int) = AthleteRadarTimeline(
        individualId = "a1",
        snapshots = (0 until n).map {
            RadarTimelineSnapshot(
                id = "e$it", timestampMillis = it * 1000L, dateLabel = "d$it",
                radarData = AthleteRadarData("a1", emptyList()), updatedCategoryIds = emptySet()
            )
        }
    )

    private val loaded = RadarTimelineState().withTimeline(timeline(4))

    @Test
    fun `first load lands on the latest session`() {
        assertEquals(3, loaded.index)
        assertTrue(loaded.hasHistory)
        assertTrue(loaded.isAtLatest)
    }

    @Test
    fun `a single session has no history to play`() {
        val single = RadarTimelineState().withTimeline(timeline(1))
        assertFalse(single.hasHistory)
        assertFalse(single.play().isPlaying)
    }

    @Test
    fun `play from the latest replays from the first and stops on the last`() {
        var s = loaded.play()
        assertEquals(0, s.index)
        assertTrue(s.isPlaying)
        s = s.step(); assertEquals(1, s.index); assertTrue(s.isPlaying)
        s = s.step(); assertEquals(2, s.index); assertTrue(s.isPlaying)
        s = s.step(); assertEquals(3, s.index); assertFalse(s.isPlaying)
        assertEquals(s, s.step())
    }

    @Test
    fun `play mid-history continues from there`() {
        val s = loaded.scrubTo(1).play()
        assertEquals(1, s.index)
        assertTrue(s.isPlaying)
    }

    @Test
    fun `scrubbing pauses and clamps`() {
        val s = loaded.play().step().scrubTo(99)
        assertFalse(s.isPlaying)
        assertEquals(3, s.index)
        assertEquals(0, loaded.scrubTo(-5).index)
    }

    @Test
    fun `refresh keeps the coach on the latest when they were there`() {
        assertEquals(4, loaded.withTimeline(timeline(5)).index)
    }

    @Test
    fun `refresh keeps a backwards position and clamps it when history shrinks`() {
        val back = loaded.scrubTo(1)
        assertEquals(1, back.withTimeline(timeline(5)).index)
        assertEquals(1, loaded.scrubTo(2).withTimeline(timeline(2)).index)
        assertFalse(loaded.play().withTimeline(timeline(1)).isPlaying)
    }

    @Test
    fun `ghost picks start or previous and is absent on the first session`() {
        val atTwo = loaded.scrubTo(2)
        assertNull(atTwo.ghost)
        assertEquals("e0", atTwo.withGhostMode(RadarGhostMode.START).ghost?.id)
        assertEquals("e1", atTwo.withGhostMode(RadarGhostMode.PREVIOUS).ghost?.id)
        assertNull(atTwo.withGhostMode(RadarGhostMode.PREVIOUS).scrubTo(0).ghost)
    }

    @Test
    fun `playback fits in about six seconds however long the history`() {
        assertEquals(700L, RadarTimelinePlayer.stepMillis(3))
        assertEquals(200L, RadarTimelinePlayer.stepMillis(31))
        assertEquals(120L, RadarTimelinePlayer.stepMillis(200))
        for (n in listOf(2, 5, 10, 31, 60)) {
            assertTrue("n=$n", RadarTimelinePlayer.stepMillis(n) * (n - 1) <= 8_000L)
        }
    }
}
