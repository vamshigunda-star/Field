package com.vamshi.field.ui.quicktest

import com.vamshi.field.ui.util.countOf
import com.vamshi.field.domain.model.testing.BodySide
import com.vamshi.field.ui.components.SidePicker
import com.vamshi.field.domain.model.standards.scoreInputText
import com.vamshi.field.domain.model.standards.parseScore
import com.vamshi.field.domain.model.standards.formatScore
import com.vamshi.field.domain.model.standards.formatRangeBound
import com.vamshi.field.domain.model.standards.InputParadigm
import com.vamshi.field.domain.model.standards.TimeEntry
import com.vamshi.field.domain.model.standards.TimeEntryMode
import com.vamshi.field.ui.components.testing.TimeEntryModeToggle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Event
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.compose.foundation.isSystemInDarkTheme
import com.vamshi.field.ui.theme.PerformanceGreenDark
import com.vamshi.field.ui.theme.PerformanceGreenText
import com.vamshi.field.ui.theme.PerformanceGreenTextDark
import com.vamshi.field.domain.model.people.BiologicalSex
import com.vamshi.field.ui.components.AppTopBar
import com.vamshi.field.ui.components.MedicalAlertStrip
import com.vamshi.field.ui.components.testing.CategoryAccordionHeader
import com.vamshi.field.ui.components.testing.TestInputSwitcher
import com.vamshi.field.ui.components.testing.TestSelectionCard
import com.vamshi.field.ui.theme.*
import androidx.compose.material3.OutlinedCard
import com.vamshi.field.ui.theme.performanceZoneColors
import com.vamshi.field.ui.components.FieldLoadingState
import com.vamshi.field.ui.components.HeroNumber

