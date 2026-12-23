package com.r34browser.app.ui

import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow

/**
 * Lightweight app-wide event bus for cross-feature one-shot signals
 * (snackbars, hardware volume navigation, and Explore reload triggers)
 * without coupling feature ViewModels directly to each other.
 */
class AppEvents {
    private val _snackbarEvents = MutableSharedFlow<String>(extraBufferCapacity = 16)
    val snackbarEvents: SharedFlow<String> = _snackbarEvents.asSharedFlow()

    private val _volumeKeyEvents = MutableSharedFlow<Int>(extraBufferCapacity = 8)
    val volumeKeyEvents: SharedFlow<Int> = _volumeKeyEvents.asSharedFlow()

    private val _exploreReloadEvents = MutableSharedFlow<Unit>(extraBufferCapacity = 4)
    val exploreReloadEvents: SharedFlow<Unit> = _exploreReloadEvents.asSharedFlow()

    fun showMessage(message: String) {
        _snackbarEvents.tryEmit(message)
    }

    fun emitVolumeKey(direction: Int) {
        _volumeKeyEvents.tryEmit(direction)
    }

    fun requestExploreReload() {
        _exploreReloadEvents.tryEmit(Unit)
    }
}
