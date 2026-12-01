package com.spzgroup.spz.ui.reminders

import android.Manifest
import android.app.TimePickerDialog
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.spzgroup.spz.data.Reminder
import com.spzgroup.spz.reminders.ReminderNotifications
import com.spzgroup.spz.ui.components.Eyebrow
import com.spzgroup.spz.ui.components.PillChoice
import java.util.Locale

private val DAY_LETTERS = listOf("M", "T", "W", "T", "F", "S", "S")
private val DAY_NAMES = listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")

@Composable
fun RemindersScreen(
    viewModel: RemindersViewModel,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val reminders by viewModel.reminders.collectAsState()
    val context = LocalContext.current

    // null = no dialog open. A reminder with id 0 means "new reminder".
    var editing by remember { mutableStateOf<Reminder?>(null) }
    var notificationsAllowed by remember { mutableStateOf(ReminderNotifications.canNotify(context)) }

    // Android 13+ asks the user before an app can show notifications
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted -> notificationsAllowed = granted }

    val askForNotifications = {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !notificationsAllowed) {
            permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                }
                Spacer(Modifier.width(4.dp))
                Column {
                    Eyebrow("Stay on track")
                    Text("Reminders", style = MaterialTheme.typography.headlineMedium)
                }
            }
        }

        if (!notificationsAllowed) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text("Notifications are off, so your reminders can't appear.")
                        TextButton(onClick = askForNotifications) { Text("Allow notifications") }
                    }
                }
            }
        }

        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = {
                        askForNotifications()
                        editing = Reminder(
                            label = "Time to read",
                            type = "READING",
                            hour = 21,
                            minute = 0,
                            days = Reminder.EVERY_DAY
                        )
                    },
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("Add")
                }

                // Shows a notification right away, so you can check that notifications work
                OutlinedButton(
                    onClick = {
                        askForNotifications()
                        ReminderNotifications.showTest(context)
                    },
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                ) {
                    Text("Test")
                }
            }
        }

        if (reminders.isEmpty()) {
            item {
                Text(
                    "No reminders yet. Add one for your commute or before bed.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 8.dp)
                )
            }
        }

        items(reminders, key = { it.id }) { reminder ->
            ReminderRow(
                reminder = reminder,
                onClick = { editing = reminder },
                onToggle = { enabled ->
                    if (enabled) askForNotifications()
                    viewModel.setEnabled(reminder, enabled)
                }
            )
        }
    }

    editing?.let { reminder ->
        ReminderDialog(
            reminder = reminder,
            onSave = {
                viewModel.save(it)
                editing = null
            },
            onDelete = {
                viewModel.delete(reminder)
                editing = null
            },
            onDismiss = { editing = null }
        )
    }
}

@Composable
private fun ReminderRow(reminder: Reminder, onClick: () -> Unit, onToggle: (Boolean) -> Unit) {
    // Turned-off reminders are drawn a bit faded
    val timeColor = if (reminder.enabled) {
        MaterialTheme.colorScheme.onSurface
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }

    Card(onClick = onClick, modifier = Modifier.fillMaxWidth()) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(20.dp)
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.weight(1f)
            ) {
                Text(
                    formatClock(reminder.hour, reminder.minute),
                    style = MaterialTheme.typography.displaySmall,
                    color = timeColor
                )
                Text(reminder.label, style = MaterialTheme.typography.titleSmall)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    TypeTag(reminder.type)
                    Text(
                        daysLabel(reminder.days),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Switch(checked = reminder.enabled, onCheckedChange = onToggle)
        }
    }
}

// A small colored label: amber for reading, sage for listening
@Composable
private fun TypeTag(type: String) {
    val isListening = type == "LISTENING"
    val background = if (isListening) {
        MaterialTheme.colorScheme.tertiaryContainer
    } else {
        MaterialTheme.colorScheme.primaryContainer
    }
    val textColor = if (isListening) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.primary

    Text(
        typeLabel(type),
        style = MaterialTheme.typography.labelMedium,
        color = textColor,
        modifier = Modifier
            .clip(CircleShape)
            .background(background)
            .padding(horizontal = 10.dp, vertical = 3.dp)
    )
}

@Composable
private fun ReminderDialog(
    reminder: Reminder,
    onSave: (Reminder) -> Unit,
    onDelete: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current

    // Form state lives only while the dialog is open
    var label by remember { mutableStateOf(reminder.label) }
    var type by remember { mutableStateOf(reminder.type) }
    var hour by remember { mutableIntStateOf(reminder.hour) }
    var minute by remember { mutableIntStateOf(reminder.minute) }
    var days by remember { mutableIntStateOf(reminder.days) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (reminder.id == 0L) "New reminder" else "Edit reminder") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                // A big clock. Tapping it opens Android's own time picker.
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(MaterialTheme.shapes.medium)
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                        .clickable {
                            TimePickerDialog(context, { _, h, m ->
                                hour = h
                                minute = m
                            }, hour, minute, true).show()
                        }
                        .padding(vertical = 12.dp)
                ) {
                    Text(formatClock(hour, minute), style = MaterialTheme.typography.displayMedium)
                    Text(
                        "Tap to change the time",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                OutlinedTextField(
                    value = label,
                    onValueChange = { label = it },
                    label = { Text("Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PillChoice("Reading", type == "READING", Modifier.weight(1f)) { type = "READING" }
                    PillChoice("Listening", type == "LISTENING", Modifier.weight(1f)) { type = "LISTENING" }
                }

                Eyebrow("Days", color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    for (dayIndex in 0..6) {
                        DayToggle(
                            letter = DAY_LETTERS[dayIndex],
                            selected = Reminder.isDaySelected(days, dayIndex),
                            // xor flips the bit of this day on or off
                            onClick = { days = days xor (1 shl dayIndex) }
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    onSave(
                        reminder.copy(
                            label = label.trim().ifEmpty { "Reminder" },
                            type = type,
                            hour = hour,
                            minute = minute,
                            days = days,
                            enabled = true
                        )
                    )
                },
                enabled = days != 0
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            Row {
                // Only a reminder that is already saved can be deleted
                if (reminder.id != 0L) {
                    TextButton(
                        onClick = onDelete,
                        colors = ButtonDefaults.textButtonColors(
                            contentColor = MaterialTheme.colorScheme.error
                        )
                    ) {
                        Text("Delete")
                    }
                }
                TextButton(onClick = onDismiss) { Text("Cancel") }
            }
        }
    )
}

// A small round button for one day of the week
@Composable
private fun DayToggle(letter: String, selected: Boolean, onClick: () -> Unit) {
    val background = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant
    val textColor = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant

    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(30.dp)
            .clip(CircleShape)
            .background(background)
            .clickable(onClick = onClick)
    ) {
        Text(letter, color = textColor, style = MaterialTheme.typography.labelLarge)
    }
}

private fun formatClock(hour: Int, minute: Int): String =
    String.format(Locale.US, "%02d:%02d", hour, minute)

private fun typeLabel(type: String): String = if (type == "LISTENING") "Listening" else "Reading"

// "Every day", "Weekdays", "Weekends" or a list like "Mon, Wed, Fri"
private fun daysLabel(days: Int): String = when (days) {
    Reminder.EVERY_DAY -> "Every day"
    0b0011111 -> "Weekdays"
    0b1100000 -> "Weekends"
    else -> (0..6).filter { Reminder.isDaySelected(days, it) }.joinToString(", ") { DAY_NAMES[it] }
}