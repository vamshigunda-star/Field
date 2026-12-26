package com.vamshi.field.domain.model.people.csv

/**
 * One CSV record. [line] is the physical line it starts on (1-based), which is what a coach sees
 * in a text editor or a spreadsheet's row number, even when a quoted field spans several lines.
 * [error] is set when the record is malformed (a stray or unclosed quote); its fields are then
 * not to be trusted.
 */
data class CsvRecord(
    val line: Int,
    val fields: List<String>,
    val error: String? = null,
)

/**
 * Strict RFC 4180 reader, written for the athlete import.
 *
 * `util/CsvParser` is not reused: it skips malformed rows silently, loses line numbers and can't
 * read an escaped quote (`""`). Here nothing is dropped except blank lines — every record comes
 * back with its line number, and a malformed one carries an [CsvRecord.error] for the caller to
 * report.
 *
 * Handles a UTF-8 BOM, CRLF / LF / CR line endings, quoted fields containing commas or line
 * breaks, and `""` inside quotes. Field values are returned untrimmed.
 */
object Rfc4180Reader {

    fun read(text: String): List<CsvRecord> {
        val input = text.removePrefix("\uFEFF")
        val records = mutableListOf<CsvRecord>()

        var fields = mutableListOf<String>()
        val field = StringBuilder()
        var line = 1
        var recordLine = 1
        var inQuotes = false
        var fieldWasQuoted = false
        var afterClosingQuote = false
        var quoteOpenedLine = 1
        var error: String? = null

        fun endField() {
            fields.add(field.toString())
            field.setLength(0)
            fieldWasQuoted = false
            afterClosingQuote = false
        }

        fun endRecord() {
            endField()
            val blank = fields.all { it.isBlank() }
            if (!blank || error != null) records.add(CsvRecord(recordLine, fields, error))
            fields = mutableListOf()
            error = null
        }

        var i = 0
        while (i < input.length) {
            val c = input[i]
            if (inQuotes) {
                when (c) {
                    '"' -> if (i + 1 < input.length && input[i + 1] == '"') {
                        field.append('"')
                        i++
                    } else {
                        inQuotes = false
                        afterClosingQuote = true
                    }
                    '\r' -> {
                        if (i + 1 < input.length && input[i + 1] == '\n') i++
                        field.append('\n')
                        line++
                    }
                    '\n' -> {
                        field.append('\n')
                        line++
                    }
                    else -> field.append(c)
                }
            } else {
                when (c) {
                    ',' -> endField()
                    '\r', '\n' -> {
                        if (c == '\r' && i + 1 < input.length && input[i + 1] == '\n') i++
                        endRecord()
                        line++
                        recordLine = line
                    }
                    '"' -> if (!fieldWasQuoted && field.isBlank()) {
                        // Whitespace before an opening quote is tolerated and dropped.
                        field.setLength(0)
                        inQuotes = true
                        fieldWasQuoted = true
                        quoteOpenedLine = line
                    } else if (error == null) {
                        error = STRAY_QUOTE
                    }
                    else -> if (afterClosingQuote) {
                        // Only whitespace may sit between a closing quote and the next comma.
                        if (!c.isWhitespace() && error == null) error = STRAY_QUOTE
                    } else {
                        field.append(c)
                    }
                }
            }
            i++
        }

        if (inQuotes) {
            error = "A quote opened on line $quoteOpenedLine is never closed."
        }
        // A file that ends without a final newline still has a last record to flush.
        if (inQuotes || field.isNotEmpty() || fields.isNotEmpty() || fieldWasQuoted) endRecord()

        return records
    }

    private const val STRAY_QUOTE =
        "Has a quote mark in the wrong place. Wrap the whole value in quotes and write a quote inside it as \"\"."
}
