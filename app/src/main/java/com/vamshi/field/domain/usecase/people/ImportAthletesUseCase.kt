package com.vamshi.field.domain.usecase.people

import com.vamshi.field.domain.model.demo.DemoDataIds
import com.vamshi.field.domain.model.demo.SampleDataLockedException
import com.vamshi.field.domain.model.people.Group
import com.vamshi.field.domain.model.people.GroupMembership
import com.vamshi.field.domain.model.people.Individual
import com.vamshi.field.domain.model.people.csv.AthleteDuplicateKey
import com.vamshi.field.domain.model.people.csv.AthleteImportRow
import com.vamshi.field.domain.model.people.csv.ImportGroups
import com.vamshi.field.domain.repository.PeopleRepository
import kotlinx.coroutines.flow.first
import java.util.UUID
import javax.inject.Inject
import kotlin.coroutines.cancellation.CancellationException

/** What a CSV import saved. */
data class AthleteImportOutcome(
    /** New athletes added to the roster. */
    val createdAthletes: Int,
    /** Athletes already on the roster that the file added to a group. */
    val linkedAthletes: Int,
    /** Rows whose athlete was already in that group: nothing to change. */
    val alreadyInGroup: Int = 0,
    /** Names of the groups the import created. */
    val createdGroups: List<String>,
    /** Names of the existing groups that received athletes. */
    val existingGroups: List<String>,
)

/**
 * Saves the athletes from a validated CSV, their groups and their group memberships in one
 * transaction.
 *
 * The roster and the groups are read again here rather than trusted from the preview: athletes or
 * groups can be added between the preview and the tap on Import, and a stale check would let a
 * duplicate athlete or a second group of the same name through.
 *
 * With [targetGroupId] (an upload from a group's screen) every athlete goes into that group.
 */
class ImportAthletesUseCase @Inject constructor(
    private val repository: PeopleRepository,
) {
    suspend operator fun invoke(
        rows: List<AthleteImportRow>,
        targetGroupId: String? = null,
    ): Result<AthleteImportOutcome> {
        if (rows.isEmpty()) return Result.failure(IllegalArgumentException("There are no athletes to import"))

        val keys = rows.map { AthleteDuplicateKey.of(it) }
        if (keys.toSet().size != keys.size) {
            return Result.failure(IllegalArgumentException("The file lists the same athlete twice"))
        }

        val targetGroup = targetGroupId?.let { id ->
            val group = repository.getGroupById(id)
                ?: return Result.failure(IllegalStateException("This group no longer exists. Nothing was imported."))
            if (DemoDataIds.isSampleGroup(group.id)) return Result.failure(SampleDataLockedException())
            group
        }

        // Fresh roster: the key decides whether a row is a new athlete or an existing one.
        val existing = repository.getAllIndividuals().first().associate { AthleteDuplicateKey.of(it) to it.id }

        // Groups: the target group, or each name in the file matched against the saved groups.
        val groupIdByKey = mutableMapOf<String, String>()
        val newGroups = mutableListOf<Group>()
        val existingGroupNames = mutableListOf<String>()
        if (targetGroup != null) {
            existingGroupNames += targetGroup.name
        } else {
            val usages = rows.mapNotNull { row -> row.groupName?.let { row.line to it } }
            if (usages.isNotEmpty()) {
                val resolution = ImportGroups.resolve(usages, repository.getAllGroups().first())
                resolution.errors.firstOrNull()?.let { return Result.failure(IllegalStateException(it.message)) }
                resolution.existing.forEach { (key, group) ->
                    groupIdByKey[key] = group.id
                    existingGroupNames += group.name
                }
                resolution.toCreate.forEach { (key, name) ->
                    val group = Group(id = UUID.randomUUID().toString(), name = name, location = null, cycle = null, category = null)
                    groupIdByKey[key] = group.id
                    newGroups += group
                }
            }
        }
        fun groupIdFor(row: AthleteImportRow): String? =
            targetGroup?.id ?: row.groupName?.let { groupIdByKey[ImportGroups.key(it)] }

        // Who is already in each existing group, so a re-upload adds nothing and says so.
        val existingGroupIds = targetGroup?.let { listOf(it.id) } ?: groupIdByKey.values.filter { id -> newGroups.none { it.id == id } }
        val currentMembers = existingGroupIds.associateWith { id ->
            repository.getIndividualsInGroup(id).first().mapTo(HashSet()) { it.id }
        }

        val individuals = mutableListOf<Individual>()
        val memberships = mutableListOf<GroupMembership>()
        var linked = 0
        var alreadyInGroup = 0
        for (row in rows) {
            val groupId = groupIdFor(row)
            val existingId = existing[AthleteDuplicateKey.of(row)]
            val athleteId = when {
                existingId == null -> UUID.randomUUID().toString().also { id ->
                    individuals += Individual(
                        id = id,
                        firstName = row.firstName,
                        lastName = row.lastName,
                        dateOfBirth = row.dateOfBirthMillis,
                        sex = row.sex,
                        email = row.email,
                        medicalAlert = row.medicalAlert,
                    )
                }
                groupId == null -> return Result.failure(
                    IllegalStateException("${row.firstName} ${row.lastName} is already on your roster. Pick the file again to re-check it.")
                )
                DemoDataIds.isSampleAthlete(existingId) -> return Result.failure(SampleDataLockedException())
                currentMembers[groupId]?.contains(existingId) == true -> {
                    alreadyInGroup++
                    continue
                }
                else -> existingId.also { linked++ }
            }
            if (groupId != null) memberships += GroupMembership(groupId, athleteId)
        }

        if (newGroups.isEmpty() && individuals.isEmpty() && memberships.isEmpty()) {
            return Result.success(AthleteImportOutcome(0, 0, alreadyInGroup, emptyList(), existingGroupNames))
        }
        return try {
            repository.importRoster(newGroups, individuals, memberships)
            Result.success(
                AthleteImportOutcome(
                    createdAthletes = individuals.size,
                    linkedAthletes = linked,
                    alreadyInGroup = alreadyInGroup,
                    createdGroups = newGroups.map { it.name },
                    existingGroups = existingGroupNames,
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
