package com.musa.volumemaster.automute

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

object AppAutoMuteRuntimeState {

    private val _isAccessibilityServiceConnected = MutableStateFlow(false)
    val isAccessibilityServiceConnected: StateFlow<Boolean> =
        _isAccessibilityServiceConnected.asStateFlow()

    private val _isKeepAliveRunning = MutableStateFlow(false)
    val isKeepAliveRunning: StateFlow<Boolean> = _isKeepAliveRunning.asStateFlow()

    private val _activeMutedPackage = MutableStateFlow<String?>(null)
    val activeMutedPackage: StateFlow<String?> = _activeMutedPackage.asStateFlow()

    fun setAccessibilityConnected(connected: Boolean) {
        _isAccessibilityServiceConnected.value = connected
        if (!connected) {
            _activeMutedPackage.value = null
        }
    }

    fun setKeepAliveRunning(running: Boolean) {
        _isKeepAliveRunning.value = running
    }

    fun setActiveMutedPackage(packageName: String?) {
        _activeMutedPackage.value = packageName
    }
}
