package com.spzgroup.spz.ui.reader

import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.Card
import androidx.compose.material3.Button
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.spzgroup.spz.data.Book
import com.spzgroup.spz.ui.AppViewModelFactory
import com.spzgroup.spz.ui.components.BookCover
import com.spzgroup.spz.ui.components.Eyebrow
import com.spzgroup.spz.ui.components.RoundIcon
import com.spzgroup.spz.ui.formatTime
import java.util.Locale
import kotlin.math.roundToInt

// Sleep timer choices in minutes, 0 = off. Tapping the button moves to the next one.
private val SLEEP_OPTIONS = listOf(0, 5, 15, 30, 60)

@Composable
fun AudioPlayerScreen(book: Book, factory: AppViewModelFactory, onClose: () -> Unit) {
    val viewModel: AudioPlayerViewModel = viewModel(factory = factory)
    val state by viewModel.uiState.collectAsState()
    val activity = LocalActivity.current

    // Position of the slider while the user drags it, null otherwise
    var dragPosition by remember { mutableStateOf<Float?>(null) }

    LaunchedEffect(book.id) { viewModel.open(book) }

    // Leaving the screen pauses the audio and saves the position.
    // Rotating the phone also rebuilds the screen, but then the audio keeps playing.
    DisposableEffect(book.id) {
        onDispose {
            if (activity?.isChangingConfigurations != true) viewModel.close()
        }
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
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Row(modifier = Modifier.fillMaxWidth()) {
            IconButton(onClick = onClose) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
            }
        }

        // ---------- Now playing ----------

        BookCover(
            title = book.title,
            isAudio = true,
            coverUrl = book.coverPath,
            modifier = Modifier.size(180.dp)
        )

        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Eyebrow("Now listening", color = MaterialTheme.colorScheme.tertiary)
            Text(
                text = book.title,
                style = MaterialTheme.typography.headlineSmall,
                textAlign = TextAlign.Center
            )
            if (book.author.isNotEmpty()) {
                Text(
                    book.author,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (state.hasChapters) {
                Text(
                    "Chapter ${state.currentChapter + 1} of ${state.chapters.size}",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }
        }

        if (state.error) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    if (state.canStream && !state.fullyDownloaded) {
                        "Couldn't play this chapter. Check your internet connection."
                    } else {
                        "Could not play this file"
                    },
                    color = MaterialTheme.colorScheme.error,
                    textAlign = TextAlign.Center
                )
                if (state.canStream) {
                    Button(onClick = { viewModel.retry() }) { Text("Try again") }
                }
            }
        }

        Column {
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
                Text(formatTime(shownPosition.toLong()), style = MaterialTheme.typography.labelMedium)
                Text(formatTime(state.durationMs), style = MaterialTheme.typography.labelMedium)
            }
        }

        Row(
            horizontalArrangement = Arrangement.spacedBy(if (state.hasChapters) 8.dp else 20.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (state.hasChapters) {
                IconButton(onClick = { viewModel.previousChapter() }) {
                    Icon(Icons.Rounded.SkipPrevious, contentDescription = "Previous chapter")
                }
            }
            FilledTonalButton(onClick = { viewModel.skip(-15_000) }) { Text("-15 s") }
            RoundIcon(
                icon = if (state.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                contentDescription = if (state.isPlaying) "Pause" else "Play",
                background = MaterialTheme.colorScheme.primary,
                tint = MaterialTheme.colorScheme.onPrimary,
                size = 72.dp,
                onClick = { viewModel.togglePlay() }
            )
            FilledTonalButton(onClick = { viewModel.skip(15_000) }) { Text("+15 s") }
            if (state.hasChapters) {
                IconButton(
                    onClick = { viewModel.nextChapter() },
                    enabled = state.currentChapter < state.chapters.lastIndex
                ) {
                    Icon(Icons.Rounded.SkipNext, contentDescription = "Next chapter")
                }
            }
        }

        // ---------- LibriVox: offline status and chapters ----------

        if (state.canStream) {
            OfflineSection(
                state = state,
                onDownload = { viewModel.downloadForOffline() }
            )
        }

        if (state.hasChapters) {
            ChaptersSection(
                state = state,
                onPlay = { viewModel.playChapter(it) }
            )
        }

        // ---------- Settings ----------

        SpeedSection(speed = state.speed, onChange = { viewModel.setSpeed(it) })

        SleepTimerSection(
            minutes = state.sleepMinutes,
            remainingMs = state.sleepRemainingMs,
            pausedBySleepTimer = state.pausedBySleepTimer,
            onChange = { viewModel.setSleepTimer(it) }
        )

        FlipToPauseSection(
            enabled = state.flipToPause,
            available = state.flipAvailable,
            pausedByFlip = state.pausedByFlip,
            onChange = { viewModel.setFlipToPause(it) }
        )
    }
}

