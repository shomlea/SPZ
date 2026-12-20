package com.spzgroup.spz.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.spzgroup.spz.ui.theme.EyebrowStyle

// Small building blocks shared by several screens.

// The small amber label above a title, like "SPZ / YOUR DAILY SPACE"
@Composable
fun Eyebrow(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.primary
) {
    Text(text.uppercase(), style = EyebrowStyle, color = color, modifier = modifier)
}

// A section title with an optional text button on the right
@Composable
fun SectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onAction: () -> Unit = {}
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .fillMaxWidth()
            .padding(top = 8.dp)
    ) {
        Text(title, style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
        if (actionLabel != null) {
            TextButton(onClick = onAction) { Text(actionLabel) }
        }
    }
}

// A round progress ring with something written in the middle
@Composable
fun ProgressRing(
    progress: Float,
    color: Color,
    modifier: Modifier = Modifier,
    strokeWidth: Dp = 8.dp,
    content: @Composable () -> Unit = {}
) {
    val trackColor = MaterialTheme.colorScheme.outline
    // The ring fills up smoothly instead of jumping
    val animated by animateFloatAsState(progress.coerceIn(0f, 1f), label = "ring")

    Box(contentAlignment = Alignment.Center, modifier = modifier) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val stroke = strokeWidth.toPx()
            // Keep the whole stroke inside the box
            val topLeft = Offset(stroke / 2, stroke / 2)
            val arcSize = Size(size.width - stroke, size.height - stroke)

            drawArc(
                color = trackColor,
                startAngle = 0f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(stroke)
            )
            // Starts at the top (-90 degrees) and goes clockwise
            drawArc(
                color = color,
                startAngle = -90f,
                sweepAngle = 360f * animated,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(stroke, cap = StrokeCap.Round)
            )
        }
        content()
    }
}

// A rounded button for picking one option out of a few, like "Reading" / "Listening"
@Composable
fun PillChoice(
    text: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val background = if (selected) colors.primaryContainer else Color.Transparent
    val borderColor = if (selected) colors.primary else colors.outline
    val textColor = if (selected) colors.primary else colors.onSurfaceVariant

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .height(40.dp)
            .clip(CircleShape)
            .background(background)
            .border(1.dp, borderColor, CircleShape)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp)
    ) {
        Text(text, style = MaterialTheme.typography.labelLarge, color = textColor)
    }
}

// Stands in for a book cover until we read real covers from the files
@Composable
fun BookThumb(title: String, isAudio: Boolean, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    val background = if (isAudio) colors.tertiaryContainer else colors.primaryContainer
    val letterColor = if (isAudio) colors.tertiary else colors.primary

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .clip(MaterialTheme.shapes.small)
            .background(background)
    ) {
        Text(
            text = title.take(1).uppercase(),
            style = MaterialTheme.typography.headlineLarge,
            color = letterColor
        )
    }
}

// A book's real cover when we have one (titles from Discover), otherwise the letter placeholder.
// The placeholder also stays visible while the image loads or if it can't be loaded.
@Composable
fun BookCover(
    title: String,
    isAudio: Boolean,
    coverUrl: String,
    modifier: Modifier = Modifier
) {
    Box(modifier = modifier.clip(MaterialTheme.shapes.small)) {
        BookThumb(title = title, isAudio = isAudio, modifier = Modifier.matchParentSize())
        if (coverUrl.isNotEmpty()) {
            AsyncImage(
                model = coverUrl,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.matchParentSize()
            )
        }
    }
}

// A colored circle with an icon in the middle. Clickable only if onClick is given.
@Composable
fun RoundIcon(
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

// The title block at the top of a tab, like on Home: amber label, big serif title, a short line
@Composable
fun ScreenHeader(eyebrow: String, title: String, subtitle: String? = null) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Eyebrow(eyebrow)
        Text(title, style = MaterialTheme.typography.headlineLarge)
        if (!subtitle.isNullOrEmpty()) {
            Text(
                subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}