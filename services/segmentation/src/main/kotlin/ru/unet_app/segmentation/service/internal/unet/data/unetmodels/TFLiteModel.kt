package ru.unet_app.segmentation.service.internal.unet.data.unetmodels

import android.content.Context
import android.util.Log
import com.google.ai.edge.litert.Accelerator
import com.google.ai.edge.litert.CompiledModel
import com.google.ai.edge.litert.TensorBuffer
import ru.unet_app.segmentation.domain.CLASS_COUNT
import ru.unet_app.segmentation.domain.SegmentationModelSession
import ru.unet_app.segmentation.domain.TILE_SIZE

@Suppress("TooGenericExceptionCaught") // LiteRT runtime failures vary by accelerator and SDK version.
internal class TFLiteModel(context: Context) : SegmentationModelSession {
    override val fingerprint = modelFingerprint(context, MODEL_ASSET_NAME)
    private val resources = try {
        createResources(context, Accelerator.GPU)
    } catch (gpuError: RuntimeException) {
        Log.w(TAG, "GPU initialization failed; using CPU", gpuError)
        createResources(context, Accelerator.CPU)
    }
    override val accelerator = resources.accelerator.toString()

    override fun predict(input: FloatArray): FloatArray {
        require(input.size == TILE_SIZE * TILE_SIZE) { "Неверный размер входного массива" }
        resources.inputs[0].writeFloat(input)
        resources.model.run(resources.inputs, resources.outputs)
        return resources.outputs[0].readFloat().also {
            require(it.size == CLASS_COUNT * TILE_SIZE * TILE_SIZE) {
                "Неверный выход LiteRT"
            }
        }
    }

    override fun close() {
        try {
            resources.outputs.forEach { it.close() }
        } finally {
            resources.model.use { resources.inputs.forEach { it.close() } }
        }
    }

    private fun createResources(context: Context, accelerator: Accelerator): Resources {
        val model = CompiledModel.create(
            context.assets,
            MODEL_ASSET_NAME,
            CompiledModel.Options(accelerator)
        )
        val inputs = try {
            model.createInputBuffers()
        } catch (error: RuntimeException) {
            model.close()
            throw error
        }
        val outputs = try {
            model.createOutputBuffers()
        } catch (error: RuntimeException) {
            model.use { inputs.forEach { it.close() } }
            throw error
        }
        return Resources(model, inputs, outputs, accelerator)
    }

    private class Resources(
        val model: CompiledModel,
        val inputs: List<TensorBuffer>,
        val outputs: List<TensorBuffer>,
        val accelerator: Accelerator
    )

    companion object {
        private const val TAG = "TFLiteModel"
        private const val MODEL_ASSET_NAME = "tiny_unet_v3.tflite"
    }
}
