package com.vamshi.field.ui.roster

import com.vamshi.field.ui.theme.primaryText
import com.vamshi.field.ui.components.FieldTextButton
import com.vamshi.field.ui.util.countOf
import androidx.compose.foundation.verticalScroll
import androidx.compose.animation.*
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import com.vamshi.field.ui.tour.TourTargetId
import com.vamshi.field.ui.tour.tourTarget
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.isSystemInDarkTheme
import com.vamshi.field.domain.model.people.BiologicalSex
import com.vamshi.field.domain.model.people.Group
import com.vamshi.field.domain.model.people.Individual
import com.vamshi.field.ui.components.AppFilterChip
import com.vamshi.field.ui.components.SampleBadge
import com.vamshi.field.ui.components.SampleDataBanner
import com.vamshi.field.domain.model.demo.DemoDataIds
import com.vamshi.field.ui.theme.ElectricBlue
import java.util.*

@Composable
fun RosterTabRow(
    currentTab: RosterTab,
    onTabSelected: (RosterTab) -> Unit,
    athleteCount: Int,
    groupCount: Int
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        AppFilterChip(
            label = "Athletes ($athleteCount)",
            isSelected = currentTab == RosterTab.ATHLETES,
            onClick = { onTabSelected(RosterTab.ATHLETES) }
        )
        AppFilterChip(
            label = "Groups ($groupCount)",
            isSelected = currentTab == RosterTab.GROUPS,
            onClick = { onTabSelected(RosterTab.GROUPS) }
        )
    }
}

@Composable
fun AthleteFilterRow(
    selectedSexFilters: Set<BiologicalSex>,
    selectedAgeRange: AthleteAgeRange?,
    onSexToggled: (BiologicalSex) -> Unit,
    onAgeRangeSelected: (AthleteAgeRange?) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            AppFilterChip(
                label = "Male",
                isSelected = BiologicalSex.MALE in selectedSexFilters,
                onClick = { onSexToggled(BiologicalSex.MALE) }
            )
            AppFilterChip(
                label = "Female",
                isSelected = BiologicalSex.FEMALE in selectedSexFilters,
                onClick = { onSexToggled(BiologicalSex.FEMALE) }
            )
        }
        // Scrolls rather than splitting the width five ways: equal weights truncated
        // "Adults 20-40" and "Adults 41-62" to an identical "Adults".
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            AthleteAgeRange.entries.forEach { range ->
                AppFilterChip(
                    label = range.label,
                    isSelected = selectedAgeRange == range,
                    onClick = { onAgeRangeSelected(if (selectedAgeRange == range) null else range) },
                    compact = true
                )
            }
        }
    }
}

