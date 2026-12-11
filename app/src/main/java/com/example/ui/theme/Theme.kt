package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.unit.dp

private fun NcColors.toColorScheme(dark: Boolean): ColorScheme {
  val base = if (dark) darkColorScheme() else lightColorScheme()
  return base.copy(
    primary = accent,
    onPrimary = onAccent,
    primaryContainer = accentContainer,
    onPrimaryContainer = navy,
    secondary = navy,
    onSecondary = onNavy,
    secondaryContainer = accentContainer,
    onSecondaryContainer = navy,
    tertiary = easy,
    onTertiary = onAccent,
    tertiaryContainer = easyBg,
    onTertiaryContainer = navy,
    background = background,
    onBackground = textPrimary,
    surface = surface,
    onSurface = textPrimary,
    surfaceVariant = surfaceVariant,
    onSurfaceVariant = textSecondary,
    surfaceContainer = surface,
    surfaceContainerLow = surface,
    surfaceContainerHigh = surfaceVariant,
    outline = outline,
    outlineVariant = outline,
    error = again,
    onError = onAccent,
    errorContainer = againBg,
    onErrorContainer = again,
  )
}

private val AppShapes =
  Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp),
  )

/** App theme; follows the system light/dark setting by default. */
@Composable
fun NcPermitTheme(
  darkTheme: Boolean = isSystemInDarkTheme(),
  content: @Composable () -> Unit,
) {
  val colors = if (darkTheme) DarkNcColors else LightNcColors
  CompositionLocalProvider(LocalNcColors provides colors) {
    MaterialTheme(
      colorScheme = colors.toColorScheme(darkTheme),
      typography = AppTypography,
      shapes = AppShapes,
      content = content,
    )
  }
}
