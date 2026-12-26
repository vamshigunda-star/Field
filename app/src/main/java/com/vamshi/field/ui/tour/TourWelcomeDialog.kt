package com.vamshi.field.ui.tour

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.RocketLaunch
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.vamshi.field.ui.components.FieldTextButton
import com.vamshi.field.ui.theme.FieldTheme
import com.vamshi.field.ui.theme.SportOrange
import com.vamshi.field.ui.theme.SportOrangeContainer

/**
 * The one-time offer shown on Home right after a new coach finishes onboarding. Optional by
 * design: "Skip for now" just closes it, and the tour stays available from Getting Started,
 * How to use Field and Settings.
 */
@Composable
fun TourWelcomeDialog(
    coachFirstName: String,
    onStartTour: () -> Unit,
    onSkip: () -> Unit,
) {
    val title = coachFirstName.trim().takeIf { it.isNotEmpty() }?.let { "Welcome, $it!" } ?: "Welcome to Field!"
    AlertDialog(
        onDismissRequest = onSkip,
        icon = {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .background(SportOrangeContainer, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Filled.RocketLaunch, contentDescription = null, tint = SportOrange)
            }
        },
        title = { Text(title, fontWeight = FontWeight.Bold) },
        text = {
            Text(
                "Want a 2-minute interactive tour? We'll walk you through adding athletes, " +
                    "recording a test and reading results, using the sample squads.",
                style = MaterialTheme.typography.bodyLarge,
            )
        },
        confirmButton = {
            Button(onClick = onStartTour) { Text("Start tour") }
        },
        dismissButton = {
            FieldTextButton(onClick = onSkip) { Text("Skip for now") }
        },
        containerColor = MaterialTheme.colorScheme.surface,
    )
}

@Preview
@Composable
private fun TourWelcomeDialogPreview() {
    FieldTheme {
        TourWelcomeDialog(coachFirstName = "Priya", onStartTour = {}, onSkip = {})
    }
}
