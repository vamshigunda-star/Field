package com.vamshi.field.domain.model.demo

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DemoDataIdsTest {

    @Test
    fun ids_coverTheSeededSampleRows() {
        assertEquals(setOf("sample_group_avengers", "sample_group_guardians"), SampleDataset.groupIds)
        assertEquals(20, SampleDataset.athleteIds.size)
        assertEquals(9, SampleDataset.eventIds.size)
        assertTrue(DemoDataIds.GROUPS.containsAll(SampleDataset.groupIds))
        assertTrue(DemoDataIds.ATHLETES.containsAll(SampleDataset.athleteIds))
        assertTrue(DemoDataIds.EVENTS.containsAll(SampleDataset.eventIds))
    }

    @Test
    fun legacyIds_stayRecognisedAsSample() {
        // A backup taken before sample data v2 restores these; they must stay hidden and locked
        // until SampleDataSeeder replaces them.
        assertEquals(setOf("group_varsity_id", "group_junior_id"), DemoDataIds.LEGACY_GROUPS)
        assertTrue(DemoDataIds.GROUPS.containsAll(DemoDataIds.LEGACY_GROUPS))
        assertTrue(DemoDataIds.ATHLETES.containsAll(DemoDataIds.LEGACY_ATHLETES))
        assertTrue("event_benchmark_0" in DemoDataIds.EVENTS)
        assertTrue("event_benchmark_9" in DemoDataIds.EVENTS)
        assertFalse("event_benchmark_10" in DemoDataIds.EVENTS)
    }

    @Test
    fun sampleGroupAthleteAndPreloadedEvent() {
        assertTrue(DemoDataIds.isSampleGroup("group_varsity_id"))
        assertFalse(DemoDataIds.isSampleGroup("my_group"))
        assertFalse(DemoDataIds.isSampleGroup(null))
        assertTrue(DemoDataIds.isSampleAthlete("athlete_sarah"))
        assertFalse(DemoDataIds.isSampleAthlete("real_athlete"))
        assertTrue(DemoDataIds.isPreloadedEvent("event_benchmark_3"))
        assertFalse(DemoDataIds.isPreloadedEvent("practice_event"))
    }

    @Test
    fun sampleEvent_benchmarkDemoGroupAndSoloDemo_areSample() {
        assertTrue("benchmark", DemoDataIds.isSampleEvent("event_benchmark_0", "group_varsity_id", emptyList()))
        assertTrue("practice on a sample group", DemoDataIds.isSampleEvent("e1", "group_junior_id", emptyList()))
        assertTrue("solo on a sample athlete", DemoDataIds.isSampleEvent("e2", null, listOf("athlete_alex")))
    }

    @Test
    fun sampleEvent_realAndEmptySoloEvents_areReal() {
        assertFalse("real group", DemoDataIds.isSampleEvent("e1", "my_group", listOf("athlete_alex")))
        assertFalse("solo, real athlete", DemoDataIds.isSampleEvent("e2", null, listOf("real_athlete")))
        assertFalse("solo, mixed", DemoDataIds.isSampleEvent("e3", null, listOf("athlete_alex", "real_athlete")))
        assertFalse("empty solo draft stays visible", DemoDataIds.isSampleEvent("e4", null, emptyList()))
    }

    @Test
    fun sampleResult_bySampleEventOrSampleAthlete() {
        val sampleEvents = setOf("practice_on_varsity")
        assertTrue(DemoDataIds.isSampleResult("practice_on_varsity", "real_athlete", sampleEvents))
        assertTrue(DemoDataIds.isSampleResult("real_event", "athlete_john", sampleEvents))
        assertFalse(DemoDataIds.isSampleResult("real_event", "real_athlete", sampleEvents))
    }

    @Test
    fun rosterChanges_addsAreLockedWheneverSamplesAreInvolved() {
        assertTrue("real into sample", DemoDataIds.isMixedRosterChange("group_varsity_id", "real_athlete"))
        assertTrue("sample into real", DemoDataIds.isMixedRosterChange("my_group", "athlete_alex"))
        assertTrue("sample into sample", DemoDataIds.isMixedRosterChange("group_junior_id", "athlete_alex"))
        assertFalse("real into real", DemoDataIds.isMixedRosterChange("my_group", "real_athlete"))
    }

    @Test
    fun rosterChanges_onlyTheShippedSquadsLockRemoval() {
        assertTrue(DemoDataIds.isLockedMembershipRemoval("group_varsity_id", "athlete_alex"))
        // Removing these separates real and sample rosters, so it stays allowed.
        assertFalse(DemoDataIds.isLockedMembershipRemoval("group_varsity_id", "real_athlete"))
        assertFalse(DemoDataIds.isLockedMembershipRemoval("my_group", "athlete_alex"))
        assertFalse(DemoDataIds.isLockedMembershipRemoval("my_group", "real_athlete"))
    }

    @Test
    fun lockedException_carriesTheReadOnlyMessage() {
        assertEquals(DemoDataIds.READ_ONLY_MESSAGE, SampleDataLockedException().message)
    }
}
