package ru.unet_app.segmentation.service.internal.unet.data.unetmodels

import android.content.Context
import android.util.Log
import com.google.ai.edge.litert.Accelerator
import com.google.ai.edge.litert.CompiledModel
import dagger.hilt.android.qualifiers.ApplicationContext
import org.pytorch.IValue
import org.pytorch.Module
import org.pytorch.Tensor
import ru.unet_app.segmentation.domain.*
import ru.unet_app.segmentation.service.internal.unet.data.Utils
import java.security.MessageDigest
import javax.inject.Inject

/** A fresh model session for each task. Legacy models remain for regression tests. */
internal class TileModelFactory @Inject constructor(
    @ApplicationContext private val context: Context
) : SegmentationModelFactory {
    override fun open(backend: Backend): SegmentationModelSession = when (backend) {
        Backend.PYTORCH -> pytorch()
        Backend.LITERT -> liteRt()
    }

    /**
     * Вычисляет SHA-256 хеш файла модели для идентификации её версии.
     * **/
    private fun fingerprint(asset: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
        context.assets.open(asset).use { stream ->
            val buffer = ByteArray(BUFFER_READ_SIZE)
            while (true) {
                val count = stream.read(buffer)
                if (count < 0) break
                digest.update(buffer, 0, count)
            }
        }
        return digest.digest().joinToString("") {
            "%02x".format(it.toInt() and 255)
        }
    }

    private fun pytorch(): SegmentationModelSession {
        val asset = "traced_model.pt"
        val hash = fingerprint(asset)
        val module = Module.load(Utils.assetFilePath(context, asset))

        return object : SegmentationModelSession {
            override val accelerator = Accelerator.CPU.toString()
            override val fingerprint = hash
            override fun predict(input: FloatArray): FloatArray {
                require(input.size == TILE_SIZE * TILE_SIZE) { INPUT_TILE_SIZE_EXCEPTION }
                val tensor = Tensor.fromBlob(
                    input,
                    longArrayOf(1, 1, TILE_SIZE.toLong(), TILE_SIZE.toLong())
                )
                return module.forward(IValue.from(tensor))
                    .toTensor()
                    .dataAsFloatArray.also {
                        require(it.size == CLASS_COUNT * TILE_SIZE * TILE_SIZE) {
                            "Неверный выход PyTorch"
                        }
                    }
            }
            override fun close() { module.destroy() }
        }
    }

    private fun liteRt(): SegmentationModelSession {
        val asset = "tiny_unet_v3.tflite"
        val hash = fingerprint(asset)
        return try {
            liteRtSession(asset, hash, Accelerator.GPU)
        } catch (gpuError: Exception) {
            Log.w(TAG, "GPU initialization failed; using CPU", gpuError)
            liteRtSession(asset, hash, Accelerator.CPU)
        }
    }

    /** Создаёт сессию LiteRT с входными и выходными буферами для выбранного ускорителя. */
    private fun liteRtSession(
        asset: String,
        hash: String,
        accelerator: Accelerator
    ): SegmentationModelSession {
        val model = CompiledModel.create(
            context.assets,
            asset,
            CompiledModel.Options(accelerator)
        )
        val inputs = try { model.createInputBuffers() }
        catch (e: Exception) {
            model.close()
            throw e
        }

        val outputs = try { model.createOutputBuffers() }
        catch (e: Exception) {
            inputs.forEach { it.close() }
            model.close()
            throw e
        }

        return object : SegmentationModelSession {
            override val accelerator = accelerator.toString()
            override val fingerprint = hash
            override fun predict(input: FloatArray): FloatArray {
                require(input.size == TILE_SIZE * TILE_SIZE) { INPUT_TILE_SIZE_EXCEPTION }
                inputs[0].writeFloat(input)
                model.run(inputs, outputs)
                return outputs[0].readFloat().also {
                    require(it.size == CLASS_COUNT * TILE_SIZE * TILE_SIZE) {
                        "Неверный выход LiteRT"
                    }
                }
            }
            override fun close() {
                try {
                    outputs.forEach { it.close() }
                } finally {
                    model.use { inputs.forEach { it.close() } }
                }
            }
        }
    }

    companion object {
        private const val TAG = "TileModelFactory"
        private const val BUFFER_READ_SIZE = 8192

        private const val INPUT_TILE_SIZE_EXCEPTION = "Неверный размер входного массива"
    }
}