@Composable
fun AthleteTabContent(
    uiState: RosterUiState,
    onAction: (RosterAction) -> Unit
) {
    Column(modifier = Modifier.fillMaxSize()) {
        SearchBar(
            query = uiState.athleteSearchQuery,
            onQueryChange = { onAction(RosterAction.OnAthleteSearchQueryChanged(it)) },
            placeholder = "Search athletes..."
        )

        AthleteFilterRow(
            selectedSexFilters = uiState.selectedSexFilters,
            selectedAgeRange = uiState.selectedAgeRange,
            onSexToggled = { onAction(RosterAction.OnSexFilterToggled(it)) },
            onAgeRangeSelected = { onAction(RosterAction.OnAgeRangeFilterSelected(it)) }
        )

        LazyColumn(
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            if (uiState.showSampleDataBanner) {
                item(key = "sample_data_banner") {
                    SampleDataBanner(
                        onHideClick = { onAction(RosterAction.OnHideSampleData) },
                        onDismissClick = { onAction(RosterAction.OnDismissSampleBanner) }
                    )
                }
            }
            items(uiState.filteredAthletes, key = { it.id }) { athlete ->
                val isSelected = uiState.selectedAthleteIds.contains(athlete.id)
                val groups = uiState.athleteGroups[athlete.id] ?: emptyList()

                SwipeableAthleteCard(
                    athlete = athlete,
                    groups = groups,
                    isSelected = isSelected,
                    isSample = DemoDataIds.isSampleAthlete(athlete.id),
                    onToggleSelection = { onAction(RosterAction.OnToggleAthleteSelection(athlete.id)) },
                    onDelete = { onAction(RosterAction.OnDeleteAthlete(athlete.id)) },
                    onEdit = { onAction(RosterAction.OnEditAthlete(athlete.id)) },
                    onClick = { onAction(RosterAction.OnNavigateToAthleteReport(athlete.id)) }
                )
            }
            item {
                Text(
                    "← Swipe left to delete",
                    modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                    textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            item { Spacer(modifier = Modifier.height(80.dp)) }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SwipeableAthleteCard(
    athlete: Individual,
    groups: List<Group>,
    isSelected: Boolean,
    onToggleSelection: () -> Unit,
    onDelete: () -> Unit,
    onEdit: () -> Unit,
    onClick: () -> Unit,
    isSample: Boolean = false
) {
    // A sample athlete still answers the swipe: onDelete shows the read-only message.
    val dismissState = rememberSwipeToDismissBoxState(
        confirmValueChange = {
            if (it == SwipeToDismissBoxValue.EndToStart) {
                onDelete()
                false // Don't dismiss yet, wait for confirmation dialog
            } else false
        }
    )

    SwipeToDismissBox(
        state = dismissState,
        enableDismissFromStartToEnd = false,
        backgroundContent = {
            // Drawn at all times, not only while swiping — so it must be transparent at
            // rest. The card above it is translucent in dark mode, and a solid errorContainer
            // here bleeds through and tints every athlete card maroon.
            val isSwiping = dismissState.targetValue != SwipeToDismissBoxValue.Settled
            val color by animateColorAsState(
                targetValue = if (isSwiping) MaterialTheme.colorScheme.errorContainer else Color.Transparent,
                label = "swipeBackground"
            )
            Box(
                Modifier
                    .fillMaxSize()
                    .clip(RoundedCornerShape(14.dp))
                    .background(color)
                    .padding(horizontal = 20.dp),
                contentAlignment = Alignment.CenterEnd
            ) {
                if (isSwiping) {
                    Icon(Icons.Default.Delete, contentDescription = "Delete", tint = MaterialTheme.colorScheme.error)
                }
            }
        }
    ) {
        ModernAthleteCard(
            athlete = athlete,
            groups = groups,
            isSelected = isSelected,
            onToggleSelection = onToggleSelection,
            onEdit = onEdit,
            onClick = onClick,
            isSample = isSample
        )
    }
}

@Composable
fun ModernAthleteCard(
    athlete: Individual,
    groups: List<Group>,
    isSelected: Boolean,
    onToggleSelection: () -> Unit,
    onEdit: () -> Unit,
    onClick: () -> Unit,
    isSample: Boolean = false
) {
    var menuExpanded by remember { mutableStateOf(false) }
    val initials = "${athlete.firstName.first()}${athlete.lastName.first()}".uppercase()
    val isRestricted = athlete.isRestricted || athlete.medicalAlert != null
    val isDark = isSystemInDarkTheme()
    
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() },
        shape = RoundedCornerShape(14.dp),
        color = if (isDark) MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f) else MaterialTheme.colorScheme.surface,
        shadowElevation = 0.dp,
        border = BorderStroke(
            width = 1.dp,
            color = if (isSelected) ElectricBlue else MaterialTheme.colorScheme.outlineVariant.copy(alpha = if (isDark) 0.40f else 0.65f)
        )
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Custom Checkbox
            Box(
                modifier = Modifier
                    .size(24.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(
                        if (isSelected) ElectricBlue 
                        else if (isDark) MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f) 
                        else MaterialTheme.colorScheme.surface
                    )
                    .border(
                        1.dp, 
                        if (isSelected) ElectricBlue else MaterialTheme.colorScheme.outlineVariant.copy(alpha = if (isDark) 0.60f else 0.80f), 
                        RoundedCornerShape(6.dp)
                    )
                    .clickable { onToggleSelection() },
                contentAlignment = Alignment.Center
            ) {
                if (isSelected) {
                    Icon(Icons.Default.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                }
            }

            Spacer(modifier = Modifier.width(12.dp))

            // Squircle Avatar
            Surface(
                modifier = Modifier.size(40.dp),
                shape = RoundedCornerShape(10.dp),
                // Always blue: the warning icon beside the name carries the medical alert, so the
                // tile doesn't need to repeat it in the error colour.
                color = ElectricBlue.copy(alpha = if (isDark) 0.20f else 0.12f)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        initials, 
                        fontWeight = FontWeight.Bold, 
                        fontSize = 14.sp,
                        color = MaterialTheme.colorScheme.primaryText
                    )
                }
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        athlete.fullName,
                        modifier = Modifier.weight(1f, fill = false),
                        style = MaterialTheme.typography.titleMedium.copy(fontSize = 15.5.sp),
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    if (isRestricted) {
                        Spacer(modifier = Modifier.width(6.dp))
                        Icon(Icons.Default.Warning, contentDescription = "Medical Alert", tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(16.dp))
                    }
                    if (isSample) {
                        Spacer(modifier = Modifier.width(6.dp))
                        SampleBadge()
                    }
                }
                Text(
                    "Age ${athlete.currentAge} • ${athlete.sex.name.lowercase().replaceFirstChar { it.uppercase() }}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                
                if (groups.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        groups.take(3).forEach { group ->
                            Surface(
                                color = if (isDark) MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.60f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.70f),
                                shape = RoundedCornerShape(5.dp)
                            ) {
                                Text(
                                    group.name,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontWeight = FontWeight.Medium,
                                    fontSize = 10.5.sp
                                )
                            }
                        }
                    }
                }
            }

            Box {
                IconButton(onClick = { menuExpanded = true }) {
                    Icon(
                        Icons.Default.MoreVert,
                        contentDescription = "Athlete options",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                DropdownMenu(
                    expanded = menuExpanded,
                    onDismissRequest = { menuExpanded = false }
                ) {
                    DropdownMenuItem(
                        text = { Text("Edit details", fontWeight = FontWeight.Medium) },
                        leadingIcon = { Icon(Icons.Default.Edit, contentDescription = null) },
                        onClick = {
                            menuExpanded = false
                            onEdit()
                        }
                    )
                }
            }
        }
    }
}

