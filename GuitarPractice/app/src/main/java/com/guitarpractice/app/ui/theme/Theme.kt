package com.guitarpractice.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight

/** Blue marks the electric guitar and the main actions; amber marks the acoustic. */
private val Light = lightColorScheme(
    primary = Color(0xFF00699A),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFCDE7F6),
    onPrimaryContainer = Color(0xFF00334B),
    secondary = Color(0xFF3F6375),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFD3E4EC),
    onSecondaryContainer = Color(0xFF10303F),
    tertiary = Color(0xFF825500),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFFFE0AE),
    onTertiaryContainer = Color(0xFF3B2500),
    background = Color(0xFFF5F8F8),
    onBackground = Color(0xFF151C1E),
    surface = Color(0xFFF5F8F8),
    onSurface = Color(0xFF151C1E),
    onSurfaceVariant = Color(0xFF4A5659),
    surfaceVariant = Color(0xFFE1E8EA),
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color.White,
    surfaceContainer = Color(0xFFECF1F2),
    surfaceContainerHigh = Color(0xFFF9FBFB),
    surfaceContainerHighest = Color(0xFFE1E8EA),
    outline = Color(0xFF758387),
    outlineVariant = Color(0xFFD0DADC),
)

private val Dark = darkColorScheme(
    primary = Color(0xFF7CC8EE),
    onPrimary = Color(0xFF00344A),
    primaryContainer = Color(0xFF004C6E),
    onPrimaryContainer = Color(0xFFCBE8F8),
    secondary = Color(0xFFA9CBDB),
    onSecondary = Color(0xFF123543),
    secondaryContainer = Color(0xFF2C4C5B),
    onSecondaryContainer = Color(0xFFD3E4EC),
    tertiary = Color(0xFFF2B95F),
    onTertiary = Color(0xFF432C00),
    tertiaryContainer = Color(0xFF5C3E00),
    onTertiaryContainer = Color(0xFFFFE0AE),
    background = Color(0xFF0F1516),
    onBackground = Color(0xFFE0E7E8),
    surface = Color(0xFF0F1516),
    onSurface = Color(0xFFE0E7E8),
    onSurfaceVariant = Color(0xFFAEBBBE),
    surfaceVariant = Color(0xFF2B3639),
    surfaceContainerLowest = Color(0xFF0B1011),
    surfaceContainerLow = Color(0xFF182022),
    surfaceContainer = Color(0xFF1A2325),
    surfaceContainerHigh = Color(0xFF20292C),
    surfaceContainerHighest = Color(0xFF2B3639),
    outline = Color(0xFF78868A),
    outlineVariant = Color(0xFF334044),
)

private val AppTypography = Typography().run {
    copy(
        headlineMedium = headlineMedium.copy(fontWeight = FontWeight.SemiBold),
        headlineSmall = headlineSmall.copy(fontWeight = FontWeight.SemiBold),
        titleLarge = titleLarge.copy(fontWeight = FontWeight.SemiBold),
        titleMedium = titleMedium.copy(fontWeight = FontWeight.SemiBold),
    )
}

/** Fill for bars, lines and meters. Separate from the scheme because it needs its own contrast in dark mode. */
val LocalChartColor = staticCompositionLocalOf { Color(0xFF0074A6) }

@Composable
fun GuitarPracticeTheme(dark: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalChartColor provides if (dark) Color(0xFF3BA3D6) else Color(0xFF0074A6)) {
        MaterialTheme(colorScheme = if (dark) Dark else Light, typography = AppTypography, content = content)
    }
}
