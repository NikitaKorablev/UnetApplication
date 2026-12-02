package ru.unet_app.core.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

data class UnetButtonStyle(
    val secondary: Boolean = false,
    val destructive: Boolean = false,
    val height: Dp = 44.dp,
)

@Composable
fun UnetButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    style: UnetButtonStyle = UnetButtonStyle(),
) {
    val shape = if (style.secondary) {
        RoundedCornerShape(if (style.height == 38.dp) 10.dp else 11.dp)
    } else {
        RoundedCornerShape(12.dp)
    }
    if (style.secondary) {
        OutlinedButton(
            onClick = onClick,
            modifier = modifier.height(style.height),
            enabled = enabled,
            shape = shape,
            border = BorderStroke(
                1.dp,
                if (style.destructive) UnetColors.outlineDestructive else UnetColors.outlineSecondary,
            ),
            colors = ButtonDefaults.outlinedButtonColors(
                contentColor = if (style.destructive) UnetColors.destructive else UnetColors.textPrimary,
            ),
        ) { Text(text) }
    } else {
        Button(
            onClick = onClick,
            modifier = modifier.height(style.height),
            enabled = enabled,
            shape = shape,
            colors = ButtonDefaults.buttonColors(
                containerColor = UnetColors.primary,
                contentColor = UnetColors.surface,
            ),
        ) { Text(text) }
    }
}

@Composable
fun UnetTextButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    color: Color = UnetColors.primary,
) {
    TextButton(
        onClick = onClick,
        modifier = modifier,
        colors = ButtonDefaults.textButtonColors(contentColor = color),
    ) { Text(text) }
}

data class UnetSurfaceCardStyle(
    val corner: Dp = 18.dp,
    val padding: Dp = UnetSpacing.medium,
    val borderColor: Color = UnetColors.outlineCard,
    val contentSpacing: Dp = 0.dp,
)

@Composable
fun UnetSurfaceCard(
    modifier: Modifier = Modifier,
    style: UnetSurfaceCardStyle = UnetSurfaceCardStyle(),
    content: @Composable ColumnScope.() -> Unit,
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(style.corner),
        color = UnetColors.surface,
        border = BorderStroke(1.dp, style.borderColor),
    ) {
        Column(
            Modifier.padding(style.padding),
            verticalArrangement = Arrangement.spacedBy(style.contentSpacing),
            content = content,
        )
    }
}

@Composable
fun EmptyState(title: String, supportingText: String, modifier: Modifier = Modifier) {
    Column(modifier.padding(UnetSpacing.large)) {
        Text(title, style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(UnetSpacing.small))
        Text(supportingText, style = MaterialTheme.typography.bodyMedium, color = UnetColors.textSecondary)
    }
}

@Preview(showBackground = true)
@Composable
@Suppress("UnusedPrivateMember") // Kept for Android Studio's Compose preview renderer.
private fun ComponentsPreview() {
    UnetTheme {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            UnetButton("Продолжить", {})
            UnetButton("Отмена", {}, style = UnetButtonStyle(secondary = true))
            UnetSurfaceCard { EmptyState("Нет изображений", "Выберите снимок для анализа") }
        }
    }
}
