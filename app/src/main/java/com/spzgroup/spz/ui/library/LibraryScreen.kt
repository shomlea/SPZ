package com.spzgroup.spz.ui.library

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.spzgroup.spz.data.Book
import com.spzgroup.spz.data.ChapterStats
import com.spzgroup.spz.data.Reflection
import com.spzgroup.spz.discover.DownloadProgress
import com.spzgroup.spz.ui.components.BookCover
import com.spzgroup.spz.ui.components.BookThumb
import com.spzgroup.spz.ui.components.ScreenHeader
import com.spzgroup.spz.ui.components.SectionHeader
import com.spzgroup.spz.ui.isAudio
import com.spzgroup.spz.ui.isFromDiscover
import com.spzgroup.spz.ui.kindLabel
import com.spzgroup.spz.ui.libraryLabel
import com.spzgroup.spz.ui.progressLabel
import com.spzgroup.spz.ui.sourceLabel
import kotlin.math.roundToInt

// Files the picker offers. Generic data is included because some phones
// report EPUB files that way; unsupported files are rejected after picking.
private val MEDIA_MIME_TYPES = arrayOf(
    "application/pdf",
    "application/epub+zip",
    "audio/*",
    "application/octet-stream"
)

@Composable
fun LibraryScreen(
    viewModel: LibraryViewModel,
    onOpenBook: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    val books by viewModel.books.collectAsState()
    val selectedBook by viewModel.selectedBook.collectAsState()
    val reflections by viewModel.reflections.collectAsState()
    val message by viewModel.message.collectAsState()
    val importing by viewModel.importing.collectAsState()
    val downloads by viewModel.downloads.collectAsState()
    val chapterStats by viewModel.chapterStats.collectAsState()
    val context = LocalContext.current

    // The title waiting for the user to confirm "Delete?", or null
    var bookToDelete by remember { mutableStateOf<Book?>(null) }

    // System file picker. No storage permission is needed for this.
    val pickFile = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) viewModel.importBook(uri)
    }

    // The same picker, used by "Find file" for a missing title
    val findFile = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        viewModel.finishRelink(uri)
    }

    // Check the files every time the Library is shown
    LaunchedEffect(Unit) { viewModel.refreshAvailability() }

    LaunchedEffect(message) {
        message?.let {
            Toast.makeText(context, it, Toast.LENGTH_SHORT).show()
            viewModel.messageShown()
        }
    }

    val available = books.filter { !it.missing }
    val missing = books.filter { it.missing }
    val ebooks = available.count { !it.isAudio() }
    val audiobooks = available.count { it.isAudio() }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            ScreenHeader(
                eyebrow = "Your collection",
                title = "Library",
                subtitle = libraryLabel(ebooks, audiobooks).ifEmpty { "Nothing here yet" }
            )
        }

        item {
            Button(
                onClick = { pickFile.launch(MEDIA_MIME_TYPES) },
                enabled = !importing,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp)
                    .height(52.dp)
            ) {
                if (importing) {
                    // Copying a big audiobook can take a few seconds
                    CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.width(10.dp))
                    Text("Adding…")
                } else {
                    Icon(Icons.Rounded.Add, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Add media")
                }
            }
        }

        if (available.isEmpty() && missing.isEmpty()) {
            item {
                Text(
                    "Tap \"Add media\" to add a PDF, an EPUB or an audiobook from your phone, " +
                        "or find free books and audiobooks in Discover.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 8.dp)
                )
            }
        }

        // Tap a card to open the title, tap "Details" for reflections and delete
        items(available, key = { it.id }) { book ->
            BookRow(
                book = book,
                download = downloads[book.id],
                stats = chapterStats[book.id],
                onOpen = { onOpenBook(book.id) },
                onDetails = { viewModel.selectBook(book) },
                onCancelDownload = { viewModel.cancelDownload(book) }
            )
        }

        if (missing.isNotEmpty()) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    SectionHeader("File not found")
                    Text(
                        "These files are no longer on your phone. Find them again to keep their " +
                                "progress, notes and reflections, or remove them.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            items(missing, key = { it.id }) { book ->
                MissingBookRow(
                    book = book,
                    onFind = {
                        viewModel.startRelink(book)
                        findFile.launch(mimeTypesFor(book))
                    },
                    onRemove = { bookToDelete = book }
                )
            }
        }
    }

    selectedBook?.let { book ->
        val stats = chapterStats[book.id]
        ReflectionDialog(
            book = book,
            reflections = reflections,
            // LibriVox titles that still stream can be saved for listening without internet
            canDownload = stats != null && stats.downloaded < stats.total &&
                book.downloadId == 0L && downloads[book.id] == null,
            onDownload = { viewModel.downloadForOffline(book) },
            onSave = { text, rating -> viewModel.saveReflection(text, rating) },
            onDelete = { bookToDelete = book },
            onClose = { viewModel.selectBook(null) }
        )
    }

    // The second dialog: nothing is deleted until the user confirms
    bookToDelete?.let { book ->
        ConfirmDeleteDialog(
            book = book,
            onConfirm = {
                viewModel.deleteBook(book)
                bookToDelete = null
            },
            onDismiss = { bookToDelete = null }
        )
    }
}

