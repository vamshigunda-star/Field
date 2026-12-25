package com.vamshi.field.ui.components

import com.vamshi.field.ui.theme.primaryText
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cake
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDefaults
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.vamshi.field.domain.model.people.BiologicalSex
import com.vamshi.field.domain.model.people.Individual
import com.vamshi.field.ui.util.countOf
import com.vamshi.field.ui.theme.SportOrange
import java.text.SimpleDateFormat
import java.util.Date
import androidx.compose.ui.platform.LocalLocale

private const val DAY_MILLIS = 86_400_000L

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RegisterAthleteSheet(
    onDismiss: () -> Unit,
    onConfirm: (String, String, Long, BiologicalSex, String?, String?) -> Unit,
    /** Null registers a new athlete; an athlete opens the sheet pre-filled to correct their details. */
    initial: Individual? = null,
    /** Edit only: how many recorded results a change of date of birth or sex would re-grade. */
    resultCount: Int? = null
) {
    val isEdit = initial != null
    var firstName by remember { mutableStateOf(initial?.firstName.orEmpty()) }
    var lastName by remember { mutableStateOf(initial?.lastName.orEmpty()) }
    var selectedSex by remember { mutableStateOf(initial?.sex ?: BiologicalSex.UNSPECIFIED) }
    var email by remember { mutableStateOf(initial?.email.orEmpty()) }
    var medicalAlert by remember { mutableStateOf(initial?.medicalAlert.orEmpty()) }

    val datePickerState = rememberDatePickerState(
        initialSelectedDateMillis = initial?.dateOfBirth,
        selectableDates = PastOrTodayDates
    )
    var showDatePicker by remember { mutableStateOf(false) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        dragHandle = { BottomSheetDefaults.DragHandle(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)) }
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
            Text(if (isEdit) "Edit Athlete" else "Register Athlete", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)

            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = firstName,
                    onValueChange = { firstName = it },
                    label = { Text("First Name *") },
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(12.dp)
                )
                OutlinedTextField(
                    value = lastName,
                    onValueChange = { lastName = it },
                    label = { Text("Last Name *") },
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(12.dp)
                )
            }

            // Date of Birth Trigger
            OutlinedCard(
                onClick = { showDatePicker = true },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.2f))
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Default.Cake, contentDescription = null, tint = SportOrange)
                    Spacer(modifier = Modifier.width(12.dp))
                    Text(
                        text = if (datePickerState.selectedDateMillis != null) {
                            val date = Date(datePickerState.selectedDateMillis!!)
                            SimpleDateFormat("MMM dd, yyyy", LocalLocale.current.platformLocale).format(date)
                        } else "Date of Birth *",
                        color = if (datePickerState.selectedDateMillis != null) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Text("Biological Sex", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                BiologicalSex.entries.forEach { sex ->
                    val isSelected = selectedSex == sex
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(20.dp))
                            .background(if (isSelected) SportOrange else MaterialTheme.colorScheme.surfaceVariant)
                            .clickable { selectedSex = sex }
                            .padding(horizontal = 16.dp, vertical = 8.dp)
                    ) {
                        Text(
                            sex.name.lowercase().replaceFirstChar { it.uppercase() },
                            color = if (isSelected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                        )
                    }
                }
            }

            OutlinedTextField(
                value = email,
                onValueChange = { email = it },
                label = { Text("Email (Optional)") },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp)
            )

            OutlinedTextField(
                value = medicalAlert,
                onValueChange = { medicalAlert = it },
                label = { Text("Medical Alert / Restriction") },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                placeholder = { Text("e.g. Asthma, Knee injury") }
            )

            // Saved results keep the grade from when they were recorded, so a corrected DOB or
            // sex re-grades them. Say so before the coach saves, not after.
            // Compared by day: the picker hands back UTC midnight, while a stored DOB may carry a time.
            val gradingChanged = initial != null && (
                datePickerState.selectedDateMillis?.let { Math.floorDiv(it, DAY_MILLIS) } !=
                    Math.floorDiv(initial.dateOfBirth, DAY_MILLIS) ||
                    selectedSex != initial.sex
                )
            if (gradingChanged && (resultCount ?: 0) > 0) {
                Text(
                    if (selectedSex == BiologicalSex.UNSPECIFIED) {
                        "Unspecified has no norms, so their ${countOf(resultCount ?: 0, "recorded result")} will show no grade."
                    } else {
                        "Their ${countOf(resultCount ?: 0, "recorded result")} will be re-graded with the corrected details."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Button(
                onClick = {
                    onConfirm(
                        firstName,
                        lastName,
                        datePickerState.selectedDateMillis ?: 0L,
                        selectedSex,
                        email.ifBlank { null },
                        medicalAlert.ifBlank { null }
                    )
                },
                enabled = firstName.isNotBlank() && lastName.isNotBlank() && datePickerState.selectedDateMillis != null,
                modifier = Modifier.fillMaxWidth().height(56.dp),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(containerColor = SportOrange)
            ) {
                Text(if (isEdit) "Save Changes" else "Register Athlete", fontWeight = FontWeight.Bold)
            }
        }
    }

    if (showDatePicker) {
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                FieldTextButton(onClick = { showDatePicker = false }) { Text("OK", color = SportOrange) }
            }
        ) {
            DatePicker(
                state = datePickerState,
                colors = DatePickerDefaults.colors(todayContentColor = MaterialTheme.colorScheme.primaryText)
            )
        }
    }
}
