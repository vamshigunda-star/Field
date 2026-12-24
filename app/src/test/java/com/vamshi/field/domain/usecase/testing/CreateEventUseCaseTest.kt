package com.vamshi.field.domain.usecase.testing

import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CreateEventUseCaseTest {

    private val testing = FakeTestingRepository()
    private val now = 1_800_000_000_000L
    private val useCase = CreateEventUseCase(testing).apply { clock = { now } }

    @Test
    fun `a past date is stored as the event date`() = runBlocking {
        val tenDaysAgo = now - 10L * 86_400_000L
        val event = useCase("Term 1", tenDaysAgo, "g1", listOf("t1")).getOrThrow()
        assertEquals(tenDaysAgo, event.date)
        assertEquals(tenDaysAgo, testing.getAllEvents().first().single().date)
    }

    @Test
    fun `a future date is refused and nothing is saved`() = runBlocking {
        val result = useCase("Term 1", now + 86_400_000L, "g1", listOf("t1"))
        assertTrue(result.isFailure)
        assertTrue(testing.getAllEvents().first().isEmpty())
    }
}
