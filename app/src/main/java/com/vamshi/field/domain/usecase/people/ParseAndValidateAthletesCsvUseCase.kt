package com.vamshi.field.domain.usecase.people

import com.vamshi.field.domain.model.demo.DemoDataIds
import com.vamshi.field.domain.model.demo.SampleDataLockedException
import com.vamshi.field.domain.model.people.csv.AthleteCsvValidation
import com.vamshi.field.domain.model.people.csv.AthleteCsvValidator
import com.vamshi.field.domain.model.people.csv.AthleteDuplicateKey
import com.vamshi.field.domain.model.people.csv.CsvRowError
import com.vamshi.field.domain.model.people.csv.ImportGroups
import com.vamshi.field.domain.repository.PeopleRepository
import kotlinx.coroutines.flow.first
import java.time.LocalDate
import javax.inject.Inject

/**
 * Reads an athlete CSV and checks all of it — headers, every row, duplicates inside the file and
 * against the roster, and the groups it names. All-or-nothing: the result is either every athlete
 * or every error.
 *
 * With [targetGroupId] (an upload from a group's screen) every athlete goes into that group.
 */
class ParseAndValidateAthletesCsvUseCase @Inject constructor(
    private val repository: PeopleRepository,
) {
    suspend operator fun invoke(
        text: String,
        today: LocalDate = LocalDate.now(),
        targetGroupId: String? = null,
    ): AthleteCsvValidation {
        val targetGroup = targetGroupId?.let { id ->
            val group = repository.getGroupById(id)
                ?: return invalid("This group no longer exists. Go back and pick another one.")
            if (DemoDataIds.isSampleGroup(group.id)) return invalid(SampleDataLockedException().message.orEmpty())
            group
        }
        val existing = repository.getAllIndividuals().first()
            .associate { AthleteDuplicateKey.of(it) to it.id }

        val result = AthleteCsvValidator.validate(text, existing, today, targetGroup?.name)
        if (result !is AthleteCsvValidation.Valid) return result
        if (targetGroup != null) {
            return result.copy(
                existingGroupNames = listOf(targetGroup.name),
                alreadyInGroup = countAlreadyIn(result.rows) { targetGroup.id },
            )
        }

        val usages = result.rows.mapNotNull { row -> row.groupName?.let { row.line to it } }
        if (usages.isEmpty()) return result
        val groups = ImportGroups.resolve(usages, repository.getAllGroups().first())
        if (groups.errors.isNotEmpty()) return AthleteCsvValidation.Invalid(groups.errors)
        return result.copy(
            newGroupNames = groups.toCreate.values.toList(),
            existingGroupNames = groups.existing.values.map { it.name }.distinct(),
            alreadyInGroup = countAlreadyIn(result.rows) { row ->
                row.groupName?.let { groups.existing[ImportGroups.key(it)]?.id }
            },
        )
    }

    /** Rows naming an existing athlete who is already in the (existing) group the row names. */
    private suspend fun countAlreadyIn(
        rows: List<com.vamshi.field.domain.model.people.csv.AthleteImportRow>,
        groupIdOf: (com.vamshi.field.domain.model.people.csv.AthleteImportRow) -> String?,
    ): Int {
        val members = mutableMapOf<String, Set<String>>()
        return rows.count { row ->
            val athleteId = row.existingAthleteId ?: return@count false
            val groupId = groupIdOf(row) ?: return@count false
            athleteId in members.getOrPut(groupId) {
                repository.getIndividualsInGroup(groupId).first().mapTo(HashSet()) { it.id }
            }
        }
    }

    private fun invalid(message: String) = AthleteCsvValidation.Invalid(listOf(CsvRowError(null, message)))
}
