package com.vamshi.field.ui.roster

import com.vamshi.field.domain.model.people.AgeBracket
import com.vamshi.field.domain.model.people.BiologicalSex
import com.vamshi.field.domain.model.people.BiologicalSex.FEMALE
import com.vamshi.field.domain.model.people.BiologicalSex.MALE
import com.vamshi.field.domain.model.people.BiologicalSex.UNSPECIFIED
import com.vamshi.field.domain.model.people.Group
import com.vamshi.field.domain.model.people.Individual
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AthleteFiltersTest {

    private val year = 31_557_600_000L

    /** Born half a year past [age] birthdays ago, so currentAge is exactly [age]. */
    private fun athlete(id: String, first: String, last: String, age: Int, sex: BiologicalSex) = Individual(
        id = id,
        firstName = first,
        lastName = last,
        dateOfBirth = System.currentTimeMillis() - age * year - year / 2,
        sex = sex
    )

    private val asha = athlete("a", "Asha", "Rao", 10, FEMALE)      // Childhood
    private val bilal = athlete("b", "Bilal", "Khan", 15, MALE)     // Adolescence
    private val chitra = athlete("c", "Chitra", "Iyer", 40, FEMALE) // Adults 20-40, top edge
    private val dev = athlete("d", "Dev", "Shah", 41, MALE)         // Adults 41-62, bottom edge
    private val esha = athlete("e", "esha", "Arora", 70, UNSPECIFIED) // Older adults, lower-case name
    private val all = listOf(dev, asha, esha, chitra, bilal)

    private val u12 = Group("g1", "U12 Football", null, null, null)
    private val seniors = Group("g2", "Senior Fitness", null, null, null)
    private val groups = mapOf(
        asha.id to listOf(u12),
        bilal.id to listOf(u12, seniors),
        esha.id to listOf(seniors)
    )

    private fun run(filters: AthleteFilters = AthleteFilters(), query: String = "") =
        filterAndSortAthletes(all, query, filters, groups).map { it.id }

    @Test
    fun `no filters keeps everyone, sorted by first name ignoring case`() {
        assertEquals(listOf("a", "b", "c", "d", "e"), run())
    }

    @Test
    fun `sexes within the facet are OR'd`() {
        assertEquals(listOf("a", "c"), run(AthleteFilters(sexes = setOf(FEMALE))))
        assertEquals(listOf("a", "b", "c", "d"), run(AthleteFilters(sexes = setOf(FEMALE, MALE))))
    }

    @Test
    fun `selecting every sex is the same as selecting none`() {
        assertEquals(run(), run(AthleteFilters(sexes = BiologicalSex.entries.toSet())))
    }

    @Test
    fun `age brackets are OR'd and split adults at 40 and 41`() {
        assertEquals(listOf("c"), run(AthleteFilters(ageBrackets = setOf(AgeBracket.YOUNG_ADULT))))
        assertEquals(listOf("d"), run(AthleteFilters(ageBrackets = setOf(AgeBracket.MIDDLE_ADULT))))
        assertEquals(
            listOf("a", "b"),
            run(AthleteFilters(ageBrackets = setOf(AgeBracket.CHILDHOOD, AgeBracket.ADOLESCENCE)))
        )
    }

    @Test
    fun `groups are OR'd by membership`() {
        assertEquals(listOf("a", "b"), run(AthleteFilters(groupIds = setOf("g1"))))
        assertEquals(listOf("a", "b", "e"), run(AthleteFilters(groupIds = setOf("g1", "g2"))))
    }

    @Test
    fun `an athlete whose groups haven't loaded doesn't match a group filter`() {
        assertEquals(listOf<String>(), filterAndSortAthletes(listOf(dev), "", AthleteFilters(groupIds = setOf("g1")), groups).map { it.id })
    }

    @Test
    fun `facets are AND'd together`() {
        val filters = AthleteFilters(
            sexes = setOf(MALE),
            groupIds = setOf("g1"),
            ageBrackets = setOf(AgeBracket.ADOLESCENCE, AgeBracket.MIDDLE_ADULT)
        )
        assertEquals(listOf("b"), run(filters))
    }

    @Test
    fun `search combines with filters`() {
        assertEquals(listOf("b"), run(AthleteFilters(groupIds = setOf("g1")), query = "kha"))
        assertEquals(listOf<String>(), run(AthleteFilters(sexes = setOf(FEMALE)), query = "kha"))
        // Last names match too, and surrounding spaces are ignored.
        assertEquals(listOf("e"), run(query = " aror "))
    }

    @Test
    fun `sort by last name`() {
        assertEquals(listOf("e", "c", "b", "a", "d"), run(AthleteFilters(sortOrder = AthleteSortOrder.LAST_NAME_ASC)))
    }

    @Test
    fun `sort by age both ways`() {
        assertEquals(listOf("a", "b", "c", "d", "e"), run(AthleteFilters(sortOrder = AthleteSortOrder.AGE_YOUNGEST)))
        assertEquals(listOf("e", "d", "c", "b", "a"), run(AthleteFilters(sortOrder = AthleteSortOrder.AGE_OLDEST)))
    }

    @Test
    fun `equal ages fall back to first name`() {
        val twinB = athlete("t2", "Bina", "Rao", 12, FEMALE)
        val twinA = athlete("t1", "Anu", "Rao", 12, FEMALE)
        val sorted = filterAndSortAthletes(
            listOf(twinB, twinA), "", AthleteFilters(sortOrder = AthleteSortOrder.AGE_OLDEST), emptyMap()
        )
        assertEquals(listOf("t1", "t2"), sorted.map { it.id })
    }

    @Test
    fun `count agrees with the list`() {
        val filters = AthleteFilters(sexes = setOf(FEMALE), groupIds = setOf("g1", "g2"))
        assertEquals(run(filters, "a").size, countMatchingAthletes(all, "a", filters, groups))
    }

    @Test
    fun `active count covers filter facets, not sort`() {
        assertEquals(0, AthleteFilters(sortOrder = AthleteSortOrder.AGE_OLDEST).activeFilterCount)
        val filters = AthleteFilters(sexes = setOf(MALE, FEMALE), groupIds = setOf("g1"))
        assertEquals(2, filters.activeFilterCount)
        assertTrue(filters.hasActiveFilters)
    }

    @Test
    fun `clearing filters keeps the sort, and resetting returns to default`() {
        val filters = AthleteFilters(
            sexes = setOf(MALE),
            ageBrackets = setOf(AgeBracket.CHILDHOOD),
            groupIds = setOf("g1"),
            sortOrder = AthleteSortOrder.LAST_NAME_ASC
        )
        val cleared = filters.withoutFilters()
        assertFalse(cleared.hasActiveFilters)
        assertEquals(AthleteSortOrder.LAST_NAME_ASC, cleared.sortOrder)
        assertFalse(cleared.isDefault)
        assertTrue(AthleteFilters().isDefault)
        assertEquals(5, run(cleared).size)
    }

    @Test
    fun `age labels use an en dash without changing the bracket`() {
        assertEquals("Adults 41–62", AgeBracket.MIDDLE_ADULT.filterLabel)
        assertEquals("Older Adults 63+", AgeBracket.OLDER_ADULT.filterLabel)
        assertEquals(41, AgeBracket.MIDDLE_ADULT.minAge)
    }
}
