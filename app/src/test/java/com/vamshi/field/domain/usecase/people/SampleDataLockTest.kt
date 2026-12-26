package com.vamshi.field.domain.usecase.people

import com.vamshi.field.domain.model.demo.SampleDataLockedException
import com.vamshi.field.domain.model.people.BiologicalSex
import com.vamshi.field.domain.model.people.Group
import com.vamshi.field.domain.model.people.Individual
import com.vamshi.field.domain.usecase.testing.FakePeopleRepository
import com.vamshi.field.domain.usecase.testing.FakeTestingRepository
import com.vamshi.field.domain.usecase.testing.DiscardEmptyEventUseCase
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/** The read-only lock at the use-case layer, over the in-memory fakes. */
class SampleDataLockTest {

    private val people = FakePeopleRepository()
    private val roster = ManageRosterUseCase(people)

    private fun athlete(id: String) = Individual(id, id, "Test", 0L, BiologicalSex.MALE)
    private fun group(id: String) = Group(id, id, null, null, null)

    private val varsity = group("group_varsity_id")
    private val realGroup = group("my_group")
    private val alex = athlete("athlete_alex")
    private val realAthlete = athlete("real_athlete")

    private suspend fun assertLocked(block: suspend () -> Unit) {
        try {
            block()
            fail("expected SampleDataLockedException")
        } catch (_: SampleDataLockedException) {
        }
    }

    @Test
    fun addingRealAthleteToSampleGroup_isRefused() = runTest {
        people.givenGroupWithAthletes(varsity, listOf(alex))
        people.givenGroupWithAthletes(realGroup, listOf(realAthlete))

        assertLocked { roster.addStudentToGroup(varsity.id, realAthlete.id) }
        assertEquals(listOf(alex.id), people.getIndividualsInGroup(varsity.id).first().map { it.id })
    }

    @Test
    fun addingSampleAthleteToRealGroup_isRefused() = runTest {
        people.givenGroupWithAthletes(varsity, listOf(alex))
        people.givenGroupWithAthletes(realGroup, listOf(realAthlete))

        assertLocked { roster.addStudentToGroup(realGroup.id, alex.id) }
        assertEquals(listOf(realAthlete.id), people.getIndividualsInGroup(realGroup.id).first().map { it.id })
    }

    @Test
    fun removingSampleAthleteFromSampleGroup_isRefused() = runTest {
        people.givenGroupWithAthletes(varsity, listOf(alex))

        assertLocked { roster.removeStudentFromGroup(varsity.id, alex.id) }
        assertEquals(listOf(alex.id), people.getIndividualsInGroup(varsity.id).first().map { it.id })
    }

    @Test
    fun realRosterChanges_stillWork() = runTest {
        people.givenGroupWithAthletes(realGroup, emptyList())
        people.givenGroupWithAthletes(group("other"), listOf(realAthlete))

        roster.addStudentToGroup(realGroup.id, realAthlete.id)
        assertEquals(listOf(realAthlete.id), people.getIndividualsInGroup(realGroup.id).first().map { it.id })
        roster.removeStudentFromGroup(realGroup.id, realAthlete.id)
        assertTrue(people.getIndividualsInGroup(realGroup.id).first().isEmpty())
    }

    @Test
    fun untanglingAnOldMix_isAllowed() = runTest {
        // A real athlete added to a sample squad before the lock existed can be taken out again.
        people.givenGroupWithAthletes(varsity, listOf(alex, realAthlete))

        roster.removeStudentFromGroup(varsity.id, realAthlete.id)
        assertEquals(listOf(alex.id), people.getIndividualsInGroup(varsity.id).first().map { it.id })
    }

    @Test
    fun deletingSampleGroup_failsWithTheLock_andKeepsIt() = runTest {
        people.givenGroupWithAthletes(varsity, listOf(alex))

        val result = DeleteGroupUseCase(people)(varsity)
        assertTrue(result.exceptionOrNull() is SampleDataLockedException)
        assertEquals(listOf(varsity.id), people.getAllGroups().first().map { it.id })
    }

    @Test
    fun deletingRealGroup_succeeds() = runTest {
        people.givenGroupWithAthletes(realGroup, listOf(realAthlete))

        assertTrue(DeleteGroupUseCase(people)(realGroup).isSuccess)
        assertTrue(people.getAllGroups().first().isEmpty())
    }

    @Test
    fun discardingAnEmptiedBenchmarkEvent_keepsIt() = runTest {
        // Clearing every practice score from a benchmark event and leaving the grid must not try
        // to delete it (the repository would refuse, and the grid would log a failure).
        val discarded = DiscardEmptyEventUseCase(FakeTestingRepository())("event_benchmark_4")
        assertFalse(discarded)
    }
}
