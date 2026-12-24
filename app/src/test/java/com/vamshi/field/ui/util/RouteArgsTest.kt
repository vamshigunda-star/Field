package com.vamshi.field.ui.util

import org.junit.Assert.assertEquals
import org.junit.Test

class RouteArgsTest {

    @Test
    fun `null or blank argument is no ids`() {
        assertEquals(emptySet<String>(), parseIdListArg(null))
        assertEquals(emptySet<String>(), parseIdListArg(""))
        assertEquals(emptySet<String>(), parseIdListArg(" , ,"))
    }

    @Test
    fun `ids are trimmed, de-duplicated and keep their order`() {
        assertEquals(listOf("pacer", "grip", "sit_reach"), parseIdListArg(" pacer,grip ,,sit_reach,pacer").toList())
    }
}
