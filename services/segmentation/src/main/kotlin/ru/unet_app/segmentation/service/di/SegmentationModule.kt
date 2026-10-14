package ru.unet_app.segmentation.service.di

import android.os.SystemClock
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import ru.unet_app.datastore.segmentation.FileSegmentationResultStore
import ru.unet_app.datastore.segmentation.FileTaskRepository
import ru.unet_app.datastore.segmentation.RegionImageSourceFactory
import ru.unet_app.segmentation.domain.ImageSourceFactory
import ru.unet_app.segmentation.domain.MemoryProbe
import ru.unet_app.segmentation.domain.MonotonicClock
import ru.unet_app.segmentation.domain.RunSegmentationTask
import ru.unet_app.segmentation.domain.SegmentationLauncher
import ru.unet_app.segmentation.domain.SegmentationModelFactory
import ru.unet_app.segmentation.domain.SegmentationResultStore
import ru.unet_app.segmentation.domain.SegmentationRunner
import ru.unet_app.segmentation.domain.SegmentationTaskRepository
import ru.unet_app.segmentation.service.AndroidMemoryProbe
import ru.unet_app.segmentation.service.AndroidSegmentationLauncher
import ru.unet_app.segmentation.service.internal.unet.data.unetmodels.TileModelFactory

@Module
@InstallIn(SingletonComponent::class)
internal abstract class SegmentationBindings {
    @Binds abstract fun tasks(value: FileTaskRepository): SegmentationTaskRepository
    @Binds abstract fun source(value: RegionImageSourceFactory): ImageSourceFactory
    @Binds abstract fun model(value: TileModelFactory): SegmentationModelFactory
    @Binds abstract fun results(value: FileSegmentationResultStore): SegmentationResultStore
    @Binds abstract fun memory(value: AndroidMemoryProbe): MemoryProbe
    @Binds abstract fun launcher(value: AndroidSegmentationLauncher): SegmentationLauncher
}

@Module
@InstallIn(SingletonComponent::class)
internal object SegmentationUseCases {
    @Provides fun runner(
        sources: ImageSourceFactory,
        models: SegmentationModelFactory,
        results: SegmentationResultStore,
        memory: MemoryProbe
    ): SegmentationRunner = RunSegmentationTask(
        sources, models, results,
        memory, MonotonicClock {
            SystemClock.elapsedRealtime()
        }
    )
}
