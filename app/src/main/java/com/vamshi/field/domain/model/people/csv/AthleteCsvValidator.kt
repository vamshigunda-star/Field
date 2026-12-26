package com.vamshi.field.domain.model.people.csv

import com.vamshi.field.domain.model.demo.DemoDataIds
import com.vamshi.field.domain.model.people.BiologicalSex
import java.time.DateTimeException
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Checks a whole athlete CSV and either returns every athlete or every problem — never a mix.
 * Pure: no repository, no clock. [existing] maps the duplicate key of each athlete already on the
 * roster to their id; [today] is the coach's local date.
 *
 * A row that matches an athlete already on the roster is refused — unless it puts them in a group
 * (the `group` column, or [targetGroupName] when the file is uploaded from a group). Then the row
 * adds the existing athlete to that group instead of creating a second record.
 *
 * [targetGroupName] is set when the file is uploaded from a group's screen: every row goes into
 * that group, and a `group` value naming any other group is an error rather than a silent move.
 */
object AthleteCsvValidator {

    fun validate(
        text: String,
        existing: Map<AthleteDuplicateKey, String>,
        today: LocalDate,
        targetGroupName: String? = null,
    ): AthleteCsvValidation {
        val records = Rfc4180Reader.read(text)
        if (records.isEmpty()) return invalid(null, "The file is empty. It needs a header row and at least one athlete.")

        val headerRecord = records.first()
        if (headerRecord.error != null) return invalid(headerRecord.line, headerRecord.error)

        val headers = headerRecord.fields.map { it.trim().lowercase(Locale.ROOT) }
        val headerErrors = checkHeaders(headers, headerRecord.line)
        if (headerErrors.isNotEmpty()) return AthleteCsvValidation.Invalid(headerErrors)

        val dataRecords = records.drop(1)
        if (dataRecords.isEmpty()) return invalid(null, "The file has a header row but no athletes.")
        if (dataRecords.size > AthleteCsvFormat.MAX_ROWS) {
            return invalid(
                null,
                "The file has ${dataRecords.size} athletes; the limit is ${AthleteCsvFormat.MAX_ROWS} per upload. Split it into smaller files.",
            )
        }

        val column = headers.withIndex().associate { (index, name) -> name to index }
        val errors = mutableListOf<CsvRowError>()
        val rows = mutableListOf<AthleteImportRow>()
        val firstLineByKey = mutableMapOf<AthleteDuplicateKey, Int>()

        for (record in dataRecords) {
            if (record.error != null) {
                errors += CsvRowError(record.line, record.error)
                continue
            }
            if (record.fields.size != headers.size) {
                errors += CsvRowError(
                    record.line,
                    "Has ${record.fields.size} ${if (record.fields.size == 1) "column" else "columns"}; every row needs ${headers.size}. Check for a missing or extra comma.",
                )
                continue
            }

            fun value(name: String) = column[name]?.let { record.fields[it].trim() }.orEmpty()
            val rowErrors = mutableListOf<String>()

            val firstName = value(AthleteCsvFormat.FIRST_NAME)
            if (firstName.isEmpty()) rowErrors += "first_name is empty."
            val lastName = value(AthleteCsvFormat.LAST_NAME)
            if (lastName.isEmpty()) rowErrors += "last_name is empty."

            val dateOfBirth = parseDateOfBirth(value(AthleteCsvFormat.DATE_OF_BIRTH), today, rowErrors)

            val sexText = value(AthleteCsvFormat.SEX)
            val sex = if (sexText.isEmpty()) {
                BiologicalSex.UNSPECIFIED
            } else {
                BiologicalSex.entries.firstOrNull { it.name.equals(sexText, ignoreCase = true) }.also {
                    if (it == null) rowErrors += "sex \"$sexText\" must be MALE, FEMALE or UNSPECIFIED, or left blank."
                }
            }

            val email = value(AthleteCsvFormat.EMAIL).ifEmpty { null }
            if (email != null && !EMAIL.matches(email)) rowErrors += "email \"$email\" isn't a valid email address."

            val medicalAlert = value(AthleteCsvFormat.MEDICAL_ALERT).ifEmpty { null }

            val fileGroup = value(AthleteCsvFormat.GROUP).replace(WHITESPACE, " ").ifEmpty { null }
            if (targetGroupName != null && fileGroup != null &&
                ImportGroups.key(fileGroup) != ImportGroups.key(targetGroupName)
            ) {
                rowErrors += "group is \"$fileGroup\", but this file is being added to \"$targetGroupName\". " +
                    "Leave the group column blank, or upload the file from the Roster to use other groups."
            }
            val groupName = targetGroupName ?: fileGroup

            if (rowErrors.isEmpty() && dateOfBirth != null && sex != null) {
                val row = AthleteImportRow(record.line, firstName, lastName, dateOfBirth, sex, email, medicalAlert, groupName)
                val key = AthleteDuplicateKey.of(row)
                val earlierLine = firstLineByKey[key]
                val existingId = existing[key]
                when {
                    earlierLine != null -> rowErrors += "Same athlete as line $earlierLine (same name and date of birth). " +
                        "List each athlete once; to put someone in a second group, upload that group's file separately."
                    existingId == null -> {
                        firstLineByKey[key] = record.line
                        rows += row
                    }
                    groupName == null -> rowErrors += "$firstName $lastName, born $dateOfBirth, is already on your roster."
                    DemoDataIds.isSampleAthlete(existingId) ->
                        rowErrors += "$firstName $lastName is a sample athlete and can't be added to your groups."
                    else -> {
                        firstLineByKey[key] = record.line
                        rows += row.copy(existingAthleteId = existingId)
                    }
                }
            }
            rowErrors.mapTo(errors) { CsvRowError(record.line, it) }
        }

        return if (errors.isEmpty()) AthleteCsvValidation.Valid(rows) else AthleteCsvValidation.Invalid(errors)
    }

