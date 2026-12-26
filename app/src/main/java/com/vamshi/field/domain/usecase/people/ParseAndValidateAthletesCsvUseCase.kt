package com.vamshi.field.domain.usecase.people

import com.vamshi.field.domain.model.people.csv.AthleteCsvValidation
import com.vamshi.field.domain.model.people.csv.AthleteCsvValidator
import com.vamshi.field.domain.model.people.csv.AthleteDuplicateKey
import com.vamshi.field.domain.repository.PeopleRepository
import kotlinx.coroutines.flow.first
import java.time.LocalDate
import javax.inject.Inject

/**
 * Reads an athlete CSV and checks all of it — headers, every row, duplicates inside the file and
 * against the roster. All-or-nothing: the result is either every athlete or every error.
 */
class ParseAndValidateAthletesCsvUseCase @Inject constructor(
    private val repository: PeopleRepository,
) {
    suspend operator fun invoke(
        text: String,
        today: LocalDate = LocalDate.now(),
    ): AthleteCsvValidation {
        val existing = repository.getAllIndividuals().first()
            .mapTo(HashSet()) { AthleteDuplicateKey.of(it) }
        return AthleteCsvValidator.validate(text, existing, today)
    }
}
