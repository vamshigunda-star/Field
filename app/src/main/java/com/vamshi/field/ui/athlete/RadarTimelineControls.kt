package com.vamshi.field.ui.athlete

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.draw.shadow
import com.vamshi.field.ui.theme.FieldMotion
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

/**
 * Play / scrub bar for the radar time-lapse. Stateless: [AthleteDashboardViewModel] owns the
 * position and the playback clock; this only reports intents.
 */
@Composable
fun RadarTimelineControls(
    state: RadarTimelineState,
    onScrub: (Int) -> Unit,
    onPlayPause: () -> Unit,
    onGhostModeChange: (RadarGhostMode) -> Unit,
    modifier: Modifier = Modifier
) {
    val snapshots = state.snapshots
    if (snapshots.size < 2) return
    val current = state.current ?: return
    val position = "Session ${state.index + 1} of ${snapshots.size}"
    val spoken = listOfNotNull(position, current.dateLabel, current.sessionLabel).joinToString(", ")
    // Tabular figures so the date and counter don't jitter as they change.
    val numeric = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum")

    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            // 36 dp to sit with the slim scrubber; IconButton still pads the touch area to 48 dp.
            FilledIconButton(
                onClick = onPlayPause,
                modifier = Modifier.size(36.dp)
            ) {
                Icon(
                    imageVector = if (state.isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                    contentDescription = if (state.isPlaying) "Pause time-lapse" else "Play time-lapse",
                    modifier = Modifier.size(20.dp)
                )
            }
            TimelineSlider(
                index = state.index,
                lastIndex = snapshots.lastIndex,
                onScrub = onScrub,
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 8.dp)
                    .semantics {
                        contentDescription = "Testing history"
                        stateDescription = spoken
                    }
            )
            Text(
                text = current.dateLabel,
                style = numeric.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.End,
                modifier = Modifier.widthIn(min = 56.dp)
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = current.sessionLabel ?: "Untitled session",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Text(
                text = "${state.index + 1} / ${snapshots.size}",
                style = numeric,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.semantics { contentDescription = position }
            )
        }

        val options = listOf(
            RadarGhostMode.OFF to "No ghost",
            RadarGhostMode.START to "vs. Start",
            RadarGhostMode.PREVIOUS to "vs. Prev"
        )
        // Nothing to compare with on the first session.
        val canCompare = state.index > 0
        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
            options.forEachIndexed { i, (mode, label) ->
                SegmentedButton(
                    selected = state.ghostMode == mode,
                    onClick = { if (state.ghostMode != mode) onGhostModeChange(mode) },
                    enabled = mode == RadarGhostMode.OFF || canCompare,
                    shape = SegmentedButtonDefaults.itemShape(index = i, count = options.size),
                    label = { Text(label, maxLines = 1) }
                )
            }
        }
    }
}

/**
 * A slim scrubber: 4 dp track and a round thumb that grows while dragged.
 *
 * Material 3's default slider is the Expressive one, a 16 dp track with a tall bar thumb, sized
 * to be the main control on a screen. Here it is a secondary control under a chart, so it uses
 * the slot API ([Slider]'s `thumb` and `track`) to draw a thin media-style scrubber instead, while
 * keeping the stock slider's drag handling, keyboard support and accessibility actions.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TimelineSlider(
    index: Int,
    lastIndex: Int,
    onScrub: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val interaction = remember { MutableInteractionSource() }
    val dragged by interaction.collectIsDraggedAsState()
    val pressed by interaction.collectIsPressedAsState()
    val thumbSize by animateDpAsState(
        targetValue = if (dragged || pressed) 24.dp else 18.dp,
        animationSpec = FieldMotion.fastSpatial(),
        label = "timelineThumb"
    )
    val colors = SliderDefaults.colors(
        thumbColor = MaterialTheme.colorScheme.primary,
        activeTrackColor = MaterialTheme.colorScheme.primary,
        // The theme's default inactive track is a dark orange-red, which reads as a
        // "needs improvement" zone sitting under the radar. Keep it neutral.
        inactiveTrackColor = MaterialTheme.colorScheme.surfaceVariant
    )

    Slider(
        value = index.toFloat(),
        onValueChange = { v ->
            val target = v.roundToInt()
            if (target != index) onScrub(target)
        },
        valueRange = 0f..lastIndex.toFloat(),
        // No tick stops: an athlete with 30 sessions turned the track into a row of dots.
        // The thumb still snaps, because the value is always a whole index.
        interactionSource = interaction,
        colors = colors,
        modifier = modifier,
        thumb = {
            Box(
                modifier = Modifier.size(24.dp),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(thumbSize)
                        .shadow(2.dp, CircleShape)
                        .background(MaterialTheme.colorScheme.primary, CircleShape)
                        .border(3.dp, MaterialTheme.colorScheme.surface, CircleShape)
                )
            }
        },
        track = { sliderState ->
            SliderDefaults.Track(
                sliderState = sliderState,
                modifier = Modifier.height(4.dp),
                colors = colors,
                thumbTrackGapSize = 0.dp,
                drawStopIndicator = null
            )
        }
    )
}
