package com.musa.volumemaster.updater

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.atomic.AtomicBoolean

object UpdateStateHolder {

    private val _state = MutableStateFlow<UpdateState>(UpdateState.Idle)
    val state: StateFlow<UpdateState> = _state.asStateFlow()

    private val pendingAutoInstall = AtomicBoolean(false)

    fun setState(newState: UpdateState) {
        if (newState !is UpdateState.ReadyToInstall) {
            pendingAutoInstall.set(false)
        }
        _state.value = newState
    }

    fun setReadyToInstall(
        release: UpdateReleaseInfo,
        apkFilePath: String,
        shouldAutoInstall: Boolean
    ) {
        pendingAutoInstall.set(shouldAutoInstall)
        _state.value = UpdateState.ReadyToInstall(
            release = release,
            apkFilePath = apkFilePath
        )
    }

    fun markPendingAutoInstall(pending: Boolean) {
        pendingAutoInstall.set(pending)
    }

    fun hasPendingAutoInstall(): Boolean = pendingAutoInstall.get()

    fun consumePendingAutoInstall(): Boolean = pendingAutoInstall.getAndSet(false)
}
