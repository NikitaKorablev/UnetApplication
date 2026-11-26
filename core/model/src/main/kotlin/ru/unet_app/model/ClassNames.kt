package ru.unet_app.model

enum class PredictedClasses(val className: String) {
    MITOCHONDRIA("mitochondria"),
    PSD("PSD"),
    VESICLES("vesicles"),
    AXON("axon"),
    BOUNDARIES("boundaries"),
    MITOCHONDRIAL_BOUNDARIES("mitochondrial_boundaries");

    fun label(): String = className

    companion object {
        const val NUM_CLASSES: Int = 6

        operator fun get(index: Int): PredictedClasses =
            entries.getOrNull(index) ?: throw IndexOutOfBoundsException("Невалидный индекс: $index")
    }
}

object ClassNames {
    val NAMES = PredictedClasses.entries.map { it.className }
}
