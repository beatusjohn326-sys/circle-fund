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

private val LightColors = lightColorScheme(
    primary = NavyDeep,
    onPrimary = PureWhite,
    primaryContainer = NavyPrimary,
    onPrimaryContainer = PureWhite,
    secondary = GoldPrimary,
    onSecondary = NavyDeep,
    secondaryContainer = GoldSoftContainer,
    onSecondaryContainer = GoldOnContainer,
    tertiary = EmeraldVerified,
    onTertiary = PureWhite,
    tertiaryContainer = EmeraldContainer,
    onTertiaryContainer = Color(0xFF064E3B),
    background = PorcelainWhite,
    onBackground = InkPrimary,
    surface = PureWhite,
    onSurface = InkPrimary,
    surfaceVariant = SlateSurfaceVariant,
    onSurfaceVariant = InkSecondary,
    outline = SlateBorder,
    outlineVariant = SlateBorder,
    error = CrimsonRejected,
    onError = PureWhite,
    errorContainer = CrimsonContainer,
    onErrorContainer = Color(0xFF7F1D1D)
)

private val DarkColors = darkColorScheme(
    primary = GoldDarkPrimary,
    onPrimary = ObsidianNavy,
    primaryContainer = NavyElevated,
    onPrimaryContainer = PureWhite,
    secondary = GoldBright,
    onSecondary = ObsidianNavy,
    secondaryContainer = Color(0xFF3E3007),
    onSecondaryContainer = GoldSoftContainer,
    tertiary = EmeraldVerified,
    onTertiary = PureWhite,
    tertiaryContainer = Color(0xFF064E3B),
    onTertiaryContainer = EmeraldContainer,
    background = ObsidianNavy,
    onBackground = PorcelainWhite,
    surface = DarkCardNavy,
    onSurface = PorcelainWhite,
    surfaceVariant = DarkSurfaceVariant,
    onSurfaceVariant = Color(0xFFCBD5E1),
    outline = DarkBorder,
    outlineVariant = DarkBorder,
    error = Color(0xFFF87171),
    onError = ObsidianNavy,
    errorContainer = Color(0xFF7F1D1D),
    onErrorContainer = CrimsonContainer
)

val CircleFundShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun CircleFundTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColors else LightColors
    MaterialTheme(
        colorScheme = colorScheme,
        typography = CircleFundTypography,
        shapes = CircleFundShapes,
        content = content
    )
}