@Composable
private fun BookRow(
    book: Book,
    download: DownloadProgress?,
    stats: ChapterStats?,
    onOpen: () -> Unit,
    onDetails: () -> Unit,
    onCancelDownload: () -> Unit
) {
    Card(onClick = onOpen, modifier = Modifier.fillMaxWidth()) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(start = 12.dp, top = 12.dp, bottom = 12.dp, end = 4.dp)
        ) {
            BookCover(
                title = book.title,
                isAudio = book.isAudio(),
                coverUrl = book.coverPath,
                modifier = Modifier.size(width = 48.dp, height = 68.dp)
            )
            Spacer(Modifier.width(14.dp))
            Column(
                verticalArrangement = Arrangement.spacedBy(2.dp),
                modifier = Modifier.weight(1f)
            ) {
                Text(
                    book.title,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    bookDetails(book),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (download != null) {
                    // Downloading from Discover: progress and a way to stop it
                    Text(
                        "Downloading · ${(download.fraction * 100).roundToInt()}% ",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                    LinearProgressIndicator(
                        progress = { download.fraction },
                        modifier = Modifier.fillMaxWidth().padding(top = 4.dp)
                    )
                } else if (stats != null) {
                    Text(
                        offlineLabel(stats),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
            if (download != null) {
                TextButton(onClick = onCancelDownload) { Text("Cancel") }
            } else {
                TextButton(onClick = onDetails) { Text("Details") }
            }
        }
    }
}

// A title whose file is gone: greyed out, with "Find file" and "Remove"
@Composable
private fun MissingBookRow(book: Book, onFind: () -> Unit, onRemove: () -> Unit) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(start = 12.dp, top = 12.dp, end = 4.dp, bottom = 4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                BookThumb(
                    title = book.title,
                    isAudio = book.isAudio(),
                    modifier = Modifier.size(width = 48.dp, height = 68.dp)
                )
                Spacer(Modifier.width(14.dp))
                Column(verticalArrangement = Arrangement.spacedBy(2.dp), modifier = Modifier.weight(1f)) {
                    Text(
                        book.title,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        "File not found",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
            Row(horizontalArrangement = Arrangement.End, modifier = Modifier.fillMaxWidth()) {
                TextButton(onClick = onFind) { Text("Find file") }
                TextButton(
                    onClick = onRemove,
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
                ) {
                    Text("Remove")
                }
            }
        }
    }
}

// "Rob Walker · PDF · Page 3 of 120", skipping the parts that are empty
private fun bookDetails(book: Book): String =
    listOf(
        book.author.ifEmpty { "Unknown author" },
        if (book.isAudio()) "Audiobook" else book.format,
        book.sourceLabel(),
        book.progressLabel()
    ).filter { it.isNotEmpty() }.joinToString(" · ")

// LibriVox audiobooks play from the internet until all chapters are downloaded
private fun offlineLabel(stats: ChapterStats): String = when (stats.downloaded) {
    stats.total -> "Downloaded"
    0 -> "Streams from the internet"
    else -> "${stats.downloaded} of ${stats.total} chapters downloaded"
}

// "Find file" only offers files of the same kind as the missing one
private fun mimeTypesFor(book: Book): Array<String> = when (book.format) {
    "PDF" -> arrayOf("application/pdf", "application/octet-stream")
    "EPUB" -> arrayOf("application/epub+zip", "application/octet-stream")
    else -> arrayOf("audio/*", "application/octet-stream")
}

@Composable
private fun ReflectionDialog(
    book: Book,
    reflections: List<Reflection>,
    canDownload: Boolean,
    onDownload: () -> Unit,
    onSave: (String, Int) -> Unit,
    onDelete: () -> Unit,
    onClose: () -> Unit
) {
    // Form state lives only while the dialog is open
    var text by remember(book.id) { mutableStateOf("") }
    var rating by remember(book.id) { mutableIntStateOf(5) }

    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(book.title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (canDownload) {
                    OutlinedButton(onClick = onDownload, modifier = Modifier.fillMaxWidth()) {
                        Icon(Icons.Rounded.Download, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("Download for offline")
                    }
                }

                Text("How did this ${book.kindLabel()} stay with you?")

                // Tap a star to set the rating
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (value in 1..5) {
                        Text(
                            text = if (value <= rating) "★" else "☆",
                            style = MaterialTheme.typography.headlineMedium,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.clickable { rating = value }
                        )
                    }
                }

                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    label = { Text("Your takeaway") },
                    modifier = Modifier.fillMaxWidth()
                )

                if (reflections.isNotEmpty()) {
                    Text("Saved reflections", style = MaterialTheme.typography.titleSmall)
                    Column(
                        modifier = Modifier
                            .heightIn(max = 160.dp)
                            .verticalScroll(rememberScrollState())
                    ) {
                        reflections.forEach { reflection ->
                            Text("${reflection.rating}/5 · ${reflection.text}")
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    onSave(text, rating)
                    text = "" // clear the field for the next reflection
                },
                enabled = text.isNotBlank()
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            Row {
                // "Delete book" or "Delete audiobook". It only asks, the next dialog deletes.
                TextButton(
                    onClick = onDelete,
                    colors = ButtonDefaults.textButtonColors(
                        contentColor = MaterialTheme.colorScheme.error
                    )
                ) {
                    Text("Delete ${book.kindLabel()}")
                }
                TextButton(onClick = onClose) { Text("Close") }
            }
        }
    )
}

@Composable
private fun ConfirmDeleteDialog(book: Book, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Delete \"${book.title}\"?") },
        text = {
            Text(
                if (book.isFromDiscover()) {
                    "This ${book.kindLabel()} will be removed from your library, together with its " +
                        "notes, reflections and downloaded files. You can get it again from Discover."
                } else {
                    "This ${book.kindLabel()} will be removed from your library, together with its " +
                        "notes and reflections. The original file on your phone is not affected."
                }
            )
        },
        confirmButton = {
            TextButton(
                onClick = onConfirm,
                colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
            ) {
                Text("Delete")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}