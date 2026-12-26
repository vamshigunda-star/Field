package com.vamshi.field.domain.model.people.csv

import com.vamshi.field.domain.model.demo.DemoDataIds
import com.vamshi.field.domain.model.people.Group
import java.util.Locale

/**
 * Matches the group names in an athlete CSV to the coach's groups. Names compare trimmed,
 * case-insensitively, with inner spaces collapsed, so "U14  kabaddi" in a file finds the saved
 * "U14 Kabaddi" instead of creating a second group.
 */
object ImportGroups {

    fun key(name: String): String = name.trim().replace(WHITESPACE, " ").lowercase(Locale.ROOT)

    /** How a file's group names map onto the existing groups. */
    data class Resolution(
        /** Name key → the existing group rows with that name go into. */
        val existing: Map<String, Group>,
        /** Name key → the name to create the group with (the file's first spelling). */
        val toCreate: Map<String, String>,
        val errors: List<CsvRowError>,
    )

    /**
     * [usages] are (line, group name as typed) for every row that names a group. A name can't be
     * used when two of the coach's groups already share it (the rows couldn't be placed
     * unambiguously) or when it is a sample group (sample data is read-only).
     */
    fun resolve(usages: List<Pair<Int, String>>, existingGroups: List<Group>): Resolution {
        val byKey = existingGroups.groupBy { key(it.name) }
        val existing = mutableMapOf<String, Group>()
        val toCreate = linkedMapOf<String, String>()
        val errors = mutableListOf<CsvRowError>()
        val reported = mutableSetOf<String>()

        for ((line, name) in usages) {
            val k = key(name)
            val matches = byKey[k].orEmpty()
            when {
                matches.isEmpty() -> toCreate.putIfAbsent(k, name.trim().replace(WHITESPACE, " "))
                matches.size > 1 -> if (reported.add(k)) {
                    errors += CsvRowError(
                        line,
                        "You have ${matches.size} groups called \"${matches.first().name}\", so the athletes can't be placed. Rename one of them first.",
                    )
                }
                DemoDataIds.isSampleGroup(matches.single().id) -> if (reported.add(k)) {
                    errors += CsvRowError(
                        line,
                        "\"${matches.single().name}\" is a sample group and can't take your athletes. Use a different group name.",
                    )
                }
                else -> existing[k] = matches.single()
            }
        }
        return Resolution(existing, toCreate, errors)
    }

    private val WHITESPACE = Regex("\\s+")
}
