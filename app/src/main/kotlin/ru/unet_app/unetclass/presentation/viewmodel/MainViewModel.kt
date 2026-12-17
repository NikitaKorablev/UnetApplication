package ru.unet_app.unetclass.presentation.viewmodel

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.util.Size
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import ru.unet_app.datastore.data.PredictionHistoryItem
import ru.unet_app.datastore.domain.repository.PredictionHistoryRepository
import ru.unet_app.segmentation.domain.Backend
import ru.unet_app.segmentation.domain.LaunchResult
import ru.unet_app.segmentation.domain.SegmentationLauncher
import ru.unet_app.segmentation.domain.SegmentationTaskRepository
import ru.unet_app.segmentation.domain.TaskStatus
import java.io.File
import java.io.IOException
import javax.inject.Inject

data class HistoryScreenState(
    val isLoading: Boolean = true,
    val items: List<PredictionHistoryItem> = emptyList(),
    val errorMessage: String? = null,
)

data class ImagePreview(
    val bitmap: Bitmap,
    val fileName: String?,
    val dimensions: Size,
    val sourceUri: Uri?,
)

@HiltViewModel
class MainViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val launcher: SegmentationLauncher,
    private val tasks: SegmentationTaskRepository,
    private val history: PredictionHistoryRepository,
) : ViewModel() {
    val buttonsStateManager = ButtonsStateManager()
    private val previewDecoder = PreviewDecoder(context)
    private val _preview = MutableStateFlow<ImagePreview?>(null)
    val preview = _preview.asStateFlow()
    private val _usePyTorch = MutableStateFlow(false)
    val usePyTorch = _usePyTorch.asStateFlow()
    private var selectionVersion = 0L
    private var launchedVersion = 0L
    private var previewJob: Job? = null
    private val _historyScreenState = MutableStateFlow(HistoryScreenState())
    val historyScreenState = _historyScreenState.asStateFlow()
    private val _selectedHistoryItem = MutableStateFlow<PredictionHistoryItem?>(null)
    val selectedHistoryItem = _selectedHistoryItem.asStateFlow()
    private val _errorMessage = MutableSharedFlow<String?>(extraBufferCapacity = 1)
    val errorMessage = _errorMessage.asSharedFlow()
    val task = tasks.task
    val lastSavedPath: String get() = _selectedHistoryItem.value?.outputPath.orEmpty()
    private var lastTerminalId: String? = null

    init {
        viewModelScope.launch {
            tasks.initialize()
            refreshHistory()
            tasks.task.collect { current ->
                updateButtons()
                if (current != null && !current.active && lastTerminalId != current.request.id) {
                    lastTerminalId = current.request.id
                    if (current.status == TaskStatus.SUCCEEDED) {
                        val completedVersion = launchedVersion
                        refreshHistory()
                        if (selectionVersion == completedVersion &&
                            (selectionVersion == 0L || _preview.value?.sourceUri.toString() == current.request.source)
                        ) {
                            _historyScreenState.value.items.firstOrNull {
                                it.outputPath == current.outputPath
                            }?.let(::loadHistoryImage)
                        }
                    } else current.error?.let { _errorMessage.emit(it) }
                }
            }
        }
    }

    fun setSelectedImage(uri: Uri) {
        if (task.value?.active == true) return
        openPreview(uri, null)
    }

    fun runSegmentation() {
        val uri = _preview.value?.sourceUri ?: return
        if (task.value?.active == true) return
        viewModelScope.launch {
            try {
                val backend = if (_usePyTorch.value) Backend.PYTORCH else Backend.LITERT
                launchedVersion = selectionVersion
                when (val result = launcher.start(uri.toString(), backend)) {
                    LaunchResult.Busy ->
                        _errorMessage.emit("Дождитесь завершения текущей разметки")
                    is LaunchResult.Failed -> _errorMessage.emit(result.message)
                    is LaunchResult.Started -> Unit
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (e: IllegalStateException) {
                _errorMessage.emit(e.message ?: "Не удалось запустить разметку")
            }
        }
    }

    fun cancelSegmentation() {
        task.value?.takeIf { it.active }?.let { launcher.cancel(it.request.id) }
    }

    fun setModelType(usePyTorch: Boolean) {
        if (task.value?.active != true) _usePyTorch.value = usePyTorch
    }

    fun loadHistoryImage(item: PredictionHistoryItem) {
        openPreview(Uri.fromFile(File(item.outputPath, "united_mask.png")), item)
    }

    @Suppress("SwallowedException") // Access failures share one user-facing message.
    private fun openPreview(uri: Uri, item: PredictionHistoryItem?) {
        val version = ++selectionVersion
        previewJob?.cancel()
        _selectedHistoryItem.value = item
        _preview.value = null
        updateButtons()
        previewJob = viewModelScope.launch {
            try {
                val image = withContext(Dispatchers.IO) { previewDecoder.decode(uri, item) }
                if (version != selectionVersion) return@launch
                if (image == null) {
                    _errorMessage.emit(
                        if (item == null) {
                            "Не удалось прочитать изображение"
                        } else {
                            "Не удалось открыть результат"
                        },
                    )
                } else {
                    _preview.value = image
                    updateButtons()
                }
            } catch (e: IOException) {
                if (version == selectionVersion) _errorMessage.emit(e.message ?: "Не удалось открыть изображение")
            } catch (e: SecurityException) {
                if (version == selectionVersion) _errorMessage.emit("Нет доступа к изображению")
            }
        }
    }

    suspend fun refreshHistory() {
        _historyScreenState.update { it.copy(isLoading = true, errorMessage = null) }
        try {
            val items = withContext(Dispatchers.IO) {
                history.getAllSavedPredictions(context)
            }
            _historyScreenState.value = HistoryScreenState(isLoading = false, items = items)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (e: IOException) {
            _historyScreenState.update {
                it.copy(isLoading = false, errorMessage = e.message ?: "Не удалось загрузить историю")
            }
        } catch (e: SecurityException) {
            _historyScreenState.update {
                it.copy(isLoading = false, errorMessage = e.message ?: "Не удалось загрузить историю")
            }
        }
    }

    private fun updateButtons() {
        buttonsStateManager.update(
            task.value?.active == true,
            _preview.value?.sourceUri != null,
            _selectedHistoryItem.value != null
        )
    }
}
