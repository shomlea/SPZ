package com.spzgroup.spz.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.NightsStay
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.spzgroup.spz.data.Book
import com.spzgroup.spz.data.DayStat
import com.spzgroup.spz.timer.FocusMode
import com.spzgroup.spz.timer.FocusTimerState
import com.spzgroup.spz.ui.components.BookThumb
import com.spzgroup.spz.ui.components.Eyebrow
import com.spzgroup.spz.ui.components.PillChoice
import com.spzgroup.spz.ui.components.ProgressRing
import com.spzgroup.spz.ui.components.SectionHeader
import com.spzgroup.spz.ui.formatTime
import com.spzgroup.spz.ui.progressFraction
import com.spzgroup.spz.ui.progressLabel
import com.spzgroup.spz.ui.theme.currentHour
import com.spzgroup.spz.ui.theme.warmthAt
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

// Session lengths offered in the reading mode card
private val SESSION_MINUTES = listOf(15, 25, 45, 60)

@Composable
fun HomeScreen(
    viewModel: HomeViewModel,
    onOpenBook: (Long) -> Unit,
    onOpenReminders: () -> Unit,
    modifier: Modifier = Modifier
) {
    val state by viewModel.uiState.collectAsState()
    val timer by viewModel.timerState.collectAsState()
    val lastBook by viewModel.lastBook.collectAsState()
    val reminders by viewModel.reminderSummary.collectAsState()
    val nightFilterOn by viewModel.nightFilter.collectAsState()
    var editingGoals by remember { mutableStateOf(false) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Header(bookCount = state.bookCount)

        SectionHeader("Today", actionLabel = "Edit goals", onAction = { editingGoals = true })
        TodayCard(state)

        lastBook?.let { book ->
            NowReadingCard(book = book, onOpen = { onOpenBook(book.id) })
        }

        SectionHeader("Reading mode")
        ReadingModeCard(
            timer = timer,
            onStart = { mode, minutes -> viewModel.startTimer(mode, minutes) },
            onStop = { viewModel.stopTimer() }
        )

        SectionHeader("This week")
        WeekCard(state)

        SectionHeader("Reminders")
        RemindersCard(reminders, onClick = onOpenReminders)
        NightFilterCard(on = nightFilterOn, onChange = { viewModel.setNightFilter(it) })
    }

    if (editingGoals) {
        EditGoalsDialog(
            readingGoal = state.readingGoal,
            listeningGoal = state.listeningGoal,
            onSave = { reading, listening ->
                viewModel.setGoals(reading, listening)
                editingGoals = false
            },
            onDismiss = { editingGoals = false }
        )
    }
}

// ---------- Header ----------

@Composable
private fun Header(bookCount: Int) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Eyebrow("SPZ / Your daily space")
        Text(greeting(), style = MaterialTheme.typography.displaySmall)

        val books = if (bookCount == 1) "1 book" else "$bookCount books"
        Text(
            "${todayLabel()} · $books in your library",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

private fun greeting(): String = when (Calendar.getInstance().get(Calendar.HOUR_OF_DAY)) {
    in 5..11 -> "Good morning."
    in 12..17 -> "Good afternoon."
    else -> "Good evening."
}

// "Tuesday, 1 December"
private fun todayLabel(): String = SimpleDateFormat("EEEE, d MMMM", Locale.US).format(Date())

// ---------- Today: goal rings ----------

@Composable
private fun TodayCard(state: HomeUiState) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            Row(
                horizontalArrangement = Arrangement.SpaceEvenly,
                modifier = Modifier.fillMaxWidth()
            ) {
                GoalRing("Reading", state.readingMinutes, state.readingGoal, MaterialTheme.colorScheme.primary)
                GoalRing("Listening", state.listeningMinutes, state.listeningGoal, MaterialTheme.colorScheme.tertiary)
            }
            StreakRow(state.streakDays)
        }
    }
}

@Composable
private fun GoalRing(label: String, minutes: Int, goal: Int, color: Color) {
    val reached = goal > 0 && minutes >= goal

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Without a goal the ring stays empty and only shows the minutes
        val progress = if (goal > 0) minutes.toFloat() / goal else 0f
        ProgressRing(progress = progress, color = color, modifier = Modifier.size(112.dp)) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("$minutes", style = MaterialTheme.typography.displaySmall)
                Text(
                    "min",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        Text(label, style = MaterialTheme.typography.titleSmall)
        val goalText = when {
            goal == 0 -> "No daily goal"
            reached -> "Goal reached"
            else -> "of $goal min"
        }
        Text(
            goalText,
            style = MaterialTheme.typography.bodySmall,
            color = if (reached) color else MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun StreakRow(days: Int) {
    val text = when (days) {
        0 -> "Reach a daily goal to start a streak."
        1 -> "1 day in a row. Small moments, lasting change."
        else -> "$days days in a row. Keep it going!"
    }

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.small)
            .background(MaterialTheme.colorScheme.primaryContainer)
            .padding(horizontal = 14.dp, vertical = 10.dp)
    ) {
        Icon(
            Icons.Rounded.LocalFireDepartment,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(20.dp)
        )
        Spacer(Modifier.width(10.dp))
        Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onPrimaryContainer)
    }
}

