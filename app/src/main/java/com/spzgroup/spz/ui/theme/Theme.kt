package com.spzgroup.spz.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable

// The app always uses its own dark, warm colors, so it looks the same on every phone
private val SpzColorScheme = darkColorScheme(
    primary = Amber,
    onPrimary = Ink,
    primaryContainer = AmberDeep,
    onPrimaryContainer = AmberLight,

    secondary = Sand,
    onSecondary = Ink,
    secondaryContainer = SandDeep,
    onSecondaryContainer = Paper,

    tertiary = Sage,
    onTertiary = Ink,
    tertiaryContainer = SageDeep,
    onTertiaryContainer = Paper,

    background = Ink,
    onBackground = Paper,
    surface = Ink,
    onSurface = Paper,
    surfaceVariant = CardSurface,
    onSurfaceVariant = PaperMuted,

    // Material uses these for cards, the navigation bar and dialogs
    surfaceContainerLowest = Ink,
    surfaceContainerLow = InkRaised,
    surfaceContainer = InkRaised,
    surfaceContainerHigh = CardSurfaceRaised,
    surfaceContainerHighest = CardSurface,

    outline = Line,
    outlineVariant = Line,

    error = Coral,
    onError = Ink,
    errorContainer = CoralDeep,
    onErrorContainer = Paper
)

@Composable
fun SPZTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = SpzColorScheme,
        typography = Typography,
        shapes = Shapes,
        content = content
    )
}