package ru.unet_app.segmentation.service.internal.unet.data.unetmodels

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import ru.unet_app.segmentation.domain.Backend
import ru.unet_app.segmentation.domain.SegmentationModelFactory
import ru.unet_app.segmentation.domain.SegmentationModelSession
import javax.inject.Inject

/** Creates a fresh model session for each task. */
internal class TileModelFactory @Inject constructor(
    @ApplicationContext private val context: Context
) : SegmentationModelFactory {
    override fun open(backend: Backend): SegmentationModelSession = when (backend) {
        Backend.PYTORCH -> PyTorchModel(context)
        Backend.LITERT -> TFLiteModel(context)
    }
}
