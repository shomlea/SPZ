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

// How strong the warm layer gets in the middle of the night
private const val MAX_TINT = 0.2f
private val WarmTint = Color(0xFFFF9800)

// Puts a soft orange layer over the whole app in the evening and at night,
// so the screen is easier on the eyes before sleep.
@Composable
fun CircadianFilter(enabled: Boolean, content: @Composable () -> Unit) {
    var hour by remember { mutableFloatStateOf(currentHour()) }

    // Check the clock once a minute, so the tint grows slowly through the evening
    LaunchedEffect(Unit) {
        while (true) {
            hour = currentHour()
            delay(60_000)
        }
    }

    val target = if (enabled) warmthAt(hour) * MAX_TINT else 0f
    // Fades in and out when the switch on Home is flipped
    val tint by animateFloatAsState(target, animationSpec = tween(600), label = "night filter")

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