package com.vamshi.field.ui.testlibrary

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class TestLibrarySelectionTest {

    private val empty = TestLibraryUiState()

    @Test
    fun `toggling ticks then unticks a test`() {
        val ticked = empty.toggleSelected("pacer")
        assertEquals(setOf("pacer"), ticked.selectedTestIds)
        assertEquals(emptySet<String>(), ticked.toggleSelected("pacer").selectedTestIds)
    }

    @Test
    fun `selection keeps the order tests were ticked in`() {
        val state = empty.toggleSelected("sit_reach").toggleSelected("pacer").toggleSelected("grip")
        assertEquals(listOf("sit_reach", "pacer", "grip"), state.selectedTestIds.toList())
    }

    @Test
    fun `opening from the bar launches the whole selection`() {
        val state = empty.toggleSelected("pacer").toggleSelected("grip").openStartSheet()
        assertTrue(state.isStartSheetVisible)
        assertEquals(listOf("pacer", "grip"), state.pendingStartTestIds)
    }

    @Test
    fun `opening with nothing selected does nothing`() {
        assertSame(empty, empty.openStartSheet())
    }

    @Test
    fun `a removed test leaves the selection and the open sheet`() {
        val state = empty.toggleSelected("custom_1").toggleSelected("pacer").openStartSheet()
            .withoutTest("custom_1")
        assertEquals(setOf("pacer"), state.selectedTestIds)
        assertEquals(listOf("pacer"), state.pendingStartTestIds)
        assertTrue(state.isStartSheetVisible)
    }

    @Test
    fun `removing the only test on the sheet closes it`() {
        val state = empty.toggleSelected("custom_1").openStartSheet().withoutTest("custom_1")
        assertFalse(state.isStartSheetVisible)
        assertTrue(state.pendingStartTestIds.isEmpty())
    }
}
