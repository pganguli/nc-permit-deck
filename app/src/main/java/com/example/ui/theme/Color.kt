package com.example.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

/**
 * Brand and semantic colors. Every foreground/background pairing used by the UI meets WCAG AA
 * (4.5:1) in both light and dark themes.
 */
@Immutable
data class NcColors(
  /** Headline/brand ink; also used as a container (with [onNavy] content). */
  val navy: Color,
  val onNavy: Color,
  /** Interactive accent for buttons, links, and highlighted labels. */
  val accent: Color,
  val onAccent: Color,
  val accentContainer: Color,
  val background: Color,
  val surface: Color,
  val surfaceVariant: Color,
  val outline: Color,
  val textPrimary: Color,
  val textSecondary: Color,
  val again: Color,
  val againBg: Color,
  val hard: Color,
  val hardBg: Color,
  val good: Color,
  val goodBg: Color,
  val easy: Color,
  val easyBg: Color,
)

internal val LightNcColors =
  NcColors(
    navy = Color(0xFF13294B),
    onNavy = Color(0xFFFFFFFF),
    accent = Color(0xFF2A6FA8),
    onAccent = Color(0xFFFFFFFF),
    accentContainer = Color(0xFFE3F2FD),
    background = Color(0xFFF8FAFC),
    surface = Color(0xFFFFFFFF),
    surfaceVariant = Color(0xFFEEF4FA),
    outline = Color(0xFFCBD5E1),
    textPrimary = Color(0xFF0F172A),
    textSecondary = Color(0xFF475569),
    again = Color(0xFFB91C1C),
    againBg = Color(0xFFFEF2F2),
    hard = Color(0xFFB45309),
    hardBg = Color(0xFFFFFBEB),
    good = Color(0xFF15803D),
    goodBg = Color(0xFFF0FDF4),
    easy = Color(0xFF0369A1),
    easyBg = Color(0xFFF0F9FF),
  )

internal val DarkNcColors =
  NcColors(
    navy = Color(0xFFE2ECF7),
    onNavy = Color(0xFF0B1628),
    accent = Color(0xFF8CC4EE),
    onAccent = Color(0xFF0B1628),
    accentContainer = Color(0xFF1E3A5F),
    background = Color(0xFF0B1628),
    surface = Color(0xFF132238),
    surfaceVariant = Color(0xFF1C304F),
    outline = Color(0xFF2D4468),
    textPrimary = Color(0xFFF1F5F9),
    textSecondary = Color(0xFFA9B8CC),
    again = Color(0xFFFCA5A5),
    againBg = Color(0xFF3B1518),
    hard = Color(0xFFFCD34D),
    hardBg = Color(0xFF33270A),
    good = Color(0xFF86EFAC),
    goodBg = Color(0xFF0F2E1C),
    easy = Color(0xFF7DD3FC),
    easyBg = Color(0xFF0B2A3C),
  )

internal val LocalNcColors = staticCompositionLocalOf { LightNcColors }

// Theme-aware accessors, so call sites read like constants but follow light/dark mode.
// They are composable: capture them in a local before using inside a DrawScope.
val TarHeelNavy: Color
  @Composable @ReadOnlyComposable get() = LocalNcColors.current.navy
val OnNavy: Color
  @Composable @ReadOnlyComposable get() = LocalNcColors.current.onNavy
val BrandAccent: Color
  @Composable @ReadOnlyComposable get() = LocalNcColors.current.accent
val CarolinaBlueContainer: Color
  @Composable @ReadOnlyComposable get() = LocalNcColors.current.accentContainer
val AgainRed: Color
  @Composable @ReadOnlyComposable get() = LocalNcColors.current.again
val AgainRedBg: Color
  @Composable @ReadOnlyComposable get() = LocalNcColors.current.againBg
val HardAmber: Color
  @Composable @ReadOnlyComposable get() = LocalNcColors.current.hard
val HardAmberBg: Color
  @Composable @ReadOnlyComposable get() = LocalNcColors.current.hardBg
val GoodGreen: Color
  @Composable @ReadOnlyComposable get() = LocalNcColors.current.good
val GoodGreenBg: Color
  @Composable @ReadOnlyComposable get() = LocalNcColors.current.goodBg
val EasySky: Color
  @Composable @ReadOnlyComposable get() = LocalNcColors.current.easy
val EasySkyBg: Color
  @Composable @ReadOnlyComposable get() = LocalNcColors.current.easyBg

// Official MUTCD traffic sign colors — physical sign colors, identical in both themes.
val SignRed = Color(0xFFC8102E)
val SignYellow = Color(0xFFFFCD00)
val SignOrange = Color(0xFFFF6A13)
val SignGreen = Color(0xFF006A4E)
val SignBlack = Color(0xFF111827)
val SignWhite = Color(0xFFFFFFFF)
