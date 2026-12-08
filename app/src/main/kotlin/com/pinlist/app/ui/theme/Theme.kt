package com.pinlist.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable

private val PinListDarkColorScheme = darkColorScheme(
    primary = PrimarySky,
    onPrimary = OnPrimaryDark,
    primaryContainer = PrimaryContainerDark,
    onPrimaryContainer = OnPrimaryContainerDark,
    secondary = EmeraldDone,
    onSecondary = BackgroundDark,
    background = BackgroundDark,
    onBackground = TextPrimary,
    surface = SurfaceDark,
    onSurface = TextPrimary,
    surfaceVariant = SurfaceElevatedDark,
    onSurfaceVariant = TextSecondary,
    outline = BorderSubtle,
    error = ErrorCoral,
    onError = BackgroundDark,
)

@Composable
fun PinListTheme(
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = PinListDarkColorScheme,
        typography = Typography,
        content = content,
    )
}
