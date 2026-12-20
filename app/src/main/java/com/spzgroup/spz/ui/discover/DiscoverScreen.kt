package com.spzgroup.spz.ui.discover

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.spzgroup.spz.discover.CatalogItem
import com.spzgroup.spz.discover.CatalogLanguage
import com.spzgroup.spz.discover.CatalogSource
import com.spzgroup.spz.discover.DiscoverMode
import com.spzgroup.spz.discover.TOPICS
import com.spzgroup.spz.ui.components.BookCover
import com.spzgroup.spz.ui.components.Eyebrow
import com.spzgroup.spz.ui.components.PillChoice
import com.spzgroup.spz.ui.components.ScreenHeader
import kotlin.math.roundToInt

// The Discover tab: search free public-domain books (Project Gutenberg)
// and audiobooks (LibriVox), then download them into the library.
@Composable
fun DiscoverScreen(
    viewModel: DiscoverViewModel,
    gridState: LazyGridState,
    onOpenBook: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    val state by viewModel.uiState.collectAsState()
    val detail by viewModel.detail.collectAsState()
    val library by viewModel.library.collectAsState()
    val openBook by viewModel.openBook.collectAsState()
    val context = LocalContext.current

    // "Play now", "Read now" and "Listen" open the title in the reader or player
    LaunchedEffect(openBook) {
        openBook?.let {
            viewModel.bookOpened()
            onOpenBook(it)
        }
    }

    LaunchedEffect(Unit) {
        viewModel.messages.collect { Toast.makeText(context, it, Toast.LENGTH_LONG).show() }
    }

    val shown = detail
    if (shown != null) {
        // The phone's back button closes the detail page first
        BackHandler { viewModel.closeDetail() }
        DiscoverDetailScreen(
            state = shown,
            status = library[shown.item.key],
            onBack = { viewModel.closeDetail() },
            onDownload = { viewModel.download(shown.item) },
            onPlayNow = { viewModel.playNow(shown.item) },
            onOpen = { viewModel.open(it) },
            onCancel = { viewModel.cancelDownload(it) },
            onRetry = { viewModel.retryDetail() },
            modifier = modifier
        )
        return
    }

    val keyboard = LocalSoftwareKeyboardController.current
    val isAudio = state.mode == DiscoverMode.AUDIOBOOKS

    LazyVerticalGrid(
        columns = GridCells.Adaptive(minSize = 150.dp),
        state = gridState,
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 24.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
        modifier = modifier.fillMaxSize()
    ) {
        // ---------- Header, search and filters (full width) ----------

        fullWidth {
            ScreenHeader(
                eyebrow = "Free to read and listen",
                title = "Discover",
                subtitle = if (isAudio) {
                    "Audiobooks read by LibriVox volunteers"
                } else {
                    "Public-domain books from Project Gutenberg"
                }
            )
        }

        fullWidth {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PillChoice("Books", !isAudio, Modifier.weight(1f)) { viewModel.setMode(DiscoverMode.BOOKS) }
                PillChoice("Audiobooks", isAudio, Modifier.weight(1f)) { viewModel.setMode(DiscoverMode.AUDIOBOOKS) }
            }
        }

        fullWidth {
            OutlinedTextField(
                value = state.query,
                onValueChange = { viewModel.setQuery(it) },
                placeholder = { Text("Search by title or author") },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                trailingIcon = {
                    if (state.query.isNotEmpty()) {
                        IconButton(onClick = { viewModel.setQuery("") }) {
                            Icon(Icons.Rounded.Close, contentDescription = "Clear search")
                        }
                    }
                },
                singleLine = true,
                shape = CircleShape,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { keyboard?.hide() }),
                modifier = Modifier.fillMaxWidth()
            )
        }

        fullWidth {
            // Categories: tap one to filter, tap it again to see everything
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(TOPICS) { topic ->
                    PillChoice(topic.label, state.topic == topic) { viewModel.setTopic(topic) }
                }
            }
        }

        fullWidth {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(CatalogLanguage.entries) { language ->
                    PillChoice(language.label, state.language == language) { viewModel.setLanguage(language) }
                }
            }
        }

        fullWidth {
            val heading = if (state.query.isBlank() && state.topic == null) "Most popular" else "Results"
            Eyebrow(heading, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }

        // ---------- Results ----------

        when {
            state.loading && state.items.isEmpty() -> fullWidth {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxWidth().padding(48.dp)) {
                    CircularProgressIndicator()
                }
            }

            state.error -> fullWidth {
                ErrorState(onRetry = { viewModel.retry() })
            }

            state.items.isEmpty() -> fullWidth {
                Text(
                    text = if (state.query.isNotBlank()) {
                        "Nothing found for \"${state.query.trim()}\". Try other words, another category or all languages."
                    } else {
                        "Nothing here yet. Try another category or all languages."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(vertical = 32.dp)
                )
            }

            else -> {
                items(state.items, key = { it.key }) { item ->
                    ResultCard(
                        item = item,
                        status = library[item.key],
                        onClick = { viewModel.openDetail(item) }
                    )
                }

                // The last row asks for the next page as soon as it shows up
                if (state.nextPage != null) {
                    fullWidth {
                        LaunchedEffect(state.items.size) { viewModel.loadMore() }
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxWidth().padding(16.dp)) {
                            CircularProgressIndicator(modifier = Modifier.size(28.dp), strokeWidth = 3.dp)
                        }
                    }
                }
            }
        }
    }
}

// A grid item that takes the whole width, for the header and messages
private fun androidx.compose.foundation.lazy.grid.LazyGridScope.fullWidth(
    content: @Composable () -> Unit
) {
    item(span = { GridItemSpan(maxLineSpan) }) { content() }
}

// One result: cover, title and author. A small badge shows titles already in the library.
@Composable
private fun ResultCard(item: CatalogItem, status: LibraryStatus?, onClick: () -> Unit) {
    val isAudio = item.source == CatalogSource.LIBRIVOX

    Column(
        verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier
            .clip(MaterialTheme.shapes.medium)
            .clickable(onClick = onClick)
            .padding(bottom = 4.dp)
    ) {
        Box {
            BookCover(
                title = item.title,
                isAudio = isAudio,
                coverUrl = item.coverUrl,
                // Book covers are tall, audiobook covers are square
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(if (isAudio) 1f else 2f / 3f)
            )
            if (status != null) {
                LibraryBadge(status, Modifier.align(Alignment.TopEnd).padding(8.dp))
            }
        }
        Text(
            item.title,
            style = MaterialTheme.typography.titleSmall,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            item.author,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun LibraryBadge(status: LibraryStatus, modifier: Modifier = Modifier) {
    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.primary,
        contentColor = MaterialTheme.colorScheme.onPrimary,
        modifier = modifier
    ) {
        if (status.downloading) {
            Text(
                "${(status.progress * 100).roundToInt()}%",
                style = MaterialTheme.typography.labelMedium,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
            )
        } else {
            Icon(
                Icons.Rounded.CheckCircle,
                contentDescription = "In your library",
                modifier = Modifier.padding(2.dp).size(20.dp)
            )
        }
    }
}

// Shown when the catalog can't be reached, usually because there is no internet
@Composable
private fun ErrorState(onRetry: () -> Unit) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxWidth().padding(vertical = 32.dp)
    ) {
        Icon(
            Icons.Rounded.WifiOff,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(40.dp)
        )
        Text("Can't reach the library right now", style = MaterialTheme.typography.titleMedium)
        Text(
            "Check your internet connection and try again.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        Button(onClick = onRetry) { Text("Try again") }
    }
}
