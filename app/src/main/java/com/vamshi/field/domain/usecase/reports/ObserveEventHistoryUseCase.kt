package com.vamshi.field.domain.usecase.reports

import com.vamshi.field.domain.repository.PeopleRepository
import com.vamshi.field.domain.model.demo.DemoDataIds
import com.vamshi.field.domain.repository.TestingRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import javax.inject.Inject

/**
 * One past or ongoing testing event, as the History list shows it.
 *
 * A group event has [groupId] and opens the session report. An individual or quick-test event
 * has no group; [soloAthleteId] is its one athlete (null if nothing was recorded), and it opens
 * that athlete's dashboard for the session.
 */
data class EventHistoryItem(
    val eventId: String,
    val name: String,
    val date: Long,
    val groupId: String?,
    val groupName: String?,
    /** Distinct athletes with at least one result in this event. */
    val athletesLogged: Int,
    /** Athletes currently in the group; 0 for events without a group. */
    val groupSize: Int,
    val soloAthleteId: String?,
    val soloAthleteName: String?,
    /** Practice on the preloaded sample data ([DemoDataIds.isSampleEvent]). */
    val isSample: Boolean = false
) {
    val isGroupEvent: Boolean get() = groupId != null
    /** A group event with athletes still to log. */
    val isIncomplete: Boolean get() = groupId != null && groupSize > 0 && athletesLogged < groupSize
}

/** Every event, newest first, for the History screen. */
class ObserveEventHistoryUseCase @Inject constructor(
    private val testingRepository: TestingRepository,
    private val peopleRepository: PeopleRepository
) {
    operator fun invoke(): Flow<List<EventHistoryItem>> = combine(
        testingRepository.getAllEvents(),
        testingRepository.getAllResults(),
        peopleRepository.getAllGroups(),
        peopleRepository.getGroupAthleteCounts(),
        peopleRepository.getAllIndividuals()
    ) { events, results, groups, groupCounts, people ->
        val groupNames = groups.associate { it.id to it.name }
        val names = people.associate { it.id to it.fullName }
        val athletesByEvent = results.groupBy({ it.eventId }, { it.individualId })
            .mapValues { (_, ids) -> ids.distinct() }
        events.sortedByDescending { it.date }.map { event ->
            val logged = athletesByEvent[event.id].orEmpty()
            val solo = if (event.groupId == null) logged.firstOrNull() else null
            EventHistoryItem(
                eventId = event.id,
                name = event.name,
                date = event.date,
                groupId = event.groupId,
                groupName = event.groupId?.let { groupNames[it] },
                athletesLogged = logged.size,
                groupSize = event.groupId?.let { groupCounts[it] } ?: 0,
                soloAthleteId = solo,
                soloAthleteName = solo?.let { names[it] },
                isSample = DemoDataIds.isSampleEvent(event.id, event.groupId, logged)
            )
        }
    }
}
