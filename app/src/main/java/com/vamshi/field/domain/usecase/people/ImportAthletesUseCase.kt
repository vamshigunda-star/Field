package com.vamshi.field.domain.usecase.people

import com.vamshi.field.domain.model.people.Individual
import com.vamshi.field.domain.model.people.csv.AthleteDuplicateKey
import com.vamshi.field.domain.model.people.csv.AthleteImportRow
import com.vamshi.field.domain.repository.PeopleRepository
import kotlinx.coroutines.flow.first
import java.util.UUID
import javax.inject.Inject
import kotlin.coroutines.cancellation.CancellationException

/**
 * Saves the athletes from a validated CSV in one transaction. Returns how many were imported.
 *
 * The roster is checked for duplicates again here: athletes can be added between the preview and
 * the tap on Import, and a stale check would let a duplicate through.
 */
class ImportAthletesUseCase @Inject constructor(
    private val repository: PeopleRepository,
) {
    suspend operator fun invoke(rows: List<AthleteImportRow>): Result<Int> {
        if (rows.isEmpty()) return Result.failure(IllegalArgumentException("There are no athletes to import"))

        val keys = rows.map { AthleteDuplicateKey.of(it) }
        if (keys.toSet().size != keys.size) {
            return Result.failure(IllegalArgumentException("The file lists the same athlete twice"))
        }
        val existing = repository.getAllIndividuals().first().mapTo(HashSet()) { AthleteDuplicateKey.of(it) }
        val clash = rows.firstOrNull { AthleteDuplicateKey.of(it) in existing }
        if (clash != null) {
            return Result.failure(
                IllegalStateException("${clash.firstName} ${clash.lastName} is already on your roster. Pick the file again to re-check it.")
            )
        }

        val individuals = rows.map { row ->
            Individual(
                id = UUID.randomUUID().toString(),
                firstName = row.firstName,
                lastName = row.lastName,
                dateOfBirth = row.dateOfBirthMillis,
                sex = row.sex,
                email = row.email,
                medicalAlert = row.medicalAlert,
            )
        }
        return try {
            repository.insertIndividuals(individuals)
            Result.success(individuals.size)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
