package com.vamshi.field.ui.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DriveAuthErrorsTest {

    @Test
    fun `status 16 is a cancel, not a failure`() {
        assertEquals(DriveAuthOutcome.Cancelled, driveAuthOutcome(16))
        assertEquals(DRIVE_AUTH_CANCELLED_MESSAGE, driveAuthMessage(16))
    }

    @Test
    fun `no status means the consent screen was dismissed`() {
        assertEquals(DriveAuthOutcome.Cancelled, driveAuthOutcome(null))
    }

    @Test
    fun `developer error names the unregistered signing key and its code`() {
        val outcome = driveAuthOutcome(10) as DriveAuthOutcome.Failed
        assertEquals(10, outcome.statusCode)
        assertTrue(outcome.message.contains("registered"))
        assertTrue(outcome.message.contains("code 10"))
    }

    @Test
    fun `network error says to reconnect`() {
        assertTrue(driveAuthMessage(7).contains("internet"))
    }

    @Test
    fun `any other status is shown with its code`() {
        assertTrue(driveAuthMessage(8).contains("code 8"))
    }
}
