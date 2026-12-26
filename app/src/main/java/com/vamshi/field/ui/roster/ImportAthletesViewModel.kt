package com.vamshi.field.ui.roster

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.vamshi.field.domain.model.people.BiologicalSex
import com.vamshi.field.domain.model.people.csv.AthleteCsvValidation
import com.vamshi.field.domain.model.people.csv.AthleteImportRow
import com.vamshi.field.domain.usecase.people.ImportAthletesUseCase
import com.vamshi.field.domain.usecase.people.ParseAndValidateAthletesCsvUseCase
import com.vamshi.field.ui.util.countOf
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import javax.inject.Inject

enum class ImportPhase { Idle, Reading, Invalid, Preview }

data class ImportErrorItem(val id: String, val lineLabel: String?, val message: String)

data class ImportPreviewItem(
    val id: String,
    val name: String,
    val dateOfBirthLabel: String,
    val sexLabel: String,
    val email: String?,
    val medicalAlert: String?,
)

data class ImportAthletesUiState(
    val phase: ImportPhase = ImportPhase.Idle,
    val fileName: String? = null,
    val errorSummary: String = "",
    val errors: List<ImportErrorItem> = emptyList(),
    val previewTitle: String = "",
    val importButtonLabel: String = "",
    val preview: List<ImportPreviewItem> = emptyList(),
    val isImporting: Boolean = false,
    val userMessage: String? = null,
    /** Set once the batch is saved; the screen navigates back and reports it on the roster. */
    val importedCount: Int? = null,
)

sealed interface ImportAthletesAction {
    // Handled by the screen: the pickers need an Activity, and leaving is navigation.
    data object OnNavigateBack : ImportAthletesAction
    data object OnPickFile : ImportAthletesAction
    data object OnDownloadTemplate : ImportAthletesAction

    data class OnFileReadStarted(val fileName: String?) : ImportAthletesAction
    data class OnFileLoaded(val fileName: String?, val text: String) : ImportAthletesAction
    data class OnFileReadFailed(val fileName: String?, val message: String) : ImportAthletesAction
    data class OnTemplateSaved(val success: Boolean) : ImportAthletesAction
    data object OnImport : ImportAthletesAction
    data object OnDismissUserMessage : ImportAthletesAction
    data object OnNavigationConsumed : ImportAthletesAction
}

/**
 * Upload CSV screen. The file's text is held only in this ViewModel while the screen is open: it
 * is never written to disk, cached or put in saved state, and goes when the screen is left.
 */
@HiltViewModel
class ImportAthletesViewModel @Inject constructor(
    private val parseAndValidateAthletesCsv: ParseAndValidateAthletesCsvUseCase,
    private val importAthletes: ImportAthletesUseCase,
) : ViewModel() {

    private val _uiState = MutableStateFlow(ImportAthletesUiState())
    val uiState: StateFlow<ImportAthletesUiState> = _uiState.asStateFlow()

    /** The validated athletes behind the preview; what Import saves. */
    private var validRows: List<AthleteImportRow> = emptyList()
    private var validationJob: Job? = null

    fun onAction(action: ImportAthletesAction) {
        when (action) {
            is ImportAthletesAction.OnFileReadStarted -> {
                validationJob?.cancel()
                validRows = emptyList()
                _uiState.update {
                    ImportAthletesUiState(phase = ImportPhase.Reading, fileName = action.fileName)
                }
            }
            is ImportAthletesAction.OnFileLoaded -> validate(action.fileName, action.text)
            is ImportAthletesAction.OnFileReadFailed -> showInvalid(
                action.fileName,
                listOf(ImportErrorItem(id = "read", lineLabel = null, message = action.message)),
            )
            is ImportAthletesAction.OnTemplateSaved -> _uiState.update {
                it.copy(
                    userMessage = if (action.success) "Template saved" else "Couldn't save the template"
                )
            }
            ImportAthletesAction.OnImport -> import()
            ImportAthletesAction.OnDismissUserMessage -> _uiState.update { it.copy(userMessage = null) }
            ImportAthletesAction.OnNavigationConsumed -> _uiState.update { it.copy(importedCount = null) }
            ImportAthletesAction.OnNavigateBack,
            ImportAthletesAction.OnPickFile,
            ImportAthletesAction.OnDownloadTemplate -> Unit
        }
    }

    private fun validate(fileName: String?, text: String) {
        validationJob?.cancel()
        validationJob = viewModelScope.launch {
            when (val result = parseAndValidateAthletesCsv(text)) {
                is AthleteCsvValidation.Invalid -> showInvalid(
                    fileName,
                    result.errors.mapIndexed { index, error ->
                        ImportErrorItem(
                            id = "e$index",
                            lineLabel = error.line?.let { "Line $it" },
                            message = error.message,
                        )
                    },
                )
                is AthleteCsvValidation.Valid -> showPreview(fileName, result.rows)
            }
        }
    }

    private fun showInvalid(fileName: String?, errors: List<ImportErrorItem>) {
        validRows = emptyList()
        _uiState.update {
            ImportAthletesUiState(
                phase = ImportPhase.Invalid,
                fileName = fileName,
                errorSummary = "Couldn't import file — ${countOf(errors.size, "problem")} found",
                errors = errors,
            )
        }
    }

    private fun showPreview(fileName: String?, rows: List<AthleteImportRow>) {
        validRows = rows
        val athletes = countOf(rows.size, "athlete")
        _uiState.update {
            ImportAthletesUiState(
                phase = ImportPhase.Preview,
                fileName = fileName,
                previewTitle = "$athletes ready to import",
                importButtonLabel = "Import $athletes",
                preview = rows.map { it.toPreviewItem() },
            )
        }
    }

    private fun import() {
        val rows = validRows
        if (rows.isEmpty() || _uiState.value.isImporting) return
        _uiState.update { it.copy(isImporting = true) }
        viewModelScope.launch {
            importAthletes(rows)
                .onSuccess { count ->
                    validRows = emptyList()
                    _uiState.update { it.copy(isImporting = false, importedCount = count) }
                }
                .onFailure { error ->
                    _uiState.update {
                        it.copy(
                            isImporting = false,
                            userMessage = error.message ?: "Couldn't import the athletes. Nothing was saved.",
                        )
                    }
                }
        }
    }

    private fun AthleteImportRow.toPreviewItem() = ImportPreviewItem(
        id = "row$line",
        name = "$firstName $lastName",
        dateOfBirthLabel = dateOfBirth.format(DOB_FORMAT),
        sexLabel = when (sex) {
            BiologicalSex.MALE -> "Male"
            BiologicalSex.FEMALE -> "Female"
            BiologicalSex.UNSPECIFIED -> "Sex not given"
        },
        email = email,
        medicalAlert = medicalAlert,
    )

    private companion object {
        val DOB_FORMAT: DateTimeFormatter = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)
    }
}
