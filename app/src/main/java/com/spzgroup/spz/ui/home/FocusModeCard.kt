package com.spzgroup.spz.ui.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.spzgroup.spz.timer.FocusMode
import com.spzgroup.spz.timer.FocusTimerState
import com.spzgroup.spz.timer.MAX_FOCUS_MINUTES
import com.spzgroup.spz.timer.MIN_FOCUS_MINUTES
import com.spzgroup.spz.timer.parseFocusMinutes
import com.spzgroup.spz.ui.components.Eyebrow
import com.spzgroup.spz.ui.components.PillChoice
import com.spzgroup.spz.ui.components.RoundIcon
import com.spzgroup.spz.ui.formatTime

// Session lengths offered as quick choices. Any other length is a "custom" one.
private val SESSION_MINUTES = listOf(15, 25, 45, 60)

// The "Focus mode" card on Home: pick reading or listening and a length, then start.
// While a session runs, it shows the time left and a Stop button.
@Composable
fun FocusModeCard(
    timer: FocusTimerState,
    mode: FocusMode,
    minutes: Int,
    onModeChange: (FocusMode) -> Unit,
    onMinutesChange: (Int) -> Unit,
    onStart: () -> Unit,
    onStop: () -> Unit
) {
    // Survives rotation, so the dialog stays open while typing
    var showCustomDialog by rememberSaveable { mutableStateOf(false) }
    val isCustom = minutes !in SESSION_MINUTES

    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            if (timer.isActive) {
                ActiveTimer(timer, onStop)
            } else {
                Text(
                    "Set a timer and stay with one title. It only counts while you read or listen.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PillChoice("Reading", mode == FocusMode.READING, Modifier.weight(1f)) {
                        onModeChange(FocusMode.READING)
                    }
                    PillChoice("Listening", mode == FocusMode.LISTENING, Modifier.weight(1f)) {
                        onModeChange(FocusMode.LISTENING)
                    }
                }

                Eyebrow("Minutes", color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SESSION_MINUTES.forEach { option ->
                        PillChoice("$option", minutes == option, Modifier.weight(1f)) {
                            onMinutesChange(option)
                        }
                    }
                }

                // The custom length, and the button that opens the dialog
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = if (isCustom) "Custom: $minutes min" else "",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(onClick = { showCustomDialog = true }) { Text("Custom time") }
                }

                Button(
                    onClick = onStart,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                ) {
                    Icon(Icons.Rounded.PlayArrow, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Start $minutes-minute session")
                }
            }
        }
    }

    if (showCustomDialog) {
        CustomMinutesDialog(
            current = minutes,
            onSet = {
                onMinutesChange(it)
                showCustomDialog = false
            },
            onDismiss = { showCustomDialog = false }
        )
    }
}

@Composable
private fun ActiveTimer(timer: FocusTimerState, onStop: () -> Unit) {
    val isReading = timer.mode == FocusMode.READING
    val accent = if (isReading) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.tertiary

    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(modifier = Modifier.weight(1f)) {
            Eyebrow(if (isReading) "Focus · Reading" else "Focus · Listening", color = accent)
            Text(formatTime(timer.remainingMs), style = MaterialTheme.typography.displayLarge)
        }
        RoundIcon(
            icon = Icons.Rounded.Stop,
            contentDescription = "Stop",
            background = MaterialTheme.colorScheme.primaryContainer,
            tint = accent,
            size = 56.dp,
            onClick = onStop
        )
    }

    // How much of the session is already done
    val done = if (timer.totalMs > 0) 1f - timer.remainingMs.toFloat() / timer.totalMs else 0f
    LinearProgressIndicator(
        progress = { done.coerceIn(0f, 1f) },
        color = accent,
        trackColor = MaterialTheme.colorScheme.outline,
        modifier = Modifier.fillMaxWidth()
    )
    Text(
        timerStatus(timer),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
}

// Tells the user why the timer is paused and what to do to keep it going
private fun timerStatus(timer: FocusTimerState): String = when {
    timer.isTicking -> "${timer.totalMs / 60_000}-minute focus · counting down"
    timer.mode == FocusMode.READING ->
        "Paused. Open a PDF or EPUB from the Library to keep counting."
    else -> "Paused. Play an audiobook from the Library to keep counting."
}

// Lets the user type any session length from 1 to 180 minutes
@Composable
private fun CustomMinutesDialog(current: Int, onSet: (Int) -> Unit, onDismiss: () -> Unit) {
    var text by remember { mutableStateOf(current.toString()) }
    val minutes = parseFocusMinutes(text)
    val showError = text.isNotEmpty() && minutes == null

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Custom session") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("How many minutes do you want to focus for?")
                OutlinedTextField(
                    value = text,
                    // Keep only digits, so pasted text can't sneak in
                    onValueChange = { new -> text = new.filter { it.isDigit() }.take(3) },
                    label = { Text("Minutes") },
                    singleLine = true,
                    isError = showError,
                    supportingText = {
                        if (showError) {
                            Text("Enter a number from $MIN_FOCUS_MINUTES to $MAX_FOCUS_MINUTES")
                        }
                    },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { minutes?.let(onSet) }, enabled = minutes != null) { Text("Set") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}