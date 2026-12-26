package com.vamshi.field.ui.roster

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import com.vamshi.field.ui.components.AppTopBar
import com.vamshi.field.ui.components.FieldLoadingState
import com.vamshi.field.ui.components.FieldOutlinedButton
import com.vamshi.field.ui.components.SampleBadge
import com.vamshi.field.ui.theme.ElectricBlue
import com.vamshi.field.ui.theme.primaryText

/**
 * Group Details: a group's roster with its own Upload a CSV. Opened by tapping a group on the
 * Roster's Groups tab. Testing and the group report are one tap away, so a group can go from an
 * uploaded class list to a testing event without detours.
 */
@Composable
fun GroupDetailsScreen(
    onNavigateBack: () -> Unit,
    onUploadCsv: (groupId: String) -> Unit,
    onStartTesting: (groupId: String) -> Unit,
    onViewReport: (groupId: String) -> Unit,
    onOpenAthlete: (athleteId: String) -> Unit,
    /** The CSV import pops back here with its summary; shown in this screen's snackbar. */
    importSummary: String? = null,
    onImportSummaryConsumed: () -> Unit = {},
    viewModel: GroupDetailsViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsState()

    LaunchedEffect(importSummary) {
        importSummary?.let {
            viewModel.onAction(GroupDetailsAction.OnShowUserMessage(it))
            onImportSummaryConsumed()
        }
    }
    LaunchedEffect(state.isGone) {
        if (state.isGone) onNavigateBack()
    }

    GroupDetailsContent(
        state = state,
        onAction = { action ->
            when (action) {
                GroupDetailsAction.OnNavigateBack -> onNavigateBack()
                GroupDetailsAction.OnUploadCsv -> onUploadCsv(viewModel.groupId)
                GroupDetailsAction.OnStartTesting -> onStartTesting(viewModel.groupId)
                GroupDetailsAction.OnViewReport -> onViewReport(viewModel.groupId)
                is GroupDetailsAction.OnOpenAthlete -> onOpenAthlete(action.athleteId)
                else -> viewModel.onAction(action)
            }
        },
    )
}

@Composable
fun GroupDetailsContent(
    state: GroupDetailsUiState,
    onAction: (GroupDetailsAction) -> Unit,
) {
    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(state.userMessage) {
        state.userMessage?.let {
            snackbarHostState.showSnackbar(it, duration = SnackbarDuration.Short, withDismissAction = true)
            onAction(GroupDetailsAction.OnDismissUserMessage)
        }
    }
    LaunchedEffect(state.errorMessage) {
        state.errorMessage?.let {
            snackbarHostState.showSnackbar(it, duration = SnackbarDuration.Long, withDismissAction = true)
            onAction(GroupDetailsAction.OnDismissError)
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            AppTopBar(
                title = state.groupName,
                navigationIcon = {
                    IconButton(onClick = { onAction(GroupDetailsAction.OnNavigateBack) }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    if (!state.isSample && !state.isLoading) GroupMenu(onAction)
                },
            )
        },
    ) { padding ->
        Box(
            Modifier
                .fillMaxSize()
                .padding(padding),
            contentAlignment = Alignment.TopCenter,
        ) {
            if (state.isLoading) {
                FieldLoadingState()
            } else {
                GroupDetailsBody(state, onAction, Modifier.widthIn(max = 720.dp).fillMaxSize())
            }
        }
    }

    if (state.showAddMembersSheet) {
        ManageGroupMembersSheet(
            allAthletes = state.roster,
            currentAthleteIds = state.memberIds,
            onDismiss = { onAction(GroupDetailsAction.OnDismissAddMembers) },
            onAddAthlete = { onAction(GroupDetailsAction.OnAddMember(it)) },
            onRemoveAthlete = { onAction(GroupDetailsAction.OnRequestRemoveMember(it)) },
        )
    }
    state.pendingRemoval?.let { member ->
        ConfirmationDialog(
            title = "Remove from Group",
            message = "Remove ${member.name} from ${state.groupName}? They stay on your roster, and their results are kept.",
            confirmText = "Remove",
            isDestructive = true,
            onConfirm = { onAction(GroupDetailsAction.OnConfirmRemoveMember) },
            onDismiss = { onAction(GroupDetailsAction.OnDismissRemoveMember) },
        )
    }
    if (state.showDeleteConfirmation) {
        ConfirmationDialog(
            title = "Delete Group",
            message = "Are you sure you want to delete \"${state.groupName}\"? Athletes in this group will remain in your roster, and past testing events will become ungrouped.",
            confirmText = "Delete",
            isDestructive = true,
            onConfirm = { onAction(GroupDetailsAction.OnConfirmDeleteGroup) },
            onDismiss = { onAction(GroupDetailsAction.OnDismissDeleteGroup) },
        )
    }
}

@Composable
private fun GroupMenu(onAction: (GroupDetailsAction) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { expanded = true }) {
            Icon(Icons.Default.MoreVert, contentDescription = "Group options")
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            DropdownMenuItem(
                text = { Text("Delete Group", color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.Medium) },
                leadingIcon = { Icon(Icons.Default.Delete, contentDescription = null, tint = MaterialTheme.colorScheme.error) },
                onClick = {
                    expanded = false
                    onAction(GroupDetailsAction.OnRequestDeleteGroup)
                },
            )
        }
    }
}

