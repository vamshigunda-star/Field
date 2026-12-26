package com.vamshi.field.ui.history

import android.content.res.Configuration.UI_MODE_NIGHT_NO
import android.content.res.Configuration.UI_MODE_NIGHT_YES
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.vamshi.field.ui.components.SampleBadge
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.vamshi.field.domain.usecase.reports.EventHistoryItem
import com.vamshi.field.ui.components.AppTopBar
import com.vamshi.field.ui.dashboard.EmptyState
import com.vamshi.field.ui.theme.BlueIconBg
import com.vamshi.field.ui.theme.FieldTheme
import com.vamshi.field.ui.theme.PeachIconBg
import com.vamshi.field.ui.theme.SportBlue
import com.vamshi.field.ui.theme.SportOrange
import com.vamshi.field.ui.theme.SportOrangeContainer
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

@Composable
fun EventHistoryScreen(
    onNavigateBack: () -> Unit,
    onOpenGroupEvent: (groupId: String, eventId: String) -> Unit,
    onOpenSoloEvent: (athleteId: String, eventId: String) -> Unit,
    onStartSession: () -> Unit,
    viewModel: EventHistoryViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsState()
    EventHistoryContent(
        state = state,
        onAction = { action ->
            when (action) {
                EventHistoryAction.OnNavigateBack -> onNavigateBack()
                EventHistoryAction.OnStartSessionClick -> onStartSession()
                is EventHistoryAction.OnEventClick -> {
                    val e = action.event
                    when {
                        e.groupId != null -> onOpenGroupEvent(e.groupId, e.eventId)
                        e.soloAthleteId != null -> onOpenSoloEvent(e.soloAthleteId, e.eventId)
                    }
                }
                else -> viewModel.onAction(action)
            }
        }
    )
}

/**
 * Every testing event, newest first, grouped by month (Home → Quick Actions → History).
 * A group event opens its session report; an individual or quick test opens that athlete for
 * the session. Unfinished group sessions say so.
 */
@Composable
fun EventHistoryContent(state: EventHistoryUiState, onAction: (EventHistoryAction) -> Unit) {
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            AppTopBar(
                title = "History",
                navigationIcon = {
                    IconButton(onClick = { onAction(EventHistoryAction.OnNavigateBack) }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        }
    ) { padding ->
        Box(
            Modifier
                .fillMaxSize()
                .padding(padding),
            contentAlignment = Alignment.TopCenter
        ) {
            when {
                state.isLoading -> CircularProgressIndicator(Modifier.padding(top = 48.dp))
                state.events.isEmpty() && state.errorMessage == null -> EmptyState(
                    icon = Icons.Default.History,
                    title = "No events yet",
                    message = "Every group session, individual test and quick test you run will be listed here.",
                    actionLabel = "Start a session",
                    onAction = { onAction(EventHistoryAction.OnStartSessionClick) }
                )
                else -> HistoryList(state, onAction)
            }
        }
    }
}

@Composable
private fun HistoryList(state: EventHistoryUiState, onAction: (EventHistoryAction) -> Unit) {
    val months = state.events.groupBy { monthKey(it.date) }
    LazyColumn(
        modifier = Modifier
            .widthIn(max = 720.dp)
            .fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        state.errorMessage?.let { error ->
            item(key = "error") {
                Text(
                    "Couldn't load history: $error",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error
                )
            }
        }
        months.entries.forEachIndexed { index, (month, events) ->
            item(key = "month_$month") {
                Text(
                    month,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier
                        .padding(top = if (index == 0) 0.dp else 12.dp, bottom = 2.dp)
                        .semantics { heading() }
                )
            }
            items(events.size, key = { events[it].eventId }) { i ->
                val event = events[i]
                HistoryRow(event) { onAction(EventHistoryAction.OnEventClick(event)) }
            }
        }
    }
}

@Composable
private fun HistoryRow(event: EventHistoryItem, onClick: () -> Unit) {
    val who = when {
        event.isGroupEvent -> listOfNotNull(
            event.groupName,
            // The count only matters while a session is unfinished; a complete one just says so by omission.
            when {
                event.isIncomplete && event.groupSize > 0 ->
                    "${event.athletesLogged.coerceAtMost(event.groupSize)} of ${event.groupSize} logged"
                event.groupSize == 0 -> "${event.athletesLogged} logged"
                else -> null
            }
        ).joinToString(" • ")
        event.soloAthleteName != null -> "Individual • ${event.soloAthleteName}"
        else -> "Individual • nothing recorded"
    }
    val canOpen = event.isGroupEvent || event.soloAthleteId != null
    val shape = RoundedCornerShape(16.dp)
    Surface(
        onClick = onClick,
        enabled = canOpen,
        shape = shape,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.12f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                Modifier
                    .size(40.dp)
                    .background(if (event.isGroupEvent) BlueIconBg else PeachIconBg, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    if (event.isGroupEvent) Icons.Default.Group else Icons.Default.Person,
                    contentDescription = null,
                    tint = if (event.isGroupEvent) SportBlue else SportOrange,
                    modifier = Modifier.size(22.dp)
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        event.name,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (event.isSample) {
                        Spacer(Modifier.width(6.dp))
                        SampleBadge()
                    }
                }
                Text(
                    "${dayLabel(event.date)} • $who",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2
                )
            }
            if (event.isIncomplete) {
                Spacer(Modifier.width(8.dp))
                Text(
                    "In progress",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = lerp(SportOrange, Color.Black, 0.4f),
                    modifier = Modifier
                        .background(SportOrangeContainer, CircleShape)
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                )
            }
            if (canOpen) {
                Icon(
                    Icons.Default.ChevronRight,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

private fun monthKey(date: Long): String {
    val then = Calendar.getInstance().apply { timeInMillis = date }
    val now = Calendar.getInstance()
    val pattern = if (then.get(Calendar.YEAR) == now.get(Calendar.YEAR)) "MMMM" else "MMMM yyyy"
    return SimpleDateFormat(pattern, Locale.getDefault()).format(then.time)
}

private fun dayLabel(date: Long): String =
    SimpleDateFormat("EEE d MMM", Locale.getDefault()).format(date)

// ---------------------------------------------------------------------------------------------
// Previews
// ---------------------------------------------------------------------------------------------

private val day = 24L * 60 * 60 * 1000
private val previewEvents = listOf(
    EventHistoryItem("e1", "Backdate check", System.currentTimeMillis(), "g1", "Junior Basketball", 1, 2, null, null),
    EventHistoryItem("e2", "Sprint retest", System.currentTimeMillis() - 2 * day, null, null, 1, 0, "a1", "Alex Mercer"),
    EventHistoryItem("e3", "Benchmark Testing Round 10", System.currentTimeMillis() - 36 * day, "g2", "Varsity Football", 4, 4, null, null),
)

@Preview(name = "History – light", uiMode = UI_MODE_NIGHT_NO, heightDp = 700)
@Preview(name = "History – dark", uiMode = UI_MODE_NIGHT_YES, heightDp = 700)
@Composable
private fun EventHistoryPreview() {
    FieldTheme { EventHistoryContent(EventHistoryUiState(events = previewEvents, isLoading = false), onAction = {}) }
}
