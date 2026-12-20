package com.spzgroup.spz.ui.player

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.spzgroup.spz.ui.components.BookCover
import com.spzgroup.spz.ui.components.Eyebrow
import com.spzgroup.spz.ui.components.ScreenHeader
import com.spzgroup.spz.ui.isAudio
import com.spzgroup.spz.ui.progressFraction
import com.spzgroup.spz.ui.progressLabel

@Composable
fun PlayerScreen(
    viewModel: PlayerViewModel,
    onOpenBook: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    val lastBook by viewModel.lastBook.collectAsState()

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 20.dp, vertical = 24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        ScreenHeader(eyebrow = "Pick up where you left off", title = "Player")

        val book = lastBook
        if (book == null) {
            Text(
                "Nothing opened yet. Pick a book or an audiobook from your library.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else {
            val isAudio = book.isAudio()
            val accent = if (isAudio) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.primary

            Card(onClick = { onOpenBook(book.id) }, modifier = Modifier.fillMaxWidth()) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(16.dp)
                ) {
                    BookCover(
                        title = book.title,
                        isAudio = isAudio,
                        coverUrl = book.coverPath,
                        modifier = Modifier.size(width = 64.dp, height = 92.dp)
                    )
                    Spacer(Modifier.width(16.dp))
                    Column(
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Eyebrow(if (isAudio) "Audiobook" else "Book", color = accent)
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
                }
            }

            Button(
                onClick = { onOpenBook(book.id) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
            ) {
                Icon(Icons.Rounded.PlayArrow, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text(if (isAudio) "Continue listening" else "Continue reading")
            }
        }
    }
}