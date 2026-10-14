package ru.unet_app.segmentation.service

import android.app.Notification
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import ru.unet_app.segmentation.domain.Backend
import ru.unet_app.segmentation.domain.Progress
import ru.unet_app.segmentation.domain.SegmentationTask
import ru.unet_app.segmentation.domain.Stage
import ru.unet_app.segmentation.domain.TaskRequest
import ru.unet_app.segmentation.domain.TaskStatus

@RunWith(AndroidJUnit4::class)
class SegmentationNotificationsAndroidTest {
    @Test
    fun activeTaskNotification_containsProgressEtaAndCancelAction() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val task = SegmentationTask(
            request = TaskRequest("notification-task", "file:///source.png", Backend.PYTORCH),
            status = TaskStatus.RUNNING,
            progress = Progress(Stage.SEGMENTING, completed = 3, total = 10, remainingMs = 12_000),
        )

        val notification = SegmentationNotifications(context).build(task)

        assertEquals(
            "Разметка: 3/10 тайлов · ещё ≈12 с инференса",
            notification.extras.getString(Notification.EXTRA_TEXT),
        )
        assertEquals(30, notification.extras.getInt(Notification.EXTRA_PROGRESS))
        assertEquals(100, notification.extras.getInt(Notification.EXTRA_PROGRESS_MAX))
        assertTrue(notification.extras.getBoolean(Notification.EXTRA_PROGRESS_INDETERMINATE).not())
        assertEquals(1, notification.actions.size)
        assertNotNull(notification.actions.single().actionIntent)
    }
}
