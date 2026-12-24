package com.vamshi.field.domain.usecase.testing

import com.vamshi.field.domain.model.testing.TestingEvent
import com.vamshi.field.domain.repository.TestingRepository
import java.util.UUID
import javax.inject.Inject

class CreateEventUseCase @Inject constructor(
    private val repository: TestingRepository
) {
    /** Overridable for tests; the app always uses the device clock. */
    internal var clock: () -> Long = System::currentTimeMillis

    suspend operator fun invoke(
        name: String,
        date: Long,
        groupId: String?,
        testIds: List<String>,
        location: String? = null,
        notes: String? = null
    ): Result<TestingEvent> {
        if (name.isBlank()) return Result.failure(IllegalArgumentException("Event name is required"))
        if (testIds.isEmpty()) return Result.failure(IllegalArgumentException("At least one test must be selected"))
        // The picker already blocks future days; this guards any other caller. An event records
        // scores that have happened, and a future date would sort above every real event.
        if (date > clock()) return Result.failure(IllegalArgumentException("Event date can't be in the future"))

        val event = TestingEvent(
            id = UUID.randomUUID().toString(),
            name = name.trim(),
            date = date,
            groupId = groupId,
            location = location?.trim(),
            notes = notes?.trim()
        )
        repository.createEvent(event, testIds)
        return Result.success(event)
    }
}
