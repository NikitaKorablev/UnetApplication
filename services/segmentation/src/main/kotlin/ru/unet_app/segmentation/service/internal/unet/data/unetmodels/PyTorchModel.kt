package ru.unet_app.segmentation.service.internal.unet.data.unetmodels

import android.content.Context
import com.google.ai.edge.litert.Accelerator
import org.pytorch.IValue
import org.pytorch.Module
import org.pytorch.Tensor
import ru.unet_app.segmentation.domain.CLASS_COUNT
import ru.unet_app.segmentation.domain.SegmentationModelSession
import ru.unet_app.segmentation.domain.TILE_SIZE
import ru.unet_app.segmentation.service.internal.unet.data.Utils

internal class PyTorchModel(context: Context) : SegmentationModelSession {
    override val accelerator = Accelerator.CPU.toString()
    override val fingerprint = modelFingerprint(context, MODEL_ASSET_NAME)
    private val module = Module.load(
        Utils.assetFilePath(context, MODEL_ASSET_NAME)
    )

    override fun predict(input: FloatArray): FloatArray {
        require(input.size == TILE_SIZE * TILE_SIZE) { "Неверный размер входного массива" }
        val tensor = Tensor.fromBlob(
            input,
            longArrayOf(1, 1, TILE_SIZE.toLong(), TILE_SIZE.toLong())
        )
        return module.forward(IValue.from(tensor)).toTensor().dataAsFloatArray.also {
            require(it.size == CLASS_COUNT * TILE_SIZE * TILE_SIZE) {
                "Неверный выход PyTorch"
            }
        }
    }

    override fun close() {
        module.destroy()
    }

    companion object {
        private const val MODEL_ASSET_NAME = "traced_model.pt"
    }
}
