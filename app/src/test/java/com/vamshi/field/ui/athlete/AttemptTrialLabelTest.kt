package com.vamshi.field.ui.athlete

import com.vamshi.field.domain.model.reports.AttemptRow
import com.vamshi.field.domain.model.reports.Classification
import com.vamshi.field.domain.model.testing.BodySide
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AttemptTrialLabelTest {

    private fun row(trial: Int, count: Int, best: Boolean, side: BodySide? = null) = AttemptRow(
        resultId = "r", sessionId = "e", sessionName = "End-of-season Testing", date = 0L, rawScore = 135.0,
        percentile = 60, classification = Classification.HEALTHY, classificationLabel = null,
        deltaRaw = null, deltaPercentile = null, side = side, trialNumber = trial, trialCount = count, isBestTrial = best,
    )

    @Test
    fun namesTheTrialAndMarksTheBest() {
        assertEquals("Trial 3/3 · Best", attemptTrialLabel(row(3, 3, best = true)))
        assertEquals("Trial 1/3", attemptTrialLabel(row(1, 3, best = false)))
    }

    @Test
    fun bilateral_leadsWithTheSide() {
        assertEquals("Right · Trial 2/2 · Best", attemptTrialLabel(row(2, 2, best = true, side = BodySide.RIGHT)))
    }

    @Test
    fun singleTrialSession_hasNoSecondLine() {
        assertNull(attemptTrialLabel(row(1, 1, best = true)))
    }
}
