package ru.unet_app.core.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp

@Composable
fun UnetButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    secondary: Boolean = false,
) {
    if (secondary) OutlinedButton(
        onClick = onClick,
        modifier = modifier.heightIn(min = 48.dp),
        enabled = enabled,
        border = BorderStroke(1.dp, UnetColors.outline),
    ) { Text(text) }
    else Button(onClick = onClick, modifier = modifier.heightIn(min = 48.dp), enabled = enabled) { Text(text) }
}

@Composable
fun UnetSurfaceCard(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    Surface(
        modifier = modifier,
        shape = MaterialTheme.shapes.medium,
        color = UnetColors.surface,
        border = BorderStroke(1.dp, UnetColors.outline),
    ) {
        Column(Modifier.padding(UnetSpacing.medium), content = content)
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
            UnetButton("Отмена", {}, secondary = true)
            UnetSurfaceCard { EmptyState("Нет изображений", "Выберите снимок для анализа") }
        }
    }
}
