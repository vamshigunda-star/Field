package com.vamshi.field.domain.usecase.people

import com.vamshi.field.domain.model.people.BiologicalSex
import com.vamshi.field.domain.model.people.Group
import com.vamshi.field.domain.model.people.Individual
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

/**
 * The optional `group` column and uploads from a group's screen: validation through import, on
 * the same fake repository, so what the preview promised is what gets saved.
 */
class GroupedCsvImportTest {

    private val today = LocalDate.of(2026, 12, 26)
    private val repository = FakePeopleRepository()
    private val parse = ParseAndValidateAthletesCsvUseCase(repository)
    private val import = ImportAthletesUseCase(repository)

    private val header = "first_name,last_name,date_of_birth,sex,email,medical_alert,group"
    private val sixColumnHeader = "first_name,last_name,date_of_birth,sex,email,medical_alert"

    private fun athlete(id: String, first: String, last: String, dob: LocalDate) = Individual(
        id = id, firstName = first, lastName = last,
        dateOfBirth = dob.toEpochDay() * 86_400_000L, sex = BiologicalSex.UNSPECIFIED,
    )

    private fun group(id: String, name: String) = Group(id, name, location = null, cycle = null, category = null)

    private suspend fun valid(text: String, targetGroupId: String? = null): AthleteCsvValidation.Valid {
        val result = parse(text, today, targetGroupId)
        assertTrue("Expected valid, got $result", result is AthleteCsvValidation.Valid)
        return result as AthleteCsvValidation.Valid
    }

    private suspend fun errors(text: String, targetGroupId: String? = null): List<CsvRowError> {
        val result = parse(text, today, targetGroupId)
        assertTrue("Expected invalid, got $result", result is AthleteCsvValidation.Invalid)
        return (result as AthleteCsvValidation.Invalid).errors
    }

    private suspend fun groupNamed(name: String) = repository.getAllGroups().first().single { it.name == name }
    private suspend fun membersOf(groupId: String) = repository.getIndividualsInGroup(groupId).first().map { it.fullName }.toSet()

    // --- Group column, uploaded from the Roster ---

    @Test
    fun `group column creates each group once and puts every athlete in it, in one import`() = runTest {
        val preview = valid(
            """
            $header
            Asha,Rao,2011-04-23,FEMALE,,,U14 Kabaddi
            Ravi,Kumar,2010-11-02,MALE,,,u14  KABADDI
            Meera,Nair,1980-01-15,FEMALE,,,Masters 45+
            Sam,Das,2012-01-15,,,,
            """.trimIndent()
        )
        assertEquals(listOf("U14 Kabaddi", "Masters 45+"), preview.newGroupNames)

        val outcome = import(preview.rows).getOrThrow()

        assertEquals(4, outcome.createdAthletes)
        assertEquals(listOf("U14 Kabaddi", "Masters 45+"), outcome.createdGroups)
        assertEquals(2, repository.getAllGroups().first().size)
        assertEquals(setOf("Asha Rao", "Ravi Kumar"), membersOf(groupNamed("U14 Kabaddi").id))
        assertEquals(setOf("Meera Nair"), membersOf(groupNamed("Masters 45+").id))
        assertEquals(4, repository.getAllIndividuals().first().size)
    }

    @Test
    fun `a file without the group column imports exactly as before`() = runTest {
        val preview = valid("$sixColumnHeader\nAsha,Rao,2011-04-23,FEMALE,,")
        assertNull(preview.rows.single().groupName)
        val outcome = import(preview.rows).getOrThrow()
        assertEquals(1, outcome.createdAthletes)
        assertTrue(outcome.createdGroups.isEmpty())
        assertTrue(repository.getAllGroups().first().isEmpty())
    }

