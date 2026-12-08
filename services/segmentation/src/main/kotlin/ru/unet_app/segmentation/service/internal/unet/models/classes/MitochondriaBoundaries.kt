package ru.unet_app.segmentation.service.internal.unet.models.classes

import ru.unet_app.model.PredictedClasses

internal class MitochondriaBoundaries(
    override val label: Array<FloatArray> = emptyArray()
): BaseLabel() {
    override val type = PredictedClasses.MITOCHONDRIAL_BOUNDARIES
}
