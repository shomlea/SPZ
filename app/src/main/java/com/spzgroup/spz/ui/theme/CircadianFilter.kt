package com.spzgroup.spz.ui.theme

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import kotlinx.coroutines.delay
import java.util.Calendar

// How strong the layer can get (intensity 100%, middle of the night)
private const val MAX_TINT = 0.35f

// A deep amber instead of bright orange: it warms and dims the screen
// instead of making it look yellow
private val WarmTint = Color(0xFFB8621B)

// Puts a warm layer over the whole app in the evening and at night,
// so the screen is easier on the eyes before sleep.
// intensity: 0 to 1, chosen by the user. preview: show it now, even during the day.
@Composable
fun CircadianFilter(
    enabled: Boolean,
    intensity: Float,
    preview: Boolean,
    content: @Composable () -> Unit
) {
    var hour by remember { mutableFloatStateOf(currentHour()) }

    // Check the clock once a minute, so the tint grows slowly through the evening
    LaunchedEffect(Unit) {
        while (true) {
            hour = currentHour()
            delay(60_000)
        }
    }

    val warmth = when {
        preview -> 1f
        enabled -> warmthAt(hour)
        else -> 0f
    }
    val target = warmth * intensity.coerceIn(0f, 1f) * MAX_TINT

    // Fades in and out instead of jumping
    val tint by animateFloatAsState(target, animationSpec = tween(400), label = "night filter")

    Box(
        modifier = Modifier
            .fillMaxSize()
            .drawWithContent {
                drawContent()
                if (tint > 0f) drawRect(WarmTint.copy(alpha = tint))
            }
    ) {
        content()
    }
}

// 0 during the day, 1 at night.
// Grows from 17:00 to 21:00 and fades out from 5:00 to 7:00.
fun warmthAt(hour: Float): Float = when {
    hour < 5f -> 1f
    hour < 7f -> (7f - hour) / 2f
    hour < 17f -> 0f
    hour < 21f -> (hour - 17f) / 4f
    else -> 1f
}

// The time right now as a number, so 19:30 becomes 19.5
fun currentHour(): Float {
    val now = Calendar.getInstance()
    return now.get(Calendar.HOUR_OF_DAY) + now.get(Calendar.MINUTE) / 60f
}