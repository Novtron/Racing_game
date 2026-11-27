package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection

private val HillClimbColorScheme = darkColorScheme(
    primary = TurfGreenBright,
    onPrimary = Color(0xFF062109),
    primaryContainer = TurfGreen,
    onPrimaryContainer = Color.White,
    secondary = TrophyGold,
    onSecondary = Color(0xFF281A00),
    secondaryContainer = TrophyGoldDark,
    onSecondaryContainer = Color.White,
    tertiary = SkyBlueBright,
    onTertiary = Color(0xFF001E36),
    tertiaryContainer = SkyBluePrimary,
    onTertiaryContainer = Color.White,
    error = RacingRed,
    onError = Color.White,
    errorContainer = RacingRedDark,
    onErrorContainer = Color.White,
    background = GarageDarkBg,
    onBackground = TextOnDark,
    surface = GarageSurface,
    onSurface = TextOnDark,
    surfaceVariant = GarageSurfaceElevated,
    onSurfaceVariant = TextMutedOnDark,
    outline = GarageCardBorder,
    outlineVariant = Color(0xFF2A3B61)
)

@Composable
fun HillClimbTheme(
    content: @Composable () -> Unit
) {
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        MaterialTheme(
            colorScheme = HillClimbColorScheme,
            typography = HillClimbTypography,
            content = content
        )
    }
}
