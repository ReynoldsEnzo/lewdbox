package com.r34browser.app.ui.viewmodel

import androidx.lifecycle.ViewModel
import com.r34browser.app.data.prefs.AppSettings
import com.r34browser.app.data.session.VaultSessionManager
import com.r34browser.app.ui.AppEvents
import com.r34browser.app.ui.PinVerifyResult
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import okhttp3.OkHttpClient

/**
 * Root-level session & vault ViewModel consumed by MainActivity and the navigation chrome.
 * Exposes ONLY lock/theme/event state so screen-level changes never recompose the app shell.
 */
class VaultViewModel(
    private val vaultSession: VaultSessionManager,
    private val appEvents: AppEvents,
    val okHttpClient: OkHttpClient
) : ViewModel() {

    val persistedSettings: StateFlow<AppSettings?> = vaultSession.persistedSettings
    val activeSettings: StateFlow<AppSettings> = vaultSession.effectiveSettings
    val isDecoySafeMode: StateFlow<Boolean> = vaultSession.isDecoySafeMode
    val snackbarEvents: SharedFlow<String> = appEvents.snackbarEvents
    val volumeKeyEvents: SharedFlow<Int> = appEvents.volumeKeyEvents

    fun hasAnyLockConfigured(): Boolean = vaultSession.hasAnyLockConfigured()

    suspend fun verifyVaultPin(candidate: String, allowDecoy: Boolean): PinVerifyResult =
        vaultSession.verifyVaultPin(candidate, allowDecoy)

    fun onVaultUnlocked(isDecoy: Boolean) = vaultSession.onVaultUnlocked(isDecoy)

    fun onVaultLocked() = vaultSession.onVaultLocked()

    fun emitVolumeKey(direction: Int) = appEvents.emitVolumeKey(direction)

    fun showMessage(msg: String) = appEvents.showMessage(msg)
}
