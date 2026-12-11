package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val LightColorScheme =
  lightColorScheme(
    primary = CarolinaBlue,
    onPrimary = PureWhite,
    primaryContainer = CarolinaBlueContainer,
    onPrimaryContainer = OnCarolinaBlueContainer,
    secondary = TarHeelNavy,
    onSecondary = PureWhite,
    secondaryContainer = TarHeelNavyContainer,
    onSecondaryContainer = OnTarHeelNavyContainer,
    tertiary = EasySky,
    onTertiary = PureWhite,
    tertiaryContainer = EasySkyBg,
    onTertiaryContainer = TarHeelNavy,
    background = SlateBackground,
    onBackground = TextPrimary,
    surface = PureWhite,
    onSurface = TextPrimary,
    surfaceVariant = SoftSurfaceVariant,
    onSurfaceVariant = TextSecondary,
    outline = BorderHairline,
    outlineVariant = BorderHairline,
    error = AgainRed,
    onError = PureWhite,
    errorContainer = AgainRedBg,
    onErrorContainer = AgainRed,
  )

private val DarkColorScheme =
  darkColorScheme(
    primary = CarolinaBlue,
    onPrimary = TarHeelNavy,
    primaryContainer = CarolinaBlueDark,
    onPrimaryContainer = PureWhite,
    secondary = CarolinaBlueContainer,
    onSecondary = TarHeelNavy,
    secondaryContainer = DarkSurfaceVariant,
    onSecondaryContainer = PureWhite,
    background = DarkBackground,
    onBackground = PureWhite,
    surface = DarkSurface,
    onSurface = PureWhite,
    surfaceVariant = DarkSurfaceVariant,
    onSurfaceVariant = CarolinaBlueContainer,
    outline = DarkOutline,
    error = AgainRed,
    onError = PureWhite,
    errorContainer = AgainRedBg,
    onErrorContainer = AgainRed,
  )

val AppShapes =
  Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp),
  )

@Composable
fun NcPermitTheme(
  darkTheme: Boolean = false,
  content: @Composable () -> Unit,
) {
  val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme

  MaterialTheme(
    colorScheme = colorScheme,
    typography = AppTypography,
    shapes = AppShapes,
    content = content,
  )
}
