package dev.kityr.homeostasis.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable

private val HomeostasisColorScheme = darkColorScheme(
    primary = HomeostasisColors.bright,
    onPrimary = HomeostasisColors.background,
    secondary = HomeostasisColors.muted,
    onSecondary = HomeostasisColors.background,
    background = HomeostasisColors.background,
    onBackground = HomeostasisColors.text,
    surface = HomeostasisColors.surface,
    onSurface = HomeostasisColors.text,
    surfaceVariant = HomeostasisColors.raised,
    onSurfaceVariant = HomeostasisColors.text,
    outline = HomeostasisColors.border,
    error = HomeostasisColors.bright,
    onError = HomeostasisColors.background,
)

private val SquareShapes = Shapes(
    extraSmall = RoundedCornerShape(HomeostasisDimens.cornerRadius),
    small = RoundedCornerShape(HomeostasisDimens.cornerRadius),
    medium = RoundedCornerShape(HomeostasisDimens.cornerRadius),
    large = RoundedCornerShape(HomeostasisDimens.cornerRadius),
    extraLarge = RoundedCornerShape(HomeostasisDimens.cornerRadius),
)

@Composable
fun HomeostasisTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = HomeostasisColorScheme,
        typography = HomeostasisTypography,
        shapes = SquareShapes,
        content = content,
    )
}
