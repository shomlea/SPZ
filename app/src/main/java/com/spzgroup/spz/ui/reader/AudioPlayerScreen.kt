package com.spzgroup.spz.ui.reader

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.spzgroup.spz.data.Book
import com.spzgroup.spz.ui.AppViewModelFactory
import com.spzgroup.spz.ui.formatTime

// Sleep timer choices in minutes, 0 = off. Tapping the button moves to the next one.
private val SLEEP_OPTIONS = listOf(0, 5, 15, 30, 60)

@Composable
fun AudioPlayerScreen(book: Book, factory: AppViewModelFactory, onClose: () -> Unit) {
    val viewModel: AudioPlayerViewModel = viewModel(factory = factory)
    val state by viewModel.uiState.collectAsState()

    // Position of the slider while the user drags it, null otherwise
    var dragPosition by remember { mutableStateOf<Float?>(null) }

    LaunchedEffect(book.id) { viewModel.open(book) }

    // Leaving the screen pauses the audio and saves the position
    DisposableEffect(book.id) {
        onDispose { viewModel.close() }
    }

    // The slider needs a range that is never empty
    val maxPosition = maxOf(state.durationMs.toFloat(), 1f)
    val shownPosition = (dragPosition ?: state.positionMs.toFloat()).coerceIn(0f, maxPosition)

    Column(
        modifier = Modifier
            .fillMaxSize()
            // Watch every touch on the screen, without blocking it, to reset the sleep timer
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        awaitPointerEvent(PointerEventPass.Initial)
                        viewModel.onUserActivity()
                    }
                }
            }
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(modifier = Modifier.fillMaxWidth()) {
            TextButton(onClick = onClose) { Text("Back") }
        }

        Spacer(modifier = Modifier.weight(1f))

        Text(
            text = book.title,
            style = MaterialTheme.typography.headlineMedium,
            textAlign = TextAlign.Center
        )
        if (book.author.isNotEmpty()) {
            Text(book.author, style = MaterialTheme.typography.titleMedium)
        }

        Spacer(modifier = Modifier.height(32.dp))

        if (state.error) {
            Text("Could not play this file", color = MaterialTheme.colorScheme.error)
            Spacer(modifier = Modifier.height(16.dp))
        }

        Slider(
            value = shownPosition,
            onValueChange = { dragPosition = it },
            onValueChangeFinished = {
                dragPosition?.let { viewModel.seekTo(it.toLong()) }
                dragPosition = null
            },
            valueRange = 0f..maxPosition,
            enabled = state.durationMs > 0
        )
        Row(
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(formatTime(shownPosition.toLong()))
            Text(formatTime(state.durationMs))
        }

        Spacer(modifier = Modifier.height(24.dp))

        Row(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Button(onClick = { viewModel.skip(-15_000) }) { Text("-15 s") }
            Button(onClick = { viewModel.togglePlay() }) {
                Text(if (state.isPlaying) "Pause" else "Play")
            }
            Button(onClick = { viewModel.skip(15_000) }) { Text("+15 s") }
        }

        Spacer(modifier = Modifier.height(24.dp))

        SleepTimerSection(
            minutes = state.sleepMinutes,
            remainingMs = state.sleepRemainingMs,
            pausedBySleepTimer = state.pausedBySleepTimer,
            onChange = { viewModel.setSleepTimer(it) }
        )

        Spacer(modifier = Modifier.height(16.dp))

        FlipToPauseSection(
            enabled = state.flipToPause,
            available = state.flipAvailable,
            pausedByFlip = state.pausedByFlip,
            onChange = { viewModel.setFlipToPause(it) }
        )

        Spacer(modifier = Modifier.weight(1f))
    }
}

@Composable
private fun SleepTimerSection(
    minutes: Int,
    remainingMs: Long,
    pausedBySleepTimer: Boolean,
    onChange: (Int) -> Unit
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        OutlinedButton(onClick = {
            val next = (SLEEP_OPTIONS.indexOf(minutes) + 1) % SLEEP_OPTIONS.size
            onChange(SLEEP_OPTIONS[next])
        }) {
            Text(if (minutes == 0) "Sleep timer: off" else "Sleep timer: $minutes min")
        }

        when {
            pausedBySleepTimer -> Text("Paused by the sleep timer. Sleep well!")
            minutes > 0 -> Text(
                text = "Pauses after $minutes min without touching the screen " +
                        "(${formatTime(remainingMs)} left)",
                textAlign = TextAlign.Center,
                style = MaterialTheme.typography.bodySmall
            )
        }
    }
}

@Composable
private fun FlipToPauseSection(
    enabled: Boolean,
    available: Boolean,
    pausedByFlip: Boolean,
    onChange: (Boolean) -> Unit
) {
    if (!available) {
        Text(
            "Flip to pause needs a motion sensor, and this phone doesn't have one.",
            textAlign = TextAlign.Center,
            style = MaterialTheme.typography.bodySmall
        )
        return
    }

    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Flip to pause", modifier = Modifier.padding(end = 12.dp))
            Switch(checked = enabled, onCheckedChange = onChange)
        }

        when {
            pausedByFlip -> Text("Paused because the phone is face down.")
            enabled -> Text(
                "Turn the phone face down to pause the audiobook.",
                textAlign = TextAlign.Center,
                style = MaterialTheme.typography.bodySmall
            )
        }
    }
}