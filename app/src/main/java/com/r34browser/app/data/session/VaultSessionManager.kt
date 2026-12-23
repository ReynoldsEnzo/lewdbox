package com.r34browser.app.data.session

import android.os.SystemClock
import com.r34browser.app.data.api.DohDns
import com.r34browser.app.data.prefs.AppSettings
import com.r34browser.app.data.prefs.SettingsRepository
import com.r34browser.app.data.security.PinHasher
import com.r34browser.app.data.security.PinLockoutPolicy
import com.r34browser.app.ui.PinVerifyResult
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Single source of truth for Vault lock state, PIN verification/lockout, and
 * strict Decoy Safe Mode settings isolation shared across all scoped ViewModels.
 */
class VaultSessionManager(
    private val settingsRepo: SettingsRepository,
    applicationScope: CoroutineScope,
    private val onClearImageMemoryCache: () -> Unit
) {
    // Null until DataStore emits real persisted settings (cold-start lock gate)
    val persistedSettings: StateFlow<AppSettings?> = settingsRepo.settingsFlow
        .stateIn(applicationScope, SharingStarted.Eagerly, null)

    private val _isDecoySafeMode = MutableStateFlow(false)
    val isDecoySafeMode: StateFlow<Boolean> = _isDecoySafeMode.asStateFlow()

    private val _decoySettings = MutableStateFlow(AppSettings.decoyFrom(AppSettings()))

    val effectiveSettings: StateFlow<AppSettings> = combine(
        persistedSettings,
        _isDecoySafeMode,
        _decoySettings
    ) { persisted, isDecoy, decoy ->
        if (isDecoy) decoy else (persisted ?: AppSettings())
    }.stateIn(applicationScope, SharingStarted.Eagerly, AppSettings())

    private val _sessionPurgeEvents = MutableSharedFlow<Unit>(extraBufferCapacity = 4)
    val sessionPurgeEvents: SharedFlow<Unit> = _sessionPurgeEvents.asSharedFlow()

    // replay = 1 ensures ViewModels created after cold-start auto-unlock still receive the bootstrap signal
    private val _sessionBootstrapEvents = MutableSharedFlow<Boolean>(replay = 1, extraBufferCapacity = 4)
    val sessionBootstrapEvents: SharedFlow<Boolean> = _sessionBootstrapEvents.asSharedFlow()

    @Volatile
    private var bootstrappedForDecoy: Boolean? = null

    init {
        applicationScope.launch {
            val initial = settingsRepo.settingsFlow.first()
            DohDns.enabled = initial.useDohDns
            if (!initial.hasAnyLock) {
                onVaultUnlocked(isDecoy = false)
            }
        }
        applicationScope.launch {
            settingsRepo.settingsFlow.collect { s ->
                if (!_isDecoySafeMode.value) {
                    DohDns.enabled = s.useDohDns
                }
            }
        }
    }

    fun hasAnyLockConfigured(): Boolean = persistedSettings.value?.hasAnyLock == true

    suspend fun currentPersistedSettings(): AppSettings = settingsRepo.settingsFlow.first()

    fun currentDecoySettings(): AppSettings = _decoySettings.value

    fun updateDecoySettings(transform: (AppSettings) -> AppSettings) {
        _decoySettings.update(transform)
    }

    /**
     * Central PIN verification enforcing the shared monotonic + wall-clock lockout policy
     * for both the cold-start VaultLockGate and Settings PIN confirmation dialog.
     */
    suspend fun verifyVaultPin(candidate: String, allowDecoy: Boolean): PinVerifyResult {
        val persisted = settingsRepo.settingsFlow.first()
        if (PinLockoutPolicy.isLockedOut(
                lockoutUntilWallMs = persisted.pinLockoutUntilMs,
                lockoutUntilElapsedMs = persisted.pinLockoutElapsedMs,
                nowWallMs = System.currentTimeMillis(),
                nowElapsedMs = SystemClock.elapsedRealtime()
            )
        ) {
            return PinVerifyResult.LOCKED_OUT
        }
        val matchResult = withContext(Dispatchers.Default) {
            when {
                PinHasher.verifyPin(candidate, persisted.customPin) -> PinVerifyResult.MATCHED_REAL
                allowDecoy && persisted.decoyPin.isNotBlank() &&
                    PinHasher.verifyPin(candidate, persisted.decoyPin) -> PinVerifyResult.MATCHED_DECOY
                else -> PinVerifyResult.WRONG_PIN
            }
        }
        when (matchResult) {
            PinVerifyResult.MATCHED_REAL -> {
                settingsRepo.clearPinFailures()
                if (PinHasher.isLegacyPlaintext(persisted.customPin)) {
                    settingsRepo.upgradeLegacyPin(isDecoy = false, plaintextPin = candidate)
                }
            }
            PinVerifyResult.MATCHED_DECOY -> {
                settingsRepo.clearPinFailures()
                if (PinHasher.isLegacyPlaintext(persisted.decoyPin)) {
                    settingsRepo.upgradeLegacyPin(isDecoy = true, plaintextPin = candidate)
                }
            }
            PinVerifyResult.WRONG_PIN -> {
                settingsRepo.recordPinFailure()
            }
            PinVerifyResult.LOCKED_OUT -> Unit
        }
        return matchResult
    }

    fun onVaultUnlocked(isDecoy: Boolean) {
        val prevDecoy = bootstrappedForDecoy
        _isDecoySafeMode.value = isDecoy
        if (isDecoy) {
            purgeAllInMemoryState()
            val persisted = persistedSettings.value ?: AppSettings()
            _decoySettings.value = AppSettings.decoyFrom(persisted)
        } else {
            persistedSettings.value?.let { DohDns.enabled = it.useDohDns }
        }
        if (prevDecoy == null || prevDecoy != isDecoy) {
            bootstrappedForDecoy = isDecoy
            _sessionBootstrapEvents.tryEmit(isDecoy)
        }
    }

    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    fun onVaultLocked() {
        _isDecoySafeMode.value = false
        bootstrappedForDecoy = null
        _sessionBootstrapEvents.resetReplayCache()
        purgeAllInMemoryState()
    }

    private fun purgeAllInMemoryState() {
        runCatching { onClearImageMemoryCache() }
        _sessionPurgeEvents.tryEmit(Unit)
    }
}
