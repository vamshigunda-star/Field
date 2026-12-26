package com.vamshi.field.ui.testing

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Person
import androidx.compose.ui.graphics.vector.ImageVector

/**
 * The ways to capture a timed score, as [TimingChoiceDialog] offers them. The app tour's legend
 * reads the same entries, so it can never describe an option the dialog doesn't have.
 */
enum class CaptureMethodCopy(val title: String, val description: String, val icon: ImageVector) {
    INDIVIDUAL("Individual Timer", "Dedicated timer for one athlete", Icons.Default.Person),
    GROUP("Group / Heat Timer", "Mass start with split tap capture", Icons.Default.Groups),
    MANUAL("Manual Keypad Entry", "Type in pre-recorded score numbers", Icons.Default.Edit),
}
