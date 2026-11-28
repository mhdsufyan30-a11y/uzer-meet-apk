package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

@Immutable
data class UzerExtendedColors(
    val success: Color,
    val warning: Color,
    val stageBackground: Color,
    val tileSurface: Color,
    val controlDock: Color
)

val LocalUzerColors = staticCompositionLocalOf {
    UzerExtendedColors(
        success = MeetSuccessGreen,
        warning = MeetWarningAmber,
        stageBackground = CallStageBlack,
        tileSurface = CallTileSurface,
        controlDock = CallControlDock
    )
}

private val LightColorScheme = lightColorScheme(
    primary = UzerBluePrimary,
    onPrimary = Color.White,
    primaryContainer = UzerBlueContainerLight,
    onPrimaryContainer = UzerBlueDeep,
    secondary = UzerCyanAccent,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFD6F5F7),
    onSecondaryContainer = Color(0xFF00363A),
    tertiary = Color(0xFF111418),
    onTertiary = Color.White,
    background = LightBackground,
    onBackground = LightOnSurface,
    surface = LightSurface,
    onSurface = LightOnSurface,
    surfaceVariant = LightSurfaceVariant,
    onSurfaceVariant = LightOnSurfaceVariant,
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xFFF6F9FE),
    surfaceContainer = LightSurfaceVariant,
    surfaceContainerHigh = Color(0xFFE5ECF7),
    outline = LightOutline,
    outlineVariant = Color(0xFFE8EAED),
    error = MeetDangerRed,
    onError = Color.White,
    errorContainer = MeetDangerContainerLight,
    onErrorContainer = Color(0xFF8C1D18)
)

private val DarkColorScheme = darkColorScheme(
    primary = UzerBluePrimaryDark,
    onPrimary = Color(0xFF062E6F),
    primaryContainer = UzerBlueContainerDark,
    onPrimaryContainer = UzerBlueContainerLight,
    secondary = UzerCyanAccentDark,
    onSecondary = Color(0xFF00363A),
    secondaryContainer = Color(0xFF004F54),
    onSecondaryContainer = Color(0xFF9DF0F8),
    tertiary = Color(0xFFE8EAED),
    onTertiary = Color(0xFF111418),
    background = DarkBackground,
    onBackground = DarkOnSurface,
    surface = DarkSurface,
    onSurface = DarkOnSurface,
    surfaceVariant = DarkSurfaceVariant,
    onSurfaceVariant = DarkOnSurfaceVariant,
    surfaceContainerLowest = Color(0xFF070A0E),
    surfaceContainerLow = DarkSurface,
    surfaceContainer = DarkSurfaceVariant,
    surfaceContainerHigh = Color(0xFF232C3D),
    outline = DarkOutline,
    outlineVariant = Color(0xFF222938),
    error = MeetDangerRedDark,
    onError = Color(0xFF601410),
    errorContainer = MeetDangerContainerDark,
    onErrorContainer = Color(0xFFFCE8E6)
)

private val UzerShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

enum class AppThemeMode {
    SYSTEM, LIGHT, DARK
}

@Composable
fun UzerMeetTheme(
    themeMode: AppThemeMode = AppThemeMode.SYSTEM,
    content: @Composable () -> Unit
) {
    val isDark = when (themeMode) {
        AppThemeMode.SYSTEM -> isSystemInDarkTheme()
        AppThemeMode.LIGHT -> false
        AppThemeMode.DARK -> true
    }

    val colorScheme = if (isDark) DarkColorScheme else LightColorScheme
    val extendedColors = UzerExtendedColors(
        success = if (isDark) MeetSuccessGreenDark else MeetSuccessGreen,
        warning = MeetWarningAmber,
        stageBackground = CallStageBlack,
        tileSurface = CallTileSurface,
        controlDock = CallControlDock
    )

    CompositionLocalProvider(LocalUzerColors provides extendedColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = UzerTypography,
            shapes = UzerShapes,
            content = content
        )
    }
}