    private fun checkHeaders(headers: List<String>, line: Int): List<CsvRowError> {
        val errors = mutableListOf<CsvRowError>()
        val seen = mutableSetOf<String>()
        headers.forEachIndexed { index, header ->
            when {
                header.isEmpty() -> errors += CsvRowError(line, "Column ${index + 1} has no header. Remove the empty column or any trailing comma.")
                header !in AthleteCsvFormat.HEADERS -> errors += CsvRowError(
                    line,
                    "Unknown column \"$header\". Only the template columns are allowed: ${AthleteCsvFormat.HEADERS.joinToString(", ")}.",
                )
                !seen.add(header) -> errors += CsvRowError(line, "Column \"$header\" appears more than once.")
            }
        }
        AthleteCsvFormat.CORE_HEADERS.filterNot { it in headers }.forEach { missing ->
            val kind = if (missing in AthleteCsvFormat.REQUIRED_HEADERS) "required" else "optional, but the header must be there even if the column is empty"
            errors += CsvRowError(line, "Missing column \"$missing\" ($kind).")
        }
        return errors
    }

    private fun parseDateOfBirth(text: String, today: LocalDate, rowErrors: MutableList<String>): LocalDate? {
        if (text.isEmpty()) {
            rowErrors += "date_of_birth is empty."
            return null
        }
        if (!ISO_DATE_SHAPE.matches(text)) {
            rowErrors += if (OTHER_DATE_SHAPE.matches(text)) {
                "date_of_birth \"$text\" must be YYYY-MM-DD (e.g. 2010-03-15). Spreadsheet apps often change dates to this form; format the column as Text and save again."
            } else {
                "date_of_birth \"$text\" must be YYYY-MM-DD (e.g. 2010-03-15)."
            }
            return null
        }
        val date = try {
            // ISO_LOCAL_DATE resolves strictly, so 2008-02-30 is an error, not 2008-03-01.
            LocalDate.parse(text, DateTimeFormatter.ISO_LOCAL_DATE)
        } catch (e: DateTimeException) {
            rowErrors += "date_of_birth \"$text\" isn't a real date."
            return null
        }
        return when {
            date.isAfter(today) -> {
                rowErrors += "date_of_birth $text is in the future."
                null
            }
            !date.isAfter(today.minusYears(AthleteCsvFormat.MAX_AGE_YEARS + 1)) -> {
                rowErrors += "date_of_birth $text is more than ${AthleteCsvFormat.MAX_AGE_YEARS} years ago. Check the year."
                null
            }
            else -> date
        }
    }

    private fun invalid(line: Int?, message: String) =
        AthleteCsvValidation.Invalid(listOf(CsvRowError(line, message)))

    private val ISO_DATE_SHAPE = Regex("\\d{4}-\\d{2}-\\d{2}")
    private val OTHER_DATE_SHAPE = Regex("\\d{1,4}[/.\\-]\\d{1,2}[/.\\-]\\d{1,4}")
    private val EMAIL = Regex("[^\\s@]+@[^\\s@]+\\.[^\\s@]+")
    private val WHITESPACE = Regex("\\s+")
}
