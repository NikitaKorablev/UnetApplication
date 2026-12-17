package ru.unet_app.unetclass.presentation

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Environment
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import ru.unet_app.datastore.data.ResultMetadataReader
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.util.concurrent.TimeUnit

class SavedMaskProvider : FileProvider()

internal class SavedMaskViewer(
    private val context: Context,
    private val legacyRoot: File = File(
        Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES), "UnetClass",
    ),
) {
    private val cache = File(context.cacheDir, "mask-viewer")

    suspend fun prepare(resultPath: String): Intent = withContext(Dispatchers.IO) {
        val directory = File(resultPath).canonicalFile
        val appRoot = context.getExternalFilesDir(Environment.DIRECTORY_PICTURES)
            ?.let { File(it, "UnetClass") }
            ?.canonicalFile
        val legacy = legacyRoot.canonicalFile
        val root = listOfNotNull(appRoot, legacy).firstOrNull { directory.parentFile == it }
            ?: throw IOException("Unknown result directory")
        require(!directory.name.startsWith('.') && directory.isDirectory)
        require(!ResultMetadataReader.isPending(directory))
        require(ResultMetadataReader.readJson(directory)?.let(ResultMetadataReader::isReady) != false)

        val mask = File(directory, "united_mask.png").canonicalFile
        require(mask.parentFile == directory && mask.isFile && mask.canRead())
        val uri = if (root == appRoot) uriFor(mask) else copyToCache(mask)
        Intent(Intent.ACTION_VIEW).setDataAndType(uri, "image/png")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }

    // Keep copies across backgrounding and return: viewers may read lazily.
    suspend fun cleanExpiredCopies() = withContext(Dispatchers.IO) {
        val cutoff = System.currentTimeMillis() - TimeUnit.DAYS.toMillis(1)
        cache.listFiles()?.filter { it.isFile && it.lastModified() < cutoff }?.forEach { it.delete() }
        Unit
    }

    private suspend fun copyToCache(mask: File): Uri {
        if (!cache.isDirectory && !cache.mkdirs() && !cache.isDirectory) throw IOException("Viewer cache unavailable")
        val copy = File.createTempFile("mask-", ".png", cache)
        var complete = false
        try {
            mask.inputStream().use { input -> copy.outputStream().use { output -> copyStream(input, output) } }
            currentCoroutineContext().ensureActive()
            return uriFor(copy).also { complete = true }
        } finally {
            if (!complete) copy.delete()
        }
    }

    private suspend fun copyStream(input: InputStream, output: OutputStream) {
        val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
        while (true) {
            currentCoroutineContext().ensureActive()
            val count = input.read(buffer)
            if (count < 0) break
            output.write(buffer, 0, count)
        }
    }

    private fun uriFor(file: File): Uri =
        FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
}
