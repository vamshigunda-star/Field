package com.vamshi.field.ui.roster

import com.vamshi.field.domain.model.people.AgeBracket
import com.vamshi.field.domain.model.people.BiologicalSex
import com.vamshi.field.domain.model.people.Group
import com.vamshi.field.domain.model.people.Individual

enum class AthleteSortOrder(val label: String) {
    FIRST_NAME_ASC("First Name (A–Z)"),
    LAST_NAME_ASC("Last Name (A–Z)"),
    AGE_YOUNGEST("Age (Youngest first)"),
    AGE_OLDEST("Age (Oldest first)")
}

/**
 * The roster's filter and sort choices. Within a facet the choices are OR'd ("Male or Female"),
 * across facets AND'd ("Female and in U16 Athletics"). An empty facet doesn't filter.
 *
 * One value rather than loose fields so the Filters sheet can edit a copy (the draft) and commit
 * it whole, and so the draft's "Show N athletes" and the list run the same code.
 */
data class AthleteFilters(
    val sexes: Set<BiologicalSex> = emptySet(),
    val ageBrackets: Set<AgeBracket> = emptySet(),
    val groupIds: Set<String> = emptySet(),
    val sortOrder: AthleteSortOrder = AthleteSortOrder.FIRST_NAME_ASC
) {
    /** Facets narrowing the list. Sort isn't one: it never hides an athlete. */
    val activeFilterCount: Int
        get() = listOf(sexes, ageBrackets, groupIds).count { it.isNotEmpty() }

    val hasActiveFilters: Boolean get() = activeFilterCount > 0

    val isDefault: Boolean get() = this == AthleteFilters()

    /** Drops every filter but keeps the sort, which the applied-filter row doesn't show. */
    fun withoutFilters(): AthleteFilters = AthleteFilters(sortOrder = sortOrder)
}

/** Display text for a sex chip. Field records biological sex for norm lookup, nothing more. */
val BiologicalSex.filterLabel: String
    get() = when (this) {
        BiologicalSex.MALE -> "Male"
        BiologicalSex.FEMALE -> "Female"
        BiologicalSex.UNSPECIFIED -> "Unspecified"
    }

/** "Childhood 5–12": the bracket's own label with an en dash for the range. */
val AgeBracket.filterLabel: String
    get() = label.replace('-', '–')

private fun matches(
    athlete: Individual,
    age: Int,
    query: String,
    filters: AthleteFilters,
    athleteGroups: Map<String, List<Group>>
): Boolean {
    if (query.isNotBlank() &&
        !athlete.firstName.contains(query, ignoreCase = true) &&
        !athlete.lastName.contains(query, ignoreCase = true)
    ) return false
    if (filters.sexes.isNotEmpty() && athlete.sex !in filters.sexes) return false
    if (filters.ageBrackets.isNotEmpty() && filters.ageBrackets.none { age in it }) return false
    if (filters.groupIds.isNotEmpty() &&
        athleteGroups[athlete.id].orEmpty().none { it.id in filters.groupIds }
    ) return false
    return true
}

/**
 * The roster list: search, then filters, then sort. The single implementation behind both the
 * list and the Filters sheet's count, so the number on the button is the number you get.
 *
 * Age is [Individual.currentAge] (whole years), read once per athlete.
 */
fun filterAndSortAthletes(
    athletes: List<Individual>,
    query: String,
    filters: AthleteFilters,
    athleteGroups: Map<String, List<Group>>
): List<Individual> {
    val trimmed = query.trim()
    val aged = athletes
        .map { it to it.currentAge }
        .filter { (athlete, age) -> matches(athlete, age, trimmed, filters, athleteGroups) }

    val byFirst = compareBy<Pair<Individual, Int>, String>(String.CASE_INSENSITIVE_ORDER) { it.first.firstName }
        .thenBy(String.CASE_INSENSITIVE_ORDER) { it.first.lastName }
    val byLast = compareBy<Pair<Individual, Int>, String>(String.CASE_INSENSITIVE_ORDER) { it.first.lastName }
        .thenBy(String.CASE_INSENSITIVE_ORDER) { it.first.firstName }
    val comparator = when (filters.sortOrder) {
        AthleteSortOrder.FIRST_NAME_ASC -> byFirst
        AthleteSortOrder.LAST_NAME_ASC -> byLast
        AthleteSortOrder.AGE_YOUNGEST -> compareBy<Pair<Individual, Int>> { it.second }.then(byFirst)
        AthleteSortOrder.AGE_OLDEST -> compareByDescending<Pair<Individual, Int>> { it.second }.then(byFirst)
    }.thenBy { it.first.id }

    return aged.sortedWith(comparator).map { it.first }
}

/** How many athletes [filters] would show, without sorting them. */
fun countMatchingAthletes(
    athletes: List<Individual>,
    query: String,
    filters: AthleteFilters,
    athleteGroups: Map<String, List<Group>>
): Int {
    val trimmed = query.trim()
    return athletes.count { matches(it, it.currentAge, trimmed, filters, athleteGroups) }
}
