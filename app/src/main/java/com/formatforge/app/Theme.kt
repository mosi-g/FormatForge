package com.formatforge.app

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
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
 * FormatForge design tokens (see DESIGN.md): a forge identity — warm
 * amber/copper accent on charcoal in dark mode, deep copper on warm
 * paper in light mode. One accent, quiet surfaces, no gradients.
 */
private val DarkScheme = darkColorScheme(
    primary = Color(0xFFFFB25E), onPrimary = Color(0xFF3A1E00),
    primaryContainer = Color(0xFF5A3405), onPrimaryContainer = Color(0xFFFFDDB3),
    secondary = Color(0xFFD8C7B4), onSecondary = Color(0xFF3A2E22),
    secondaryContainer = Color(0xFF4A3A28), onSecondaryContainer = Color(0xFFF3E4D3),
    background = Color(0xFF161311), onBackground = Color(0xFFF2ECE6),
    surface = Color(0xFF201C19), onSurface = Color(0xFFF2ECE6),
    surfaceVariant = Color(0xFF2C2622), onSurfaceVariant = Color(0xFFD9CCC0),
    outline = Color(0xFF8A7B6E), outlineVariant = Color(0xFF4A3F36),
    error = Color(0xFFFFB4A8), onError = Color(0xFF5F130B),
    errorContainer = Color(0xFF7A271C), onErrorContainer = Color(0xFFFFDAD3),
)

private val LightScheme = lightColorScheme(
    primary = Color(0xFF9A4A00), onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFFFDDB3), onPrimaryContainer = Color(0xFF3A1E00),
    secondary = Color(0xFF6B5847), onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFF0DFCF), onSecondaryContainer = Color(0xFF3A2E22),
    background = Color(0xFFFBF7F2), onBackground = Color(0xFF211A14),
    surface = Color(0xFFFFFFFF), onSurface = Color(0xFF211A14),
    surfaceVariant = Color(0xFFF0E6DA), onSurfaceVariant = Color(0xFF4A3D31),
    outline = Color(0xFF7A6A5C), outlineVariant = Color(0xFFD8C7B4),
    error = Color(0xFFB3261E), onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFF9DEDC), onErrorContainer = Color(0xFF410E0B),
)

private val ForgeShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

private val ForgeTypography = Typography(
    headlineMedium = TextStyle(
        fontSize = 28.sp, lineHeight = 34.sp, fontWeight = FontWeight.Bold,
    ),
    titleLarge = TextStyle(
        fontSize = 21.sp, lineHeight = 27.sp, fontWeight = FontWeight.SemiBold,
    ),
    titleMedium = TextStyle(
        fontSize = 17.sp, lineHeight = 23.sp, fontWeight = FontWeight.SemiBold,
    ),
    bodyLarge = TextStyle(fontSize = 16.sp, lineHeight = 24.sp),
    bodyMedium = TextStyle(fontSize = 14.sp, lineHeight = 21.sp),
    bodySmall = TextStyle(fontSize = 12.5.sp, lineHeight = 18.sp),
    labelLarge = TextStyle(
        fontSize = 15.sp, lineHeight = 20.sp, fontWeight = FontWeight.SemiBold,
    ),
    labelMedium = TextStyle(
        fontSize = 13.sp, lineHeight = 18.sp, fontWeight = FontWeight.Medium,
    ),
)

@Composable
fun FormatForgeTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (isSystemInDarkTheme()) DarkScheme else LightScheme,
        shapes = ForgeShapes,
        typography = ForgeTypography,
        content = content,
    )
}
