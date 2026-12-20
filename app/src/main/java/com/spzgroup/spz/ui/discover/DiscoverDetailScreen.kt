package com.spzgroup.spz.ui.discover

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.spzgroup.spz.discover.CatalogSource
import com.spzgroup.spz.discover.languageName
import com.spzgroup.spz.ui.components.BookCover
import com.spzgroup.spz.ui.components.Eyebrow
import com.spzgroup.spz.ui.formatTime
import kotlin.math.roundToInt

// Everything about one title from Discover, with the buttons to get it.
@Composable
fun DiscoverDetailScreen(
    state: DetailState,
    status: LibraryStatus?,
    onBack: () -> Unit,
    onDownload: () -> Unit,
    onPlayNow: () -> Unit,
    onOpen: (Long) -> Unit,
    onCancel: (Long) -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier
) {
    val item = state.item
    val isAudio = item.source == CatalogSource.LIBRIVOX
    val chapters = state.audio?.chapters.orEmpty()

    LazyColumn(
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
        modifier = modifier.fillMaxSize()
    ) {
        item {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back to Discover")
            }
        }

        // Cover next to the title, author and a few facts
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                BookCover(
                    title = item.title,
                    isAudio = isAudio,
                    coverUrl = item.coverUrl,
                    modifier = Modifier
                        .width(130.dp)
                        .aspectRatio(if (isAudio) 1f else 2f / 3f)
                )
                Column(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.weight(1f)) {
                    Eyebrow(if (isAudio) "Audiobook · LibriVox" else "Book · Project Gutenberg")
                    Text(item.title, style = MaterialTheme.typography.titleLarge)
                    Text(
                        item.author,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    FactLine(listOfNotNull(
                        languageName(item.language).takeIf { it.isNotEmpty() },
                        state.audio?.let { "${chapters.size} chapters" },
                        state.audio?.totalMs?.takeIf { it > 0 }?.let { lengthLabel(it) },
                        item.popularity.takeIf { it > 0 }?.let { "${formatCount(it)} downloads" }
                    ))
                    if (status != null && !status.downloading) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                Icons.Rounded.CheckCircle,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(
                                "In your library",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }
        }

        item {
            if (isAudio) {
                AudiobookActions(state, status, onDownload, onPlayNow, onOpen, onCancel)
            } else {
                BookActions(state, status, onDownload, onOpen, onCancel)
            }
        }

        // The description: three lines first, tap to read all of it
        val description = state.audio?.description?.takeIf { it.isNotBlank() } ?: item.description
        if (description.isNotBlank()) {
            item { Description(description) }
        }

        if (item.subjects.isNotEmpty()) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Eyebrow("Subjects", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(item.subjects.joinToString(" · "), style = MaterialTheme.typography.bodySmall)
                }
            }
        }

        // Audiobooks: the chapter list, or why it isn't there
        if (isAudio) {
            when {
                state.loading -> item {
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxWidth().padding(24.dp)) {
                        CircularProgressIndicator()
                    }
                }

                state.error && state.audio == null -> item {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp)
                    ) {
                        Icon(Icons.Rounded.WifiOff, contentDescription = null)
                        Text("Couldn't load the chapters.", style = MaterialTheme.typography.bodyMedium)
                        Button(onClick = onRetry) { Text("Try again") }
                    }
                }

                chapters.isNotEmpty() -> {
                    item { Eyebrow("Chapters", color = MaterialTheme.colorScheme.onSurfaceVariant) }
                    item {
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
                        ) {
                            Column {
                                chapters.forEachIndexed { index, chapter ->
                                    if (index > 0) HorizontalDivider()
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
                                    ) {
                                        Text(
                                            "${chapter.number}",
                                            style = MaterialTheme.typography.labelLarge,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.widthIn(min = 28.dp)
                                        )
                                        Text(
                                            chapter.title,
                                            style = MaterialTheme.typography.bodyMedium,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f)
                                        )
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
                }
            }
        }

        // Where it comes from (both projects ask for credit)
        item {
            Text(
                if (isAudio) {
                    "Read by LibriVox volunteers and hosted by the Internet Archive. " +
                        "LibriVox recordings are in the public domain."
                } else {
                    "From Project Gutenberg. This book is in the public domain in the USA; " +
                        "check the copyright laws of your country before sharing it."
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun BookActions(
    state: DetailState,
    status: LibraryStatus?,
    onDownload: () -> Unit,
    onOpen: (Long) -> Unit,
    onCancel: (Long) -> Unit
) {
    when {
        status?.downloading == true -> DownloadingRow("Downloading the book", status, onCancel)

        status?.ready == true -> Button(onClick = { onOpen(status.bookId) }, modifier = Modifier.fillMaxWidth()) {
            Icon(Icons.Rounded.PlayArrow, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text("Read now")
        }

        else -> Button(
            onClick = onDownload,
            enabled = !state.busy,
            modifier = Modifier.fillMaxWidth()
        ) {
            Icon(Icons.Rounded.Download, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text("Download to library")
        }
    }
}

@Composable
private fun AudiobookActions(
    state: DetailState,
    status: LibraryStatus?,
    onDownload: () -> Unit,
    onPlayNow: () -> Unit,
    onOpen: (Long) -> Unit,
    onCancel: (Long) -> Unit
) {
    // We need the chapter list before we can play or download anything
    val canStart = state.audio != null && state.audio.chapters.isNotEmpty() && !state.busy

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Button(
            onClick = { if (status != null) onOpen(status.bookId) else onPlayNow() },
            enabled = status != null || canStart,
            modifier = Modifier.fillMaxWidth()
        ) {
            Icon(Icons.Rounded.Headphones, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text(if (status != null) "Listen" else "Play now")
        }

        when {
            status?.downloading == true -> DownloadingRow(
                "Downloading ${status.downloadedChapters} of ${status.totalChapters} chapters",
                status,
                onCancel
            )

            status?.fullyDownloaded == true -> Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.CloudDone, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(8.dp))
                Text("Downloaded · plays without internet", style = MaterialTheme.typography.bodyMedium)
            }

            else -> OutlinedButton(
                onClick = onDownload,
                enabled = canStart || (status != null && !state.busy),
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Rounded.Download, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("Download for offline")
            }
        }

        if (status == null) {
            Text(
                "Play now streams from the internet. Download to listen anywhere.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

// Progress bar with the percentage and a button to stop the download
@Composable
private fun DownloadingRow(label: String, status: LibraryStatus, onCancel: (Long) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
            Text("${(status.progress * 100).roundToInt()}%", style = MaterialTheme.typography.labelLarge)
            TextButton(onClick = { onCancel(status.bookId) }) {
                Icon(Icons.Rounded.Close, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(4.dp))
                Text("Cancel")
            }
        }
        LinearProgressIndicator(progress = { status.progress }, modifier = Modifier.fillMaxWidth())
    }
}

@Composable
private fun Description(text: String) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    Column(
        verticalArrangement = Arrangement.spacedBy(4.dp),
        modifier = Modifier
            .animateContentSize()
            .clickable { expanded = !expanded }
    ) {
        Eyebrow("About", color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(
            text,
            style = MaterialTheme.typography.bodyMedium,
            maxLines = if (expanded) Int.MAX_VALUE else 4,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            if (expanded) "Show less" else "Read more",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary
        )
    }
}

@Composable
private fun FactLine(facts: List<String>) {
    if (facts.isEmpty()) return
    Text(
        facts.joinToString(" · "),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
}

// 18_900_000 ms -> "5 h 15 min"
private fun lengthLabel(ms: Long): String {
    val minutes = ms / 60_000
    return if (minutes >= 60) "${minutes / 60} h ${minutes % 60} min" else "$minutes min"
}

// 12345 -> "12.3k"
private fun formatCount(count: Int): String =
    if (count >= 1000) String.format(java.util.Locale.US, "%.1fk", count / 1000f) else count.toString()