    @Test
    fun `an existing group is reused, matched ignoring case and spacing`() = runTest {
        repository.insertGroup(group("g1", "U14 Kabaddi"))
        val preview = valid("$header\nAsha,Rao,2011-04-23,,,, u14 kabaddi ")
        assertTrue(preview.newGroupNames.isEmpty())
        assertEquals(listOf("U14 Kabaddi"), preview.existingGroupNames)

        import(preview.rows).getOrThrow()

        assertEquals(listOf("g1"), repository.getAllGroups().first().map { it.id })
        assertEquals(setOf("Asha Rao"), membersOf("g1"))
    }

    @Test
    fun `an athlete already on the roster is added to the group, not duplicated`() = runTest {
        repository.insertIndividual(athlete("existing", "Asha", "Rao", LocalDate.of(2011, 4, 23)))
        val preview = valid("$header\nASHA,rao,2011-04-23,,,,Athletics")
        assertEquals("existing", preview.rows.single().existingAthleteId)

        val outcome = import(preview.rows).getOrThrow()

        assertEquals(0, outcome.createdAthletes)
        assertEquals(1, outcome.linkedAthletes)
        assertEquals(listOf("existing"), repository.getAllIndividuals().first().map { it.id })
        assertEquals(setOf("Asha Rao"), membersOf(groupNamed("Athletics").id))
    }

    @Test
    fun `an athlete already on the roster with no group is still refused`() = runTest {
        repository.insertIndividual(athlete("existing", "Asha", "Rao", LocalDate.of(2011, 4, 23)))
        assertTrue(errors("$header\nAsha,Rao,2011-04-23,,,,").single().message.contains("already on your roster"))
    }

    @Test
    fun `a sample group name is refused`() = runTest {
        repository.insertGroup(group("group_varsity_id", "Varsity Football"))
        val err = errors("$header\nAsha,Rao,2011-04-23,,,,varsity football").single()
        assertEquals(2, err.line)
        assertTrue(err.message.contains("sample group"))
    }

    @Test
    fun `a name shared by two existing groups is refused rather than guessed`() = runTest {
        repository.insertGroup(group("a", "Athletics"))
        repository.insertGroup(group("b", "athletics"))
        assertTrue(errors("$header\nAsha,Rao,2011-04-23,,,,Athletics").single().message.contains("2 groups called"))
    }

    @Test
    fun `a sample athlete can't be pulled into a coach's group`() = runTest {
        repository.insertIndividual(athlete("athlete_sarah", "Sarah", "Connor", LocalDate.of(2009, 5, 1)))
        assertTrue(errors("$header\nSarah,Connor,2009-05-01,,,,Athletics").single().message.contains("sample athlete"))
    }

    @Test
    fun `a group created between preview and import is reused, not created twice`() = runTest {
        val preview = valid("$header\nAsha,Rao,2011-04-23,,,,Athletics")
        repository.insertGroup(group("made-meanwhile", "Athletics"))

        val outcome = import(preview.rows).getOrThrow()

        assertTrue(outcome.createdGroups.isEmpty())
        assertEquals(listOf("made-meanwhile"), repository.getAllGroups().first().map { it.id })
        assertEquals(setOf("Asha Rao"), membersOf("made-meanwhile"))
    }

    @Test
    fun `the same athlete twice is refused even with different groups`() = runTest {
        val errs = errors("$header\nAsha,Rao,2011-04-23,,,,A\nAsha,Rao,2011-04-23,,,,B")
        assertEquals(listOf(3), errs.map { it.line })
    }

    @Test
    fun `uploading the same grouped file again changes nothing and says so`() = runTest {
        val file = "$header\nAsha,Rao,2011-04-23,,,,Athletics\nRavi,Kumar,2010-11-02,,,,Athletics"
        import(valid(file).rows).getOrThrow()

        val again = valid(file)
        assertEquals(2, again.alreadyInGroup)
        val outcome = import(again.rows).getOrThrow()

        assertEquals(0, outcome.createdAthletes)
        assertEquals(0, outcome.linkedAthletes)
        assertEquals(2, outcome.alreadyInGroup)
        assertEquals(2, repository.getAllIndividuals().first().size)
        assertEquals(1, repository.getAllGroups().first().size)
        assertEquals(setOf("Asha Rao", "Ravi Kumar"), membersOf(groupNamed("Athletics").id))
    }

