package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val ShiftSleepDarkScheme = darkColorScheme(
    primary = SleepIce,
    onPrimary = Color(0xFF04131D),
    primaryContainer = Color(0xFF0F293B),
    onPrimaryContainer = SleepIce,
    secondary = SleepTeal,
    onSecondary = Color(0xFF031F1B),
    secondaryContainer = Color(0xFF0E2B29),
    onSecondaryContainer = SleepTeal,
    tertiary = ShiftAmber,
    onTertiary = Color(0xFF1F1200),
    tertiaryContainer = Color(0xFF2D210B),
    onTertiaryContainer = ShiftAmber,
    error = AlertCoral,
    onError = Color(0xFF2B070E),
    errorContainer = Color(0xFF33141B),
    onErrorContainer = AlertCoral,
    background = NightSlate,
    onBackground = TextPrimary,
    surface = CardSurface,
    onSurface = TextPrimary,
    surfaceVariant = CardElevated,
    onSurfaceVariant = TextSecondary,
    outline = BorderHairline,
    outlineVariant = Color(0xFF1A2330)
)

private val ShiftSleepOledScheme = ShiftSleepDarkScheme.copy(
    background = OledBlack,
    surface = Color(0xFF0A0D11),
    surfaceVariant = Color(0xFF11161D),
    outline = Color(0xFF1A222C)
)

@Composable
fun ShiftSleepTheme(
    oledMode: Boolean = false,
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = if (oledMode) ShiftSleepOledScheme else ShiftSleepDarkScheme,
        typography = ShiftSleepTypography,
        content = content
    )
}
