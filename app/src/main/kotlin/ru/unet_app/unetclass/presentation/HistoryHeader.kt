package ru.unet_app.unetclass.presentation

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import ru.unet_app.core.ui.UnetColors
import ru.unet_app.core.ui.UnetSpacing

private const val TITLE = "Последние результаты"
private const val CLEAR = "Очистить"
private val MINIMUM_TARGET = 48.dp

@Composable
internal fun HistoryHeader(count: String, canClear: Boolean, onClear: () -> Unit) {
    val typography = MaterialTheme.typography
    val measurer = rememberTextMeasurer()
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val titleWidth = measurer.measure(TITLE, typography.titleMedium).size.width
        val labelWidth = measurer.measure(CLEAR, typography.labelLarge).size.width
        val sideBySide = with(LocalDensity.current) {
            val buttonWidth = maxOf(MINIMUM_TARGET, labelWidth.toDp() + UnetSpacing.small * 2)
            titleWidth.toDp() + UnetSpacing.small + buttonWidth <= maxWidth
        }
        when {
            !canClear -> HistoryHeading(count)
            sideBySide -> Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(UnetSpacing.small),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                HistoryHeading(count, Modifier.weight(1f))
                ClearHistoryButton(onClear)
            }
            else -> Column(Modifier.fillMaxWidth()) {
                HistoryHeading(count)
                ClearHistoryButton(onClear, Modifier.align(Alignment.End))
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun HistoryHeading(count: String, modifier: Modifier = Modifier) {
    FlowRow(modifier, horizontalArrangement = Arrangement.spacedBy(UnetSpacing.small)) {
        Text(TITLE, Modifier.align(Alignment.CenterVertically), style = MaterialTheme.typography.titleMedium)
        Text(
            count,
            Modifier.align(Alignment.CenterVertically),
            color = UnetColors.textTertiary,
            style = MaterialTheme.typography.bodySmall,
        )
    }
}

@Composable
private fun ClearHistoryButton(onClear: () -> Unit, modifier: Modifier = Modifier) {
    TextButton(
        onClick = onClear,
        modifier = modifier.sizeIn(minWidth = MINIMUM_TARGET, minHeight = MINIMUM_TARGET),
        contentPadding = PaddingValues(horizontal = UnetSpacing.small),
        colors = ButtonDefaults.textButtonColors(contentColor = UnetColors.destructive),
    ) {
        Text(CLEAR, style = MaterialTheme.typography.labelLarge, maxLines = 1, softWrap = false)
    }
}