    // --- Uploaded from a group's screen ---

    @Test
    fun `upload from a group puts every athlete in that group`() = runTest {
        repository.insertGroup(group("g1", "U14 Kabaddi"))
        repository.insertIndividual(athlete("existing", "Ravi", "Kumar", LocalDate.of(2010, 11, 2)))
        val preview = valid(
            "$sixColumnHeader\nAsha,Rao,2011-04-23,,,\nRavi,Kumar,2010-11-02,,,",
            targetGroupId = "g1",
        )
        assertEquals(listOf("U14 Kabaddi"), preview.existingGroupNames)

        val outcome = import(preview.rows, targetGroupId = "g1").getOrThrow()

        assertEquals(1, outcome.createdAthletes)
        assertEquals(1, outcome.linkedAthletes)
        assertEquals(setOf("Asha Rao", "Ravi Kumar"), membersOf("g1"))
        assertEquals(1, repository.getAllGroups().first().size)
    }

    @Test
    fun `upload from a group accepts a group column that names the same group or is blank`() = runTest {
        repository.insertGroup(group("g1", "U14 Kabaddi"))
        val preview = valid("$header\nAsha,Rao,2011-04-23,,,,u14 kabaddi\nRavi,Kumar,2010-11-02,,,,", targetGroupId = "g1")
        assertEquals(2, preview.rows.size)
    }

    @Test
    fun `upload from a group refuses rows that name another group`() = runTest {
        repository.insertGroup(group("g1", "U14 Kabaddi"))
        val err = errors("$header\nAsha,Rao,2011-04-23,,,,U16 Athletics", targetGroupId = "g1").single()
        assertTrue(err.message.contains("U14 Kabaddi"))
        assertTrue(repository.getAllIndividuals().first().isEmpty())
    }

    @Test
    fun `upload to a sample group or a deleted group is refused`() = runTest {
        repository.insertGroup(group("group_varsity_id", "Varsity Football"))
        assertTrue(errors("$sixColumnHeader\nAsha,Rao,2011-04-23,,,", targetGroupId = "group_varsity_id").single().message.contains("read-only"))
        assertTrue(errors("$sixColumnHeader\nAsha,Rao,2011-04-23,,,", targetGroupId = "gone").single().message.contains("no longer exists"))
    }

    @Test
    fun `an athlete registered between preview and import is linked, not duplicated`() = runTest {
        val preview = valid("$header\nAsha,Rao,2011-04-23,,,,Athletics")
        repository.insertIndividual(athlete("added", "Asha", "Rao", LocalDate.of(2011, 4, 23)))

        val outcome = import(preview.rows).getOrThrow()

        assertEquals(0, outcome.createdAthletes)
        assertEquals(listOf("added"), repository.getAllIndividuals().first().map { it.id })
        assertEquals(setOf("Asha Rao"), membersOf(groupNamed("Athletics").id))
    }

    @Test
    fun `a failed save leaves no groups, athletes or memberships behind`() = runTest {
        val preview = valid("$header\nAsha,Rao,2011-04-23,,,,Athletics\nRavi,Kumar,2010-11-02,,,,Athletics")
        // Force the transaction to fail: a duplicate id in the batch, as a DB constraint would.
        val clashing = preview.rows.map { it }
        val failing = ImportAthletesUseCase(object : com.vamshi.field.domain.repository.PeopleRepository by repository {
            override suspend fun importRoster(
                groups: List<Group>,
                individuals: List<Individual>,
                memberships: List<com.vamshi.field.domain.model.people.GroupMembership>,
            ) = throw IllegalStateException("disk full")
        })

        assertTrue(failing(clashing).isFailure)
        assertTrue(repository.getAllGroups().first().isEmpty())
        assertTrue(repository.getAllIndividuals().first().isEmpty())
    }
}
