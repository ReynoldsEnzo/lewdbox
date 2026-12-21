package com.r34browser.app.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.r34browser.app.BuildConfig
import com.r34browser.app.data.model.AccentTheme
import com.r34browser.app.data.model.AppReleaseUpdate
import com.r34browser.app.data.model.LayoutMode
import com.r34browser.app.data.model.StorageBreakdown
import com.r34browser.app.data.model.SupportConfig
import com.r34browser.app.data.prefs.AppSettings
import com.r34browser.app.data.prefs.SettingsRepository
import com.r34browser.app.data.security.PinHasher
import com.r34browser.app.data.update.UpdateInstallState
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    settings: AppSettings,
    storageBreakdown: StorageBreakdown,
    isDecoySafeMode: Boolean = false,
    isImportingFavorites: Boolean,
    onSaveApiCredentials: (String, String) -> Unit,
    onSaveGelbooruCredentials: (String, String) -> Unit,
    onTestConnection: suspend (String, String) -> Result<Int>,
    onImportAccountFavorites: () -> Unit,
    onOpenApiWebHelper: () -> Unit,
    onOpenWebMode: () -> Unit,
    onAddBlacklistTag: (String) -> Unit,
    onRemoveBlacklistTag: (String) -> Unit,
    onSetGridColumns: (Int) -> Unit,
    onSetLayoutMode: (LayoutMode) -> Unit,
    onSetAccentTheme: (AccentTheme) -> Unit,
    onSetPureAmoledBlack: (Boolean) -> Unit,
    onSetDataSaver: (Boolean) -> Unit,
    onSetAutoPlayVideos: (Boolean) -> Unit,
    onSetMuteVideos: (Boolean) -> Unit,
    onSetGridVideoPreview: (Boolean) -> Unit,
    onSetGridVideoPreviewWifiOnly: (Boolean) -> Unit,
    onSetUseDohDns: (Boolean) -> Unit,
    onSetRecordHistory: (Boolean) -> Unit,
    onSetBiometricLock: (Boolean) -> Unit,
    onSetPrivacyScreen: (Boolean) -> Unit,
    onSetHideFromGallery: (Boolean) -> Unit,
    onSetDiscreetIcon: (Boolean) -> Unit,
    onSetShowWebMode: (Boolean) -> Unit,
    onSetVolumeButtonNav: (Boolean) -> Unit,
    onSetPanicShake: (Boolean) -> Unit,
    onSaveVaultPins: (String, String, Boolean) -> Unit,
    onRecordPinFailure: () -> Unit,
    onClearPinFailures: () -> Unit,
    availableUpdate: AppReleaseUpdate?,
    updateInstallState: UpdateInstallState,
    onCheckGithubUpdate: suspend () -> Result<AppReleaseUpdate>,
    onDownloadAndInstallUpdate: (AppReleaseUpdate, Context) -> Unit,
    onInstallReadyApk: (File, Context) -> Unit,
    onSetDefaultMinScore: (Int) -> Unit,
    onExportBackup: (Uri) -> Unit,
    onImportBackup: (Uri) -> Unit,
    onClearCache: () -> Unit,
    onDeleteLargestDownloads: () -> Unit,
    onDeleteOldDownloads: () -> Unit,
    onClearAllOfflineDoujins: () -> Unit
) {
    val context = LocalContext.current
    var userIdInput by remember(settings.userId) { mutableStateOf(settings.userId) }
    var apiKeyInput by remember(settings.apiKey) { mutableStateOf(settings.apiKey) }
    var showR34ApiKey by remember { mutableStateOf(false) }
    var gelUserIdInput by remember(settings.gelbooruUserId) { mutableStateOf(settings.gelbooruUserId) }
    var gelApiKeyInput by remember(settings.gelbooruApiKey) { mutableStateOf(settings.gelbooruApiKey) }
    var showGelApiKey by remember { mutableStateOf(false) }
    // Never pre-fill PIN inputs from stored PBKDF2 hashes
    var realPinInput by remember { mutableStateOf("") }
    var decoyPinInput by remember { mutableStateOf("") }
    // Require current PIN confirmation before modifying/disabling an existing PIN lock
    var pendingPinConfirmAction by remember { mutableStateOf<Pair<String, () -> Unit>?>(null) }
    var confirmCurrentPinInput by remember { mutableStateOf("") }
    var confirmPinError by remember { mutableStateOf(false) }
    var isVerifyingCurrentPin by remember { mutableStateOf(false) }
    var pinValidationError by remember { mutableStateOf<String?>(null) }
    var smartPasteInput by remember { mutableStateOf("") }
    var blacklistInput by remember { mutableStateOf("") }
    var isTesting by remember { mutableStateOf(false) }
    var testStatus by remember { mutableStateOf<String?>(null) }
    var isCheckingUpdate by remember { mutableStateOf(false) }
    var updateError by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) onExportBackup(uri)
    }

    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) onImportBackup(uri)
    }

    LazyColumn(
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        item {
            Text("Settings", style = MaterialTheme.typography.titleLarge)
            Text(
                "100% Free • Ad-Free • No Subscriptions",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary
            )
        }

        // Section 1: Rule34 API (hidden in Decoy Safe Mode)
        if (!isDecoySafeMode) {
            item {
                SettingsCard(title = "Rule34 API Key (Free)", icon = Icons.Default.Key) {
                Text(
                    text = "rule34.xxx requires a free account. Sign in first, then open Account → Options → bottom (API Access Credentials → Generate New Key & Save).",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = onOpenApiWebHelper,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Icon(Icons.Default.Key, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Auto-Detect", fontSize = 12.sp)
                    }
                    OutlinedButton(
                        onClick = {
                            runCatching {
                                context.startActivity(
                                    Intent(Intent.ACTION_VIEW, Uri.parse("https://rule34.xxx/index.php?page=account&s=login"))
                                )
                            }
                        },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Open Browser", fontSize = 12.sp, maxLines = 1)
                    }
                }
                if (settings.showWebMode) {
                    OutlinedButton(
                        onClick = onOpenWebMode,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Icon(Icons.Default.Language, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Web Mode", fontSize = 12.sp)
                    }
                }

                OutlinedTextField(
                    value = smartPasteInput,
                    onValueChange = { pasted ->
                        smartPasteInput = pasted
                        val parsed = SettingsRepository.parseCredentialsString(pasted)
                        if (parsed != null) {
                            userIdInput = parsed.first
                            apiKeyInput = parsed.second
                            smartPasteInput = ""
                            onSaveApiCredentials(parsed.first, parsed.second)
                            testStatus = "Credentials detected and saved!"
                        }
                    },
                    label = { Text("Quick paste (&api_key=...&user_id=...)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = userIdInput,
                    onValueChange = { userIdInput = it },
                    label = { Text("User ID") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = apiKeyInput,
                    onValueChange = { apiKeyInput = it },
                    label = { Text("API Key") },
                    visualTransformation = if (showR34ApiKey) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        IconButton(onClick = { showR34ApiKey = !showR34ApiKey }) {
                            Icon(
                                imageVector = if (showR34ApiKey) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                contentDescription = if (showR34ApiKey) "Hide API key" else "Show API key"
                            )
                        }
                    },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = { onSaveApiCredentials(userIdInput, apiKeyInput) },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text("Save")
                    }
                    OutlinedButton(
                        onClick = {
                            scope.launch {
                                isTesting = true
                                testStatus = null
                                val res = onTestConnection(userIdInput, apiKeyInput)
                                isTesting = false
                                testStatus = res.fold(
                                    onSuccess = { count -> "Connection successful ($count posts fetched)!" },
                                    onFailure = { err -> "Failed: ${err.message}" }
                                )
                            }
                        },
                        enabled = !isTesting,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        if (isTesting) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                        } else {
                            Text("Test API")
                        }
                    }
                }

                testStatus?.let { status ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.CheckCircle,
                            contentDescription = null,
                            tint = if (status.startsWith("Failed")) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = status,
                            style = MaterialTheme.typography.bodySmall,
                            color = if (status.startsWith("Failed")) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                        )
                    }
                }

                OutlinedButton(
                    onClick = onImportAccountFavorites,
                    enabled = !isImportingFavorites,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    if (isImportingFavorites) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.width(8.dp))
                        Text("Importing...")
                    } else {
                        Icon(Icons.Default.CloudDownload, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Import my rule34.xxx favorites", fontSize = 12.sp)
                    }
                }
            }
        }

        // Optional Gelbooru API Key section
            item {
                SettingsCard(title = "Gelbooru API Key (Optional)", icon = Icons.Default.Key) {
                    Text(
                        "RedGIFs, Reddit, Danbooru, Yande.re, Konachan, e621, and Xbooru work without an API key. If you use Gelbooru, enter your free key below.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                OutlinedTextField(
                    value = gelUserIdInput,
                    onValueChange = { gelUserIdInput = it },
                    label = { Text("Gelbooru User ID") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = gelApiKeyInput,
                    onValueChange = { gelApiKeyInput = it },
                    label = { Text("Gelbooru API Key") },
                    visualTransformation = if (showGelApiKey) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        IconButton(onClick = { showGelApiKey = !showGelApiKey }) {
                            Icon(
                                imageVector = if (showGelApiKey) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                contentDescription = if (showGelApiKey) "Hide Gelbooru API key" else "Show Gelbooru API key"
                            )
                        }
                    },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedButton(
                    onClick = { onSaveGelbooruCredentials(gelUserIdInput, gelApiKeyInput) },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text("Save Gelbooru")
                }
            }
        }
        }

        // Section 2: Appearance & AMOLED Theme
        item {
            SettingsCard(title = "Theme & Appearance", icon = Icons.Default.Palette) {
                Text("Accent Color", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    AccentTheme.entries.forEach { accent ->
                        FilterChip(
                            selected = settings.accentTheme == accent,
                            onClick = { onSetAccentTheme(accent) },
                            label = { Text(accent.label, fontSize = 12.sp) }
                        )
                    }
                }
                ToggleRow(
                    title = "Pure AMOLED Black (#000000)",
                    subtitle = "Turns off black pixels completely on OLED screens",
                    checked = settings.pureAmoledBlack,
                    onCheckedChange = onSetPureAmoledBlack
                )
            }
        }

        // Section 3: Display & Media
        item {
            SettingsCard(title = "Display & Media", icon = Icons.Default.Tune) {
                Text("Layout Mode", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    LayoutMode.entries.forEach { mode ->
                        FilterChip(
                            selected = settings.layoutMode == mode,
                            onClick = { onSetLayoutMode(mode) },
                            label = { Text(mode.label) }
                        )
                    }
                }

                Text("Grid Columns", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(2, 3, 4).forEach { cols ->
                        FilterChip(
                            selected = settings.gridColumns == cols,
                            onClick = { onSetGridColumns(cols) },
                            label = { Text("$cols col.") }
                        )
                    }
                }

                Text("Default Minimum Score", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(0, 20, 50, 100).forEach { score ->
                        FilterChip(
                            selected = settings.defaultMinScore == score,
                            onClick = { onSetDefaultMinScore(score) },
                            label = { Text(if (score == 0) "All" else "$score+") }
                        )
                    }
                }

                ToggleRow(
                    title = "Data Saver",
                    subtitle = "Load optimized sample image before full HD file",
                    checked = settings.dataSaver,
                    onCheckedChange = onSetDataSaver
                )
                ToggleRow(
                    title = "Auto-Play Videos",
                    subtitle = "Automatically start videos when opened in the viewer",
                    checked = settings.autoPlayVideos,
                    onCheckedChange = onSetAutoPlayVideos
                )
                ToggleRow(
                    title = "Mute Videos by Default",
                    subtitle = "Start videos muted when opened",
                    checked = settings.muteVideosByDefault,
                    onCheckedChange = onSetMuteVideos
                )
                ToggleRow(
                    title = "Grid Auto Video Preview",
                    subtitle = "Silently preview visible videos directly in the Explore grid",
                    checked = settings.gridVideoPreview,
                    onCheckedChange = onSetGridVideoPreview
                )
                if (settings.gridVideoPreview) {
                    ToggleRow(
                        title = "Video Preview on Wi-Fi Only",
                        subtitle = "Save mobile data by only auto-previewing on Wi-Fi",
                        checked = settings.gridVideoPreviewWifiOnly,
                        onCheckedChange = onSetGridVideoPreviewWifiOnly
                    )
                }
                ToggleRow(
                    title = "Volume Button Navigation (+ / −)",
                    subtitle = "Switch posts, Reels, or manga pages with hardware volume keys",
                    checked = settings.volumeButtonNav,
                    onCheckedChange = onSetVolumeButtonNav
                )
                ToggleRow(
                    title = "Show Web Mode",
                    subtitle = "Show or hide built-in web browser buttons across the app",
                    checked = settings.showWebMode,
                    onCheckedChange = onSetShowWebMode
                )
            }
        }

        // Section 4: Blacklist
        item {
            SettingsCard(title = "Tag Blacklist", icon = Icons.Default.Close) {
                Text(
                    "These tags are automatically hidden from searches unless explicitly searched.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = blacklistInput,
                        onValueChange = { blacklistInput = it },
                        placeholder = { Text("Add a tag to hide...") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(
                        onClick = {
                            if (blacklistInput.isNotBlank()) {
                                onAddBlacklistTag(blacklistInput.replace(" ", "_"))
                                blacklistInput = ""
                            }
                        }
                    ) {
                        Icon(Icons.Default.Add, contentDescription = "Add", tint = MaterialTheme.colorScheme.primary)
                    }
                }
                if (settings.blacklist.isNotEmpty()) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        settings.blacklist.forEach { tag ->
                            InputChip(
                                selected = false,
                                onClick = { onRemoveBlacklistTag(tag) },
                                label = { Text("-$tag", fontSize = 12.sp) },
                                trailingIcon = {
                                    Icon(Icons.Default.Close, contentDescription = "Remove", modifier = Modifier.size(14.dp))
                                }
                            )
                        }
                    }
                }
            }
        }

        // Section 5: Privacy & Security
        item {
            SettingsCard(title = "Privacy & Security", icon = Icons.Default.Lock) {
                ToggleRow(
                    title = "Encrypted DNS (Cloudflare 1.1.1.1 DoH)",
                    subtitle = "Bypasses ISP DNS blocks and TLS errors on nhentai, HentaiFox, IMHentai, etc.",
                    checked = settings.useDohDns,
                    onCheckedChange = onSetUseDohDns
                )
                if (!isDecoySafeMode) {
                    ToggleRow(
                        title = "Biometric / Device Lock",
                        subtitle = "Require fingerprint or device unlock on app launch",
                        checked = settings.biometricLock,
                        onCheckedChange = onSetBiometricLock
                    )
                }
                ToggleRow(
                    title = "Privacy Screen (Recent Apps)",
                    subtitle = "Hide preview in recent apps switcher and block screenshots",
                    checked = settings.privacyScreen,
                    onCheckedChange = onSetPrivacyScreen
                )
                ToggleRow(
                    title = "Private Downloads (.nomedia)",
                    subtitle = "Hide downloaded files from system Gallery (still visible in Downloads tab)",
                    checked = settings.hideFromGallery,
                    onCheckedChange = onSetHideFromGallery
                )
                ToggleRow(
                    title = "Discreet Launcher Icon (\"Notes\")",
                    subtitle = "Replace the home screen icon and name with \"Notes\"",
                    checked = settings.discreetIcon,
                    onCheckedChange = onSetDiscreetIcon
                )
                ToggleRow(
                    title = "Panic Shake Gesture",
                    subtitle = "Shake your phone firmly to immediately lock and hide the app",
                    checked = settings.panicShakeEnabled,
                    onCheckedChange = onSetPanicShake
                )
                ToggleRow(
                    title = "Record Viewing History",
                    subtitle = "Keep a local list of recently viewed posts",
                    checked = settings.recordHistory,
                    onCheckedChange = onSetRecordHistory
                )

                if (!isDecoySafeMode) {
                    pendingPinConfirmAction?.let { (actionLabel, action) ->
                        AlertDialog(
                            onDismissRequest = {
                                if (!isVerifyingCurrentPin) {
                                    pendingPinConfirmAction = null
                                    confirmCurrentPinInput = ""
                                    confirmPinError = false
                                }
                            },
                            title = { Text("Confirm Current PIN") },
                            text = {
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text(
                                        "Enter your current Primary PIN to $actionLabel.",
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                    OutlinedTextField(
                                        value = confirmCurrentPinInput,
                                        onValueChange = {
                                            if (it.length <= 8 && it.all(Char::isDigit)) {
                                                confirmCurrentPinInput = it
                                                confirmPinError = false
                                            }
                                        },
                                        label = { Text("Current Primary PIN") },
                                        visualTransformation = PasswordVisualTransformation(),
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                                        isError = confirmPinError,
                                        singleLine = true,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    if (confirmPinError) {
                                        Text("Incorrect PIN", color = MaterialTheme.colorScheme.error, fontSize = 12.sp)
                                    }
                                }
                            },
                            confirmButton = {
                                Button(
                                    enabled = !isVerifyingCurrentPin && confirmCurrentPinInput.isNotBlank(),
                                    onClick = {
                                        val candidate = confirmCurrentPinInput
                                        isVerifyingCurrentPin = true
                                        scope.launch {
                                            val valid = withContext(Dispatchers.Default) {
                                                PinHasher.verifyPin(candidate, settings.customPin)
                                            }
                                            isVerifyingCurrentPin = false
                                            if (valid) {
                                                onClearPinFailures()
                                                action()
                                                pendingPinConfirmAction = null
                                                confirmCurrentPinInput = ""
                                                confirmPinError = false
                                            } else {
                                                onRecordPinFailure()
                                                confirmPinError = true
                                                confirmCurrentPinInput = ""
                                            }
                                        }
                                    }
                                ) {
                                    Text(if (isVerifyingCurrentPin) "Verifying..." else "Confirm")
                                }
                            },
                            dismissButton = {
                                TextButton(
                                    enabled = !isVerifyingCurrentPin,
                                    onClick = {
                                        pendingPinConfirmAction = null
                                        confirmCurrentPinInput = ""
                                        confirmPinError = false
                                    }
                                ) { Text("Cancel") }
                            }
                        )
                    }

                    Text(
                        "Double-PIN Vault (Optional)",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        if (settings.customPin.isNotBlank()) {
                            "PIN lock is active (salted PBKDF2). Leave Decoy blank to keep your existing Decoy PIN."
                        } else {
                            "Set a primary PIN, plus an optional decoy PIN that opens an empty SFW (Safe) session."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = realPinInput,
                            onValueChange = {
                                if (it.length <= 8 && it.all(Char::isDigit)) {
                                    realPinInput = it
                                    pinValidationError = null
                                }
                            },
                            label = { Text(if (settings.customPin.isNotBlank()) "New Primary PIN" else "Primary PIN") },
                            visualTransformation = PasswordVisualTransformation(),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = decoyPinInput,
                            onValueChange = {
                                if (it.length <= 8 && it.all(Char::isDigit)) {
                                    decoyPinInput = it
                                    pinValidationError = null
                                }
                            },
                            label = { Text(if (settings.decoyPin.isNotBlank()) "New Decoy (keep)" else "Decoy PIN (Safe)") },
                            visualTransformation = PasswordVisualTransformation(),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    pinValidationError?.let { err ->
                        Text(err, color = MaterialTheme.colorScheme.error, fontSize = 12.sp)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(
                            onClick = {
                                if (realPinInput.isNotBlank()) {
                                    if (decoyPinInput.isNotBlank() && decoyPinInput == realPinInput) {
                                        pinValidationError = "Primary PIN and Decoy PIN must be different."
                                        return@OutlinedButton
                                    }
                                    val newReal = realPinInput
                                    val newDecoy = decoyPinInput
                                    val keepDecoy = settings.decoyPin.isNotBlank() && newDecoy.isBlank()
                                    val applySave = {
                                        onSaveVaultPins(newReal, newDecoy, keepDecoy)
                                        realPinInput = ""
                                        decoyPinInput = ""
                                        pinValidationError = null
                                    }
                                    if (settings.customPin.isNotBlank()) {
                                        pendingPinConfirmAction = "update your vault PINs" to applySave
                                    } else {
                                        applySave()
                                    }
                                }
                            },
                            enabled = realPinInput.isNotBlank(),
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Text("Save PINs", fontSize = 12.sp)
                        }
                        if (settings.customPin.isNotBlank()) {
                            OutlinedButton(
                                onClick = {
                                    pendingPinConfirmAction = "disable the PIN lock" to {
                                        onSaveVaultPins("", "", false)
                                        realPinInput = ""
                                        decoyPinInput = ""
                                    }
                                },
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Text("Disable Lock", fontSize = 12.sp)
                            }
                        }
                    }
                }
            }
        }

        // GitHub Release In-App Self-Updater card (streaming download + SHA-256 + native APK installer)
        item {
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

        // Community, Feedback & Crypto Support card
        item {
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
                            runCatching {
                                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(SupportConfig.BUG_REPORT_URL)))
                            }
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
                            runCatching {
                                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(SupportConfig.FEATURE_REQUEST_URL)))
                            }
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
                        runCatching {
                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(SupportConfig.GITHUB_REPO_URL)))
                        }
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
                            clipboard?.setPrimaryClip(
                                ClipData.newPlainText("${wallet.symbol} (${wallet.network})", wallet.address)
                            )
                            copiedWalletAddress = wallet.address
                            Toast.makeText(
                                context,
                                "${wallet.symbol} address copied",
                                Toast.LENGTH_SHORT
                            ).show()
                            scope.launch {
                                delay(2500)
                                if (copiedWalletAddress == wallet.address) {
                                    copiedWalletAddress = null
                                }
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

        // Section 6: Backup Export / Import (hidden in Decoy Safe Mode)
        if (!isDecoySafeMode) {
        item {
            SettingsCard(title = "Backup (Favorites & Collections)", icon = Icons.Default.Save) {
                Text(
                    "Export your favorites, collections, manga progress, creators, saved searches, and blacklist to a JSON file so you never lose your data when switching devices.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = { exportLauncher.launch("lewdbox_backup.json") },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Icon(Icons.Default.FileUpload, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Export", fontSize = 12.sp)
                    }
                    OutlinedButton(
                        onClick = { importLauncher.launch(arrayOf("application/json", "text/plain", "*/*")) },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Icon(Icons.Default.FileDownload, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Import", fontSize = 12.sp)
                    }
                }
            }
        }
        }

        // Section 7: Advanced Storage Manager & Cache
        item {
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

                // Segmented storage breakdown bar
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
                        Spacer(
                            Modifier
                                .weight(cacheFrac)
                                .height(8.dp)
                                .background(MaterialTheme.colorScheme.primary, RoundedCornerShape(4.dp))
                        )
                    }
                    if (storageBreakdown.publicDownloadsBytes > 0L) {
                        Spacer(
                            Modifier
                                .weight(pubFrac)
                                .height(8.dp)
                                .background(MaterialTheme.colorScheme.secondary, RoundedCornerShape(4.dp))
                        )
                    }
                    if (storageBreakdown.privateDownloadsBytes > 0L) {
                        Spacer(
                            Modifier
                                .weight(privFrac)
                                .height(8.dp)
                                .background(MaterialTheme.colorScheme.tertiary, RoundedCornerShape(4.dp))
                        )
                    }
                    if (storageBreakdown.doujinsBytes > 0L) {
                        Spacer(
                            Modifier
                                .weight(doujinFrac)
                                .height(8.dp)
                                .background(MaterialTheme.colorScheme.error.copy(alpha = 0.8f), RoundedCornerShape(4.dp))
                        )
                    }
                }

                StorageStatRow("Media & Thumbnail Cache", formatFileSize(storageBreakdown.cacheBytes), MaterialTheme.colorScheme.primary)
                StorageStatRow(
                    "Public Gallery (${storageBreakdown.publicDownloadsCount} files)",
                    formatFileSize(storageBreakdown.publicDownloadsBytes),
                    MaterialTheme.colorScheme.secondary
                )
                StorageStatRow(
                    "Private Vault .nomedia (${storageBreakdown.privateDownloadsCount} files)",
                    formatFileSize(storageBreakdown.privateDownloadsBytes),
                    MaterialTheme.colorScheme.tertiary
                )
                StorageStatRow(
                    "Offline Manga (${storageBreakdown.doujinsCount} chapters)",
                    formatFileSize(storageBreakdown.doujinsBytes),
                    MaterialTheme.colorScheme.error
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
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
                            onClick = {
                                confirmCleanupAction = "delete the 10 largest downloaded files" to onDeleteLargestDownloads
                            },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp)
                        ) {
                            Text("Del. 10 Largest", fontSize = 11.sp, maxLines = 1)
                        }
                    }
                }
                if (!isDecoySafeMode) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                confirmCleanupAction = "delete downloads older than 30 days" to onDeleteOldDownloads
                            },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp)
                        ) {
                            Text("Clean > 30d", fontSize = 11.sp, maxLines = 1)
                        }
                        OutlinedButton(
                            onClick = {
                                confirmCleanupAction = "delete all offline manga chapters" to onClearAllOfflineDoujins
                            },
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

        item { Spacer(Modifier.height(18.dp)) }
    }
}

@Composable
private fun SettingsCard(
    title: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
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
private fun ToggleRow(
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
    dotColor: androidx.compose.ui.graphics.Color
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Spacer(
                modifier = Modifier
                    .size(8.dp)
                    .background(dotColor, RoundedCornerShape(4.dp))
            )
            Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Text(value, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
    }
}

private fun formatFileSize(bytes: Long): String {
    if (bytes < 1024L) return "$bytes B"
    val kb = bytes / 1024.0
    if (kb < 1024.0) return "%.1f KB".format(kb)
    val mb = kb / 1024.0
    return "%.1f MB".format(mb)
}
