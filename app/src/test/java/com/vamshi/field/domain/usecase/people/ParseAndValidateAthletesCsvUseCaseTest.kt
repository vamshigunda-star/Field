package com.vamshi.field.domain.usecase.people

import com.vamshi.field.domain.model.people.BiologicalSex
import com.vamshi.field.domain.model.people.Individual
import com.vamshi.field.domain.model.people.csv.AthleteCsvFormat
import com.vamshi.field.domain.model.people.csv.AthleteCsvValidation
import com.vamshi.field.domain.model.people.csv.CsvRowError
import com.vamshi.field.domain.usecase.testing.FakePeopleRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class ParseAndValidateAthletesCsvUseCaseTest {

    private val today = LocalDate.of(2026, 12, 26)
    private val repository = FakePeopleRepository()
    private val useCase = ParseAndValidateAthletesCsvUseCase(repository)

    private val header = "first_name,last_name,date_of_birth,sex,email,medical_alert"

    private suspend fun validate(text: String) = useCase(text, today)

    private suspend fun valid(text: String): AthleteCsvValidation.Valid {
        val result = validate(text)
        assertTrue("Expected valid, got $result", result is AthleteCsvValidation.Valid)
        return result as AthleteCsvValidation.Valid
    }

    private suspend fun errors(text: String): List<CsvRowError> {
        val result = validate(text)
        assertTrue("Expected invalid, got $result", result is AthleteCsvValidation.Invalid)
        return (result as AthleteCsvValidation.Invalid).errors
    }

    private fun List<CsvRowError>.lines() = map { it.line }

    private fun List<CsvRowError>.anyMessage(fragment: String) = any { it.message.contains(fragment) }

    // --- Valid files ---

    @Test
    fun `valid file with blank optional fields`() = runTest {
        val rows = valid(
            """
            $header
            Asha,Rao,2011-04-23,FEMALE,asha@example.com,Asthma
            Ravi,Kumar,2010-11-02,,,
            """.trimIndent()
        ).rows

        assertEquals(2, rows.size)
        val ravi = rows[1]
        assertEquals("Ravi", ravi.firstName)
        assertEquals(BiologicalSex.UNSPECIFIED, ravi.sex)
        assertNull(ravi.email)
        assertNull(ravi.medicalAlert)
        assertEquals(3, ravi.line)
        assertEquals(LocalDate.of(2010, 11, 2), ravi.dateOfBirth)
        assertEquals("Asthma", rows[0].medicalAlert)
        assertEquals("asha@example.com", rows[0].email)
    }

    @Test
    fun `columns in any order with mixed-case padded headers`() = runTest {
        val row = valid(
            """
             Medical_Alert , EMAIL,Sex,Date_Of_Birth,LAST_NAME,  first_name
            ,,male,2009-06-01,  Singh ,  Priya
            """.trimIndent()
        ).rows.single()

        assertEquals("Priya", row.firstName)
        assertEquals("Singh", row.lastName)
        assertEquals(BiologicalSex.MALE, row.sex)
        assertEquals(LocalDate.of(2009, 6, 1), row.dateOfBirth)
    }

    @Test
    fun `BOM, CRLF, quoted commas and escaped quotes`() = runTest {
        val text = "\uFEFF$header\r\n" +
            "\"Anna, Jr\",\"O\"\"Neil\",2010-01-01,FEMALE,,\"Peanut allergy, \"\"severe\"\"\"\r\n"
        val row = valid(text).rows.single()

        assertEquals("Anna, Jr", row.firstName)
        assertEquals("O\"Neil", row.lastName)
        assertEquals("Peanut allergy, \"severe\"", row.medicalAlert)
        assertEquals(2, row.line)
    }

    @Test
    fun `quoted line break keeps later line numbers right`() = runTest {
        val errs = errors(
            "$header\n" +
                "Asha,Rao,2011-04-23,,,\"Line one\nline two\"\n" +
                ",Kumar,2010-11-02,,,\n"
        )
        assertEquals(listOf<Int?>(4), errs.lines())
    }

    @Test
    fun `blank lines are skipped`() = runTest {
        val rows = valid("$header\n\nAsha,Rao,2011-04-23,,,\n   \n,,,,,\n").rows
        assertEquals(1, rows.size)
    }

    @Test
    fun `sex accepted in any case`() = runTest {
        val rows = valid(
            """
            $header
            A,One,2010-01-01,female,,
            B,Two,2010-01-02,Male,,
            C,Three,2010-01-03,unspecified,,
            """.trimIndent()
        ).rows
        assertEquals(
            listOf(BiologicalSex.FEMALE, BiologicalSex.MALE, BiologicalSex.UNSPECIFIED),
            rows.map { it.sex },
        )
    }

    @Test
    fun `pre-1970 birth date is accepted and stored as negative UTC midnight`() = runTest {
        val row = valid("$header\nAda,Older,1955-03-10,FEMALE,,").rows.single()
        assertTrue(row.dateOfBirthMillis < 0)
        assertEquals(0L, Math.floorMod(row.dateOfBirthMillis, 86_400_000L))
        assertEquals(LocalDate.of(1955, 3, 10).toEpochDay() * 86_400_000L, row.dateOfBirthMillis)
    }

    @Test
    fun `the downloadable template is itself a valid file`() = runTest {
        assertEquals(3, valid(AthleteCsvFormat.TEMPLATE).rows.size)
    }

    // --- File-level errors ---

    @Test
    fun `empty file`() = runTest {
        assertTrue(errors("").anyMessage("empty"))
        assertTrue(errors("\uFEFF\n\n").anyMessage("empty"))
    }

    @Test
    fun `header-only file`() = runTest {
        assertTrue(errors("$header\n").anyMessage("no athletes"))
    }

    @Test
    fun `missing header`() = runTest {
        val errs = errors("first_name,last_name,sex,email,medical_alert\nA,B,,,")
        assertEquals(1, errs.size)
        assertTrue(errs.anyMessage("Missing column \"date_of_birth\""))
        assertEquals(1, errs.single().line)
    }

    @Test
    fun `missing optional header is still an error`() = runTest {
        val errs = errors("first_name,last_name,date_of_birth,sex,email\nA,B,2010-01-01,,")
        assertTrue(errs.anyMessage("Missing column \"medical_alert\""))
    }

    @Test
    fun `unknown extra header`() = runTest {
        val errs = errors("$header,age\nA,B,2010-01-01,,,,12")
        assertTrue(errs.anyMessage("Unknown column \"age\""))
    }

    @Test
    fun `duplicated header`() = runTest {
        val errs = errors("first_name,first_name,last_name,date_of_birth,sex,email\nA,A,B,2010-01-01,,")
        assertTrue(errs.anyMessage("appears more than once"))
        assertTrue(errs.anyMessage("Missing column \"medical_alert\""))
    }

    @Test
    fun `too many rows`() = runTest {
        val rows = (1..AthleteCsvFormat.MAX_ROWS + 1).joinToString("\n") { "A$it,B,2010-01-01,,," }
        assertTrue(errors("$header\n$rows").anyMessage("limit"))
    }

    // --- Row errors ---

    @Test
    fun `wrong column count reported with exact line numbers`() = runTest {
        val errs = errors(
            """
            $header
            Asha,Rao,2011-04-23,,,
            Ravi,Kumar,2010-11-02,,
            Sam,Lee,2012-01-15,,,
            Too,Many,2012-01-15,,,,extra
            """.trimIndent()
        )
        assertEquals(listOf<Int?>(3, 5), errs.lines())
        assertTrue(errs.anyMessage("Has 5 columns"))
        assertTrue(errs.anyMessage("Has 7 columns"))
    }

    @Test
    fun `stray quote and unclosed quote are row errors`() = runTest {
        val errs = errors("$header\nAs\"ha,Rao,2011-04-23,,,\nRavi,\"Kumar,2010-11-02,,,\n")
        assertEquals(listOf<Int?>(2, 3), errs.lines())
        assertTrue(errs.anyMessage("never closed"))
    }

    @Test
    fun `blank names`() = runTest {
        val errs = errors("$header\n  ,Rao,2011-04-23,,,\nRavi,,2010-11-02,,,")
        assertEquals(listOf<Int?>(2, 3), errs.lines())
        assertTrue(errs.anyMessage("first_name is empty"))
        assertTrue(errs.anyMessage("last_name is empty"))
    }

    @Test
    fun `invalid dates`() = runTest {
        val errs = errors(
            """
            $header
            A,One,15/03/2010,,,
            B,Two,2008-02-30,,,
            C,Three,2027-01-01,,,
            D,Four,,,,
            E,Five,2010-3-5,,,
            F,Six,1900-01-01,,,
            """.trimIndent()
        )
        assertEquals(listOf<Int?>(2, 3, 4, 5, 6, 7), errs.lines())
        assertTrue(errs[0].message.contains("format the column as Text"))
        assertTrue(errs[1].message.contains("isn't a real date"))
        assertTrue(errs[2].message.contains("in the future"))
        assertTrue(errs[3].message.contains("date_of_birth is empty"))
        assertTrue(errs[4].message.contains("YYYY-MM-DD"))
        assertTrue(errs[5].message.contains("more than 115 years"))
    }

    @Test
    fun `today is not in the future`() = runTest {
        valid("$header\nNew,Born,2026-12-26,,,")
    }

    @Test
    fun `invalid sex`() = runTest {
        assertTrue(errors("$header\nA,B,2010-01-01,M,,").anyMessage("sex \"M\""))
    }

    @Test
    fun `invalid email`() = runTest {
        val errs = errors("$header\nA,B,2010-01-01,,not-an-email,\nC,D,2010-01-01,,a@b,")
        assertEquals(listOf<Int?>(2, 3), errs.lines())
    }

    // --- Duplicates ---

    @Test
    fun `duplicate within the file, case and spacing ignored`() = runTest {
        val errs = errors("$header\nAsha,Rao,2011-04-23,,,\n  ASHA , rao ,2011-04-23,FEMALE,,")
        val err = errs.single()
        assertEquals(3, err.line)
        assertTrue(err.message.contains("line 2"))
    }

    @Test
    fun `same name with a different birth date is not a duplicate`() = runTest {
        assertEquals(2, valid("$header\nAsha,Rao,2011-04-23,,,\nAsha,Rao,2011-04-24,,,").rows.size)
    }

    @Test
    fun `duplicate of an athlete already on the roster`() = runTest {
        repository.insertIndividual(
            Individual(
                id = "existing",
                firstName = "Asha",
                lastName = "Rao",
                // Stored a few hours off UTC midnight, as a local-midnight value would be.
                dateOfBirth = LocalDate.of(2011, 4, 23).toEpochDay() * 86_400_000L - 5 * 3_600_000L,
                sex = BiologicalSex.FEMALE,
            )
        )
        val err = errors("$header\nasha,RAO,2011-04-23,,,").single()
        assertTrue(err.message.contains("already on your roster"))
    }

    // --- All-or-nothing ---

    @Test
    fun `every error is reported and valid rows are not returned`() = runTest {
        val result = validate(
            """
            $header
            Good,Row,2010-01-01,,,
            ,Bad,2010-01-01,X,bad,
            Also,Good,2011-01-01,,,
            Bad,Date,2010-13-01,,,
            """.trimIndent()
        )
        val errs = (result as AthleteCsvValidation.Invalid).errors
        assertEquals(listOf<Int?>(3, 3, 3, 5), errs.lines())
        assertTrue(repository.getAllIndividuals().first().isEmpty())
    }
}
