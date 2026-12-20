package com.ddi.platform.core.designsystem

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Design tokens (§31.2). Colors are paired so text meets WCAG 2.2 AA
 * contrast in both themes (§31.9); status is never conveyed by color alone —
 * see [StatusChip], which always carries text.
 */
object DdiTokens {
    val Primary = Color(0xFF0B5D56)
    val OnPrimary = Color(0xFFFFFFFF)
    val PrimaryContainer = Color(0xFFCDEAE4)
    val OnPrimaryContainer = Color(0xFF06332E)
    val Secondary = Color(0xFF8A5A00)
    val OnSecondary = Color(0xFFFFFFFF)
    val Error = Color(0xFFB3261E)
    val OnError = Color(0xFFFFFFFF)

    val PrimaryDark = Color(0xFF7FD1C4)
    val OnPrimaryDark = Color(0xFF06332E)
    val PrimaryContainerDark = Color(0xFF0A4A43)
    val OnPrimaryContainerDark = Color(0xFFCDEAE4)
    val SecondaryDark = Color(0xFFFFC46B)
    val OnSecondaryDark = Color(0xFF4A2E00)
    val ErrorDark = Color(0xFFF2B8B5)
    val OnErrorDark = Color(0xFF601410)

    /** Spacing scale; use start/end (never left/right) for RTL (§31.10). */
    val SpaceXs = 4.dp
    val SpaceSm = 8.dp
    val SpaceMd = 16.dp
    val SpaceLg = 24.dp
    val SpaceXl = 32.dp

    /** §31.2 driver ergonomics: ≥48dp targets, ≥56dp primary in-vehicle actions. */
    val MinTouchTarget = 48.dp
    val PrimaryActionHeight = 56.dp
}

private val LightColors = lightColorScheme(
    primary = DdiTokens.Primary,
    onPrimary = DdiTokens.OnPrimary,
    primaryContainer = DdiTokens.PrimaryContainer,
    onPrimaryContainer = DdiTokens.OnPrimaryContainer,
    secondary = DdiTokens.Secondary,
    onSecondary = DdiTokens.OnSecondary,
    error = DdiTokens.Error,
    onError = DdiTokens.OnError,
)

private val DarkColors = darkColorScheme(
    primary = DdiTokens.PrimaryDark,
    onPrimary = DdiTokens.OnPrimaryDark,
    primaryContainer = DdiTokens.PrimaryContainerDark,
    onPrimaryContainer = DdiTokens.OnPrimaryContainerDark,
    secondary = DdiTokens.SecondaryDark,
    onSecondary = DdiTokens.OnSecondaryDark,
    error = DdiTokens.ErrorDark,
    onError = DdiTokens.OnErrorDark,
)

/** Type scale in sp so system font scaling to 200% applies (§31.2/§31.9). */
private val DdiTypography = Typography(
    headlineMedium = TextStyle(fontSize = 28.sp, lineHeight = 36.sp, fontWeight = FontWeight.SemiBold),
    titleLarge = TextStyle(fontSize = 22.sp, lineHeight = 28.sp, fontWeight = FontWeight.SemiBold),
    titleMedium = TextStyle(fontSize = 16.sp, lineHeight = 24.sp, fontWeight = FontWeight.Medium),
    bodyLarge = TextStyle(fontSize = 16.sp, lineHeight = 24.sp),
    bodyMedium = TextStyle(fontSize = 14.sp, lineHeight = 20.sp),
    labelLarge = TextStyle(fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight.Medium),
)

@Composable
fun DdiTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        typography = DdiTypography,
        content = content,
    )
}
