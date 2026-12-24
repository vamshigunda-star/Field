package com.vamshi.field.ui.components

import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.SelectableDates
import com.vamshi.field.domain.model.testing.EventDate
import java.time.LocalDate

/**
 * DatePicker bounds for a day that has already happened: a birth date, or the date a testing
 * event took place. The use cases reject a future date too; this keeps the picker from offering one.
 */
@OptIn(ExperimentalMaterial3Api::class)
internal object PastOrTodayDates : SelectableDates {
    // Picker days are UTC midnights; compare calendar days, not instants. Comparing against
    // System.currentTimeMillis() greyed out today east of UTC just after midnight (Dec 25 00:30 IST
    // is still Dec 24 in UTC) and offered tomorrow west of UTC in the evening.
    override fun isSelectableDate(utcTimeMillis: Long): Boolean =
        !EventDate.pickerDay(utcTimeMillis).isAfter(LocalDate.now())

    override fun isSelectableYear(year: Int): Boolean = year <= LocalDate.now().year
}
