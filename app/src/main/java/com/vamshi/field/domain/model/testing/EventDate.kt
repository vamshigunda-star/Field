package com.vamshi.field.domain.model.testing

import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset

/**
 * Conversions between Material's DatePicker value and [TestingEvent.date].
 *
 * The picker speaks UTC-midnight millis for a calendar day; [TestingEvent.date] is a real instant.
 * Reading the picker value in the device zone instead of UTC shifts the day by one for any coach
 * west of UTC, so every conversion goes through here, never inline in a Composable.
 */
object EventDate {

    /** Picker value → stored instant: that calendar day at [timeOfDay] in [zone]. */
    fun fromPicker(utcMidnightMillis: Long, timeOfDay: LocalTime, zone: ZoneId): Long =
        pickerDay(utcMidnightMillis).atTime(timeOfDay).atZone(zone).toInstant().toEpochMilli()

    /** Stored instant → picker value: UTC midnight of the instant's local calendar day. */
    fun toPicker(epochMillis: Long, zone: ZoneId): Long =
        localDay(epochMillis, zone).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()

    /** The calendar day a picker value names. */
    fun pickerDay(utcMidnightMillis: Long): LocalDate =
        Instant.ofEpochMilli(utcMidnightMillis).atZone(ZoneOffset.UTC).toLocalDate()

    fun localDay(epochMillis: Long, zone: ZoneId): LocalDate =
        Instant.ofEpochMilli(epochMillis).atZone(zone).toLocalDate()

    fun localTime(epochMillis: Long, zone: ZoneId): LocalTime =
        Instant.ofEpochMilli(epochMillis).atZone(zone).toLocalTime()

    fun isToday(epochMillis: Long, now: Long, zone: ZoneId): Boolean =
        localDay(epochMillis, zone) == localDay(now, zone)
}
