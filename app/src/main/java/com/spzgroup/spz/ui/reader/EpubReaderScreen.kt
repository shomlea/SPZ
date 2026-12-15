package com.spzgroup.spz.ui.reader

import android.content.Intent
import android.net.Uri
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.spzgroup.spz.data.Book
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

// Warm "paper" colors for the page, matching the app's palette
private val PAPER_COLOR = android.graphics.Color.rgb(0xF4, 0xEC, 0xDF)

// Added to every chapter: keeps wide images, tables and code inside the screen,
// so the user never has to scroll sideways
private const val FIT_CSS =
    "html, body { max-width: 100% !important; overflow-x: hidden; overflow-wrap: break-word; } " +
            "body { margin: 0; padding: 0 5%; box-sizing: border-box; " +
            "background-color: #F4ECDF; color: #2A241E; } " +
            "img, svg, video, table { max-width: 100% !important; height: auto !important; } " +
            "pre, code { white-space: pre-wrap !important; word-break: break-word; }"

// One chapter ready to show: its file (for images and links) and its HTML with our style
private class LoadedChapter(val file: File, val html: String)

// Shows one EPUB chapter at a time in a WebView, with Previous / Next buttons.
@Composable
fun EpubReaderScreen(book: Book, viewModel: ReaderViewModel, onClose: () -> Unit) {
    var chapters by remember(book.id) { mutableStateOf<List<File>?>(null) }
    var chapterIndex by rememberSaveable(book.id) { mutableIntStateOf(book.position.toInt()) }
    var textZoom by rememberSaveable { mutableIntStateOf(100) } // percent
    var loaded by remember { mutableStateOf<LoadedChapter?>(null) }

    TrackReadingTime(viewModel)

    // Learning mode: the notes of this book
    val notes by remember(book.id) { viewModel.notesFor(book.id) }.collectAsState(initial = emptyList())
    var showNotes by remember { mutableStateOf(false) }

    // Unzipping and parsing can take a moment, so it runs off the main thread
    LaunchedEffect(book.id) { chapters = viewModel.loadEpubChapters(book) }

    val chapterFiles = chapters
    val chapterCount = chapterFiles?.size ?: 0
    val currentChapter = chapterIndex.coerceIn(0, (chapterCount - 1).coerceAtLeast(0))

    // Read the chapter and add our style, then remember where the reader stopped
    LaunchedEffect(chapterFiles, currentChapter) {
        if (chapterFiles.isNullOrEmpty()) return@LaunchedEffect
        val file = chapterFiles[currentChapter]
        loaded = withContext(Dispatchers.IO) { LoadedChapter(file, addFitStyle(file.readText())) }
        viewModel.saveProgress(book.id, currentChapter.toLong(), chapterFiles.size.toLong())
    }

    // Links inside the book (table of contents, footnotes) jump to the right chapter
    val openChapterFile: (File) -> Unit = { target ->
        val index = chapterFiles?.indexOfFirst { it.canonicalPath == target.canonicalPath } ?: -1
        if (index >= 0) chapterIndex = index
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp)
        ) {
            IconButton(onClick = onClose) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
            }
            Text(
                text = book.title,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            TextButton(onClick = { textZoom = (textZoom - 10).coerceAtLeast(70) }) { Text("A-") }
            TextButton(onClick = { textZoom = (textZoom + 10).coerceAtMost(200) }) { Text("A+") }
            TextButton(onClick = { showNotes = true }) { Text("Notes (${notes.size})") }
        }

        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            val chapter = loaded
            when {
                chapterFiles == null -> CircularProgressIndicator()
                chapterFiles.isEmpty() -> Text("Could not read this EPUB")
                chapter == null -> CircularProgressIndicator()
                else -> AndroidView(
                    modifier = Modifier.fillMaxSize(),
                    factory = { context ->
                        WebView(context).apply {
                            settings.javaScriptEnabled = false // book content is not trusted
                            settings.allowFileAccess = true // needed for the images of the chapter
                            settings.allowContentAccess = false
                            setBackgroundColor(PAPER_COLOR)

                            webViewClient = object : WebViewClient() {
                                override fun shouldOverrideUrlLoading(
                                    view: WebView,
                                    request: WebResourceRequest
                                ): Boolean {
                                    val url = request.url
                                    when (url.scheme) {
                                        // A link to another chapter of the book
                                        "file" -> url.path?.let { openChapterFile(File(it)) }
                                        // A link to a website opens in the browser
                                        "http", "https", "mailto" -> try {
                                            context.startActivity(Intent(Intent.ACTION_VIEW, url))
                                        } catch (e: Exception) {
                                            // No app can open it, nothing to do
                                        }
                                    }
                                    // We handled it ourselves, the WebView stays on this chapter
                                    return true
                                }
                            }
                        }
                    },
                    update = { webView ->
                        webView.settings.textZoom = textZoom
                        val url = Uri.fromFile(chapter.file).toString()
                        // Only load when the chapter changed, not when just the font size did
                        if (webView.tag != url) {
                            webView.tag = url
                            webView.loadDataWithBaseURL(url, chapter.html, mimeTypeOf(chapter.file), "UTF-8", null)
                        }
                    }
                )
            }
        }

        if (chapterCount > 0) {
            Row(
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp)
            ) {
                FilledTonalIconButton(
                    onClick = { chapterIndex = currentChapter - 1 },
                    enabled = currentChapter > 0
                ) {
                    Icon(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, contentDescription = "Previous chapter")
                }
                Text(
                    "Chapter ${currentChapter + 1} of $chapterCount",
                    style = MaterialTheme.typography.labelLarge
                )
                FilledTonalIconButton(
                    onClick = { chapterIndex = currentChapter + 1 },
                    enabled = currentChapter < chapterCount - 1
                ) {
                    Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = "Next chapter")
                }
            }
        }
    }

    if (showNotes) {
        NotesDialog(
            notes = notes,
            currentPosition = currentChapter.toLong(),
            positionLabel = { "Chapter ${it + 1}" },
            onAdd = { viewModel.addNote(book.id, currentChapter.toLong(), it) },
            onDelete = { viewModel.deleteNote(it) },
            onJump = { note ->
                chapterIndex = note.position.toInt()
                showNotes = false
            },
            onDismiss = { showNotes = false }
        )
    }
}

// Puts our <style> at the end of <head>, so the book's own styles stay but can't overflow.
// Without a <head>, it goes right after <body>. If neither exists, the chapter is left as it is.
private fun addFitStyle(html: String): String {
    val style = "<style type=\"text/css\">$FIT_CSS</style>"

    val headEnd = html.indexOf("</head>", ignoreCase = true)
    if (headEnd >= 0) return html.substring(0, headEnd) + style + html.substring(headEnd)

    val bodyStart = html.indexOf("<body", ignoreCase = true)
    if (bodyStart >= 0) {
        val bodyTagEnd = html.indexOf('>', bodyStart)
        if (bodyTagEnd >= 0) return html.substring(0, bodyTagEnd + 1) + style + html.substring(bodyTagEnd + 1)
    }
    return html
}

// EPUB chapters are usually XHTML, which must be read as XML, not as plain HTML
private fun mimeTypeOf(file: File): String =
    when (file.extension.lowercase()) {
        "xhtml", "xht", "xml" -> "application/xhtml+xml"
        else -> "text/html"
    }