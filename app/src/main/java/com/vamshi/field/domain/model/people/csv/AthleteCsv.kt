package com.vamshi.field.domain.model.people.csv

import com.vamshi.field.domain.model.people.BiologicalSex
import com.vamshi.field.domain.model.people.Individual
import java.time.LocalDate
import java.util.Locale

/**
 * The prescribed athlete CSV: six core columns plus an optional `group` column, any order, headers
 * matched case-insensitively after trimming. Defined once here so the validator, the on-screen
 * instructions and the downloadable template can't disagree.
 */
object AthleteCsvFormat {
    const val FIRST_NAME = "first_name"
    const val LAST_NAME = "last_name"
    const val DATE_OF_BIRTH = "date_of_birth"
    const val SEX = "sex"
    const val EMAIL = "email"
    const val MEDICAL_ALERT = "medical_alert"
    const val GROUP = "group"

    /** Every file must have these six headers, even when a column is empty. */
    val CORE_HEADERS = listOf(FIRST_NAME, LAST_NAME, DATE_OF_BIRTH, SEX, EMAIL, MEDICAL_ALERT)

    /**
     * Headers a file may leave out entirely. `group` came after the first files were written, so
     * a file without it must keep importing exactly as before.
     */
    val OPTIONAL_HEADERS = listOf(GROUP)

    /** Every header the import understands, in template order. */
    val HEADERS = CORE_HEADERS + OPTIONAL_HEADERS
    val REQUIRED_HEADERS = setOf(FIRST_NAME, LAST_NAME, DATE_OF_BIRTH)

    /** Largest file the import reads, so a wrong pick (a photo, a database dump) can't exhaust memory. */
    const val MAX_FILE_BYTES = 1_000_000

    /** Most athletes per upload. A roster bigger than this is almost certainly the wrong file. */
    const val MAX_ROWS = 2_000

    /** The oldest Field age bracket ends at 115; an older birth date is a typo (1910 for 2010). */
    const val MAX_AGE_YEARS = 115L

    const val TEMPLATE_FILE_NAME = "field_athletes_template.csv"

    /** The downloadable sample. `AthleteCsvValidatorTest` checks it imports cleanly. */
    val TEMPLATE: String = buildString {
        appendLine(HEADERS.joinToString(","))
        appendLine("Asha,Rao,2011-04-23,FEMALE,asha.rao@example.com,,U16 Athletics")
        appendLine("Ravi,Kumar,2010-11-02,MALE,,\"Asthma, carries inhaler\",U16 Athletics")
        appendLine("Sam,D'Souza,2012-01-15,,,,")
    }
}

/** One athlete read from a valid file, ready to preview and import. */
data class AthleteImportRow(
    val line: Int,
    val firstName: String,
    val lastName: String,
    val dateOfBirth: LocalDate,
    val sex: BiologicalSex,
    val email: String?,
    val medicalAlert: String?,
    /** The group this row puts the athlete in, as typed (trimmed); null for none. */
    val groupName: String? = null,
    /**
     * Set when the athlete is already on the roster and the row only adds them to a group: no new
     * athlete is created and their saved details are kept.
     */
    val existingAthleteId: String? = null,
) {
    /** UTC midnight, the same encoding the Material 3 DatePicker gives `RegisterAthleteSheet`. */
    val dateOfBirthMillis: Long get() = dateOfBirth.toEpochDay() * DAY_MILLIS
}

/** A reason the file can't be imported. [line] is null for a problem with the file as a whole. */
data class CsvRowError(val line: Int?, val message: String)

sealed interface AthleteCsvValidation {
    data class Valid(
        val rows: List<AthleteImportRow>,
        /** Groups the file names that don't exist yet and will be created, as first spelled. */
        val newGroupNames: List<String> = emptyList(),
        /** Groups the file names that already exist, as they're saved. */
        val existingGroupNames: List<String> = emptyList(),
        /** Rows whose athlete is already in that group, so importing them changes nothing. */
        val alreadyInGroup: Int = 0,
    ) : AthleteCsvValidation
    data class Invalid(val errors: List<CsvRowError>) : AthleteCsvValidation
}

internal const val DAY_MILLIS = 86_400_000L

/**
 * Identity used to spot duplicates: trimmed, case-insensitive first and last name (inner spaces
 * collapsed) plus the calendar day of birth.
 */
data class AthleteDuplicateKey(val firstName: String, val lastName: String, val epochDay: Long) {
    companion object {
        fun of(firstName: String, lastName: String, epochDay: Long) =
            AthleteDuplicateKey(normalise(firstName), normalise(lastName), epochDay)

        fun of(row: AthleteImportRow) =
            of(row.firstName, row.lastName, row.dateOfBirth.toEpochDay())

        /**
         * Birth dates from the date picker are UTC midnight, but a row written by older code or a
         * restore could sit a few hours either side. Rounding to the nearest day keeps such a row
         * on its calendar date instead of sliding to the day before.
         */
        fun of(individual: Individual) = of(
            individual.firstName,
            individual.lastName,
            Math.floorDiv(individual.dateOfBirth + DAY_MILLIS / 2, DAY_MILLIS),
        )

        private fun normalise(name: String) =
            name.trim().replace(WHITESPACE, " ").lowercase(Locale.ROOT)

        private val WHITESPACE = Regex("\\s+")
    }
}
