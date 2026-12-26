package com.vamshi.field.ui.testing

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CreateEventPrefillTest {

    @Test
    fun `waits until the group has loaded`() {
        assertNull(prefillGroupIdToApply("group_varsity_id", alreadyApplied = false, loadedGroupIds = emptyList()))
        assertEquals(
            "group_varsity_id",
            prefillGroupIdToApply("group_varsity_id", alreadyApplied = false, loadedGroupIds = listOf("group_varsity_id"))
        )
    }

    @Test
    fun `is applied once, so a coach's own pick is never overwritten`() {
        assertNull(prefillGroupIdToApply("group_varsity_id", alreadyApplied = true, loadedGroupIds = listOf("group_varsity_id")))
    }

    @Test
    fun `ignores a group that no longer exists, and no request`() {
        assertNull(prefillGroupIdToApply("deleted_group", alreadyApplied = false, loadedGroupIds = listOf("group_a")))
        assertNull(prefillGroupIdToApply(null, alreadyApplied = false, loadedGroupIds = listOf("group_a")))
    }
}
