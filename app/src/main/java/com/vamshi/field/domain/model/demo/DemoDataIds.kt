package com.vamshi.field.domain.model.demo

/**
 * The preloaded sample records, by their fixed primary keys (seeded by `SeedDataManager` and
 * `tools/build_prepackaged_db.py`). The one place that decides what counts as sample data: the
 * Show sample data toggle hides it, and the read-only lock refuses to change it.
 *
 * Sample data stays practice-friendly: coaches may record scores in the benchmark events, start
 * new events on a sample group, run a Quick Test on a sample athlete, and delete those practice
 * events again. What they can't do is change the samples themselves or mix them with real rosters.
 */
object DemoDataIds {
    val GROUPS: Set<String> = setOf("group_varsity_id", "group_junior_id")

    val ATHLETES: Set<String> = setOf(
        "athlete_alex", "athlete_sarah", "athlete_marcus", "athlete_lara", "athlete_john"
    )

    val EVENTS: Set<String> = (0 until 10).mapTo(linkedSetOf()) { "event_benchmark_$it" }

    const val READ_ONLY_MESSAGE = "Sample data is read-only. Create your own group or hide sample data in Settings."

    fun isSampleGroup(groupId: String?): Boolean = groupId != null && groupId in GROUPS

    fun isSampleAthlete(athleteId: String): Boolean = athleteId in ATHLETES

    /** One of the ten shipped benchmark events. These can't be deleted; their scores can change. */
    fun isPreloadedEvent(eventId: String): Boolean = eventId in EVENTS

    /**
     * Whether an event is practice on sample data, and so hidden with it: a benchmark event, any
     * event on a sample group, or a solo event (Quick / Individual Test) whose results are all
     * for sample athletes. A solo event with no results yet is a real draft and stays visible.
     */
    fun isSampleEvent(eventId: String, groupId: String?, eventResultAthleteIds: Collection<String>): Boolean =
        eventId in EVENTS ||
            (groupId != null && groupId in GROUPS) ||
            (groupId == null && eventResultAthleteIds.isNotEmpty() && eventResultAthleteIds.all { it in ATHLETES })

    fun isSampleResult(eventId: String, individualId: String, sampleEventIds: Set<String>): Boolean =
        eventId in sampleEventIds || individualId in ATHLETES

    /** Adding to a group: refused whenever a sample group or a sample athlete is involved. */
    fun isMixedRosterChange(groupId: String, individualId: String): Boolean =
        groupId in GROUPS || individualId in ATHLETES

    /**
     * Removing from a group: refused only for a sample athlete in a sample group (the shipped
     * squads). Taking a real athlete out of a sample group, or a sample athlete out of a real
     * group, separates the two rosters, so it stays allowed.
     */
    fun isLockedMembershipRemoval(groupId: String, individualId: String): Boolean =
        groupId in GROUPS && individualId in ATHLETES
}

/** Thrown when a write would change preloaded sample data. Its message is shown to the coach. */
class SampleDataLockedException(message: String = DemoDataIds.READ_ONLY_MESSAGE) : IllegalStateException(message)
