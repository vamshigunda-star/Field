package com.vamshi.field.ui.roster

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.vamshi.field.domain.model.people.csv.AthleteCsvFormat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.CodingErrorAction

/**
 * The only place the import touches the picked file. It is read once, straight into memory —
 * never copied, cached, modified or deleted.
 */
internal object CsvFileAccess {

    /** MIME types a CSV turns up as across file providers; octet-stream so a `.csv` is never greyed out. */
    val PICKER_MIME_TYPES = arrayOf(
        "text/csv",
        "text/comma-separated-values",
        "application/csv",
        "text/plain",
        "application/vnd.ms-excel",
        "application/octet-stream",
    )

    sealed interface ReadResult {
        data class Text(val text: String) : ReadResult
        data class Failed(val message: String) : ReadResult
    }

    fun displayName(context: Context, uri: Uri): String? = try {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { cursor -> if (cursor.moveToFirst()) cursor.getString(0) else null }
    } catch (e: Exception) {
        null
    }

    suspend fun readText(context: Context, uri: Uri): ReadResult = withContext(Dispatchers.IO) {
        try {
            val bytes = context.contentResolver.openInputStream(uri)?.use { input ->
                val out = ByteArrayOutputStream()
                val buffer = ByteArray(8 * 1024)
                while (true) {
                    val n = input.read(buffer)
                    if (n < 0) break
                    out.write(buffer, 0, n)
                    if (out.size() > AthleteCsvFormat.MAX_FILE_BYTES) {
                        return@withContext ReadResult.Failed(
                            "The file is larger than 1 MB. Check you picked the athletes CSV, or split it into smaller files."
                        )
                    }
                }
                out.toByteArray()
            } ?: return@withContext ReadResult.Failed("Couldn't open the file.")
            ReadResult.Text(decodeUtf8(bytes))
        } catch (e: CharacterCodingException) {
            ReadResult.Failed(
                "The file isn't saved as UTF-8, so accented names would come out garbled. In Excel use Save As → \"CSV UTF-8\"; in Google Sheets, Download → CSV."
            )
        } catch (e: IOException) {
            ReadResult.Failed("Couldn't read the file. Try picking it again.")
        } catch (e: SecurityException) {
            ReadResult.Failed("Field isn't allowed to read that file. Try picking it again.")
        }
    }

    suspend fun writeTemplate(context: Context, uri: Uri): Boolean = withContext(Dispatchers.IO) {
        try {
            context.contentResolver.openOutputStream(uri)?.use {
                it.write(AthleteCsvFormat.TEMPLATE.toByteArray(Charsets.UTF_8))
                true
            } ?: false
        } catch (e: Exception) {
            false
        }
    }

    /** Strict decode: a Windows-1252 file fails here instead of importing names with � in them. */
    private fun decodeUtf8(bytes: ByteArray): String =
        Charsets.UTF_8.newDecoder()
            .onMalformedInput(CodingErrorAction.REPORT)
            .onUnmappableCharacter(CodingErrorAction.REPORT)
            .decode(ByteBuffer.wrap(bytes))
            .toString()
}
