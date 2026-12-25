package com.vamshi.field.domain.usecase.people

import com.vamshi.field.domain.model.people.BiologicalSex
import com.vamshi.field.domain.model.people.Individual
import com.vamshi.field.domain.repository.PeopleRepository
import com.vamshi.field.domain.usecase.testing.RegradeAthleteResultsUseCase
import javax.inject.Inject

data class AthleteUpdate(val athlete: Individual, val regradedResults: Int)

/** Thrown when the athlete saved but their results could not be graded again. */
class RegradeFailedException(cause: Throwable) :
    Exception("Details saved, but their results couldn't be re-graded. Save again to retry.", cause)

/**
 * Corrects an athlete's details. Starts from the stored athlete and changes only the form's
 * fields, so `isRestricted`, `isActive` and `notes` — which the form doesn't show — survive.
 * A change of date of birth or sex grades their saved results again.
 */
class UpdateAthleteUseCase @Inject constructor(
    private val peopleRepository: PeopleRepository,
    private val regradeResults: RegradeAthleteResultsUseCase
) {
    suspend operator fun invoke(
        id: String,
        firstName: String,
        lastName: String,
        dateOfBirth: Long,
        sex: BiologicalSex,
        email: String?,
        medicalAlert: String?,
        // Retry after RegradeFailedException: the details already match, so nothing would
        // look changed and the re-grade would otherwise be skipped.
        forceRegrade: Boolean = false
    ): Result<AthleteUpdate> {
        if (firstName.isBlank()) return Result.failure(IllegalArgumentException("First name is required"))
        if (lastName.isBlank()) return Result.failure(IllegalArgumentException("Last name is required"))
        // Same rule as registration: negative millis are pre-1970 births, so only the future is invalid.
        if (dateOfBirth > System.currentTimeMillis()) {
            return Result.failure(IllegalArgumentException("Date of birth can't be in the future"))
        }

        val existing = peopleRepository.getIndividualById(id)
            ?: return Result.failure(IllegalArgumentException("Athlete not found"))

        val updated = existing.copy(
            firstName = firstName.trim(),
            lastName = lastName.trim(),
            dateOfBirth = dateOfBirth,
            sex = sex,
            email = email?.trim()?.ifBlank { null },
            // Clearing the alert is a deliberate edit; only rebuilding the record must not lose it.
            medicalAlert = medicalAlert?.trim()?.ifBlank { null }
        )
        try {
            peopleRepository.updateIndividual(updated)
        } catch (e: Exception) {
            return Result.failure(e)
        }

        val gradingChanged = updated.dateOfBirth != existing.dateOfBirth || updated.sex != existing.sex
        if (!gradingChanged && !forceRegrade) return Result.success(AthleteUpdate(updated, 0))

        return try {
            Result.success(AthleteUpdate(updated, regradeResults(updated)))
        } catch (e: Exception) {
            Result.failure(RegradeFailedException(e))
        }
    }
}
