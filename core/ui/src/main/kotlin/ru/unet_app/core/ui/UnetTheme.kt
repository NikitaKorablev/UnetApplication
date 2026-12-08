@file:Suppress("MagicNumber") // Palette and spacing values are the design system tokens.

package ru.unet_app.core.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ru.unet_app.core.ui.R

object UnetColors {
    val background = Color(0xFFF4F6F5)
    val surface = Color(0xFFFFFFFF)
    val primary = Color(0xFF0E6B5E)
    val primaryStrong = Color(0xFF006D68)
    val textPrimary = Color(0xFF161D1B)
    val textSecondary = Color(0xFF5D6764)
    val textTertiary = Color(0xFF747F7C)
    val outline = Color(0xFFDCE2E0)
    val outlineCard = Color(0xFFE2E7E5)
    val outlineSecondary = Color(0xFFD3DCD9)
    val outlineDestructive = Color(0xFFE8C9C4)
    val destructive = Color(0xFFB93829)
    val imageBackground = Color(0xFF5D6266)
    val iconBackground = Color(0xFFF1F6F5)
    val iconBorder = Color(0xFFD5E5E2)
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
    val screenHorizontal = 18.dp
    val screenTop = 16.dp
    val screenBottom = 28.dp
    val cardPaddingSmall = 12.dp
    val cardPaddingLarge = 20.dp
    val cardInner = 10.dp
}

private val InterFontFamily = FontFamily(
    Font(R.font.inter_regular, FontWeight.Normal),
    Font(R.font.inter_medium, FontWeight.Medium),
    Font(R.font.inter_semibold, FontWeight.SemiBold),
    Font(R.font.inter_bold, FontWeight.Bold),
)

private val UnetTypography = Typography(
    labelSmall = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        lineHeight = 13.sp,
    ),
    labelLarge = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 14.sp,
        lineHeight = 17.sp,
    ),
    bodyMedium = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 13.sp,
        lineHeight = 18.sp,
    ),
    bodySmall = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 16.sp,
    ),
    titleSmall = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 14.sp,
        lineHeight = 17.sp,
    ),
    titleMedium = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 16.sp,
        lineHeight = 19.sp,
    ),
    titleLarge = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 20.sp,
        lineHeight = 24.sp,
    ),
    headlineSmall = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 22.sp,
        lineHeight = 27.sp,
    ),
)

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
        typography = UnetTypography,
        shapes = Shapes(
            small = androidx.compose.foundation.shape.RoundedCornerShape(10.dp),
            medium = androidx.compose.foundation.shape.RoundedCornerShape(14.dp),
            large = androidx.compose.foundation.shape.RoundedCornerShape(20.dp),
        ),
        content = content,
    )
}