@Composable
fun GroupsTabContent(
    uiState: RosterUiState,
    onAction: (RosterAction) -> Unit,
    tourGroupId: String? = null
) {
    val listState = rememberLazyListState()
    LaunchedEffect(tourGroupId) {
        val index = uiState.filteredGroups.indexOfFirst { it.id == tourGroupId }
        if (index >= 0) listState.animateScrollToItem(index)
    }
    Column(modifier = Modifier.fillMaxSize()) {
        SearchBar(
            query = uiState.groupSearchQuery,
            onQueryChange = { onAction(RosterAction.OnGroupSearchQueryChanged(it)) },
            placeholder = "Search groups..."
        )

        LazyColumn(
            state = listState,
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            if (uiState.showSampleDataBanner) {
                item(key = "sample_data_banner") {
                    SampleDataBanner(
                        onHideClick = { onAction(RosterAction.OnHideSampleData) },
                        onDismissClick = { onAction(RosterAction.OnDismissSampleBanner) }
                    )
                }
            }
            items(uiState.filteredGroups, key = { it.id }) { group ->
                val isExpanded = uiState.expandedGroupIds.contains(group.id)
                val members = uiState.groupMembers[group.id] ?: emptyList()
                
                ModernGroupCard(
                    group = group,
                    members = members,
                    isExpanded = isExpanded,
                    isSample = DemoDataIds.isSampleGroup(group.id),
                    onOpen = { onAction(RosterAction.OnOpenGroup(group.id)) },
                    onRemoveMember = { athleteId -> onAction(RosterAction.OnRemoveAthleteFromGroup(group.id, athleteId)) },
                    onAddMember = { onAction(RosterAction.OnShowManageMembersDialog(group.id)) },
                    onDeleteGroup = { onAction(RosterAction.OnDeleteGroup(group)) },
                    modifier = if (group.id == tourGroupId) Modifier.tourTarget(TourTargetId.ROSTER_GROUP_CARD) else Modifier
                )
            }
            item { Spacer(modifier = Modifier.height(80.dp)) }
        }
    }
}

