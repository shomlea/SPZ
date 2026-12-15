package com.spzgroup.spz.ui.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.NightsStay
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.spzgroup.spz.ui.components.Eyebrow
import com.spzgroup.spz.ui.components.RoundIcon
import com.spzgroup.spz.ui.theme.currentHour
import com.spzgroup.spz.ui.theme.warmthAt
import kotlin.math.roundToInt

// The card on Home. The switch turns the filter on or off,
// tapping anywhere else opens the settings sheet.
@Composable
fun NightFilterCard(
    on: Boolean,
    intensity: Float,
    onChange: (Boolean) -> Unit,
    onOpenSettings: () -> Unit
) {
    val activeNow = on && warmthAt(currentHour()) > 0f
    val percent = (intensity * 100).roundToInt()
    val text = when {
        !on -> "Off. Tap to adjust it."
        activeNow -> "On now at $percent%. Tap to adjust it."
        else -> "Turns on by itself from 17:00, at $percent%."
    }

    Card(onClick = onOpenSettings, modifier = Modifier.fillMaxWidth()) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(20.dp)
        ) {
            RoundIcon(
                icon = Icons.Rounded.NightsStay,
                contentDescription = null,
                background = MaterialTheme.colorScheme.secondaryContainer,
                tint = MaterialTheme.colorScheme.secondary,
                size = 44.dp
            )
            Spacer(Modifier.width(16.dp))

            Column(
                verticalArrangement = Arrangement.spacedBy(2.dp),
                modifier = Modifier.weight(1f)
            ) {
                Text("Night filter", style = MaterialTheme.typography.titleMedium)
                Text(
                    text,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(Modifier.width(12.dp))
            Switch(checked = on, onCheckedChange = onChange)
        }
    }
}

// The settings that open from the card: on/off and how strong the filter is.
// While the sheet is open, the filter is shown at full warmth, so the user can see
// the change even during the day.
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NightFilterSheet(
    on: Boolean,
    intensity: Float,
    onChange: (Boolean) -> Unit,
    onIntensityChange: (Float) -> Unit,
    onPreviewChange: (Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    // Preview on while the sheet is open, off as soon as it closes
    DisposableEffect(Unit) {
        onPreviewChange(true)
        onDispose { onPreviewChange(false) }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        // A light scrim, so the preview behind the sheet is easy to see
        scrimColor = Color.Black.copy(alpha = 0.15f)
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(16.dp),
            modifier = Modifier.padding(start = 24.dp, end = 24.dp, bottom = 32.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Eyebrow("Display")
                Text("Night filter", style = MaterialTheme.typography.headlineSmall)
                Text(
                    "Warms the screen in the evening, so it is easier on your eyes before sleep. " +
                            "It starts at 17:00, is strongest after 21:00 and fades out by 7:00.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "Turn on automatically",
                    style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.weight(1f)
                )
                Switch(checked = on, onCheckedChange = onChange)
            }

            Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Strength", style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                    Text(
                        "${(intensity * 100).roundToInt()}%",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                Slider(
                    value = intensity,
                    onValueChange = onIntensityChange,
                    valueRange = 0f..1f
                )
                Row {
                    Text(
                        "Softer",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        "Warmer",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Text(
                "You are seeing the strongest version right now. At night it follows the clock.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}