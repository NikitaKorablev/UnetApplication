package ru.unet_app.unetclass

import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasProgressBarRangeInfo
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import ru.unet_app.core.ui.UnetTheme
import ru.unet_app.segmentation.domain.Backend
import ru.unet_app.segmentation.domain.Progress
import ru.unet_app.segmentation.domain.SegmentationTask
import ru.unet_app.segmentation.domain.Stage
import ru.unet_app.segmentation.domain.TaskRequest
import ru.unet_app.segmentation.domain.TaskStatus
import ru.unet_app.unetclass.presentation.TaskStatusPanel

@RunWith(AndroidJUnit4::class)
class TaskStatusPanelTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun runningTaskShowsProgressAndCanBeCancelled() {
        val task = SegmentationTask(
            request = TaskRequest("panel-test", "file:///source.png", Backend.LITERT),
            status = TaskStatus.RUNNING,
            progress = Progress(Stage.SEGMENTING, completed = 1, total = 4),
        )
        var cancellations = 0
        composeRule.setContent {
            UnetTheme {
                TaskStatusPanel(task, onCancel = { cancellations++ }, onDismiss = {})
            }
        }

        composeRule.onNodeWithText("Разметка выполняется").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Ход разметки")
            .assertIsDisplayed()
            .assert(hasProgressBarRangeInfo(ProgressBarRangeInfo(0.25f, 0f..1f)))
        composeRule.onNodeWithText("Отменить разметку").assertIsDisplayed().performClick()
        composeRule.runOnIdle { assertEquals(1, cancellations) }
    }
}
