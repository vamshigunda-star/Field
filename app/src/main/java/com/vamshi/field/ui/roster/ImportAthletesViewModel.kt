package com.vamshi.field.ui.roster

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.vamshi.field.domain.model.people.BiologicalSex
import com.vamshi.field.domain.model.people.csv.AthleteCsvValidation
import com.vamshi.field.domain.model.people.csv.AthleteImportRow
import com.vamshi.field.domain.usecase.people.AthleteImportOutcome
import com.vamshi.field.domain.usecase.people.ImportAthletesUseCase
import com.vamshi.field.domain.usecase.people.ObserveGroupDetailsUseCase
import com.vamshi.field.domain.usecase.people.ParseAndValidateAthletesCsvUseCase
import com.vamshi.field.ui.util.countOf
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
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
    /** The group the row goes into, when the file names groups; null otherwise. */
    val groupName: String? = null,
    /** True when the athlete is already on the roster and is only added to the group. */
    val isExisting: Boolean = false,
)

data class ImportAthletesUiState(
    val phase: ImportPhase = ImportPhase.Idle,
    /** Set when uploading from a group's screen: every athlete goes into this group. */
    val targetGroupName: String? = null,
    val fileName: String? = null,
    val errorSummary: String = "",
    val errors: List<ImportErrorItem> = emptyList(),
    val previewTitle: String = "",
    /** One line per fact about the groups and existing athletes, under the preview title. */
    val previewNotes: List<String> = emptyList(),
    val importButtonLabel: String = "",
    val preview: List<ImportPreviewItem> = emptyList(),
    val isImporting: Boolean = false,
    val userMessage: String? = null,
    /** Set once the batch is saved; the screen navigates back and shows it where it came from. */
    val importedSummary: String? = null,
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
    savedStateHandle: SavedStateHandle,
    private val parseAndValidateAthletesCsv: ParseAndValidateAthletesCsvUseCase,
    private val importAthletes: ImportAthletesUseCase,
    private val observeGroupDetails: ObserveGroupDetailsUseCase,
) : ViewModel() {

    /** The group being uploaded to (the Group Details screen's Upload a CSV); null from the Roster. */
    private val targetGroupId: String? = savedStateHandle.get<String>("groupId")?.takeIf { it.isNotBlank() }

    private val _uiState = MutableStateFlow(ImportAthletesUiState())
    val uiState: StateFlow<ImportAthletesUiState> = _uiState.asStateFlow()

    init {
        targetGroupId?.let { id ->
            viewModelScope.launch {
                val name = observeGroupDetails(id).first()?.group?.name
                _uiState.update { it.copy(targetGroupName = name) }
            }
        }
    }

    /** The validated athletes behind the preview; what Import saves. */
    private var validRows: List<AthleteImportRow> = emptyList()
    private var validationJob: Job? = null

    fun onAction(action: ImportAthletesAction) {
        when (action) {
            is ImportAthletesAction.OnFileReadStarted -> {
                validationJob?.cancel()
                validRows = emptyList()
                _uiState.update {
                    ImportAthletesUiState(
                        phase = ImportPhase.Reading,
                        fileName = action.fileName,
                        targetGroupName = it.targetGroupName,
                    )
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
            ImportAthletesAction.OnNavigationConsumed -> _uiState.update { it.copy(importedSummary = null) }
            ImportAthletesAction.OnNavigateBack,
            ImportAthletesAction.OnPickFile,
            ImportAthletesAction.OnDownloadTemplate -> Unit
        }
    }

    private fun validate(fileName: String?, text: String) {
        validationJob?.cancel()
        validationJob = viewModelScope.launch {
            when (val result = parseAndValidateAthletesCsv(text, targetGroupId = targetGroupId)) {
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
                is AthleteCsvValidation.Valid -> showPreview(fileName, result)
            }
        }
    }

    private fun showInvalid(fileName: String?, errors: List<ImportErrorItem>) {
        validRows = emptyList()
        _uiState.update {
            ImportAthletesUiState(
                phase = ImportPhase.Invalid,
                targetGroupName = it.targetGroupName,
                fileName = fileName,
                errorSummary = "Couldn't import file — ${countOf(errors.size, "problem")} found",
                errors = errors,
            )
        }
    }

    private fun showPreview(fileName: String?, result: AthleteCsvValidation.Valid) {
        val rows = result.rows
        validRows = rows
        val athletes = countOf(rows.size, "athlete")
        val already = result.alreadyInGroup
        val existing = rows.count { it.existingAthleteId != null } - already
        val notes = buildList {
            if (targetGroupId != null) {
                result.existingGroupNames.firstOrNull()?.let { add("Every athlete goes into $it.") }
            } else {
                if (result.newGroupNames.isNotEmpty()) {
                    add("New ${if (result.newGroupNames.size == 1) "group" else "groups"}: ${result.newGroupNames.joinToString(", ")}")
                }
                if (result.existingGroupNames.isNotEmpty()) {
                    add("Adds to ${result.existingGroupNames.joinToString(", ")}")
                }
                val ungrouped = rows.count { it.groupName == null }
                if (ungrouped > 0 && ungrouped < rows.size) add("${countOf(ungrouped, "athlete")} with no group")
            }
            if (existing > 0) {
                add("${countOf(existing, "athlete")} already on your roster ${if (existing == 1) "is" else "are"} added to the group, not duplicated. Their saved details are kept.")
            }
            if (already > 0) {
                add("${countOf(already, "athlete")} ${if (already == 1) "is" else "are"} already in ${if (targetGroupId != null) "this group" else "their group"}; nothing changes for them.")
            }
        }
        _uiState.update {
            ImportAthletesUiState(
                phase = ImportPhase.Preview,
                targetGroupName = it.targetGroupName,
                fileName = fileName,
                previewTitle = "$athletes ready to import",
                previewNotes = notes,
                importButtonLabel = "Import $athletes",
                preview = rows.map { row -> row.toPreviewItem(showGroup = targetGroupId == null) },
            )
        }
    }

    private fun import() {
        val rows = validRows
        if (rows.isEmpty() || _uiState.value.isImporting) return
        _uiState.update { it.copy(isImporting = true) }
        viewModelScope.launch {
            importAthletes(rows, targetGroupId)
                .onSuccess { outcome ->
                    validRows = emptyList()
                    _uiState.update { it.copy(isImporting = false, importedSummary = outcome.summary()) }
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

    /** e.g. "Imported 400 athletes · 10 new groups", "Imported 38 athletes · 2 existing added · into U14 Kabaddi". */
    private fun AthleteImportOutcome.summary(): String = buildList {
        if (createdAthletes > 0) add("Imported ${countOf(createdAthletes, "athlete")}")
        if (linkedAthletes > 0) add("${countOf(linkedAthletes, "existing athlete")} added")
        if (alreadyInGroup > 0) add("${countOf(alreadyInGroup, "athlete")} already in place")
        when {
            createdGroups.isNotEmpty() -> add(countOf(createdGroups.size, "new group"))
            existingGroups.size == 1 -> add("into ${existingGroups.single()}")
        }
    }.joinToString(" · ")

    private fun AthleteImportRow.toPreviewItem(showGroup: Boolean) = ImportPreviewItem(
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
        groupName = groupName?.takeIf { showGroup },
        isExisting = existingAthleteId != null,
    )

    private companion object {
        val DOB_FORMAT: DateTimeFormatter = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)
    }
}
