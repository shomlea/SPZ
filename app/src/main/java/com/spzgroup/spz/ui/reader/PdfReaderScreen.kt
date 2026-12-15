package com.spzgroup.spz.ui.reader

import android.content.pm.ActivityInfo
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import android.widget.Toast
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.ScreenRotation
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.spzgroup.spz.data.Book
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.min
import kotlin.math.sqrt

// Pages are drawn at twice the size they take on screen, so text stays sharp when zooming in
private const val RENDER_SCALE = 2f

// ...but never bigger than this, so a huge page can't use up all the memory (about 24 MB)
private const val MAX_PIXELS = 6_000_000f

private const val MAX_ZOOM = 5f

// One drawn page, and whether it is wider than tall
private class RenderedPage(val image: ImageBitmap, val isLandscape: Boolean)

// Shows one PDF page at a time, drawn with Android's built-in PdfRenderer.
// The whole page fits the screen. Pinch or double-tap to zoom in.
@Composable
fun PdfReaderScreen(book: Book, viewModel: ReaderViewModel, onClose: () -> Unit) {
    val context = LocalContext.current
    val activity = LocalActivity.current

    // PdfRenderer can only draw one page at a time, so we take turns with a lock
    val renderLock = remember { Mutex() }

    // Stays null if the file is broken
    val renderer = remember(book.id) { openRenderer(File(book.filePath)) }

    DisposableEffect(renderer) {
        onDispose {
            if (renderer != null) {
                // Wait for a page that may still be drawing, then close
                CoroutineScope(Dispatchers.IO).launch { renderLock.withLock { renderer.close() } }
            }
        }
    }

    TrackReadingTime(viewModel)

    val pageCount = renderer?.pageCount ?: 0
    var pageIndex by rememberSaveable(book.id) { mutableIntStateOf(book.position.toInt()) }
    val currentPage = pageIndex.coerceIn(0, (pageCount - 1).coerceAtLeast(0))

    var page by remember { mutableStateOf<RenderedPage?>(null) }

    // Zoom: 1 = the whole page fits the screen
    var zoom by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }

    // Auto-rotate: landscape pages turn the screen sideways
    val autoRotate by viewModel.autoRotate.collectAsState()

    LaunchedEffect(autoRotate, page) {
        // Wait for the page: right after a rotation it is still being drawn
        val shown = page ?: return@LaunchedEffect
        activity?.requestedOrientation = if (autoRotate && shown.isLandscape) {
            ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        } else {
            ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
    }

    // Leaving the reader gives the screen its normal rotation back
    DisposableEffect(activity) {
        onDispose {
            // Not when the screen is only rotating: the reader comes right back
            if (activity != null && !activity.isChangingConfigurations) {
                activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            }
        }
    }

    // A new page always starts fitted to the screen
    LaunchedEffect(currentPage) {
        zoom = 1f
        offset = Offset.Zero
    }

    // Learning mode: the notes of this book
    val notes by remember(book.id) { viewModel.notesFor(book.id) }.collectAsState(initial = emptyList())
    var showNotes by remember { mutableStateOf(false) }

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
            IconButton(onClick = {
                viewModel.setAutoRotate(!autoRotate)
                val message = if (!autoRotate) {
                    "Landscape pages will turn the screen"
                } else {
                    "Auto-rotate for landscape pages is off"
                }
                Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
            }) {
                Icon(
                    Icons.Rounded.ScreenRotation,
                    contentDescription = "Rotate for landscape pages",
                    tint = if (autoRotate) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    }
                )
            }
            TextButton(onClick = { showNotes = true }) { Text("Notes (${notes.size})") }
        }

        BoxWithConstraints(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .clipToBounds()
        ) {
            val viewWidth = constraints.maxWidth
            val viewHeight = constraints.maxHeight

            // Draw the page again when the page or the space on screen changes (rotation)
            LaunchedEffect(renderer, currentPage, viewWidth, viewHeight) {
                if (renderer == null || pageCount == 0 || viewWidth <= 0 || viewHeight <= 0) {
                    return@LaunchedEffect
                }
                page = withContext(Dispatchers.IO) {
                    renderLock.withLock { renderPage(renderer, currentPage, viewWidth, viewHeight) }
                }
                viewModel.saveProgress(book.id, currentPage.toLong(), pageCount.toLong())
            }

            val shown = page
            when {
                renderer == null || pageCount == 0 -> Text("Could not open this PDF")
                shown == null -> CircularProgressIndicator()
                else -> {
                    // The size of the page on screen at zoom 1
                    val fit = min(
                        viewWidth / shown.image.width.toFloat(),
                        viewHeight / shown.image.height.toFloat()
                    )
                    val pageWidth = shown.image.width * fit
                    val pageHeight = shown.image.height * fit

                    // How far the zoomed page may move, so its edges never leave the screen
                    fun limit(value: Offset, scale: Float): Offset {
                        val maxX = ((pageWidth * scale - viewWidth) / 2f).coerceAtLeast(0f)
                        val maxY = ((pageHeight * scale - viewHeight) / 2f).coerceAtLeast(0f)
                        return Offset(value.x.coerceIn(-maxX, maxX), value.y.coerceIn(-maxY, maxY))
                    }

                    Image(
                        bitmap = shown.image,
                        contentDescription = "Page ${currentPage + 1}",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxSize()
                            .pointerInput(shown, viewWidth, viewHeight) {
                                detectTapGestures(
                                    onDoubleTap = {
                                        if (zoom > 1.01f) {
                                            // Back to the whole page
                                            zoom = 1f
                                            offset = Offset.Zero
                                        } else {
                                            // Fit the width of the page, or zoom 2.5x if it already does
                                            val widthZoom = viewWidth / pageWidth
                                            zoom = if (widthZoom > 1.2f) widthZoom else 2.5f
                                            // Start from the top of the page
                                            offset = limit(Offset(0f, Float.MAX_VALUE), zoom)
                                        }
                                    }
                                )
                            }
                            .pointerInput(shown, viewWidth, viewHeight) {
                                detectTransformGestures { _, pan, gestureZoom, _ ->
                                    zoom = (zoom * gestureZoom).coerceIn(1f, MAX_ZOOM)
                                    offset = limit(offset + pan, zoom)
                                }
                            }
                            .graphicsLayer {
                                scaleX = zoom
                                scaleY = zoom
                                translationX = offset.x
                                translationY = offset.y
                            }
                    )
                }
            }
        }

        if (pageCount > 0) {
            Row(
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp)
            ) {
                FilledTonalIconButton(onClick = { pageIndex = currentPage - 1 }, enabled = currentPage > 0) {
                    Icon(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, contentDescription = "Previous page")
                }
                Text(
                    "Page ${currentPage + 1} of $pageCount",
                    style = MaterialTheme.typography.labelLarge
                )
                FilledTonalIconButton(
                    onClick = { pageIndex = currentPage + 1 },
                    enabled = currentPage < pageCount - 1
                ) {
                    Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = "Next page")
                }
            }
        }
    }

    if (showNotes) {
        NotesDialog(
            notes = notes,
            currentPosition = currentPage.toLong(),
            positionLabel = { "Page ${it + 1}" },
            onAdd = { viewModel.addNote(book.id, currentPage.toLong(), it) },
            onDelete = { viewModel.deleteNote(it) },
            onJump = { note ->
                pageIndex = note.position.toInt()
                showNotes = false
            },
            onDismiss = { showNotes = false }
        )
    }
}

