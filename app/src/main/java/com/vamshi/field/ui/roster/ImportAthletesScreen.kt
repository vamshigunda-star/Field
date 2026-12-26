package com.vamshi.field.ui.roster

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.vamshi.field.domain.model.people.csv.AthleteCsvFormat
import com.vamshi.field.ui.components.AppTopBar
import com.vamshi.field.ui.components.FieldOutlinedButton
import com.vamshi.field.ui.theme.primaryText
import kotlinx.coroutines.launch

/**
 * Upload a CSV: bulk-add athletes from a file in the prescribed format, optionally into groups.
 * Opened from the Roster (the file's `group` column places athletes) or from a group's screen
 * (every athlete goes into that group).
 * Idle (format guidance) → Invalid (every problem, nothing saved) or Preview → Import.
 */
@Composable
fun ImportAthletesScreen(
    onNavigateBack: () -> Unit,
    onImported: (summary: String) -> Unit,
    viewModel: ImportAthletesViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsState()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val pickFile = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        val name = CsvFileAccess.displayName(context, uri)
        viewModel.onAction(ImportAthletesAction.OnFileReadStarted(name))
        scope.launch {
            when (val read = CsvFileAccess.readText(context, uri)) {
                is CsvFileAccess.ReadResult.Text ->
                    viewModel.onAction(ImportAthletesAction.OnFileLoaded(name, read.text))
                is CsvFileAccess.ReadResult.Failed ->
                    viewModel.onAction(ImportAthletesAction.OnFileReadFailed(name, read.message))
            }
        }
    }

    val saveTemplate = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            viewModel.onAction(ImportAthletesAction.OnTemplateSaved(CsvFileAccess.writeTemplate(context, uri)))
        }
    }

    LaunchedEffect(state.importedSummary) {
        state.importedSummary?.let { summary ->
            viewModel.onAction(ImportAthletesAction.OnNavigationConsumed)
            onImported(summary)
        }
    }

    ImportAthletesContent(
        state = state,
        onAction = { action ->
            when (action) {
                ImportAthletesAction.OnNavigateBack -> onNavigateBack()
                ImportAthletesAction.OnPickFile -> pickFile.launch(CsvFileAccess.PICKER_MIME_TYPES)
                ImportAthletesAction.OnDownloadTemplate -> saveTemplate.launch(AthleteCsvFormat.TEMPLATE_FILE_NAME)
                else -> viewModel.onAction(action)
            }
        },
    )
}

