package io.github.gentuser.datum.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable

private val HudColorScheme = darkColorScheme(
    primary = HudPrimary,
    onPrimary = HudBackground,
    primaryContainer = HudSurfaceVariant,
    onPrimaryContainer = HudPrimary,
    secondary = HudSecondary,
    onSecondary = HudBackground,
    secondaryContainer = HudSurfaceVariant,
    onSecondaryContainer = HudSecondary,
    tertiary = HudAccent,
    onTertiary = HudBackground,
    tertiaryContainer = HudSurfaceVariant,
    onTertiaryContainer = HudAccent,
    error = HudError,
    onError = HudBackground,
    background = HudBackground,
    onBackground = HudOnBackground,
    surface = HudSurface,
    onSurface = HudOnSurface,
    surfaceVariant = HudSurfaceVariant,
    onSurfaceVariant = HudMuted,
    outline = HudOutline,
    outlineVariant = HudOutline,
    surfaceDim = HudBackground,
    surfaceBright = HudSurfaceVariant
)

@Composable
fun DatumTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = HudColorScheme,
        typography = Typography,
        content = content
    )
}
