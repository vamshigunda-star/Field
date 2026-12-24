package com.vamshi.field.ui.testing

import com.vamshi.field.ui.navigation.Screen
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CreateEventRequestedTestsTest {

    private val catalog = setOf("pacer", "grip", "sit_reach")

    @Test
    fun `waits while the catalog is still empty`() {
        assertNull(requestedTestSelection(setOf("pacer"), emptySet()))
    }

    @Test
    fun `keeps known tests and drops unknown ones`() {
        assertEquals(setOf("pacer", "grip"), requestedTestSelection(setOf("pacer", "deleted_custom", "grip"), catalog))
    }

    @Test
    fun `pre-selected tests clear the tests requirement`() {
        val selected = requestedTestSelection(setOf("pacer"), catalog)!!
        assertNull(missingRequirement("group_1", "Term 1", selected))
        assertEquals(MissingRequirement.GROUP, missingRequirement(null, "", selected))
    }

    @Test
    fun `route keeps recommendation links working and adds test ids`() {
        assertEquals("create_event", Screen.CreateEvent.createRoute())
        assertEquals("create_event?recommendationId=rec_1", Screen.CreateEvent.createRoute("rec_1"))
        assertEquals("create_event?testIds=pacer,grip", Screen.CreateEvent.createRoute(testIds = listOf("pacer", "grip")))
        assertEquals(
            "create_event?recommendationId=rec_1&testIds=pacer",
            Screen.CreateEvent.createRoute("rec_1", listOf("pacer"))
        )
    }
}
