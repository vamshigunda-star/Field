package com.vamshi.field.ui.components.testing

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.vamshi.field.domain.model.standards.TimeEntryMode

/** "Sec | Min:Sec" switch for timed tests in the manual score-entry dialogs. */
@Composable
fun TimeEntryModeToggle(
    mode: TimeEntryMode,
    onModeChange: (TimeEntryMode) -> Unit,
    modifier: Modifier = Modifier
) {
    val options = listOf(TimeEntryMode.SECONDS to "Sec", TimeEntryMode.MINUTES_SECONDS to "Min:Sec")
    SingleChoiceSegmentedButtonRow(modifier = modifier.fillMaxWidth()) {
        options.forEachIndexed { index, (option, label) ->
            SegmentedButton(
                selected = mode == option,
                onClick = { if (mode != option) onModeChange(option) },
                shape = SegmentedButtonDefaults.itemShape(index = index, count = options.size),
                label = { Text(label) }
            )
        }
    }
}
