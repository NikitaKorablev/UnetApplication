package ru.unet_app.unetclass.presentation

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import ru.unet_app.core.ui.UnetButton
import ru.unet_app.core.ui.UnetButtonStyle
import ru.unet_app.core.ui.UnetColors

@Composable
internal fun AnalysisError(errorMessage: String?, onDismissError: () -> Unit) {
    if (errorMessage != null) {
        Text(
            text = errorMessage,
            color = UnetColors.destructive,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.fillMaxWidth(),
        )
        UnetButton(
            text = "Закрыть сообщение",
            onClick = onDismissError,
            style = UnetButtonStyle(secondary = true),
        )
    }
}
