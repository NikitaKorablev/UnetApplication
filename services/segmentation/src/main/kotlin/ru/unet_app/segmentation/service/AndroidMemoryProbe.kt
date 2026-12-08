package ru.unet_app.segmentation.service

import android.app.ActivityManager
import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import ru.unet_app.segmentation.domain.MemoryProbe
import ru.unet_app.segmentation.domain.MemorySnapshot
import javax.inject.Inject

class AndroidMemoryProbe @Inject constructor(
    @ApplicationContext context: Context
) : MemoryProbe {
    private val manager = context.getSystemService(ActivityManager::class.java)
    override fun snapshot(): MemorySnapshot {
        val info = ActivityManager.MemoryInfo().also(manager::getMemoryInfo)
        val runtime = Runtime.getRuntime()
        return MemorySnapshot(
            runtime.maxMemory(),
            runtime.totalMemory() - runtime.freeMemory(),
            info.availMem,
            info.lowMemory
        )
    }
}
