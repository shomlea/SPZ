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

// A warm amber tint, like the "night light" setting on phones
private val WarmTint = Color(0xFFFF9800)

// How strong the tint gets late at night. Higher would make the text hard to read.
private const val MAX_TINT = 0.2f

// Draws a warm layer over the whole app in the evening, to cut down on blue light.
// The layer only draws, it doesn't catch any touches.
@Composable
fun CircadianFilter(content: @Composable () -> Unit) {
    var warmth by remember { mutableFloatStateOf(warmthForNow()) }

    // Check the clock once a minute
    LaunchedEffect(Unit) {
        while (true) {
            delay(60_000)
            warmth = warmthForNow()
        }
    }

    // Change slowly instead of jumping
    val shownWarmth by animateFloatAsState(targetValue = warmth, animationSpec = tween(3000))

    Box(
        modifier = Modifier
            .fillMaxSize()
            .drawWithContent {
                drawContent()
                if (shownWarmth > 0f) {
                    drawRect(color = WarmTint, alpha = shownWarmth * MAX_TINT)
                }
            }
    ) {
        content()
    }
}

private fun warmthForNow(): Float {
    val now = Calendar.getInstance()
    val hour = now.get(Calendar.HOUR_OF_DAY) + now.get(Calendar.MINUTE) / 60f
    return warmthAt(hour)
}

// 0 = no tint (day), 1 = full tint (night). hour goes from 0 to 24, e.g. 18.5 = 18:30.
fun warmthAt(hour: Float): Float = when {
    hour < 5f -> 1f // night
    hour < 7f -> 1f - (hour - 5f) / 2f // morning: fades out between 5:00 and 7:00
    hour < 17f -> 0f // day
    hour < 21f -> (hour - 17f) / 4f // evening: grows between 17:00 and 21:00
    else -> 1f // night
}