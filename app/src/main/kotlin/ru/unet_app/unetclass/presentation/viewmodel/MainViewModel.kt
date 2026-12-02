package ru.unet_app.unetclass.presentation.viewmodel

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.OpenableColumns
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

@HiltViewModel
class MainViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val launcher: SegmentationLauncher,
    private val tasks: SegmentationTaskRepository,
    private val history: PredictionHistoryRepository,
) : ViewModel() {
    val buttonsStateManager = ButtonsStateManager()
    private val _bitmap = MutableStateFlow<Bitmap?>(null)
    val bitmap = _bitmap.asStateFlow()
    private val _fileName = MutableStateFlow<String?>(null)
    val fileName = _fileName.asStateFlow()
    private val _usePyTorch = MutableStateFlow(false)
    val usePyTorch = _usePyTorch.asStateFlow()
    private var selectedUri: Uri? = null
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
                        refreshHistory()
                        _historyScreenState.value.items.firstOrNull {
                            it.outputPath == current.outputPath
                        }?.let(::loadHistoryImage)
                    } else current.error?.let { _errorMessage.emit(it) }
                }
            }
        }
    }

    fun setSelectedImage(uri: Uri) {
        if (task.value?.active == true) return
        selectedUri = uri
        _selectedHistoryItem.value = null
        updateButtons()
        previewJob?.cancel()
        previewJob = viewModelScope.launch {
            try {
                _fileName.value = withContext(Dispatchers.IO) { displayNameFor(uri) }
                val preview = withContext(Dispatchers.IO) { decodePreview(uri) }
                _bitmap.value = preview
            } catch (cancelled: CancellationException) { throw cancelled }
            catch (e: IOException) {
                _errorMessage.emit(e.message ?: "Не удалось открыть изображение")
            } catch (e: SecurityException) {
                _errorMessage.emit(e.message ?: "Не удалось открыть изображение")
            }
        }
    }

    fun runSegmentation() {
        val uri = selectedUri ?: return
        viewModelScope.launch {
            try {
                val backend = if (_usePyTorch.value) Backend.PYTORCH else Backend.LITERT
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
        _selectedHistoryItem.value = item
        selectedUri = null
        updateButtons()
        previewJob?.cancel()
        previewJob = viewModelScope.launch {
            try {
                _fileName.value = "united_mask.png"
                _bitmap.value = withContext(Dispatchers.IO) {
                    decodePreview(
                        Uri.fromFile(File(item.outputPath, "united_mask.png"))
                    )
                }
            }
            catch (cancelled: CancellationException) { throw cancelled }
            catch (e: IOException) {
                _errorMessage.emit(e.message ?: "Не удалось открыть результат")
            } catch (e: SecurityException) {
                _errorMessage.emit(e.message ?: "Не удалось открыть результат")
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
            selectedUri != null,
            _selectedHistoryItem.value != null
        )
    }

    private fun displayNameFor(uri: Uri): String? = context.contentResolver.query(
        uri,
        arrayOf(OpenableColumns.DISPLAY_NAME),
        null,
        null,
        null,
    )?.use { cursor -> if (cursor.moveToFirst()) cursor.getString(0) else null }

    private fun decodePreview(uri: Uri): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, bounds)
        }
        require(bounds.outWidth > 0 && bounds.outHeight > 0) {
            "Не удалось прочитать изображение"
        }
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / sample > PREVIEW_MAX_DIMENSION) sample *= 2
        return context.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(
                it,
                null,
                BitmapFactory.Options().apply { inSampleSize = sample }
            )
        }
    }
}

private const val PREVIEW_MAX_DIMENSION = 1024
