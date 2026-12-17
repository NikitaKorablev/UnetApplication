package ru.unet_app.unetclass.presentation.viewmodel

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import java.io.File
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import ru.unet_app.datastore.data.PredictionHistoryItem
import ru.unet_app.datastore.domain.repository.PredictionHistoryRepository
import ru.unet_app.segmentation.domain.Backend
import ru.unet_app.segmentation.domain.LaunchResult
import ru.unet_app.segmentation.domain.SegmentationLauncher
import ru.unet_app.segmentation.domain.SegmentationTask
import ru.unet_app.segmentation.domain.SegmentationTaskRepository
import ru.unet_app.segmentation.domain.TaskRequest
import ru.unet_app.segmentation.domain.TaskStatus

@RunWith(AndroidJUnit4::class)
class MainViewModelTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val launcher = mockk<SegmentationLauncher>(relaxed = true)
    private val tasks = mockk<SegmentationTaskRepository>()
    private val history = mockk<PredictionHistoryRepository>()
    private val taskFlow = MutableStateFlow<SegmentationTask?>(null)
    private lateinit var viewModel: MainViewModel
    private val files = mutableListOf<File>()

    @Before
    fun setUp() {
        coEvery { tasks.initialize() } returns Unit
        every { tasks.task } returns taskFlow
        coEvery { history.getAllSavedPredictions(any()) } returns emptyList()
        coEvery { launcher.start(any(), any()) } returns LaunchResult.Started("task-id")
        viewModel = MainViewModel(context, launcher, tasks, history)
    }

    @After
    fun tearDown() {
        files.forEach(File::deleteRecursively)
    }

    @Test
    fun previewIsDownsampledButLabelAndLaunchUseOriginalSize() = runBlocking {
        val file = image("large.png", 1536, 1152)
        viewModel.setSelectedImage(Uri.fromFile(file))
        val preview = awaitPreview()

        assertEquals(768, preview.bitmap.width)
        assertEquals(576, preview.bitmap.height)
        assertEquals(1536, preview.dimensions.width)
        assertEquals(1152, preview.dimensions.height)
        assertEquals(Uri.fromFile(file), preview.sourceUri)

        viewModel.runSegmentation()
        coVerify(timeout = TIMEOUT_MS) { launcher.start(Uri.fromFile(file).toString(), Backend.LITERT) }
    }

    @Test
    fun unreadableImageReportsErrorAndDisablesRun() = runBlocking {
        val file = File(context.cacheDir, "broken.png").apply { writeText("not an image") }
        files += file
        val error = async(start = CoroutineStart.UNDISPATCHED) {
            withTimeout(TIMEOUT_MS) { viewModel.errorMessage.filterNotNull().first() }
        }

        viewModel.setSelectedImage(Uri.fromFile(file))
        assertTrue(error.await().isNotBlank())

        assertNull(viewModel.preview.value)
        assertFalse(viewModel.buttonsStateManager.predictButtonsIsEnabled.value)
        viewModel.runSegmentation()
        coVerify(exactly = 0) { launcher.start(any(), any()) }
    }

    @Test
    fun replacingSelectionDiscardsOlderPreview() = runBlocking {
        val first = image("first.png", 1536, 1152)
        val second = image("second.png", 800, 600)

        viewModel.setSelectedImage(Uri.fromFile(first))
        viewModel.setSelectedImage(Uri.fromFile(second))
        val preview = awaitPreview { it.sourceUri == Uri.fromFile(second) }

        assertEquals(800, preview.dimensions.width)
        assertEquals(Uri.fromFile(second), preview.sourceUri)
    }

    @Test
    fun finishedTaskDoesNotOverrideSelectionMadeAfterLaunch() = runBlocking {
        val first = image("task-source.png", 800, 600)
        val second = image("new-selection.png", 400, 300)
        val request = TaskRequest("task-id", Uri.fromFile(first).toString(), Backend.LITERT)
        val completed = SegmentationTask(
            request = request,
            status = TaskStatus.SUCCEEDED,
            outputPath = "/results/old",
        )
        coEvery { history.getAllSavedPredictions(any()) } returns listOf(
            PredictionHistoryItem("20261209_120000", 10L, 0L, "/results/old", 800, 600),
        )

        viewModel.setSelectedImage(Uri.fromFile(first))
        awaitPreview { it.sourceUri == Uri.fromFile(first) }
        viewModel.runSegmentation()
        coVerify(timeout = TIMEOUT_MS) { launcher.start(Uri.fromFile(first).toString(), Backend.LITERT) }
        viewModel.setSelectedImage(Uri.fromFile(second))
        awaitPreview { it.sourceUri == Uri.fromFile(second) }

        taskFlow.value = completed
        withTimeout(TIMEOUT_MS) {
            viewModel.historyScreenState.filter { !it.isLoading && it.items.isNotEmpty() }.first()
        }

        assertEquals(Uri.fromFile(second), viewModel.preview.value?.sourceUri)
        assertNull(viewModel.selectedHistoryItem.value)
    }

    @Test
    fun historyPreviewUsesRecordedDimensionsAndCannotRunModel() = runBlocking {
        val directory = File(context.cacheDir, "history-result").apply { mkdirs() }
        files += directory
        val mask = File(directory, "united_mask.png")
        val bitmap = Bitmap.createBitmap(200, 150, Bitmap.Config.ARGB_8888)
        try {
            mask.outputStream().use { output ->
                assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG, 100, output))
            }
        } finally {
            bitmap.recycle()
        }
        val item = PredictionHistoryItem("20261209_120000", 10L, 0L, directory.absolutePath, 1536, 1152)

        viewModel.loadHistoryImage(item)
        val preview = awaitPreview()

        assertEquals(1536, preview.dimensions.width)
        assertEquals(1152, preview.dimensions.height)
        assertNull(preview.sourceUri)
        assertEquals(item, viewModel.selectedHistoryItem.value)
        viewModel.runSegmentation()
        coVerify(exactly = 0) { launcher.start(any(), any()) }
    }

    private suspend fun awaitPreview(
        predicate: (ImagePreview) -> Boolean = { true },
    ): ImagePreview = withTimeout(TIMEOUT_MS) {
        viewModel.preview.filterNotNull().first(predicate)
    }

    private fun image(name: String, width: Int, height: Int): File {
        val file = File(context.cacheDir, name)
        files += file
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        try {
            file.outputStream().use { output ->
                assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG, 100, output))
            }
        } finally {
            bitmap.recycle()
        }
        return file
    }

    private companion object {
        const val TIMEOUT_MS = 10_000L
    }
}