@Composable
fun ModernGroupCard(
    group: Group,
    members: List<Individual>,
    /** Expanded in place only by the app tour; a tap opens Group Details via [onOpen]. */
    isExpanded: Boolean,
    onOpen: () -> Unit,
    onRemoveMember: (String) -> Unit,
    onAddMember: () -> Unit,
    onDeleteGroup: () -> Unit,
    modifier: Modifier = Modifier,
    isSample: Boolean = false
) {
    val rotation by animateFloatAsState(if (isExpanded) 90f else 0f)
    val isDark = isSystemInDarkTheme()
    var menuExpanded by remember { mutableStateOf(false) }

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = if (isDark) MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f) else MaterialTheme.colorScheme.surface,
        shadowElevation = 0.dp,
        border = BorderStroke(
            width = 1.dp,
            color = if (isExpanded) ElectricBlue.copy(alpha = 0.4f) else MaterialTheme.colorScheme.outlineVariant.copy(alpha = if (isDark) 0.40f else 0.65f)
        )
    ) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onOpen() }
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    modifier = Modifier.size(40.dp),
                    shape = RoundedCornerShape(10.dp),
                    color = if (isDark) ElectricBlue.copy(alpha = 0.20f) else ElectricBlue.copy(alpha = 0.12f)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            Icons.Default.Groups,
                            contentDescription = null,
                            tint = ElectricBlue
                        )
                    }
                }

                Spacer(modifier = Modifier.width(12.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        group.name,
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.titleMedium.copy(fontSize = 15.5.sp),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    // The badge sits on the count line: the title row shares its width with
                    // the avatar stack and two icon buttons, and a badge there split the name.
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            countOf(members.size, "athlete"),
                            modifier = Modifier.weight(1f, fill = false),
                            maxLines = 1,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (isSample) {
                            Spacer(modifier = Modifier.width(6.dp))
                            SampleBadge()
                        }
                    }
                }

                if (!isExpanded) {
                    AvatarStack(members)
                }

                Box {
                    IconButton(onClick = { menuExpanded = true }) {
                        Icon(
                            Icons.Default.MoreVert,
                            contentDescription = "Group options",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    DropdownMenu(
                        expanded = menuExpanded,
                        onDismissRequest = { menuExpanded = false }
                    ) {
                        DropdownMenuItem(
                            text = {
                                Text(
                                    "Delete Group",
                                    color = MaterialTheme.colorScheme.error,
                                    fontWeight = FontWeight.Medium
                                )
                            },
                            leadingIcon = {
                                Icon(
                                    Icons.Default.Delete,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.error
                                )
                            },
                            onClick = {
                                menuExpanded = false
                                onDeleteGroup()
                            }
                        )
                    }
                }

                IconButton(onClick = onOpen) {
                    Icon(
                        Icons.Default.ChevronRight,
                        contentDescription = "Open ${group.name}",
                        modifier = Modifier.rotate(rotation),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            AnimatedVisibility(visible = isExpanded) {
                Column {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
                    members.forEach { member ->
                        val locked = DemoDataIds.isLockedMembershipRemoval(group.id, member.id)
                        MemberRow(member, onRemove = if (locked) null else { { onRemoveMember(member.id) } })
                    }

                    if (isSample) {
                        // A sample squad's membership is fixed; say so instead of offering a button that fails.
                        Text(
                            "Sample group · members can't be changed",
                            modifier = Modifier.fillMaxWidth().padding(16.dp),
                            textAlign = TextAlign.Center,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else FieldTextButton(
                        onClick = onAddMember,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp),
                        contentPadding = PaddingValues(16.dp)
                    ) {
                        Icon(Icons.Default.PersonAdd, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Add Athlete", color = MaterialTheme.colorScheme.primaryText, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
fun MemberRow(member: Individual, onRemove: (() -> Unit)?) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(Icons.Default.Menu, contentDescription = "Drag", tint = MaterialTheme.colorScheme.outline, modifier = Modifier.size(20.dp))
        Spacer(modifier = Modifier.width(12.dp))
        Box(
            modifier = Modifier.size(32.dp).clip(CircleShape).background(MaterialTheme.colorScheme.background),
            contentAlignment = Alignment.Center
        ) {
            Text("${member.firstName.first()}${member.lastName.first()}".uppercase(), fontSize = 10.sp, fontWeight = FontWeight.Bold)
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(member.fullName, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
            Text("Age ${member.currentAge}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (onRemove != null) {
            IconButton(onClick = onRemove, modifier = Modifier.size(24.dp)) {
                Icon(Icons.Default.Close, contentDescription = "Remove", tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(16.dp))
            }
        }
    }
}

@Composable
fun AvatarStack(members: List<Individual>) {
    val isDark = isSystemInDarkTheme()
    Row(horizontalArrangement = Arrangement.spacedBy((-8).dp)) {
        members.take(4).forEach { member ->
            Surface(
                modifier = Modifier.size(28.dp).border(2.dp, MaterialTheme.colorScheme.surface, CircleShape),
                shape = CircleShape,
                color = if (isDark) ElectricBlue.copy(alpha = 0.25f) else ElectricBlue.copy(alpha = 0.15f)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        "${member.firstName.first()}${member.lastName.first()}".uppercase(),
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primaryText
                    )
                }
            }
        }
        if (members.size > 4) {
            Surface(
                modifier = Modifier.size(28.dp).border(2.dp, MaterialTheme.colorScheme.surface, CircleShape),
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surfaceVariant
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text("+${members.size - 4}", fontSize = 8.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

@Composable
fun SearchBar(query: String, onQueryChange: (String) -> Unit, placeholder: String) {
    val isDark = isSystemInDarkTheme()
    OutlinedTextField(
        value = query,
        onValueChange = onQueryChange,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
        placeholder = { Text(placeholder, color = MaterialTheme.colorScheme.onSurfaceVariant) },
        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant) },
        shape = RoundedCornerShape(16.dp),
        colors = OutlinedTextFieldDefaults.colors(
            unfocusedContainerColor = if (isDark) MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f) else MaterialTheme.colorScheme.surface,
            focusedContainerColor = if (isDark) MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f) else MaterialTheme.colorScheme.surface,
            unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = if (isDark) 0.40f else 0.65f),
            focusedBorderColor = MaterialTheme.colorScheme.primary
        ),
        singleLine = true
    )
}

@Composable
fun ContextualActionBar(selectedCount: Int, onAddToGroup: () -> Unit) {
    Surface(
        color = MaterialTheme.colorScheme.primary,
        shape = RoundedCornerShape(16.dp),
        shadowElevation = 8.dp,
        modifier = Modifier.fillMaxWidth().height(64.dp)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 20.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Add, contentDescription = null, tint = Color.White)
                Spacer(modifier = Modifier.width(8.dp))
                Text("Add to Group", color = Color.White, fontWeight = FontWeight.Bold)
            }
            Surface(
                color = Color.White.copy(alpha = 0.25f),
                shape = RoundedCornerShape(8.dp)
            ) {
                Text(
                    "$selectedCount selected",
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White,
                    fontWeight = FontWeight.Bold
                )
            }
            FieldTextButton(onClick = onAddToGroup) {
                Text("CHOOSE", color = Color.White, fontWeight = FontWeight.ExtraBold)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddToGroupSelectionSheet(
    groups: List<Group>,
    onDismiss: () -> Unit,
    onGroupSelected: (String) -> Unit,
    onCreateGroup: () -> Unit
) {
    val isDark = isSystemInDarkTheme()
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(modifier = Modifier.padding(24.dp).padding(bottom = 32.dp)) {
            Text("Select Group", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            Spacer(modifier = Modifier.height(16.dp))
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(groups, key = { it.id }) { group ->
                    // Real athletes can't join a sample squad: listed, marked, not selectable.
                    val locked = DemoDataIds.isSampleGroup(group.id)
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .then(if (locked) Modifier else Modifier.clickable { onGroupSelected(group.id) }),
                        shape = RoundedCornerShape(12.dp),
                        color = if (isDark) MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = if (isDark) 0.40f else 0.65f))
                    ) {
                        Row(modifier = Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                group.name,
                                modifier = Modifier.weight(1f, fill = false),
                                fontWeight = FontWeight.Bold,
                                color = if (locked) MaterialTheme.colorScheme.onSurfaceVariant else Color.Unspecified
                            )
                            if (locked) {
                                Spacer(modifier = Modifier.width(8.dp))
                                SampleBadge()
                            }
                        }
                    }
                }
                item {
                    FieldTextButton(onClick = onCreateGroup) {
                        Icon(Icons.Default.Add, contentDescription = null)
                        Text("Create New Group")
                    }
                }
            }
        }
    }
}

@Composable
fun ConfirmationDialog(
    title: String,
    message: String,
    confirmText: String,
    isDestructive: Boolean,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title, fontWeight = FontWeight.Bold) },
        text = { Text(message) },
        confirmButton = {
            Button(
                onClick = onConfirm,
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (isDestructive) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                )
            ) {
                Text(confirmText)
            }
        },
        dismissButton = {
            FieldTextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

@Composable
fun ErrorState(message: String, onDismiss: () -> Unit) {
    Box(modifier = Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(Icons.Default.ErrorOutline, contentDescription = null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(48.dp))
            Spacer(modifier = Modifier.height(8.dp))
            Text(message, color = MaterialTheme.colorScheme.error, textAlign = TextAlign.Center)
            FieldTextButton(onClick = onDismiss) { Text("Dismiss") }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddGroupSheet(onDismiss: () -> Unit, onConfirm: (String, String?, String?) -> Unit) {
    var name by remember { mutableStateOf("") }
    var location by remember { mutableStateOf("") }
    var cycle by remember { mutableStateOf("") }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        dragHandle = { BottomSheetDefaults.DragHandle(color = MaterialTheme.colorScheme.outline) }
    ) {
        // The sheet already insets for the keyboard; once it does, the form is taller than
        // what's left, so it must scroll or the submit button is unreachable.
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(24.dp)
                .padding(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text("Create New Group", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text("Group Name *") },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp)
            )
            
            OutlinedTextField(
                value = location,
                onValueChange = { location = it },
                label = { Text("Location (Optional)") },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp)
            )
            
            OutlinedTextField(
                value = cycle,
                onValueChange = { cycle = it },
                label = { Text("Cycle/Term (e.g. Fall 2025)") },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp)
            )

            Button(
                onClick = { onConfirm(name, location.ifBlank { null }, cycle.ifBlank { null }) },
                enabled = name.isNotBlank(),
                modifier = Modifier.fillMaxWidth().height(56.dp),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
            ) {
                Text("Create Group", fontWeight = FontWeight.Bold)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ManageGroupMembersSheet(
    allAthletes: List<Individual>,
    currentAthleteIds: Set<String>,
    onDismiss: () -> Unit,
    onAddAthlete: (String) -> Unit,
    onRemoveAthlete: (String) -> Unit
) {
    var searchQuery by remember { mutableStateOf("") }
    val filteredAthletes = remember(searchQuery, allAthletes) {
        if (searchQuery.isBlank()) allAthletes else {
            allAthletes.filter { it.fullName.contains(searchQuery, ignoreCase = true) }
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        dragHandle = { BottomSheetDefaults.DragHandle(color = MaterialTheme.colorScheme.outline) }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.8f)
                .padding(horizontal = 24.dp)
        ) {
            Text("Manage Group Members", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            Spacer(modifier = Modifier.height(16.dp))
            
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("Search athletes...") },
                modifier = Modifier.fillMaxWidth(),
                leadingIcon = { Icon(Icons.Default.Search, null) },
                shape = RoundedCornerShape(12.dp),
                singleLine = true
            )

            Spacer(modifier = Modifier.height(16.dp))

            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(filteredAthletes, key = { it.id }) { athlete ->
                    val isInGroup = athlete.id in currentAthleteIds
                    // Sample athletes can't join a real group (removing one is still allowed).
                    val addLocked = !isInGroup && DemoDataIds.isSampleAthlete(athlete.id)

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (isInGroup) ElectricBlue.copy(alpha = 0.10f) else Color.Transparent)
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            modifier = Modifier.size(40.dp),
                            shape = RoundedCornerShape(10.dp),
                            color = if (isInGroup) ElectricBlue.copy(alpha = 0.20f) else MaterialTheme.colorScheme.surfaceVariant
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    athlete.firstName.first().toString().uppercase(),
                                    color = if (isInGroup) MaterialTheme.colorScheme.primaryText else MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                        
                        Column(modifier = Modifier.weight(1f).padding(horizontal = 12.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(athlete.fullName, modifier = Modifier.weight(1f, fill = false), fontWeight = FontWeight.SemiBold)
                                if (DemoDataIds.isSampleAthlete(athlete.id)) {
                                    Spacer(modifier = Modifier.width(6.dp))
                                    SampleBadge()
                                }
                            }
                            Text(athlete.sex.name, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }

                        IconButton(
                            enabled = !addLocked,
                            onClick = {
                                if (isInGroup) onRemoveAthlete(athlete.id)
                                else onAddAthlete(athlete.id)
                            }
                        ) {
                            Icon(
                                if (isInGroup) Icons.Default.RemoveCircleOutline else Icons.Default.AddCircleOutline,
                                contentDescription = null,
                                tint = when {
                                    isInGroup -> MaterialTheme.colorScheme.error
                                    addLocked -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
                                    else -> MaterialTheme.colorScheme.primary
                                }
                            )
                        }
                    }
                }
            }
            
            Button(
                onClick = onDismiss,
                modifier = Modifier.fillMaxWidth().padding(vertical = 24.dp).height(56.dp),
                shape = RoundedCornerShape(12.dp)
            ) {
                Text("Done", fontWeight = FontWeight.Bold)
            }
        }
    }
}
