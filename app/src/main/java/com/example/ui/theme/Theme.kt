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
    primary = WiFastBlue,
    onPrimary = Color.White,
    primaryContainer = WiFastBlueLight,
    onPrimaryContainer = WiFastNavy,
    secondary = WiFastSky,
    onSecondary = Color.White,
    secondaryContainer = WiFastSkyContainer,
    onSecondaryContainer = WiFastNavy,
    tertiary = WiFastEmerald,
    onTertiary = Color.White,
    tertiaryContainer = WiFastEmeraldContainer,
    onTertiaryContainer = Color(0xFF064E3B),
    background = SurfaceSoft,
    onBackground = InkPrimary,
    surface = SurfacePure,
    onSurface = InkPrimary,
    surfaceVariant = SurfaceElevated,
    onSurfaceVariant = InkSecondary,
    outline = OutlineSubtle,
    error = WiFastRose,
    onError = Color.White,
    errorContainer = WiFastRoseContainer,
    onErrorContainer = Color(0xFF7F1D1D)
)

private val DarkColorScheme = darkColorScheme(
    primary = DarkPrimary,
    onPrimary = DarkOnPrimary,
    primaryContainer = DarkPrimaryContainer,
    onPrimaryContainer = Color(0xFFD8E6FF),
    secondary = WiFastSky,
    onSecondary = Color(0xFF003549),
    secondaryContainer = Color(0xFF004C69),
    onSecondaryContainer = Color(0xFFC4E7FF),
    tertiary = WiFastEmerald,
    onTertiary = Color.White,
    background = DarkSurface,
    onBackground = Color(0xFFEAF1FF),
    surface = DarkSurfaceVariant,
    onSurface = Color(0xFFEAF1FF),
    surfaceVariant = Color(0xFF1D2D4C),
    onSurfaceVariant = Color(0xFFB3C3DF),
    outline = DarkOutline,
    error = Color(0xFFF87171),
    onError = Color(0xFF690005)
)

val WiFastShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun WiFastTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
    MaterialTheme(
        colorScheme = colorScheme,
        typography = WiFastTypography,
        shapes = WiFastShapes,
        content = content
    )
}