private fun openRenderer(file: File): PdfRenderer? =
    try {
        PdfRenderer(ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY))
    } catch (e: Exception) {
        null
    }

// Draws one page so that it fits the given space, at RENDER_SCALE for sharp zooming
private fun renderPage(renderer: PdfRenderer, index: Int, viewWidth: Int, viewHeight: Int): RenderedPage {
    val page = renderer.openPage(index)
    try {
        val fit = min(viewWidth / page.width.toFloat(), viewHeight / page.height.toFloat())
        var width = page.width * fit * RENDER_SCALE
        var height = page.height * fit * RENDER_SCALE

        // Shrink very big pages so the image stays under MAX_PIXELS
        val pixels = width * height
        if (pixels > MAX_PIXELS) {
            val shrink = sqrt(MAX_PIXELS / pixels)
            width *= shrink
            height *= shrink
        }

        val bitmap = Bitmap.createBitmap(
            width.toInt().coerceAtLeast(1),
            height.toInt().coerceAtLeast(1),
            Bitmap.Config.ARGB_8888
        )
        bitmap.eraseColor(Color.WHITE) // pages are transparent unless we paint the background
        page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
        return RenderedPage(bitmap.asImageBitmap(), isLandscape = page.width > page.height)
    } finally {
        page.close()
    }
}