@Composable
fun ImportAthletesContent(
    state: ImportAthletesUiState,
    onAction: (ImportAthletesAction) -> Unit,
) {
    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(state.userMessage) {
        state.userMessage?.let {
            snackbarHostState.showSnackbar(it, duration = SnackbarDuration.Long, withDismissAction = true)
            onAction(ImportAthletesAction.OnDismissUserMessage)
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            AppTopBar(
                title = "Upload a CSV",
                navigationIcon = {
                    IconButton(onClick = { onAction(ImportAthletesAction.OnNavigateBack) }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
            )
        },
        bottomBar = { ImportBottomBar(state, onAction) },
    ) { padding ->
        Box(
            Modifier
                .fillMaxSize()
                .padding(padding),
            contentAlignment = Alignment.TopCenter,
        ) {
            val listModifier = Modifier
                .widthIn(max = 720.dp)
                .fillMaxSize()
            when (state.phase) {
                ImportPhase.Idle -> FormatGuide(state.targetGroupName, listModifier)
                ImportPhase.Reading -> Column(
                    Modifier.padding(top = 48.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    CircularProgressIndicator()
                    Spacer(Modifier.height(12.dp))
                    Text("Checking ${state.fileName ?: "the file"}…", style = MaterialTheme.typography.bodyMedium)
                }
                ImportPhase.Invalid -> ErrorList(state, listModifier)
                ImportPhase.Preview -> PreviewList(state, listModifier)
            }
        }
    }
}

@Composable
private fun ImportBottomBar(state: ImportAthletesUiState, onAction: (ImportAthletesAction) -> Unit) {
    if (state.phase == ImportPhase.Reading) return
    Surface(tonalElevation = 3.dp) {
        Column(
            Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            when (state.phase) {
                ImportPhase.Preview -> {
                    Button(
                        onClick = { onAction(ImportAthletesAction.OnImport) },
                        enabled = !state.isImporting,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        if (state.isImporting) {
                            CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                            Spacer(Modifier.width(8.dp))
                            Text("Importing…")
                        } else {
                            Text(state.importButtonLabel)
                        }
                    }
                    FieldOutlinedButton(
                        onClick = { onAction(ImportAthletesAction.OnPickFile) },
                        enabled = !state.isImporting,
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text("Choose a different file") }
                }
                else -> {
                    Button(
                        onClick = { onAction(ImportAthletesAction.OnPickFile) },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Icon(Icons.Default.UploadFile, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(if (state.phase == ImportPhase.Invalid) "Select another file" else "Select CSV file")
                    }
                    FieldOutlinedButton(
                        onClick = { onAction(ImportAthletesAction.OnDownloadTemplate) },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Download template")
                    }
                }
            }
        }
    }
}

private data class ColumnRule(val name: String, val required: Boolean, val rule: String)

private fun columnRules(targetGroupName: String?) = listOf(
    ColumnRule(AthleteCsvFormat.FIRST_NAME, true, "Text, can't be empty."),
    ColumnRule(AthleteCsvFormat.LAST_NAME, true, "Text, can't be empty."),
    ColumnRule(AthleteCsvFormat.DATE_OF_BIRTH, true, "YYYY-MM-DD, e.g. 2010-03-15. Not in the future."),
    ColumnRule(AthleteCsvFormat.SEX, false, "MALE, FEMALE or UNSPECIFIED. Blank means unspecified."),
    ColumnRule(AthleteCsvFormat.EMAIL, false, "A valid email address, or blank."),
    ColumnRule(AthleteCsvFormat.MEDICAL_ALERT, false, "Any text, or blank."),
    ColumnRule(
        AthleteCsvFormat.GROUP,
        false,
        if (targetGroupName != null) {
            "Not needed here: every athlete goes into $targetGroupName. Leave it blank or leave the column out."
        } else {
            "The group to put the athlete in. A group that doesn't exist yet is created. " +
                "Blank means no group; the whole column can be left out."
        },
    ),
)

@Composable
private fun FormatGuide(targetGroupName: String?, modifier: Modifier) {
    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(key = "intro") {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    if (targetGroupName != null) "Add many athletes to $targetGroupName" else "Add many athletes at once",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    "Your CSV's first row names its columns, in any order. The first six headers " +
                        "must be present, even if the column is empty; group is optional.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        item(key = "columns") {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                shape = RoundedCornerShape(16.dp),
            ) {
                Column(Modifier.padding(vertical = 4.dp)) {
                    columnRules(targetGroupName).forEachIndexed { index, column ->
                        if (index > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        Column(Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    column.name,
                                    style = MaterialTheme.typography.bodyLarge,
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    if (column.required) "Required" else "Optional",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (column.required) MaterialTheme.colorScheme.primaryText
                                    else MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Text(
                                column.rule,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }
        item(key = "rules") {
            Text(
                "• If anything in the file is wrong, nothing is imported — you'll see every problem with its line number, so you can fix them and upload again.\n" +
                    "• Athletes already on your roster (same name and date of birth) are never added twice. " +
                    (if (targetGroupName != null) "They're added to $targetGroupName instead, " else "If their row names a group they're added to it instead, otherwise they're refused; ") +
                    "and their saved details are kept.\n" +
                    "• In Excel, format the date column as Text and save as \"CSV UTF-8\"; otherwise Excel changes the dates.\n" +
                    "• Up to ${AthleteCsvFormat.MAX_ROWS} athletes per file. The file is only read, never stored or changed.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun ErrorList(state: ImportAthletesUiState, modifier: Modifier) {
    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item(key = "summary") {
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.errorContainer,
                    contentColor = MaterialTheme.colorScheme.onErrorContainer,
                ),
                shape = RoundedCornerShape(16.dp),
            ) {
                Row(Modifier.padding(16.dp), verticalAlignment = Alignment.Top) {
                    Icon(Icons.Default.ErrorOutline, contentDescription = null)
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text(state.errorSummary, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                        state.fileName?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "Nothing was imported. Fix these in your spreadsheet, save it as CSV and select it again.",
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                }
            }
        }
        items(state.errors, key = { it.id }) { error ->
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                shape = RoundedCornerShape(12.dp),
            ) {
                Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                    error.lineLabel?.let {
                        Text(
                            it,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                    Text(error.message, style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
    }
}

@Composable
private fun PreviewList(state: ImportAthletesUiState, modifier: Modifier) {
    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item(key = "title") {
            Column(Modifier.padding(bottom = 4.dp)) {
                Text(state.previewTitle, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Text(
                    listOfNotNull(state.fileName, "Check the list, then import.").joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                state.previewNotes.forEach { note ->
                    Spacer(Modifier.height(4.dp))
                    Text(note, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
                }
            }
        }
        items(state.preview, key = { it.id }) { athlete ->
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                shape = RoundedCornerShape(12.dp),
            ) {
                Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                    Text(athlete.name, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
                    if (athlete.groupName != null || athlete.isExisting) {
                        Text(
                            listOfNotNull(
                                athlete.groupName,
                                "Already on your roster".takeIf { athlete.isExisting },
                            ).joinToString(" · "),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primaryText,
                        )
                    }
                    Text(
                        "${athlete.dateOfBirthLabel} · ${athlete.sexLabel}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    athlete.email?.let {
                        Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    athlete.medicalAlert?.let {
                        Text(
                            "Medical: $it",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                }
            }
        }
    }
}
