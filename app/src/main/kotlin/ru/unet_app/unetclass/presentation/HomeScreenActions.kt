package ru.unet_app.unetclass.presentation

internal data class HomeScreenActions(
    val onPickImage: () -> Unit,
    val onDismissError: () -> Unit,
    val onCancelTask: () -> Unit,
    val onRunSegmentation: () -> Unit,
    val onRefreshHistory: () -> Unit,
    val onClearHistory: () -> Unit,
)
