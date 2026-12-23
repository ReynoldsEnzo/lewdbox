package com.r34browser.app.ui.components

import android.os.SystemClock
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.r34browser.app.data.security.PinLockoutPolicy
import com.r34browser.app.ui.PinVerifyResult
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun VaultLockGate(
    hasPin: Boolean,
    hasBiometric: Boolean,
    pinLockoutUntilMs: Long,
    pinLockoutElapsedMs: Long,
    onSubmitPin: suspend (String) -> PinVerifyResult,
    onBiometricClick: () -> Unit
) {
    val scope = rememberCoroutineScope()
    var pinInput by remember { mutableStateOf("") }
    var wrongPin by remember { mutableStateOf(false) }
    var isVerifying by remember { mutableStateOf(false) }

    fun remainingLockoutSeconds(): Int = PinLockoutPolicy.remainingLockoutSeconds(
        lockoutUntilWallMs = pinLockoutUntilMs,
        lockoutUntilElapsedMs = pinLockoutElapsedMs,
        nowWallMs = System.currentTimeMillis(),
        nowElapsedMs = SystemClock.elapsedRealtime()
    )

    var lockoutSecondsLeft by remember(pinLockoutUntilMs, pinLockoutElapsedMs) {
        mutableIntStateOf(remainingLockoutSeconds())
    }

    LaunchedEffect(pinLockoutUntilMs, pinLockoutElapsedMs) {
        while (true) {
            val rem = remainingLockoutSeconds()
            lockoutSecondsLeft = rem
            if (rem <= 0) break
            delay(500L)
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(28.dp)
        ) {
            Icon(
                imageVector = if (hasPin) Icons.Default.Lock else Icons.Default.Fingerprint,
                contentDescription = "Locked",
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(62.dp)
            )
            Text("App Locked", style = MaterialTheme.typography.titleLarge)

            if (hasPin) {
                OutlinedTextField(
                    value = pinInput,
                    onValueChange = {
                        if (it.length <= 8 && it.all(Char::isDigit)) {
                            pinInput = it
                            wrongPin = false
                        }
                    },
                    enabled = lockoutSecondsLeft == 0 && !isVerifying,
                    label = { Text("PIN Code") },
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    isError = wrongPin,
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth(0.75f)
                )
                if (lockoutSecondsLeft > 0) {
                    Text(
                        "Too many failed attempts. Wait ${lockoutSecondsLeft}s.",
                        color = MaterialTheme.colorScheme.error,
                        fontSize = 12.sp
                    )
                } else if (wrongPin) {
                    Text("Incorrect PIN", color = MaterialTheme.colorScheme.error, fontSize = 12.sp)
                }
                Button(
                    onClick = {
                        if (lockoutSecondsLeft > 0 || isVerifying || pinInput.isBlank()) return@Button
                        val candidate = pinInput
                        isVerifying = true
                        scope.launch {
                            val result = onSubmitPin(candidate)
                            isVerifying = false
                            when (result) {
                                PinVerifyResult.MATCHED_REAL, PinVerifyResult.MATCHED_DECOY -> Unit
                                PinVerifyResult.WRONG_PIN -> {
                                    wrongPin = true
                                    pinInput = ""
                                }
                                PinVerifyResult.LOCKED_OUT -> {
                                    lockoutSecondsLeft = remainingLockoutSeconds()
                                    pinInput = ""
                                }
                            }
                        }
                    },
                    enabled = lockoutSecondsLeft == 0 && !isVerifying && pinInput.isNotBlank(),
                    modifier = Modifier.fillMaxWidth(0.75f),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    if (isVerifying) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                    } else {
                        Text("Unlock")
                    }
                }
            }

            if (hasBiometric) {
                Spacer(Modifier.height(4.dp))
                OutlinedButton(
                    onClick = onBiometricClick,
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(Icons.Default.Fingerprint, contentDescription = null, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Biometric Unlock")
                }
            }
        }
    }
}
