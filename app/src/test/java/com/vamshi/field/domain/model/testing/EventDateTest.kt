package com.vamshi.field.domain.model.testing

import com.vamshi.field.domain.model.people.BiologicalSex
import com.vamshi.field.domain.model.people.Individual
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.ZonedDateTime

/** The DatePicker's UTC-midnight value and the stored event instant must name the same calendar day. */
class EventDateTest {

    private val dec14Utc = LocalDate.of(2026, 12, 14).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
    private val zones = listOf("Asia/Kolkata", "America/Los_Angeles", "Pacific/Kiritimati", "Pacific/Pago_Pago")
        .map(ZoneId::of)

    @Test
    fun `picked day stays the same day in every zone`() {
        for (zone in zones) {
            for (time in listOf(LocalTime.MIDNIGHT, LocalTime.of(9, 30), LocalTime.of(23, 59))) {
                val stored = EventDate.fromPicker(dec14Utc, time, zone)
                assertEquals("$zone $time", LocalDate.of(2026, 12, 14), EventDate.localDay(stored, zone))
                assertEquals("$zone $time round trip", dec14Utc, EventDate.toPicker(stored, zone))
            }
        }
    }

    @Test
    fun `keeps the requested time of day`() {
        val zone = ZoneId.of("Asia/Kolkata")
        val stored = EventDate.fromPicker(dec14Utc, LocalTime.of(16, 45), zone)
        assertEquals(LocalTime.of(16, 45), EventDate.localTime(stored, zone))
    }

    @Test
    fun `DST change day still maps to that day`() {
        val zone = ZoneId.of("Europe/London")
        val mar29Utc = LocalDate.of(2026, 3, 29).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        // 01:30 doesn't exist on that day in London; java.time moves it forward, same day.
        val stored = EventDate.fromPicker(mar29Utc, LocalTime.of(1, 30), zone)
        assertEquals(LocalDate.of(2026, 3, 29), EventDate.localDay(stored, zone))
    }

    @Test
    fun `isToday follows the local calendar around midnight`() {
        val zone = ZoneId.of("Asia/Kolkata")
        val now = ZonedDateTime.of(2026, 12, 25, 0, 30, 0, 0, zone).toInstant().toEpochMilli()
        val lateYesterday = ZonedDateTime.of(2026, 12, 24, 23, 50, 0, 0, zone).toInstant().toEpochMilli()
        val earlyToday = ZonedDateTime.of(2026, 12, 25, 0, 5, 0, 0, zone).toInstant().toEpochMilli()
        assertFalse(EventDate.isToday(lateYesterday, now, zone))
        assertTrue(EventDate.isToday(earlyToday, now, zone))
    }

    @Test
    fun `age on a date counts the birthday only once it has passed`() {
        val zone = ZoneOffset.UTC
        val dob = LocalDate.of(2013, 12, 10).atStartOfDay(zone).toInstant().toEpochMilli()
        val athlete = Individual(id = "a", firstName = "A", lastName = "B", dateOfBirth = dob, sex = BiologicalSex.FEMALE)
        val dayBefore13th = LocalDate.of(2026, 12, 1).atStartOfDay(zone).toInstant().toEpochMilli()
        val after13th = LocalDate.of(2026, 12, 20).atStartOfDay(zone).toInstant().toEpochMilli()
        assertEquals(12, athlete.ageOn(dayBefore13th))
        assertEquals(13, athlete.ageOn(after13th))
        assertEquals(athlete.ageOn(System.currentTimeMillis()), athlete.currentAge)
    }
}