// Streams from the internet until every chapter is downloaded
@Composable
private fun OfflineSection(state: AudioUiState, onDownload: () -> Unit) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            when {
                state.fullyDownloaded -> Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.CloudDone, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(10.dp))
                    Text("Downloaded · plays without internet", style = MaterialTheme.typography.bodyMedium)
                }

                state.downloading -> {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "Downloading ${state.downloadedChapters} of ${state.chapters.size} chapters",
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            "${(state.downloadFraction * 100).roundToInt()}%",
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                    LinearProgressIndicator(
                        progress = { state.downloadFraction },
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                else -> {
                    Text(
                        if (state.downloadedChapters == 0) {
                            "Playing from the internet"
                        } else {
                            "${state.downloadedChapters} of ${state.chapters.size} chapters downloaded"
                        },
                        style = MaterialTheme.typography.titleSmall
                    )
                    Text(
                        "Download it to listen without internet and save mobile data.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedButton(onClick = onDownload, modifier = Modifier.fillMaxWidth()) {
                        Icon(Icons.Rounded.Download, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("Download for offline")
                    }
                }
            }
        }
    }
}

// Every chapter, with the one playing now highlighted. Tap one to jump to it.
@Composable
private fun ChaptersSection(state: AudioUiState, onPlay: (Int) -> Unit) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column {
            Text(
                "Chapters",
                style = MaterialTheme.typography.titleSmall,
                modifier = Modifier.padding(start = 20.dp, top = 16.dp, bottom = 8.dp)
            )
            state.chapters.forEachIndexed { index, chapter ->
                val current = index == state.currentChapter
                val color = if (current) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                if (index > 0) HorizontalDivider()
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onPlay(index) }
                        .padding(horizontal = 20.dp, vertical = 12.dp)
                ) {
                    if (current && state.isPlaying) {
                        Icon(
                            Icons.Rounded.GraphicEq,
                            contentDescription = "Playing",
                            tint = color,
                            modifier = Modifier.padding(end = 8.dp).size(20.dp)
                        )
                    } else {
                        Text(
                            "${index + 1}",
                            style = MaterialTheme.typography.labelLarge,
                            color = if (current) color else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.widthIn(min = 28.dp)
                        )
                    }
                    Text(
                        chapter.title,
                        style = MaterialTheme.typography.bodyMedium,
                        color = color,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f).padding(start = 4.dp)
                    )
                    if (chapter.downloaded) {
                        Icon(
                            Icons.Rounded.CloudDone,
                            contentDescription = "Downloaded",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 6.dp).size(16.dp)
                        )
                    }
                    if (chapter.durationMs > 0) {
                        Text(
                            formatTime(chapter.durationMs),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

// "1.3×"
private fun speedLabel(speed: Float): String = String.format(Locale.US, "%.1f×", speed)

// A slider from 0.1x to 2.0x in steps of 0.1x, with the value next to it
@Composable
private fun SpeedSection(speed: Float, onChange: (Float) -> Unit) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Speed", style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                if (speed != 1f) {
                    TextButton(onClick = { onChange(1f) }) { Text("Reset") }
                }
                Text(
                    speedLabel(speed),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            Slider(
                value = speed,
                onValueChange = onChange,
                valueRange = MIN_SPEED..MAX_SPEED,
                // 0.1, 0.2 ... 2.0 are 20 values: the two ends plus 18 steps in between
                steps = 18
            )
            Row(modifier = Modifier.fillMaxWidth()) {
                Text(
                    speedLabel(MIN_SPEED),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    speedLabel(MAX_SPEED),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun SleepTimerSection(
    minutes: Int,
    remainingMs: Long,
    pausedBySleepTimer: Boolean,
    onChange: (Int) -> Unit
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Sleep timer", style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                OutlinedButton(onClick = {
                    val next = (SLEEP_OPTIONS.indexOf(minutes) + 1) % SLEEP_OPTIONS.size
                    onChange(SLEEP_OPTIONS[next])
                }) {
                    Text(if (minutes == 0) "Off" else "$minutes min")
                }
            }

            when {
                pausedBySleepTimer -> Text(
                    "Paused by the sleep timer. Sleep well!",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                minutes > 0 -> Text(
                    "Pauses after $minutes min without touching the screen " +
                            "(${formatTime(remainingMs)} left)",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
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
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Flip to pause", style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                if (available) {
                    Switch(checked = enabled, onCheckedChange = onChange)
                }
            }

            val text = when {
                !available -> "This needs a motion sensor, and this phone doesn't have one."
                pausedByFlip -> "Paused because the phone is face down."
                enabled -> "Turn the phone face down to pause the audiobook."
                else -> ""
            }
            if (text.isNotEmpty()) {
                Text(
                    text,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}