@Composable
private fun GroupDetailsBody(
    state: GroupDetailsUiState,
    onAction: (GroupDetailsAction) -> Unit,
    modifier: Modifier,
) {
    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(key = "header") { GroupHeaderCard(state, Modifier.padding(horizontal = 16.dp)) }

        item(key = "actions") {
            Column(
                Modifier.padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (state.isSample) {
                    Text(
                        "Sample group · members can't be changed",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = { onAction(GroupDetailsAction.OnUploadCsv) },
                            modifier = Modifier.weight(1f),
                        ) {
                            Icon(Icons.Default.UploadFile, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Upload a CSV", maxLines = 1)
                        }
                        FieldOutlinedButton(
                            onClick = { onAction(GroupDetailsAction.OnShowAddMembers) },
                            modifier = Modifier.weight(1f),
                        ) {
                            Icon(Icons.Default.PersonAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Add athletes", maxLines = 1)
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FieldOutlinedButton(
                        onClick = { onAction(GroupDetailsAction.OnStartTesting) },
                        enabled = state.hasMembers,
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Start testing", maxLines = 1)
                    }
                    FieldOutlinedButton(
                        onClick = { onAction(GroupDetailsAction.OnViewReport) },
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(Icons.AutoMirrored.Filled.TrendingUp, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Group report", maxLines = 1)
                    }
                }
            }
        }

        if (state.hasMembers) {
            item(key = "athletes_title") {
                Text(
                    "Athletes",
                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
            }
            item(key = "search") {
                SearchBar(
                    query = state.memberQuery,
                    onQueryChange = { onAction(GroupDetailsAction.OnMemberQueryChanged(it)) },
                    placeholder = "Search this group...",
                )
            }
            if (state.visibleMembers.isEmpty()) {
                item(key = "no_match") {
                    Text(
                        "No athlete in this group matches \"${state.memberQuery.trim()}\".",
                        modifier = Modifier.fillMaxWidth().padding(24.dp),
                        textAlign = TextAlign.Center,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            items(state.visibleMembers, key = { it.id }) { member ->
                GroupMemberRow(
                    member = member,
                    onOpen = { onAction(GroupDetailsAction.OnOpenAthlete(member.id)) },
                    onRemove = if (member.canRemove) {
                        { onAction(GroupDetailsAction.OnRequestRemoveMember(member.id)) }
                    } else null,
                    modifier = Modifier.padding(horizontal = 16.dp),
                )
            }
        } else {
            item(key = "empty") {
                Column(
                    Modifier.fillMaxWidth().padding(horizontal = 32.dp, vertical = 32.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text("No athletes yet", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    Text(
                        "Upload a CSV of this group's athletes, or add athletes already on your roster.",
                        textAlign = TextAlign.Center,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        item(key = "bottom_space") { Spacer(Modifier.height(24.dp)) }
    }
}

@Composable
private fun GroupHeaderCard(state: GroupDetailsUiState, modifier: Modifier) {
    val isDark = isSystemInDarkTheme()
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = if (isDark) MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f) else MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = if (isDark) 0.40f else 0.65f)),
    ) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Surface(
                modifier = Modifier.size(48.dp),
                shape = RoundedCornerShape(12.dp),
                color = if (isDark) ElectricBlue.copy(alpha = 0.20f) else ElectricBlue.copy(alpha = 0.12f),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(Icons.Default.Groups, contentDescription = null, tint = ElectricBlue)
                }
            }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        state.memberCountLabel,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    if (state.isSample) {
                        Spacer(Modifier.width(8.dp))
                        SampleBadge()
                    }
                }
                if (state.subtitle.isNotEmpty()) {
                    Text(
                        state.subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                state.medicalAlertLabel?.let {
                    Spacer(Modifier.height(4.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Warning, contentDescription = null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(it, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        }
    }
}

@Composable
private fun GroupMemberRow(
    member: GroupMemberItem,
    onOpen: () -> Unit,
    onRemove: (() -> Unit)?,
    modifier: Modifier,
) {
    val isDark = isSystemInDarkTheme()
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = if (isDark) MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f) else MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = if (isDark) 0.40f else 0.65f)),
    ) {
        Row(
            Modifier
                .clickable(onClick = onOpen)
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Surface(
                modifier = Modifier.size(40.dp),
                shape = RoundedCornerShape(10.dp),
                color = if (isDark) ElectricBlue.copy(alpha = 0.20f) else ElectricBlue.copy(alpha = 0.12f),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(member.initials, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primaryText)
                }
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        member.name,
                        modifier = Modifier.weight(1f, fill = false),
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (member.hasMedicalAlert) {
                        Spacer(Modifier.width(6.dp))
                        Icon(Icons.Default.Warning, contentDescription = "Medical Alert", tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(16.dp))
                    }
                }
                Text(member.detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (onRemove != null) {
                IconButton(onClick = onRemove) {
                    Icon(Icons.Default.Close, contentDescription = "Remove ${member.name} from group", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}
