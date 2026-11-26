package ru.unet_app.model

data class TransparencyState(
    val mitochondria: Float = 0.3f,
    val psd: Float = 0.7f,
    val vesicles: Float = 0.6f,
    val axon: Float = 0.8f,
    val boundaries: Float = 0.75f,
    val mitochondrialBoundaries: Float = 0.45f
) {
    operator fun get(index: Int): Float = get(
        PredictedClasses.entries.getOrNull(index)
            ?: throw IndexOutOfBoundsException("Невалидный индекс: $index"),
    )

    operator fun get(type: PredictedClasses): Float = when (type) {
        PredictedClasses.MITOCHONDRIA -> mitochondria
        PredictedClasses.PSD -> psd
        PredictedClasses.VESICLES -> vesicles
        PredictedClasses.AXON -> axon
        PredictedClasses.BOUNDARIES -> boundaries
        PredictedClasses.MITOCHONDRIAL_BOUNDARIES -> mitochondrialBoundaries
    }
}