// ---------- Now reading ----------

@Composable
private fun NowReadingCard(book: Book, onOpen: () -> Unit) {
    val isAudio = book.format == "AUDIO" || book.mediaType == "AUDIOBOOK"
    val accent = if (isAudio) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.primary

    Card(onClick = onOpen, modifier = Modifier.fillMaxWidth()) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(16.dp)
        ) {
            BookThumb(
                title = book.title,
                isAudio = isAudio,
                modifier = Modifier.size(width = 64.dp, height = 92.dp)
            )
            Spacer(Modifier.width(16.dp))

            Column(
                verticalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.weight(1f)
            ) {
                Eyebrow(if (isAudio) "Now listening" else "Now reading", color = accent)
                Text(
                    book.title,
                    style = MaterialTheme.typography.titleLarge,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                val progress = book.progressLabel()
                if (progress.isNotEmpty()) {
                    Text(
                        progress,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                LinearProgressIndicator(
                    progress = { book.progressFraction() },
                    color = accent,
                    trackColor = MaterialTheme.colorScheme.outline,
                    modifier = Modifier.fillMaxWidth()
                )
            }
            Spacer(Modifier.width(12.dp))

            RoundIcon(
                icon = Icons.Rounded.PlayArrow,
                contentDescription = if (isAudio) "Play" else "Read",
                background = accent,
                tint = MaterialTheme.colorScheme.onPrimary,
                size = 48.dp
            )
        }
    }
}

// ---------- Reading mode ----------

@Composable
private fun ReadingModeCard(
    timer: FocusTimerState,
    onStart: (FocusMode, Int) -> Unit,
    onStop: () -> Unit
) {
    // Choices kept while the user moves between tabs
    var mode by rememberSaveable { mutableStateOf(FocusMode.READING) }
    var minutes by rememberSaveable { mutableIntStateOf(25) }

    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            if (timer.isActive) {
                ActiveTimer(timer, onStop)
            } else {
                Text(
                    "Set a timer and stay with one book. It only counts while you read or listen.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PillChoice("Reading", mode == FocusMode.READING, Modifier.weight(1f)) {
                        mode = FocusMode.READING
                    }
                    PillChoice("Listening", mode == FocusMode.LISTENING, Modifier.weight(1f)) {
                        mode = FocusMode.LISTENING
                    }
                }

                Eyebrow("Minutes", color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SESSION_MINUTES.forEach { option ->
                        PillChoice("$option", minutes == option, Modifier.weight(1f)) { minutes = option }
                    }
                }

                Button(
                    onClick = { onStart(mode, minutes) },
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
}

@Composable
private fun ActiveTimer(timer: FocusTimerState, onStop: () -> Unit) {
    val isReading = timer.mode == FocusMode.READING
    val accent = if (isReading) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.tertiary

    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(modifier = Modifier.weight(1f)) {
            Eyebrow(if (isReading) "Reading session" else "Listening session", color = accent)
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

// ---------- This week ----------

@Composable
private fun WeekCard(state: HomeUiState) {
    val readingColor = MaterialTheme.colorScheme.primary
    val listeningColor = MaterialTheme.colorScheme.tertiary

    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Row(verticalAlignment = Alignment.Bottom) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        "${state.weekReadingMinutes + state.weekListeningMinutes} min",
                        style = MaterialTheme.typography.headlineMedium
                    )
                    Text(
                        "in the last 7 days",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text("${state.booksStarted}", style = MaterialTheme.typography.headlineMedium)
                    Text(
                        "books started",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            WeekChart(state.week, readingColor, listeningColor)

            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                LegendItem(readingColor, "Reading · ${state.weekReadingMinutes} min")
                LegendItem(listeningColor, "Listening · ${state.weekListeningMinutes} min")
            }
        }
    }
}

// One bar per day, listening stacked on top of reading
@Composable
private fun WeekChart(week: List<DayStat>, readingColor: Color, listeningColor: Color) {
    // The busiest day gets the tallest bar, the others are scaled to it
    val maxMinutes = (week.maxOfOrNull { it.readingMinutes + it.listeningMinutes } ?: 0).coerceAtLeast(1)

    Row(
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Bottom,
        modifier = Modifier
            .fillMaxWidth()
            .height(140.dp)
    ) {
        week.forEachIndexed { index, day ->
            val isToday = index == week.lastIndex
            val total = day.readingMinutes + day.listeningMinutes

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.Bottom),
                modifier = Modifier.fillMaxHeight()
            ) {
                // Rounded top for the whole stack
                Column(
                    modifier = Modifier
                        .width(22.dp)
                        .clip(RoundedCornerShape(6.dp))
                ) {
                    if (total == 0) {
                        // A small stub so empty days are still visible
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(4.dp)
                                .background(MaterialTheme.colorScheme.outline)
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(barHeight(day.listeningMinutes, maxMinutes))
                                .background(listeningColor)
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(barHeight(day.readingMinutes, maxMinutes))
                                .background(readingColor)
                        )
                    }
                }
                Text(
                    day.dayLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (isToday) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

// The tallest bar is 100 dp high
private fun barHeight(minutes: Int, maxMinutes: Int): Dp = (100f * minutes / maxMinutes).dp

@Composable
private fun LegendItem(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(10.dp)
                .clip(CircleShape)
                .background(color)
        )
        Text(
            label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 6.dp)
        )
    }
}

// ---------- Reminders and night filter ----------

@Composable
private fun RemindersCard(summary: ReminderSummary, onClick: () -> Unit) {
    Card(onClick = onClick, modifier = Modifier.fillMaxWidth()) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(20.dp)
        ) {
            RoundIcon(
                icon = Icons.Rounded.NotificationsActive,
                contentDescription = null,
                background = MaterialTheme.colorScheme.primaryContainer,
                tint = MaterialTheme.colorScheme.primary,
                size = 44.dp
            )
            Spacer(Modifier.width(16.dp))

            Column(
                verticalArrangement = Arrangement.spacedBy(2.dp),
                modifier = Modifier.weight(1f)
            ) {
                val next = summary.next
                val title: String
                val subtitle: String
                if (next == null) {
                    title = if (summary.total == 0) "No reminders yet" else "All reminders are off"
                    subtitle = "Add one for your commute or before bed."
                } else {
                    title = "${dayWord(summary.nextAt)} at ${formatClock(next.hour, next.minute)}"
                    subtitle = "${next.label} · ${summary.enabledCount} of ${summary.total} on"
                }
                Text(title, style = MaterialTheme.typography.titleMedium)
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Icon(
                Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                contentDescription = "Open reminders",
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun NightFilterCard(on: Boolean, onChange: (Boolean) -> Unit) {
    val activeNow = on && warmthAt(currentHour()) > 0f
    val text = when {
        !on -> "Off. The screen keeps its normal colors."
        activeNow -> "On now. Warmer colors until 7:00."
        else -> "Turns on by itself from 17:00."
    }

    Card(modifier = Modifier.fillMaxWidth()) {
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

// "Today", "Tomorrow" or the day name, like "Friday"
private fun dayWord(timeMs: Long): String {
    val day = Calendar.getInstance().apply { timeInMillis = timeMs }
    val check = Calendar.getInstance()
    if (sameDay(day, check)) return "Today"
    check.add(Calendar.DAY_OF_YEAR, 1)
    if (sameDay(day, check)) return "Tomorrow"
    return SimpleDateFormat("EEEE", Locale.US).format(day.time)
}

private fun sameDay(a: Calendar, b: Calendar): Boolean =
    a.get(Calendar.YEAR) == b.get(Calendar.YEAR) &&
            a.get(Calendar.DAY_OF_YEAR) == b.get(Calendar.DAY_OF_YEAR)

private fun formatClock(hour: Int, minute: Int): String =
    String.format(Locale.US, "%02d:%02d", hour, minute)

// ---------- Small pieces ----------

// A colored circle with an icon in the middle. Clickable only if onClick is given.
@Composable
private fun RoundIcon(
    icon: ImageVector,
    contentDescription: String?,
    background: Color,
    tint: Color,
    size: Dp,
    onClick: (() -> Unit)? = null
) {
    var modifier = Modifier
        .size(size)
        .clip(CircleShape)
        .background(background)
    if (onClick != null) modifier = modifier.clickable(onClick = onClick)

    Box(contentAlignment = Alignment.Center, modifier = modifier) {
        Icon(icon, contentDescription = contentDescription, tint = tint)
    }
}

// Round "-" and "+" buttons that change a number of minutes in steps of 5
@Composable
private fun MinutesStepper(
    label: String,
    value: Int,
    min: Int,
    max: Int,
    onChange: (Int) -> Unit
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
        FilledTonalIconButton(
            onClick = { onChange((value - 5).coerceAtLeast(min)) },
            enabled = value > min
        ) {
            Icon(Icons.Rounded.Remove, contentDescription = "Less")
        }
        Text(
            text = if (value == 0) "Off" else "$value min",
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.padding(horizontal = 12.dp)
        )
        FilledTonalIconButton(
            onClick = { onChange((value + 5).coerceAtMost(max)) },
            enabled = value < max
        ) {
            Icon(Icons.Rounded.Add, contentDescription = "More")
        }
    }
}

@Composable
private fun EditGoalsDialog(
    readingGoal: Int,
    listeningGoal: Int,
    onSave: (Int, Int) -> Unit,
    onDismiss: () -> Unit
) {
    var reading by remember { mutableIntStateOf(readingGoal) }
    var listening by remember { mutableIntStateOf(listeningGoal) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Daily goals") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Text("How many minutes do you want to read and listen each day?")
                MinutesStepper(label = "Reading", value = reading, min = 0, max = 300) { reading = it }
                MinutesStepper(label = "Listening", value = listening, min = 0, max = 300) { listening = it }
            }
        },
        confirmButton = {
            TextButton(onClick = { onSave(reading, listening) }) { Text("Save") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}