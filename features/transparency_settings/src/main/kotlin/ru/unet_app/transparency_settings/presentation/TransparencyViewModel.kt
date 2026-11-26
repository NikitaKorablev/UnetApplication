package ru.unet_app.transparency_settings.presentation

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import ru.unet_app.datastore.domain.repository.ImageRepository
import ru.unet_app.model.InferenceMetadata
import ru.unet_app.model.PredictedClasses
import ru.unet_app.transparency_settings.domain.repository.TransparencyImageProcRepository
import ru.unet_app.model.TransparencyState
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import javax.inject.Inject
import kotlin.collections.mapIndexed

private const val PREVIEW_DEBOUNCE_MS = 250L
private const val PERCENT_SCALE = 100f
private const val MAX_FILENAME_ATTEMPTS = 10_000

@OptIn(FlowPreview::class)
@HiltViewModel
class TransparencyViewModel @Inject constructor(
    private val imageProcessor: TransparencyImageProcRepository,
    private val imageRepository: ImageRepository
) : ViewModel() {
    private var outputPath: String? = null
    private var classMasks: Map<PredictedClasses, Bitmap> = emptyMap()

    private val _transparencyState = MutableStateFlow(TransparencyState())
    val transparencyState: StateFlow<TransparencyState> = _transparencyState.asStateFlow()

    private val _metadata = MutableStateFlow<InferenceMetadata?>(null)
    val metadata: StateFlow<InferenceMetadata?> = _metadata.asStateFlow()

    private val _preview = MutableStateFlow<Bitmap?>(null)
    val preview: StateFlow<Bitmap?> = _preview.asStateFlow()

    private val _isLoading = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    private val _isSaving = MutableStateFlow(false)
    val isSaving: StateFlow<Boolean> = _isSaving.asStateFlow()

    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()

    init {
        _transparencyState
            .debounce(PREVIEW_DEBOUNCE_MS)
            .onEach { state ->
                if (classMasks.isNotEmpty()) {
                    runCatching { withContext(Dispatchers.Default) { renderPreview(state) } }
                        .onSuccess { _preview.value = it }
                        .onFailure { _error.value = it.message ?: "Не удалось обновить предпросмотр" }
                }
            }
            .launchIn(viewModelScope)
    }

    fun setupData(
        bitmapPaths: ArrayList<String>?,
        bitmapArray: ArrayList<Bitmap>?,
        resultPath: String,
    ) {
        classMasks = loadMasks(bitmapPaths, bitmapArray)
        outputPath = resultPath
        _metadata.value = imageRepository.loadMetadata(File(resultPath))
        _isLoading.value = false
        _error.value = null
    }

    fun loadData(
        bitmapPaths: ArrayList<String>?,
        bitmapArray: ArrayList<Bitmap>?,
        resultPath: String,
    ) {
        _isLoading.value = true
        _error.value = null
        outputPath = resultPath
        viewModelScope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    loadMasks(bitmapPaths, bitmapArray) to imageRepository.loadMetadata(File(resultPath))
                }
            }.onSuccess { (masks, resultMetadata) ->
                classMasks = masks
                _metadata.value = resultMetadata
                _preview.value = withContext(Dispatchers.Default) { renderPreview(_transparencyState.value) }
            }.onFailure { _error.value = it.message ?: "Не удалось загрузить результат" }
            _isLoading.value = false
        }
    }

    private fun loadMasks(
        bitmapPaths: ArrayList<String>?,
        bitmapArray: ArrayList<Bitmap>?,
    ): Map<PredictedClasses, Bitmap> = if (bitmapPaths != null) {
        require(bitmapPaths.size >= PredictedClasses.entries.size) { "Не найдены все маски классов" }
        bitmapPaths.mapIndexed { index, path ->
            val file = File(path)
            require(file.exists()) { "Файл изображения не найден: $path" }
            val bitmap = BitmapFactory.decodeFile(file.absolutePath)
                ?: error("Не удалось загрузить маску: ${file.name}")
            PredictedClasses.entries[index] to bitmap
        }.toMap()
    } else {
        require(bitmapArray != null) { "Необходимо передать маски классов" }
        bitmapArray.mapIndexed { index, bitmap -> PredictedClasses.entries[index] to bitmap }.toMap()
    }

    fun updateTransparency(type: PredictedClasses, value: Int) {
        val floatValue = value / PERCENT_SCALE
        _transparencyState.update { current ->
            when (type) {
                PredictedClasses.MITOCHONDRIA -> current.copy(mitochondria = floatValue)
                PredictedClasses.PSD -> current.copy(psd = floatValue)
                PredictedClasses.MITOCHONDRIAL_BOUNDARIES ->
                    current.copy(mitochondrialBoundaries = floatValue)
                PredictedClasses.VESICLES -> current.copy(vesicles = floatValue)
                PredictedClasses.AXON -> current.copy(axon = floatValue)
                PredictedClasses.BOUNDARIES -> current.copy(boundaries = floatValue)
            }
        }
    }

    fun getPreviewImage(): Bitmap {
        return renderPreview(transparencyState.value)
    }

    private fun renderPreview(state: ru.unet_app.model.TransparencyState): Bitmap =
        imageProcessor.unitedMask(classMasks, state)

    fun savePreviewImage(): Boolean {
        val bitmap = getPreviewImage()
        return save(bitmap)
    }

    suspend fun savePreviewImageAsync(): Boolean {
        _isSaving.value = true
        _error.value = null
        return try {
            withContext(Dispatchers.IO) { save(withContext(Dispatchers.Default) { getPreviewImage() }) }
        } catch (error: IOException) {
            _error.value = error.message ?: "Не удалось сохранить композит"
            false
        } catch (error: IllegalStateException) {
            _error.value = error.message ?: "Не удалось сохранить композит"
            false
        } catch (error: IllegalArgumentException) {
            _error.value = error.message ?: "Не удалось сохранить композит"
            false
        } finally {
            _isSaving.value = false
        }
    }

    private fun save(bitmap: Bitmap): Boolean {
        val path = outputPath ?: return false

        // Генерируем уникальное имя файла
        val fileName = generateUniqueFileName(path)
        return imageRepository.saveImage(
            bitmap,
            File(path),
            fileName
        )
    }


    private fun generateUniqueFileName(path: String): String {
        var counter = 0
        var fileName: String

        do {
            fileName = "united_mask_${counter}.png"
            counter++
        } while (File(path, fileName).exists() && counter < MAX_FILENAME_ATTEMPTS)

        return fileName
    }
}