@Composable
fun QuickTestScreen(
    onNavigateBack: () -> Unit,
    viewModel: QuickTestViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsState()

    BackHandler {
        if (uiState.step == QuickTestStep.ENTER_SCORES) {
            viewModel.onAction(QuickTestAction.OnNavigateBack)
        } else {
            onNavigateBack()
        }
    }

    QuickTestContent(
        uiState = uiState,
        onAction = { action ->
            when (action) {
                is QuickTestAction.OnNavigateBack -> {
                    if (uiState.step == QuickTestStep.ENTER_SCORES) {
                        viewModel.onAction(action)
                    } else {
                        onNavigateBack()
                    }
                }
                else -> viewModel.onAction(action)
            }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QuickTestContent(
    uiState: QuickTestUiState,
    onAction: (QuickTestAction) -> Unit
) {
    Scaffold(
        topBar = {
            AppTopBar(
                title = when (uiState.step) {
                    QuickTestStep.SETUP -> if (uiState.requireRegisteredAthlete) "Individual Test Setup" else "Quick Test Setup"
                    QuickTestStep.ENTER_SCORES -> "Enter Scores"
                    QuickTestStep.COMPLETE -> "Complete"
                },
                navigationIcon = {
                    IconButton(onClick = { onAction(QuickTestAction.OnNavigateBack) }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    if (uiState.isDeleting) {
                        CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.dp, color = Color.White)
                    }
                }
            )
        },
        bottomBar = {
            if (uiState.step == QuickTestStep.SETUP) {
                Surface(tonalElevation = 3.dp) {
                    val canStart = uiState.athleteSearchQuery.isNotBlank() &&
                                 (!uiState.requireRegisteredAthlete || uiState.selectedAthlete != null) &&
                                 uiState.selectedTestIds.isNotEmpty() &&
                                 (!uiState.isGuest || (uiState.guestAge.isNotBlank() && uiState.guestSex != BiologicalSex.UNSPECIFIED))

                    Column(modifier = Modifier.padding(16.dp)) {
                        if (!canStart) {
                            Text(
                                text = when {
                                    uiState.athleteSearchQuery.isBlank() -> "Enter an athlete name to continue"
                                    uiState.requireRegisteredAthlete && uiState.selectedAthlete == null -> "Select a registered athlete to continue"
                                    uiState.selectedTestIds.isEmpty() -> "Select at least one test"
                                    uiState.isGuest && uiState.guestAge.isBlank() -> "Enter guest age"
                                    uiState.isGuest && uiState.guestSex == BiologicalSex.UNSPECIFIED -> "Select guest sex"
                                    else -> ""
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(bottom = 8.dp)
                            )
                        }
                        Button(
                            onClick = { onAction(QuickTestAction.OnConfirmSetup) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(56.dp),
                            enabled = canStart,
                            shape = MaterialTheme.shapes.large,
                            elevation = ButtonDefaults.buttonElevation(
                                defaultElevation = 4.dp,
                                pressedElevation = 8.dp,
                                disabledElevation = 0.dp
                            ),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary,
                                disabledContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                                disabledContentColor = MaterialTheme.colorScheme.onSurfaceVariant
                            ),
                            border = if (!canStart) BorderStroke(1.dp, MaterialTheme.colorScheme.outline) else null
                        ) {
                            Icon(Icons.Default.PlayArrow, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text(
                                "Start Testing",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        },
        containerColor = MaterialTheme.colorScheme.background
    ) { padding ->
        when {
            uiState.isLoading -> FieldLoadingState("Loading...")
            uiState.errorMessage != null && uiState.categories.isEmpty() -> ErrorState(
                message = uiState.errorMessage,
                onDismiss = { onAction(QuickTestAction.OnDismissError) }
            )
            else -> {
                Box(modifier = Modifier.padding(padding)) {
                    when (uiState.step) {
                        QuickTestStep.SETUP -> SetupStep(uiState, onAction)
                        QuickTestStep.ENTER_SCORES -> EnterScoresStep(uiState, onAction)
                        QuickTestStep.COMPLETE -> CompleteStep(uiState, onAction)
                    }

                    // Floating error message if any
                    if (uiState.errorMessage != null) {
                        Snackbar(
                            modifier = Modifier.align(Alignment.BottomCenter).padding(16.dp),
                            action = {
                                TextButton(onClick = { onAction(QuickTestAction.OnDismissError) }) {
                                    Text("Dismiss")
                                }
                            }
                        ) {
                            Text(uiState.errorMessage)
                        }
                    }
                }
            }
        }
    }

    if (uiState.showDeleteConfirmation) {
        AlertDialog(
            onDismissRequest = { onAction(QuickTestAction.OnDismissDelete) },
            title = { Text("Delete Recorded Scores?") },
            text = { Text("This will permanently remove all scores recorded in this quick test session. This action cannot be undone.") },
            confirmButton = {
                Button(
                    onClick = { onAction(QuickTestAction.OnConfirmDelete) },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) {
                    Text("Delete All")
                }
            },
            dismissButton = {
                TextButton(onClick = { onAction(QuickTestAction.OnDismissDelete) }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SetupStep(
    uiState: QuickTestUiState,
    onAction: (QuickTestAction) -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Spacer(modifier = Modifier.height(4.dp))
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Athlete Search / Input Field
                OutlinedTextField(
                    value = uiState.athleteSearchQuery,
                    onValueChange = { onAction(QuickTestAction.OnAthleteQueryChange(it)) },
                    label = { Text(if (uiState.requireRegisteredAthlete) "Registered Athlete" else "Athlete Name") },
                    placeholder = {
                        Text(
                            if (uiState.requireRegisteredAthlete) "Search registered athletes..." else "Enter athlete name..."
                        )
                    },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    leadingIcon = {
                        Icon(
                            Icons.Default.Person,
                            contentDescription = "Athlete",
                            modifier = Modifier.size(20.dp),
                            tint = MaterialTheme.colorScheme.primary
                        )
                    },
                    trailingIcon = {
                        if (uiState.selectedAthlete != null) {
                            Icon(
                                Icons.Default.CheckCircle,
                                contentDescription = "Selected",
                                tint = if (isSystemInDarkTheme()) PerformanceGreenTextDark else PerformanceGreenText,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    },
                    textStyle = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                    shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = MaterialTheme.colorScheme.primary,
                        unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
                        focusedLabelColor = MaterialTheme.colorScheme.primary,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                        focusedContainerColor = MaterialTheme.colorScheme.surface
                    )
                )

                // Search Suggestions
                if (uiState.matchingAthletes.isNotEmpty()) {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        color = MaterialTheme.colorScheme.surface,
                        shadowElevation = 2.dp
                    ) {
                        Column {
                            uiState.matchingAthletes.take(4).forEachIndexed { index, athlete ->
                                ListItem(
                                    headlineContent = { Text(athlete.fullName, fontWeight = FontWeight.SemiBold) },
                                    supportingContent = { Text(athlete.sex.name.lowercase().replaceFirstChar { it.uppercase() }, style = MaterialTheme.typography.bodySmall) },
                                    leadingContent = {
                                        Box(
                                            Modifier
                                                .size(32.dp)
                                                .background(MaterialTheme.colorScheme.primary, CircleShape),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                athlete.firstName.firstOrNull()?.uppercase() ?: "A",
                                                color = Color.White,
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                    },
                                    modifier = Modifier.clickable { onAction(QuickTestAction.OnSelectAthlete(athlete)) }
                                )
                                if (index < uiState.matchingAthletes.take(4).size - 1) {
                                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                                }
                            }
                        }
                    }
                }

                // Event Name Field
                OutlinedTextField(
                    value = uiState.eventName,
                    onValueChange = { onAction(QuickTestAction.OnSetEventName(it)) },
                    label = { Text("Event Name (Optional)") },
                    placeholder = { Text("e.g. Morning Assessment") },
                    leadingIcon = {
                        Icon(
                            Icons.Default.Event,
                            contentDescription = "Event Name",
                            modifier = Modifier.size(20.dp),
                            tint = MaterialTheme.colorScheme.primary
                        )
                    },
                    textStyle = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = MaterialTheme.colorScheme.primary,
                        unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
                        focusedLabelColor = MaterialTheme.colorScheme.primary,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                        focusedContainerColor = MaterialTheme.colorScheme.surface
                    )
                )
            }
        }

        if (uiState.isGuest && uiState.athleteSearchQuery.isNotBlank()) {
            item {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    shadowElevation = 1.dp
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            "Guest Details (Required for Percentiles)",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = uiState.guestAge,
                                onValueChange = { if (it.all { char -> char.isDigit() }) onAction(QuickTestAction.OnSetGuestAge(it)) },
                                label = { Text("Age") },
                                modifier = Modifier.weight(1f),
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                shape = RoundedCornerShape(12.dp),
                                textStyle = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = MaterialTheme.colorScheme.primary,
                                    unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
                                    unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                                    focusedContainerColor = MaterialTheme.colorScheme.surface
                                )
                            )

                            var expanded by remember { mutableStateOf(false) }
                            Box(modifier = Modifier.weight(1f)) {
                                OutlinedTextField(
                                    value = uiState.guestSex.name.lowercase().replaceFirstChar { it.uppercase() },
                                    onValueChange = {},
                                    readOnly = true,
                                    label = { Text("Sex") },
                                    modifier = Modifier.fillMaxWidth(),
                                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
                                    shape = RoundedCornerShape(12.dp),
                                    textStyle = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedBorderColor = MaterialTheme.colorScheme.primary,
                                        unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
                                        focusedContainerColor = MaterialTheme.colorScheme.surface,
                                        unfocusedContainerColor = MaterialTheme.colorScheme.surface
                                    ),
                                    interactionSource = remember { MutableInteractionSource() }
                                        .also { interactionSource ->
                                            LaunchedEffect(interactionSource) {
                                                interactionSource.interactions.collect {
                                                    if (it is PressInteraction.Release) {
                                                        expanded = !expanded
                                                    }
                                                }
                                            }
                                        }
                                )
                                DropdownMenu(
                                    expanded = expanded,
                                    onDismissRequest = { expanded = false },
                                    modifier = Modifier.background(MaterialTheme.colorScheme.surface)
                                ) {
                                    BiologicalSex.entries.filter { it != BiologicalSex.UNSPECIFIED }.forEach { sex ->
                                        DropdownMenuItem(
                                            text = { Text(sex.name.lowercase().replaceFirstChar { it.uppercase() }) },
                                            onClick = {
                                                onAction(QuickTestAction.OnSetGuestSex(sex))
                                                expanded = false
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        if (uiState.categories.isNotEmpty()) {
            item {
                Spacer(modifier = Modifier.height(2.dp))
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.8f)),
                    shadowElevation = 1.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Select Tests",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = MaterialTheme.colorScheme.primaryContainer
                                ) {
                                    Text(
                                        text = "${uiState.allTests.size} Tests Available",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant
                                ) {
                                    Text(
                                        text = "${uiState.categories.size} Categories",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                            }
                        }
                        Text(
                            text = "Choose one or more tests from the categories below. Tap any category to expand tests.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            uiState.categories.forEach { category ->
                val isExpanded = category.id == uiState.expandedCategoryId
                val categoryTests = uiState.allTests.filter { it.categoryId == category.id }
                val selectedCount = categoryTests.count { it.id in uiState.selectedTestIds }
                val visual = getCategoryVisual(category.name, category.radarAxis)

                item(key = "category_${category.id}") {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(
                            width = 1.dp,
                            color = if (isExpanded) {
                                visual.accentColor.copy(alpha = 0.35f)
                            } else {
                                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.50f)
                            }
                        ),
                        shadowElevation = if (isExpanded) 1.5.dp else 0.dp,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            CategoryAccordionHeader(
                                name = category.name,
                                radarAxis = category.radarAxis,
                                selectedCount = selectedCount,
                                totalCount = categoryTests.size,
                                isExpanded = isExpanded,
                                onClick = { onAction(QuickTestAction.OnToggleCategoryExpanded(category.id)) },
                                isDocked = true
                            )

                            if (isExpanded) {
                                HorizontalDivider(
                                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f),
                                    thickness = 1.dp
                                )
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    categoryTests.forEach { test ->
                                        TestSelectionCard(
                                            test = test,
                                            isSelected = test.id in uiState.selectedTestIds,
                                            onToggle = { onAction(QuickTestAction.OnToggleTest(test.id)) },
                                            accentColor = visual.accentColor
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EnterScoresStep(
    uiState: QuickTestUiState,
    onAction: (QuickTestAction) -> Unit
) {
    var editingTest by remember { mutableStateOf<com.vamshi.field.domain.model.standards.FitnessTest?>(null) }
    // Side being entered for a bilateral test; chosen when the card is tapped.
    var editingSide by remember { mutableStateOf<BodySide?>(null) }
    
    Column(modifier = Modifier.fillMaxSize()) {
        // Athlete Banner
        Surface(
            modifier = Modifier.fillMaxWidth(),
            color = if (uiState.isGuest) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.primary
        ) {
            Row(
                modifier = Modifier.padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Box(
                    modifier = Modifier.size(48.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.2f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Default.Person, contentDescription = null, tint = Color.White, modifier = Modifier.size(28.dp))
                }
                Column {
                    Text(
                        if (uiState.isGuest) "${uiState.athleteSearchQuery} (Guest)" 
                        else uiState.selectedAthlete?.fullName ?: "Unknown",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                    Text(
                        "${uiState.headlineResults.size}/${uiState.selectedTests.size} Tests Completed",
                        style = MaterialTheme.typography.labelMedium,
                        color = Color.White.copy(alpha = 0.8f)
                    )
                }
            }
        }

        uiState.selectedAthlete?.let { athlete ->
            MedicalAlertStrip(
                medicalAlert = athlete.medicalAlert,
                isRestricted = athlete.isRestricted,
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp)
            )
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
            contentPadding = PaddingValues(vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            items(uiState.selectedTests, key = { it.id }) { test ->
                val savedResult = uiState.recordedResults.find { it.testId == test.id }
                val leftSaved = uiState.recordedResults.find { it.testId == test.id && it.side == BodySide.LEFT }
                val rightSaved = uiState.recordedResults.find { it.testId == test.id && it.side == BodySide.RIGHT }

                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                    shape = RoundedCornerShape(12.dp),
                    onClick = {
                        // Bilateral: open on the side still missing, right first.
                        editingSide = if (test.isBilateral) {
                            if (rightSaved != null && leftSaved == null) BodySide.LEFT else BodySide.RIGHT
                        } else null
                        editingTest = test
                    }
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                test.name, 
                                style = MaterialTheme.typography.titleMedium, 
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                test.unit,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        
                        Spacer(modifier = Modifier.width(16.dp))
                        
                        if (test.isBilateral) {
                            Row(modifier = Modifier.width(140.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Box(modifier = Modifier.weight(1f)) { QuickTestScoreCell(savedResult = leftSaved, sideLabel = BodySide.LEFT.shortLabel) }
                                Box(modifier = Modifier.weight(1f)) { QuickTestScoreCell(savedResult = rightSaved, sideLabel = BodySide.RIGHT.shortLabel) }
                            }
                        } else Box(modifier = Modifier.width(100.dp)) {
                            QuickTestScoreCell(savedResult = savedResult)
                        }
                    }
                }
            }
            
            item {
                val canComplete = uiState.headlineResults.isNotEmpty()
                val buttonTitle = if (uiState.requireRegisteredAthlete) "Complete Test" else "Complete Quick Test"

                Spacer(modifier = Modifier.height(24.dp))
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (!canComplete) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                        ) {
                            Text(
                                text = "Enter a test result before completing this test.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                            )
                        }
                    }
                    Button(
                        onClick = { onAction(QuickTestAction.OnCompleteTest) },
                        modifier = Modifier.fillMaxWidth().height(56.dp),
                        enabled = canComplete,
                        shape = RoundedCornerShape(28.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            disabledContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                            disabledContentColor = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    ) {
                        Text(
                            buttonTitle,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }

    if (editingTest != null) {
        val test = editingTest!!
        val side = editingSide
        val savedResult = uiState.recordedResults.find { it.testId == test.id && it.side == side }

        QuickScoreEntryDialog(
            side = side,
            onSideChange = { editingSide = it },
            testName = test.name,
            unit = test.unit,
            inputParadigm = test.inputParadigm,
            currentResult = savedResult,
            validMin = test.validMin,
            validMax = test.validMax,
            stageLimits = com.vamshi.field.domain.model.standards.StageLimits.forTest(test.id),
            onDismiss = { editingTest = null },
            onSave = { score ->
                onAction(QuickTestAction.OnSaveScore(test.id, score, side))
                editingTest = null
            },
            onDeleteSaved = {
                onAction(QuickTestAction.OnDeleteScore(test.id, side))
                editingTest = null
            }
        )
    }
}

@Composable
fun QuickTestScoreCell(savedResult: RecordedTestResult?, sideLabel: String? = null) {
    // Zone colours come from the shared mapping so QuickTest agrees with the grid and reports.
    val zone = performanceZoneColors(savedResult?.percentile, alpha = 0.7f)
    val (bgColor, textColor) = when {
        savedResult == null -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f) to MaterialTheme.colorScheme.primary
        else -> zone.background to zone.text
    }

    val cellBorder = if (savedResult == null) {
        BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f))
    } else null

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .height(56.dp),
        shape = RoundedCornerShape(8.dp),
        color = bgColor,
        border = cellBorder,
        shadowElevation = if (savedResult != null) 1.dp else 0.dp
    ) {
        Box(
            modifier = Modifier.fillMaxSize().resultEntrance(savedResult?.rawScore),
            contentAlignment = Alignment.Center
        ) {
            if (sideLabel != null) {
                Text(
                    sideLabel,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = textColor.copy(alpha = 0.7f),
                    modifier = Modifier.align(Alignment.TopStart).padding(start = 6.dp, top = 3.dp)
                )
            }
            if (savedResult != null) {
                val scoreText = formatScore(savedResult.rawScore, savedResult.inputParadigm)
                // Colour carries the zone; screen readers get the zone name (see TestingGridComponents).
                Column(
                    modifier = Modifier.semantics { contentDescription = "$scoreText, ${zone.label}" },
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(scoreText, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = textColor)
                }
            } else {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        Icons.Default.Edit,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        if (sideLabel != null) "Enter" else "Enter Result",
                        color = MaterialTheme.colorScheme.primary,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
}

@Composable
fun QuickScoreEntryDialog(
    testName: String,
    unit: String,
    inputParadigm: com.vamshi.field.domain.model.standards.InputParadigm,
    currentResult: RecordedTestResult?,
    onDismiss: () -> Unit,
    onSave: (Double) -> Unit,
    onDeleteSaved: () -> Unit,
    validMin: Double? = null,
    validMax: Double? = null,
    stageLimits: com.vamshi.field.domain.model.standards.StageLimits? = null,
    // Bilateral tests: the side being entered. Null hides the picker.
    side: BodySide? = null,
    onSideChange: (BodySide) -> Unit = {}
) {
    // Long runs can be typed as "4:32"; the score is still saved in seconds.
    val offersMinutes = inputParadigm == InputParadigm.CHRONO && TimeEntry.offersMinutes(unit, validMax)
    var timeMode by remember(currentResult) {
        mutableStateOf(
            if (offersMinutes) TimeEntry.defaultMode(unit, validMin, validMax) else TimeEntryMode.SECONDS
        )
    }
    var scoreText by remember(currentResult, side) {
        mutableStateOf(currentResult?.let { scoreInputText(it.rawScore, inputParadigm, timeMode) } ?: "")
    }
    val scrollState = rememberScrollState()
    val parsedSeconds = parseScore(scoreText, inputParadigm, timeMode)

    val isInRange = if (scoreText.isEmpty()) false else {
        val score = parsedSeconds
        if (score != null) {
            val validMinCheck = validMin?.let { score >= it } ?: true
            val validMaxCheck = validMax?.let { score <= it } ?: true
            validMinCheck && validMaxCheck
        } else false
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = null,
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp)
                    .verticalScroll(scrollState),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(testName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(unit, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (side != null) {
                    SidePicker(selected = side, onSelect = onSideChange, modifier = Modifier.fillMaxWidth())
                }
                if (offersMinutes) {
                    TimeEntryModeToggle(
                        mode = timeMode,
                        onModeChange = { newMode ->
                            // Convert what's typed rather than clearing it: 272 ↔ 4:32.
                            scoreText = parsedSeconds?.let { scoreInputText(it, inputParadigm, newMode) } ?: ""
                            timeMode = newMode
                        }
                    )
                }
                Surface(modifier = Modifier.fillMaxWidth().height(72.dp), shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.surfaceVariant) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(scoreText.ifEmpty { "—" }, style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.Bold)
                    }
                }
                if (timeMode == TimeEntryMode.MINUTES_SECONDS && parsedSeconds != null) {
                    // What will actually be saved, so "4:32" is visibly understood as 272 s.
                    Text(
                        "= ${TimeEntry.secondsLabel(parsedSeconds)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (!isInRange && scoreText.isNotEmpty()) {
                    Text(
                        text = buildString {
                            append("Valid range: ")
                            if (validMin != null) append("≥ ${formatRangeBound(validMin, inputParadigm, timeMode)}")
                            if (validMin != null && validMax != null) append(" and ")
                            if (validMax != null) append("≤ ${formatRangeBound(validMax, inputParadigm, timeMode)}")
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
                TestInputSwitcher(
                    paradigm = inputParadigm,
                    currentValue = scoreText,
                    onValueChange = { scoreText = it },
                    onSubmit = {
                        if (isInRange) {
                            parsedSeconds?.let { onSave(it) }
                        }
                    },
                    allowNegative = (validMin ?: 0.0) < 0.0,
                    stageLimits = stageLimits,
                    timeMode = timeMode
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (currentResult != null) {
                        TextButton(onClick = onDeleteSaved, modifier = Modifier.weight(1f)) {
                            Text("Delete saved", color = MaterialTheme.colorScheme.error)
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        }
    )
}

@Composable
private fun CompleteStep(
    uiState: QuickTestUiState,
    onAction: (QuickTestAction) -> Unit
) {
    val results = uiState.recordedResults
    // One per test: a bilateral test counts once, at its weaker side.
    val percentiles = uiState.headlineResults.mapNotNull { it.percentile }
    val avg = if (percentiles.isNotEmpty()) percentiles.average().toInt() else null

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier
                        .size(64.dp)
                        .clip(CircleShape)
                        .background(if (isSystemInDarkTheme()) PerformanceGreenDark else PerformanceGreenText),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.Default.Check,
                        contentDescription = "Success",
                        tint = Color.White,
                        modifier = Modifier.size(36.dp)
                    )
                }
                Spacer(Modifier.height(16.dp))
                val titleText = if (uiState.requireRegisteredAthlete) "Test Successfully Recorded" else "Quick Test Completed"
                Text(
                    titleText,
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(8.dp))
                val athleteName = if (uiState.isGuest) "${uiState.athleteSearchQuery} (Guest)" else (uiState.selectedAthlete?.fullName ?: "athlete")
                Text(
                    text = if (uiState.isGuest)
                        "Result successfully recorded for $athleteName."
                    else
                        "Result successfully recorded and saved to $athleteName's history.",
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Medium,
                    textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "${countOf(uiState.headlineResults.size, "test")} recorded successfully.",
                    style = MaterialTheme.typography.bodyMedium,
                    textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        if (avg != null) {
            item {
                OverallStandingCard(avgPercentile = avg)
            }
        }

        if (results.isNotEmpty()) {
            item {
                Text(
                    "Results",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(top = 8.dp)
                )
            }
            items(results, key = { "${it.testId}:${it.side}" }) { r -> ResultCard(result = r) }
        }

        item {
            Spacer(Modifier.height(16.dp))
            Button(
                onClick = { onAction(QuickTestAction.OnNavigateBack) },
                modifier = Modifier.fillMaxWidth().height(56.dp),
                shape = MaterialTheme.shapes.large,
                elevation = ButtonDefaults.buttonElevation(defaultElevation = 4.dp)
            ) {
                Text("Back to Dashboard", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            }

            if (!uiState.isGuest) {
                Spacer(Modifier.height(12.dp))
                OutlinedButton(
                    onClick = { onAction(QuickTestAction.OnRequestDelete) },
                    modifier = Modifier.fillMaxWidth().height(56.dp),
                    shape = MaterialTheme.shapes.large,
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error)
                ) {
                    Icon(Icons.Default.Delete, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Delete These Results", style = MaterialTheme.typography.titleMedium)
                }
            }
        }
    }
}

@Composable
private fun zoneFor(percentile: Int?): Triple<Color, Color, String> {
    val zone = performanceZoneColors(percentile)
    return Triple(zone.background, zone.text, zone.label)
}

@Composable
private fun OverallStandingCard(avgPercentile: Int) {
    val (bg, fg, label) = zoneFor(avgPercentile)
    ElevatedCard(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.elevatedCardColors(containerColor = bg)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(20.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column {
                Text("Overall Standing", style = MaterialTheme.typography.labelLarge, color = fg.copy(alpha = 0.85f))
                Spacer(Modifier.height(4.dp))
                Text(label, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = fg)
            }
            Column(horizontalAlignment = Alignment.End) {
                HeroNumber(
                    value = avgPercentile,
                    suffix = "%",
                    style = MaterialTheme.typography.displaySmall,
                    fontWeight = FontWeight.Black,
                    color = fg
                )
                Text("avg percentile", style = MaterialTheme.typography.labelSmall, color = fg.copy(alpha = 0.85f))
            }
        }
    }
}

@Composable
private fun ResultCard(result: RecordedTestResult) {
    val (bg, fg, label) = zoneFor(result.percentile)
    OutlinedCard(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    result.side?.let { "${result.testName} (${it.label})" } ?: result.testName,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    "${formatScore(result.rawScore, result.inputParadigm)} ${result.unit}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    result.classification ?: label,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = bg,
                modifier = Modifier.size(width = 72.dp, height = 56.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    if (result.percentile != null) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                "${result.percentile}",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Black,
                                color = fg
                            )
                            Text("pctile", style = MaterialTheme.typography.labelSmall, color = fg.copy(alpha = 0.85f))
                        }
                    } else {
                        Text("—", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = fg)
                    }
                }
            }
        }
    }
}

@Composable
private fun ErrorState(message: String, onDismiss: () -> Unit) {
    EmptyState(
        icon = Icons.Default.ErrorOutline,
        title = "An error occurred",
        message = message,
        actionLabel = "Dismiss",
        onAction = onDismiss
    )
}

@Composable
private fun EmptyState(
    icon: ImageVector,
    title: String,
    message: String,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null
) {
    Column(
        modifier = Modifier.fillMaxSize().padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(icon, null, modifier = Modifier.size(64.dp), tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.5f))
        Spacer(Modifier.height(16.dp))
        Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(8.dp))
        Text(message, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (actionLabel != null && onAction != null) {
            Spacer(Modifier.height(24.dp))
            Button(onClick = onAction) { Text(actionLabel) }
        }
    }
}
