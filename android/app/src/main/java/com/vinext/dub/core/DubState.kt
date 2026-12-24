package com.vinext.dub.core

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class DubRuntimeState(
    val isServiceRunning: Boolean = false,
    val isScanningActive: Boolean = false,
    val isOledBlackScreen: Boolean = false,
    val batteryTempCelsius: Float = 30.0f,
    val captureIntervalMs: Long = 280L,
    val lastDetectedText: String = "",
    val lastTranslatedText: String = "",
    val activeSpeakerLabel: String = ""
)

object DubState {
    private val _state = MutableStateFlow(DubRuntimeState())
    val state: StateFlow<DubRuntimeState> = _state.asStateFlow()

    fun update(transform: (DubRuntimeState) -> DubRuntimeState) {
        _state.value = transform(_state.value)
    }

    fun reset() {
        _state.value = DubRuntimeState()
    }
}
