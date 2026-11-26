@file:Suppress("MagicNumber") // Palette and spacing values are the design system tokens.

package ru.unet_app.core.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

object UnetColors {
    val background = Color(0xFFF4F6F5)
    val surface = Color(0xFFFFFFFF)
    val primary = Color(0xFF0E6B5E)
    val primaryStrong = Color(0xFF006D68)
    val textPrimary = Color(0xFF161D1B)
    val textSecondary = Color(0xFF5D6764)
    val textTertiary = Color(0xFF747F7C)
    val outline = Color(0xFFDCE2E0)
    val destructive = Color(0xFFB93829)
    val classMitochondria = Color(0xFFD99B52)
    val classPsd = Color(0xFFD85B7F)
    val classVesicles = Color(0xFF6FC3DF)
    val classAxon = Color(0xFF9B86BD)
    val classCellBoundaries = Color(0xFF76C879)
    val classMitochondriaBoundaries = Color(0xFFE5A93C)
}

object UnetSpacing {
    val xSmall = 4.dp
    val small = 8.dp
    val medium = 16.dp
    val large = 24.dp
    val xLarge = 32.dp
}

@Composable
fun UnetTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = lightColorScheme(
            primary = UnetColors.primary,
            onPrimary = UnetColors.surface,
            background = UnetColors.background,
            onBackground = UnetColors.textPrimary,
            surface = UnetColors.surface,
            onSurface = UnetColors.textPrimary,
            outline = UnetColors.outline,
            error = UnetColors.destructive,
        ),
        typography = Typography(),
        shapes = Shapes(
            small = androidx.compose.foundation.shape.RoundedCornerShape(10.dp),
            medium = androidx.compose.foundation.shape.RoundedCornerShape(14.dp),
            large = androidx.compose.foundation.shape.RoundedCornerShape(20.dp),
        ),
        content = content,
    )
}
