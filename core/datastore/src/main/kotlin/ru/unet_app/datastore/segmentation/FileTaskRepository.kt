package ru.unet_app.datastore.segmentation

import android.content.Context
import android.util.AtomicFile
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONObject
import ru.unet_app.segmentation.domain.Backend
import ru.unet_app.segmentation.domain.Progress
import ru.unet_app.segmentation.domain.SegmentationTask
import ru.unet_app.segmentation.domain.SegmentationTaskRepository
import ru.unet_app.segmentation.domain.Stage
import ru.unet_app.segmentation.domain.TaskRequest
import ru.unet_app.segmentation.domain.TaskStatus
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

/** One atomically persisted task, no queue. Result history remains indexed from published directories. */
@Singleton
class FileTaskRepository @Inject constructor(
    @ApplicationContext context: Context,
) : SegmentationTaskRepository {
    private val file = AtomicFile(File(context.filesDir, "segmentation-task.json"))
    private val mutex = Mutex()
    private val state = MutableStateFlow<SegmentationTask?>(null)
    override val task = state.asStateFlow()
    private var initialized = false

    override suspend fun initialize() = withContext(Dispatchers.IO) {
        mutex.withLock {
            if (initialized) return@withLock
            val saved = try {
                decode(JSONObject(file.openRead().bufferedReader().use { it.readText() }))
            } catch (_: FileNotFoundException) {
                null
            } catch (e: IOException) {
                android.util.Log.e("TaskRepository", "Cannot read task", e)
                null
            } catch (e: org.json.JSONException) {
                android.util.Log.e("TaskRepository", "Invalid persisted task", e)
                null
            } catch (e: IllegalArgumentException) {
                android.util.Log.e("TaskRepository", "Cannot read task", e)
                null
            }
            if (saved != null) {
                val restored = if (saved.active) {
                    saved.copy(
                        status = TaskStatus.INTERRUPTED,
                        error = "Обработка была прервана. Можно запустить её заново",
                    )
                } else {
                    saved
                }
                save(restored)
            }
            initialized = true
        }
    }

    override suspend fun reserve(request: TaskRequest): Boolean {
        initialize()
        return withContext(Dispatchers.IO) {
            mutex.withLock {
                if (state.value?.active == true) return@withLock false
                save(SegmentationTask(request))
                true
            }
        }
    }

    override suspend fun running(id: String): Boolean = withContext(Dispatchers.IO) {
        mutex.withLock {
            val current = state.value ?: return@withLock false
            if (current.request.id != id || current.status != TaskStatus.STARTING) return@withLock false
            save(current.copy(status = TaskStatus.RUNNING))
            true
        }
    }

    override suspend fun progress(id: String, value: Progress) = withContext(Dispatchers.IO) {
        mutex.withLock {
            val current = state.value ?: return@withLock
            if (current.request.id != id || current.status != TaskStatus.RUNNING) return@withLock
            save(current.copy(progress = value))
        }
    }

    override suspend fun requestCancellation(id: String) = withContext(Dispatchers.IO) {
        mutex.withLock {
            val current = state.value ?: return@withLock
            if (current.request.id != id || !current.active) return@withLock
            save(current.copy(status = TaskStatus.STOPPING))
        }
    }

    override suspend fun finish(id: String, status: TaskStatus, error: String?) = withContext(Dispatchers.IO) {
        mutex.withLock {
            val current = state.value ?: return@withLock
            if (current.request.id != id || !current.active) return@withLock
            save(current.copy(status = status, error = error))
        }
    }

    override suspend fun publish(id: String, action: suspend () -> String): Boolean = withContext(Dispatchers.IO) {
        mutex.withLock {
            val current = state.value ?: return@withLock false
            if (current.request.id != id || current.status != TaskStatus.RUNNING) return@withLock false
            val path = action()
            save(current.copy(status = TaskStatus.SUCCEEDED, outputPath = path, error = null))
            true
        }
    }

    private fun save(task: SegmentationTask) {
        val json = encode(task)
        val stream = file.startWrite()
        try {
            stream.write(json.toString().toByteArray(Charsets.UTF_8))
            file.finishWrite(stream)
        } catch (e: IOException) {
            file.failWrite(stream)
            throw e
        }
        state.value = task
    }

    private fun encode(task: SegmentationTask): JSONObject = JSONObject().apply {
        put("id", task.request.id)
        put("source", task.request.source)
        put("backend", task.request.backend.name)
        put("status", task.status.name)
        put("stage", task.progress.stage.name)
        put("completed", task.progress.completed)
        put("total", task.progress.total)
        put("remainingMs", task.progress.remainingMs)
        put("outputPath", task.outputPath)
        put("error", task.error)
    }

    private fun decode(json: JSONObject) = SegmentationTask(
        request = TaskRequest(
            id = json.getString("id"),
            source = json.getString("source"),
            backend = Backend.valueOf(json.getString("backend")),
        ),
        status = TaskStatus.valueOf(json.getString("status")),
        progress = Progress(
            stage = Stage.valueOf(json.getString("stage")),
            completed = json.optLong("completed"),
            total = json.optLong("total"),
            remainingMs = if (json.has("remainingMs")) json.getLong("remainingMs") else null,
        ),
        outputPath = json.optString("outputPath").takeIf { it.isNotBlank() },
        error = json.optString("error").takeIf { it.isNotBlank() },
    )
}
