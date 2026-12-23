package com.r34browser.app.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.SystemClock
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.r34browser.app.BuildConfig
import com.r34browser.app.data.model.AppReleaseUpdate
import com.r34browser.app.data.model.StorageBreakdown
import com.r34browser.app.data.model.SupportConfig
import com.r34browser.app.data.security.PinLockoutPolicy
import com.r34browser.app.data.update.UpdateInstallState
import com.r34browser.app.ui.PinVerifyResult
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File

@Composable
internal fun SettingsPinConfirmDialog(
    actionLabel: String,
    pinLockoutUntilMs: Long,
    pinLockoutElapsedMs: Long,
    onVerifyCurrentPrimaryPin: suspend (String) -> PinVerifyResult,
    onConfirmed: () -> Unit,
    onDismiss: () -> Unit
) {
    val scope = rememberCoroutineScope()
    var pinInput by remember { mutableStateOf("") }
    var pinError by remember { mutableStateOf(false) }
    var isVerifying by remember { mutableStateOf(false) }

    fun remainingConfirmLockoutSec(): Int = PinLockoutPolicy.remainingLockoutSeconds(
        lockoutUntilWallMs = pinLockoutUntilMs,
        lockoutUntilElapsedMs = pinLockoutElapsedMs,
        nowWallMs = System.currentTimeMillis(),
        nowElapsedMs = SystemClock.elapsedRealtime()
    )

    var confirmLockoutSecondsLeft by remember(pinLockoutUntilMs, pinLockoutElapsedMs) {
        mutableIntStateOf(remainingConfirmLockoutSec())
    }
    LaunchedEffect(pinLockoutUntilMs, pinLockoutElapsedMs) {
        while (true) {
            val rem = remainingConfirmLockoutSec()
            confirmLockoutSecondsLeft = rem
            if (rem <= 0) break
            delay(500L)
        }
    }

    AlertDialog(
        onDismissRequest = { if (!isVerifying) onDismiss() },
        title = { Text("Confirm Current PIN") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "Enter your current Primary PIN to $actionLabel.",
                    style = MaterialTheme.typography.bodySmall
                )
                OutlinedTextField(
                    value = pinInput,
                    onValueChange = {
                        if (it.length <= 8 && it.all(Char::isDigit)) {
                            pinInput = it
                            pinError = false
                        }
                    },
                    enabled = confirmLockoutSecondsLeft == 0 && !isVerifying,
                    label = { Text("Current Primary PIN") },
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    isError = pinError,
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                if (confirmLockoutSecondsLeft > 0) {
                    Text(
                        "Too many failed attempts. Wait ${confirmLockoutSecondsLeft}s.",
                        color = MaterialTheme.colorScheme.error,
                        fontSize = 12.sp
                    )
                } else if (pinError) {
                    Text("Incorrect PIN", color = MaterialTheme.colorScheme.error, fontSize = 12.sp)
                }
            }
        },
        confirmButton = {
            Button(
                enabled = confirmLockoutSecondsLeft == 0 && !isVerifying && pinInput.isNotBlank(),
                onClick = {
                    if (confirmLockoutSecondsLeft > 0 || isVerifying || pinInput.isBlank()) return@Button
                    val candidate = pinInput
                    isVerifying = true
                    scope.launch {
                        val result = onVerifyCurrentPrimaryPin(candidate)
                        isVerifying = false
                        when (result) {
                            PinVerifyResult.MATCHED_REAL -> onConfirmed()
                            PinVerifyResult.LOCKED_OUT -> {
                                confirmLockoutSecondsLeft = remainingConfirmLockoutSec()
                                pinError = false
                                pinInput = ""
                            }
                            PinVerifyResult.WRONG_PIN, PinVerifyResult.MATCHED_DECOY -> {
                                pinError = true
                                pinInput = ""
                            }
                        }
                    }
                }
            ) {
                Text(if (isVerifying) "Verifying..." else "Confirm")
            }
        },
        dismissButton = {
            TextButton(enabled = !isVerifying, onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
internal fun SettingsUpdateCard(
    availableUpdate: AppReleaseUpdate?,
    updateInstallState: UpdateInstallState,
    onCheckGithubUpdate: suspend () -> Result<AppReleaseUpdate>,
    onDownloadAndInstallUpdate: (AppReleaseUpdate, Context) -> Unit,
    onInstallReadyApk: (File, Context) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var isCheckingUpdate by remember { mutableStateOf(false) }
    var updateError by remember { mutableStateOf<String?>(null) }

    SettingsCard(title = "App Updates (GitHub)", icon = Icons.Default.SystemUpdate) {
        Text(
            text = "Installed version: v${BuildConfig.VERSION_NAME}",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.primary
        )
        Button(
            onClick = {
                scope.launch {
                    isCheckingUpdate = true
                    updateError = null
                    val res = onCheckGithubUpdate()
                    isCheckingUpdate = false
                    res.onFailure { err -> updateError = err.message }
                }
            },
            enabled = !isCheckingUpdate &&
                updateInstallState !is UpdateInstallState.Downloading &&
                updateInstallState !is UpdateInstallState.Verifying,
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(10.dp)
        ) {
            if (isCheckingUpdate) {
                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                Spacer(Modifier.width(8.dp))
                Text("Checking...")
            } else {
                Text("Check for Updates on GitHub")
            }
        }
        updateError?.let { err ->
            Text("Error: $err", color = MaterialTheme.colorScheme.error, fontSize = 12.sp)
        }
        availableUpdate?.let { info ->
            if (info.isNewer) {
                Text(
                    text = "New version available: ${info.tagName}!",
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp
                )
                if (info.notes.isNotBlank()) {
                    Text(
                        text = info.notes.trim(),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 4,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                when (val st = updateInstallState) {
                    is UpdateInstallState.Downloading -> {
                        val pct = (st.progress * 100).toInt()
                        val sizeLabel = if (st.totalBytes > 0L) {
                            "${formatFileSize(st.downloadedBytes)} / ${formatFileSize(st.totalBytes)}"
                        } else {
                            formatFileSize(st.downloadedBytes)
                        }
                        Text(
                            text = "Downloading ${info.tagName}... $pct% ($sizeLabel)",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.primary
                        )
                        LinearProgressIndicator(
                            progress = { st.progress.coerceIn(0f, 1f) },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    is UpdateInstallState.Verifying -> {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                            Text("Verifying SHA-256 checksum...", fontSize = 12.sp, color = MaterialTheme.colorScheme.secondary)
                        }
                    }

                    is UpdateInstallState.ReadyToInstall -> {
                        Text(
                            text = if (st.sha256Verified) "SHA-256 integrity verified ✓" else "APK downloaded and ready to install",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.secondary,
                            fontWeight = FontWeight.SemiBold
                        )
                        Button(
                            onClick = { onInstallReadyApk(st.apkFile, context) },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Icon(Icons.Default.SystemUpdate, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Install ${info.tagName} Now")
                        }
                    }

                    is UpdateInstallState.Error -> {
                        Text("Update failed: ${st.message}", color = MaterialTheme.colorScheme.error, fontSize = 12.sp)
                        Button(
                            onClick = { onDownloadAndInstallUpdate(info, context) },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Text("Retry Download & Install ${info.tagName}")
                        }
                    }

                    UpdateInstallState.Idle -> {
                        Button(
                            onClick = { onDownloadAndInstallUpdate(info, context) },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Icon(Icons.Default.FileDownload, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Download & Install ${info.tagName}")
                        }
                    }
                }

                if (info.htmlUrl.isNotBlank()) {
                    OutlinedButton(
                        onClick = {
                            runCatching {
                                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(info.htmlUrl)))
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("View Release Notes on GitHub", fontSize = 12.sp)
                    }
                }
            } else {
                Text(
                    text = "You are already on the latest version (${info.tagName})!",
                    color = MaterialTheme.colorScheme.secondary,
                    fontSize = 12.sp
                )
            }
        }
    }
}

@Composable
internal fun SettingsCommunityCard() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var copiedWalletAddress by remember { mutableStateOf<String?>(null) }

    SettingsCard(title = "Community & Support", icon = Icons.Default.Favorite) {
        Text(
            "Found a bug or have an idea for a new source or feature? Open an issue directly on GitHub.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedButton(
                onClick = {
                    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(SupportConfig.BUG_REPORT_URL))) }
                },
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(10.dp),
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp)
            ) {
                Icon(Icons.Default.BugReport, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Report Bug", fontSize = 12.sp, maxLines = 1)
            }
            OutlinedButton(
                onClick = {
                    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(SupportConfig.FEATURE_REQUEST_URL))) }
                },
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(10.dp),
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp)
            ) {
                Icon(Icons.Default.Lightbulb, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Feature Idea", fontSize = 12.sp, maxLines = 1)
            }
        }
        OutlinedButton(
            onClick = {
                runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(SupportConfig.GITHUB_REPO_URL))) }
            },
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(10.dp)
        ) {
            Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text("GitHub Repository", fontSize = 12.sp)
        }

        if (SupportConfig.DONATION_WALLETS.isNotEmpty()) {
            Spacer(Modifier.height(4.dp))
            Text(
                "Support Development (Crypto Donations)",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary
            )
            Text(
                "LewdBox is 100% free and ad-free. Tap any wallet below to copy the address.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            SupportConfig.DONATION_WALLETS.forEach { wallet ->
                val isCopied = copiedWalletAddress == wallet.address
                val copyAction = {
                    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                    clipboard?.setPrimaryClip(ClipData.newPlainText("${wallet.symbol} (${wallet.network})", wallet.address))
                    copiedWalletAddress = wallet.address
                    Toast.makeText(context, "${wallet.symbol} address copied", Toast.LENGTH_SHORT).show()
                    scope.launch {
                        delay(2500)
                        if (copiedWalletAddress == wallet.address) copiedWalletAddress = null
                    }
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
                            shape = RoundedCornerShape(10.dp)
                        )
                        .clickable { copyAction() }
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "${wallet.symbol} · ${wallet.network}",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = wallet.address,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Icon(
                        imageVector = if (isCopied) Icons.Default.Check else Icons.Default.ContentCopy,
                        contentDescription = if (isCopied) "Copied" else "Copy address",
                        tint = if (isCopied) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

@Composable
internal fun SettingsStorageCard(
    storageBreakdown: StorageBreakdown,
    isDecoySafeMode: Boolean,
    onClearCache: () -> Unit,
    onDeleteLargestDownloads: () -> Unit,
    onDeleteOldDownloads: () -> Unit,
    onClearAllOfflineDoujins: () -> Unit
) {
    var confirmCleanupAction by remember { mutableStateOf<Pair<String, () -> Unit>?>(null) }

    confirmCleanupAction?.let { (label, action) ->
        AlertDialog(
            onDismissRequest = { confirmCleanupAction = null },
            title = { Text("Confirm Cleanup") },
            text = { Text("Are you sure you want to $label? This cannot be undone.") },
            confirmButton = {
                Button(
                    onClick = {
                        action()
                        confirmCleanupAction = null
                    }
                ) { Text("Delete") }
            },
            dismissButton = {
                TextButton(onClick = { confirmCleanupAction = null }) { Text("Cancel") }
            }
        )
    }

    SettingsCard(title = "Storage Manager & Cache", icon = Icons.Default.DeleteSweep) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text("Total App Storage", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
            Text(
                text = formatFileSize(storageBreakdown.totalBytes),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )
        }

        val total = storageBreakdown.totalBytes.coerceAtLeast(1L).toFloat()
        val cacheFrac = (storageBreakdown.cacheBytes / total).coerceAtLeast(0.02f)
        val pubFrac = (storageBreakdown.publicDownloadsBytes / total).coerceAtLeast(if (storageBreakdown.publicDownloadsBytes > 0) 0.02f else 0f)
        val privFrac = (storageBreakdown.privateDownloadsBytes / total).coerceAtLeast(if (storageBreakdown.privateDownloadsBytes > 0) 0.02f else 0f)
        val doujinFrac = (storageBreakdown.doujinsBytes / total).coerceAtLeast(if (storageBreakdown.doujinsBytes > 0) 0.02f else 0f)

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(8.dp)
                .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(4.dp)),
            horizontalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            if (storageBreakdown.cacheBytes > 0L) {
                Spacer(Modifier.weight(cacheFrac).height(8.dp).background(MaterialTheme.colorScheme.primary, RoundedCornerShape(4.dp)))
            }
            if (storageBreakdown.publicDownloadsBytes > 0L) {
                Spacer(Modifier.weight(pubFrac).height(8.dp).background(MaterialTheme.colorScheme.secondary, RoundedCornerShape(4.dp)))
            }
            if (storageBreakdown.privateDownloadsBytes > 0L) {
                Spacer(Modifier.weight(privFrac).height(8.dp).background(MaterialTheme.colorScheme.tertiary, RoundedCornerShape(4.dp)))
            }
            if (storageBreakdown.doujinsBytes > 0L) {
                Spacer(Modifier.weight(doujinFrac).height(8.dp).background(MaterialTheme.colorScheme.error.copy(alpha = 0.8f), RoundedCornerShape(4.dp)))
            }
        }

        StorageStatRow("Media & Thumbnail Cache", formatFileSize(storageBreakdown.cacheBytes), MaterialTheme.colorScheme.primary)
        StorageStatRow(
            "Public Gallery (${storageBreakdown.publicDownloadsCount} files)",
            formatFileSize(storageBreakdown.publicDownloadsBytes),
            MaterialTheme.colorScheme.secondary
        )
        StorageStatRow(
            "Private Downloads .nomedia (${storageBreakdown.privateDownloadsCount} files)",
            formatFileSize(storageBreakdown.privateDownloadsBytes),
            MaterialTheme.colorScheme.tertiary
        )
        StorageStatRow(
            "Offline Manga (${storageBreakdown.doujinsCount} chapters)",
            formatFileSize(storageBreakdown.doujinsBytes),
            MaterialTheme.colorScheme.error
        )

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
                onClick = onClearCache,
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(10.dp),
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp)
            ) {
                Text("Clear Cache", fontSize = 11.sp, maxLines = 1)
            }
            if (!isDecoySafeMode) {
                OutlinedButton(
                    onClick = { confirmCleanupAction = "delete the 10 largest downloaded files" to onDeleteLargestDownloads },
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp)
                ) {
                    Text("Del. 10 Largest", fontSize = 11.sp, maxLines = 1)
                }
            }
        }
        if (!isDecoySafeMode) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = { confirmCleanupAction = "delete downloads older than 30 days" to onDeleteOldDownloads },
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp)
                ) {
                    Text("Clean > 30d", fontSize = 11.sp, maxLines = 1)
                }
                OutlinedButton(
                    onClick = { confirmCleanupAction = "delete all offline manga chapters" to onClearAllOfflineDoujins },
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp)
                ) {
                    Text("Clear Manga", fontSize = 11.sp, maxLines = 1)
                }
            }
        }
    }
}

@Composable
internal fun SettingsCard(
    title: String,
    icon: ImageVector,
    content: @Composable () -> Unit
) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.7f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            }
            content()
        }
    }
}

@Composable
internal fun ToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun StorageStatRow(
    label: String,
    value: String,
    dotColor: Color
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Spacer(modifier = Modifier.size(8.dp).background(dotColor, RoundedCornerShape(4.dp)))
            Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Text(value, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
    }
}

internal fun formatFileSize(bytes: Long): String {
    if (bytes < 1024L) return "$bytes B"
    val kb = bytes / 1024.0
    if (kb < 1024.0) return "%.1f KB".format(kb)
    val mb = kb / 1024.0
    if (mb < 1024.0) return "%.1f MB".format(mb)
    return "%.2f GB".format(mb / 1024.0)
}
