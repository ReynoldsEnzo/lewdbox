package com.r34browser.app

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Bundle
import android.os.SystemClock
import android.view.KeyEvent
import android.view.WindowManager
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.r34browser.app.data.prefs.AppSettings
import com.r34browser.app.ui.PinVerifyResult
import com.r34browser.app.ui.components.VaultLockGate
import com.r34browser.app.ui.navigation.R34BrowserRoot
import com.r34browser.app.ui.navigation.Routes
import com.r34browser.app.ui.theme.R34BrowserTheme
import com.r34browser.app.ui.viewmodel.VaultViewModel
import kotlin.math.sqrt

class MainActivity : AppCompatActivity(), SensorEventListener {

    private val viewModelFactory by lazy {
        (application as R34Application).container.viewModelFactory
    }
    private val vaultViewModel: VaultViewModel by viewModels { viewModelFactory }

    private var isUnlocked by mutableStateOf(false)
    private var hasPromptedBiometric = false
    private var activeRouteName: String = Routes.EXPLORE

    private var sensorManager: SensorManager? = null
    private var isSensorRegistered = false
    private var lastShakeTimestampMs: Long = 0L
    private var shakeCount: Int = 0
    private var backgroundedAtMs: Long = 0L

    private fun updateAccelerometerRegistration(shouldListen: Boolean) {
        if (shouldListen && !isSensorRegistered) {
            val accel = sensorManager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
            if (accel != null) {
                sensorManager?.registerListener(this, accel, SensorManager.SENSOR_DELAY_UI)
                isSensorRegistered = true
            }
        } else if (!shouldListen && isSensorRegistered) {
            sensorManager?.unregisterListener(this)
            isSensorRegistered = false
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        sensorManager = getSystemService(Context.SENSOR_SERVICE) as? SensorManager

        setContent {
            val loadedSettings by vaultViewModel.persistedSettings.collectAsStateWithLifecycle()
            val activeSettings by vaultViewModel.activeSettings.collectAsStateWithLifecycle()
            val themeSettings = if (loadedSettings != null) activeSettings else AppSettings()

            R34BrowserTheme(
                accentTheme = themeSettings.accentTheme,
                pureAmoledBlack = themeSettings.pureAmoledBlack
            ) {
                if (loadedSettings == null) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(MaterialTheme.colorScheme.background),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(34.dp),
                            strokeWidth = 3.dp,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    return@R34BrowserTheme
                }

                val persistedSettings = loadedSettings!!
                LaunchedEffect(activeSettings.privacyScreen) {
                    if (activeSettings.privacyScreen) {
                        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
                    } else {
                        window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
                    }
                }

                LaunchedEffect(activeSettings.panicShakeEnabled) {
                    updateAccelerometerRegistration(activeSettings.panicShakeEnabled)
                }

                LaunchedEffect(persistedSettings.hasAnyLock, persistedSettings.biometricLock) {
                    if (!persistedSettings.hasAnyLock) {
                        isUnlocked = true
                        vaultViewModel.onVaultUnlocked(isDecoy = false)
                    } else if (!isUnlocked && persistedSettings.biometricLock && persistedSettings.customPin.isBlank() && !hasPromptedBiometric) {
                        hasPromptedBiometric = true
                        triggerBiometricAuth()
                    }
                }

                if (persistedSettings.hasAnyLock && !isUnlocked) {
                    VaultLockGate(
                        hasPin = persistedSettings.customPin.isNotBlank(),
                        hasBiometric = persistedSettings.biometricLock,
                        pinLockoutUntilMs = persistedSettings.pinLockoutUntilMs,
                        pinLockoutElapsedMs = persistedSettings.pinLockoutElapsedMs,
                        onSubmitPin = { entered ->
                            when (vaultViewModel.verifyVaultPin(entered, allowDecoy = true)) {
                                PinVerifyResult.MATCHED_REAL -> {
                                    isUnlocked = true
                                    vaultViewModel.onVaultUnlocked(isDecoy = false)
                                    PinVerifyResult.MATCHED_REAL
                                }
                                PinVerifyResult.MATCHED_DECOY -> {
                                    isUnlocked = true
                                    vaultViewModel.onVaultUnlocked(isDecoy = true)
                                    PinVerifyResult.MATCHED_DECOY
                                }
                                PinVerifyResult.LOCKED_OUT -> PinVerifyResult.LOCKED_OUT
                                PinVerifyResult.WRONG_PIN -> PinVerifyResult.WRONG_PIN
                            }
                        },
                        onBiometricClick = { triggerBiometricAuth() }
                    )
                } else {
                    R34BrowserRoot(
                        vaultViewModel = vaultViewModel,
                        viewModelFactory = viewModelFactory,
                        onRouteChanged = { activeRouteName = it }
                    )
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        updateAccelerometerRegistration(vaultViewModel.activeSettings.value.panicShakeEnabled)
        val elapsedSinceBg = if (backgroundedAtMs > 0L) SystemClock.elapsedRealtime() - backgroundedAtMs else 0L
        if (vaultViewModel.hasAnyLockConfigured() && backgroundedAtMs > 0L && elapsedSinceBg > 15_000L) {
            isUnlocked = false
            hasPromptedBiometric = false
            vaultViewModel.onVaultLocked()
        }
        backgroundedAtMs = 0L
    }

    override fun onPause() {
        super.onPause()
        updateAccelerometerRegistration(false)
    }

    override fun onStop() {
        super.onStop()
        if (vaultViewModel.hasAnyLockConfigured() && isUnlocked) {
            backgroundedAtMs = SystemClock.elapsedRealtime()
        }
    }

    override fun onSensorChanged(event: SensorEvent?) {
        if (event == null || !vaultViewModel.activeSettings.value.panicShakeEnabled) return
        val gx = event.values[0] / SensorManager.GRAVITY_EARTH
        val gy = event.values[1] / SensorManager.GRAVITY_EARTH
        val gz = event.values[2] / SensorManager.GRAVITY_EARTH
        val gForce = sqrt((gx * gx + gy * gy + gz * gz).toDouble())
        if (gForce > 2.75) {
            val now = System.currentTimeMillis()
            if (now - lastShakeTimestampMs < 650L) {
                shakeCount++
            } else {
                shakeCount = 1
            }
            lastShakeTimestampMs = now
            if (shakeCount >= 2) {
                shakeCount = 0
                if (vaultViewModel.hasAnyLockConfigured()) {
                    isUnlocked = false
                    hasPromptedBiometric = false
                    vaultViewModel.onVaultLocked()
                }
                moveTaskToBack(true)
            }
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        val navEnabled = vaultViewModel.activeSettings.value.volumeButtonNav
        val onMediaScreen = activeRouteName in setOf(Routes.VIEWER, Routes.REELS, Routes.DOUJIN_READER)
        if (navEnabled && onMediaScreen) {
            if (keyCode == KeyEvent.KEYCODE_VOLUME_DOWN) {
                vaultViewModel.emitVolumeKey(+1)
                return true
            }
            if (keyCode == KeyEvent.KEYCODE_VOLUME_UP) {
                vaultViewModel.emitVolumeKey(-1)
                return true
            }
        }
        return super.onKeyDown(keyCode, event)
    }

    private fun triggerBiometricAuth() {
        val manager = BiometricManager.from(this)
        val authenticators = BiometricManager.Authenticators.BIOMETRIC_WEAK or
            BiometricManager.Authenticators.DEVICE_CREDENTIAL

        if (manager.canAuthenticate(authenticators) != BiometricManager.BIOMETRIC_SUCCESS) {
            if (vaultViewModel.persistedSettings.value?.customPin.isNullOrBlank()) {
                isUnlocked = true
                vaultViewModel.onVaultUnlocked(isDecoy = false)
            }
            return
        }

        val executor = ContextCompat.getMainExecutor(this)
        val prompt = BiometricPrompt(
            this,
            executor,
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    isUnlocked = true
                    vaultViewModel.onVaultUnlocked(isDecoy = false)
                }
            }
        )
        val info = BiometricPrompt.PromptInfo.Builder()
            .setTitle("Unlock")
            .setSubtitle("Use your fingerprint or device credentials")
            .setAllowedAuthenticators(authenticators)
            .build()
        prompt.authenticate(info)
    }
}
