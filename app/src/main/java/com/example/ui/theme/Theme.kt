package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val LightColorScheme = lightColorScheme(
    primary = BrandBlue,
    onPrimary = PureWhite,
    primaryContainer = BrandBlueLight,
    onPrimaryContainer = DeepNavy,
    secondary = BrandPurple,
    onSecondary = PureWhite,
    secondaryContainer = BrandPurpleLight,
    onSecondaryContainer = BrandPurpleDark,
    tertiary = BrandTeal,
    onTertiary = PureWhite,
    tertiaryContainer = BrandTealLight,
    onTertiaryContainer = DeepNavy,
    background = EditorialSnow,
    onBackground = DeepNavy,
    surface = PureWhite,
    onSurface = DeepNavy,
    surfaceVariant = SoftSlate,
    onSurfaceVariant = MutedNavy,
    outline = BorderSlate,
    outlineVariant = Color(0xFFCBD5E1),
    error = DangerRose,
    onError = PureWhite,
    errorContainer = DangerRoseBg,
    onErrorContainer = Color(0xFF7F1D1D)
)

private val DarkColorScheme = darkColorScheme(
    primary = BrandBlueSoft,
    onPrimary = DeepNavy,
    primaryContainer = BrandBlueDark,
    onPrimaryContainer = PureWhite,
    secondary = BrandPurpleSoft,
    onSecondary = DeepNavy,
    secondaryContainer = BrandPurpleDark,
    onSecondaryContainer = PureWhite,
    tertiary = Color(0xFF5EEAD4),
    onTertiary = DeepNavy,
    background = DeepNavy,
    onBackground = EditorialSnow,
    surface = SlateNavy,
    onSurface = EditorialSnow,
    surfaceVariant = MutedNavy,
    onSurfaceVariant = Color(0xFFCBD5E1),
    outline = Color(0xFF475569),
    outlineVariant = MutedNavy,
    error = Color(0xFFFCA5A5),
    onError = Color(0xFF7F1D1D),
    errorContainer = Color(0xFF7F1D1D),
    onErrorContainer = DangerRoseBg
)

val HumanWriteShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun HumanWriteTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
    MaterialTheme(
        colorScheme = colorScheme,
        typography = HumanWriteTypography,
        shapes = HumanWriteShapes,
        content = content
    )
}
