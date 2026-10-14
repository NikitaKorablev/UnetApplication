package ru.unet_app.segmentation.service.internal.unet.models.classes

import ru.unet_app.model.PredictedClasses

internal class Vesicles(
    override val label: Array<FloatArray> = emptyArray()
): BaseLabel() {
    override val type = PredictedClasses.VESICLES
}
