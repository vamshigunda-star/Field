package com.vamshi.field.domain.usecase.people

import com.vamshi.field.domain.model.people.BiologicalSex
import com.vamshi.field.domain.model.people.Individual
import com.vamshi.field.domain.model.people.csv.AthleteImportRow
import com.vamshi.field.domain.usecase.testing.FakePeopleRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class ImportAthletesUseCaseTest {

    private val repository = FakePeopleRepository()
    private val useCase = ImportAthletesUseCase(repository)

    private fun row(line: Int, first: String, last: String, dob: LocalDate, sex: BiologicalSex = BiologicalSex.UNSPECIFIED) =
        AthleteImportRow(line, first, last, dob, sex, email = null, medicalAlert = null)

    @Test
    fun `imports every row in one batch`() = runTest {
        val rows = listOf(
            row(2, "Asha", "Rao", LocalDate.of(2011, 4, 23), BiologicalSex.FEMALE),
            row(3, "Ada", "Older", LocalDate.of(1955, 3, 10)),
        )

        val result = useCase(rows)

        assertEquals(2, result.getOrThrow().createdAthletes)
        val saved = repository.getAllIndividuals().first()
        assertEquals(listOf("Asha", "Ada"), saved.map { it.firstName })
        assertEquals(2, saved.map { it.id }.toSet().size)
        assertEquals(LocalDate.of(1955, 3, 10).toEpochDay() * 86_400_000L, saved[1].dateOfBirth)
        assertEquals(BiologicalSex.FEMALE, saved[0].sex)
    }

    @Test
    fun `athlete added after the preview blocks the whole import`() = runTest {
        repository.insertIndividual(
            Individual(
                id = "added-meanwhile",
                firstName = "Asha",
                lastName = "Rao",
                dateOfBirth = LocalDate.of(2011, 4, 23).toEpochDay() * 86_400_000L,
                sex = BiologicalSex.FEMALE,
            )
        )
        val rows = listOf(
            row(2, "Ravi", "Kumar", LocalDate.of(2010, 11, 2)),
            row(3, "ASHA", "rao", LocalDate.of(2011, 4, 23)),
        )

        val result = useCase(rows)

        assertTrue(result.isFailure)
        assertEquals(listOf("added-meanwhile"), repository.getAllIndividuals().first().map { it.id })
    }

    @Test
    fun `duplicate rows are refused`() = runTest {
        val rows = listOf(
            row(2, "Asha", "Rao", LocalDate.of(2011, 4, 23)),
            row(3, "Asha", "Rao", LocalDate.of(2011, 4, 23)),
        )
        assertTrue(useCase(rows).isFailure)
        assertTrue(repository.getAllIndividuals().first().isEmpty())
    }

    @Test
    fun `empty list is refused`() = runTest {
        assertTrue(useCase(emptyList()).isFailure)
    }
}
