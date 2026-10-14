package ru.unet_app.unetclass.presentation.viewmodel

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class ButtonsStateManager {
    fun update(busy: Boolean, hasSource: Boolean, hasResult: Boolean) {
        _selectImageButtonIsEnabled.value = !busy
        _predictButtonIsEnabled.value = !busy && hasSource
        _settingsButtonIsEnabled.value = !busy && hasResult
        _moreInfoButtonIsEnabled.value = !busy && hasResult
    }
    private val _selectImageButtonIsEnabled = MutableStateFlow(true)
    val selectImageButtonIsEnabled: StateFlow<Boolean> = _selectImageButtonIsEnabled.asStateFlow()

    private val _predictButtonIsEnabled = MutableStateFlow(false)
    val predictButtonsIsEnabled: StateFlow<Boolean> = _predictButtonIsEnabled.asStateFlow()

    private val _settingsButtonIsEnabled = MutableStateFlow(false)
    val settingsButtonIsEnabled: StateFlow<Boolean> = _settingsButtonIsEnabled.asStateFlow()

    private val _moreInfoButtonIsEnabled = MutableStateFlow(false)
    val moreInfoButtonIsEnabled: StateFlow<Boolean> = _moreInfoButtonIsEnabled.asStateFlow()

    fun imageSelected() {
        _predictButtonIsEnabled.value = true
    }

    fun imageNotSelected() {
        _predictButtonIsEnabled.value = false
    }

    fun enableButtons() {
        _selectImageButtonIsEnabled.value = true
        _predictButtonIsEnabled.value = true
        _settingsButtonIsEnabled.value = true
        _moreInfoButtonIsEnabled.value = true
    }

    fun disableButtons() {
        _selectImageButtonIsEnabled.value = false
        _predictButtonIsEnabled.value = false
        _settingsButtonIsEnabled.value = false
        _moreInfoButtonIsEnabled.value = false
    }
}
