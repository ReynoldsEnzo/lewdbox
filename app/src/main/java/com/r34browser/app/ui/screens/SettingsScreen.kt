package com.r34browser.app.ui.screens

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.r34browser.app.data.model.AccentTheme
import com.r34browser.app.data.model.AppReleaseUpdate
import com.r34browser.app.data.model.LayoutMode
import com.r34browser.app.data.model.StorageBreakdown
import com.r34browser.app.data.prefs.AppSettings
import com.r34browser.app.data.prefs.SettingsRepository
import com.r34browser.app.data.update.UpdateInstallState
import com.r34browser.app.ui.PinVerifyResult
import kotlinx.coroutines.launch
import java.io.File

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
    onVerifyCurrentPrimaryPin: suspend (String) -> PinVerifyResult,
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
    val scope = rememberCoroutineScope()

    var userIdInput by remember(settings.userId) { mutableStateOf(settings.userId) }
    var apiKeyInput by remember(settings.apiKey) { mutableStateOf(settings.apiKey) }
    var showR34ApiKey by remember { mutableStateOf(false) }
    var gelUserIdInput by remember(settings.gelbooruUserId) { mutableStateOf(settings.gelbooruUserId) }
    var gelApiKeyInput by remember(settings.gelbooruApiKey) { mutableStateOf(settings.gelbooruApiKey) }
    var showGelApiKey by remember { mutableStateOf(false) }
    var realPinInput by remember { mutableStateOf("") }
    var decoyPinInput by remember { mutableStateOf("") }
    var pendingPinConfirmAction by remember { mutableStateOf<Pair<String, () -> Unit>?>(null) }
    var pinValidationError by remember { mutableStateOf<String?>(null) }
    var smartPasteInput by remember { mutableStateOf("") }
    var blacklistInput by remember { mutableStateOf("") }
    var isTesting by remember { mutableStateOf(false) }
    var testStatus by remember { mutableStateOf<String?>(null) }

    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri -> if (uri != null) onExportBackup(uri) }

    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri -> if (uri != null) onImportBackup(uri) }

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

        // Section 1: Rule34 & Gelbooru API Keys (hidden in Decoy Safe Mode)
        if (!isDecoySafeMode) {
            item {
                SettingsCard(title = "Rule34 API Key (Free)", icon = Icons.Default.Key) {
                    Text(
                        text = "rule34.xxx requires a free account. Sign in first, then open Account → Options → bottom (API Access Credentials → Generate New Key & Save).",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = onOpenApiWebHelper, modifier = Modifier.weight(1f), shape = RoundedCornerShape(10.dp)) {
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
                        OutlinedButton(onClick = onOpenWebMode, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(10.dp)) {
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

                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = { onSaveApiCredentials(userIdInput, apiKeyInput) },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(10.dp)
                        ) { Text("Save") }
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
                    ) { Text("Save Gelbooru") }
                }
            }
        }

        // Section 2: Appearance
        item {
            SettingsCard(title = "Theme & Appearance", icon = Icons.Default.Palette) {
                Text("Accent Color", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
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
                        FilterChip(selected = settings.layoutMode == mode, onClick = { onSetLayoutMode(mode) }, label = { Text(mode.label) })
                    }
                }
                Text("Grid Columns", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(2, 3, 4).forEach { cols ->
                        FilterChip(selected = settings.gridColumns == cols, onClick = { onSetGridColumns(cols) }, label = { Text("$cols col.") })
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
                ToggleRow("Data Saver", "Load optimized sample image before full HD file", settings.dataSaver, onSetDataSaver)
                ToggleRow("Auto-Play Videos", "Automatically start videos when opened in the viewer", settings.autoPlayVideos, onSetAutoPlayVideos)
                ToggleRow("Mute Videos by Default", "Start videos muted when opened", settings.muteVideosByDefault, onSetMuteVideos)
                ToggleRow("Grid Auto Video Preview", "Silently preview visible videos directly in the Explore grid", settings.gridVideoPreview, onSetGridVideoPreview)
                if (settings.gridVideoPreview) {
                    ToggleRow("Video Preview on Wi-Fi Only", "Save mobile data by only auto-previewing on Wi-Fi", settings.gridVideoPreviewWifiOnly, onSetGridVideoPreviewWifiOnly)
                }
                ToggleRow("Volume Button Navigation (+ / −)", "Switch posts, Reels, or manga pages with hardware volume keys", settings.volumeButtonNav, onSetVolumeButtonNav)
                if (!isDecoySafeMode) {
                    ToggleRow("Show Web Mode", "Show or hide built-in web browser buttons across the app", settings.showWebMode, onSetShowWebMode)
                }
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
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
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
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        settings.blacklist.forEach { tag ->
                            InputChip(
                                selected = false,
                                onClick = { onRemoveBlacklistTag(tag) },
                                label = { Text("-$tag", fontSize = 12.sp) },
                                trailingIcon = { Icon(Icons.Default.Close, contentDescription = "Remove", modifier = Modifier.size(14.dp)) }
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
                    "Encrypted DNS (Cloudflare 1.1.1.1 DoH)",
                    "Bypasses ISP DNS blocks and TLS errors on nhentai, HentaiFox, IMHentai, etc.",
                    settings.useDohDns,
                    onSetUseDohDns
                )
                if (!isDecoySafeMode) {
                    ToggleRow("Biometric / Device Lock", "Require fingerprint or device unlock on app launch", settings.biometricLock, onSetBiometricLock)
                }
                ToggleRow("Privacy Screen (Recent Apps)", "Hide preview in recent apps switcher and block screenshots", settings.privacyScreen, onSetPrivacyScreen)
                ToggleRow("Private Downloads (.nomedia)", "Hide downloaded files from system Gallery (still visible in Downloads tab)", settings.hideFromGallery, onSetHideFromGallery)
                if (!isDecoySafeMode) {
                    ToggleRow("Discreet Launcher Icon (\"Notes\")", "Replace the home screen icon and name with \"Notes\"", settings.discreetIcon, onSetDiscreetIcon)
                }
                ToggleRow("Panic Shake Gesture", "Shake your phone firmly to immediately lock and hide the app", settings.panicShakeEnabled, onSetPanicShake)
                ToggleRow("Record Viewing History", "Keep a local list of recently viewed posts", settings.recordHistory, onSetRecordHistory)

                if (!isDecoySafeMode) {
                    pendingPinConfirmAction?.let { (actionLabel, action) ->
                        SettingsPinConfirmDialog(
                            actionLabel = actionLabel,
                            pinLockoutUntilMs = settings.pinLockoutUntilMs,
                            pinLockoutElapsedMs = settings.pinLockoutElapsedMs,
                            onVerifyCurrentPrimaryPin = onVerifyCurrentPrimaryPin,
                            onConfirmed = {
                                action()
                                pendingPinConfirmAction = null
                            },
                            onDismiss = { pendingPinConfirmAction = null }
                        )
                    }

                    Text("Double-PIN Vault (Optional)", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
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
                        ) { Text("Save PINs", fontSize = 12.sp) }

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
                            ) { Text("Disable Lock", fontSize = 12.sp) }
                        }
                    }
                }
            }
        }

        // Section 6: GitHub Release Self-Updater
        item {
            SettingsUpdateCard(
                availableUpdate = availableUpdate,
                updateInstallState = updateInstallState,
                onCheckGithubUpdate = onCheckGithubUpdate,
                onDownloadAndInstallUpdate = onDownloadAndInstallUpdate,
                onInstallReadyApk = onInstallReadyApk
            )
        }

        // Section 7: Community & Support
        item { SettingsCommunityCard() }

        // Section 8: Backup Export / Import (hidden in Decoy Safe Mode)
        if (!isDecoySafeMode) {
            item {
                SettingsCard(title = "Backup (Favorites & Collections)", icon = Icons.Default.Save) {
                    Text(
                        "Export your favorites, collections, manga progress, creators, saved searches, and blacklist to a JSON file so you never lose your data when switching devices.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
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

        // Section 9: Storage Manager & Cache
        item {
            SettingsStorageCard(
                storageBreakdown = storageBreakdown,
                isDecoySafeMode = isDecoySafeMode,
                onClearCache = onClearCache,
                onDeleteLargestDownloads = onDeleteLargestDownloads,
                onDeleteOldDownloads = onDeleteOldDownloads,
                onClearAllOfflineDoujins = onClearAllOfflineDoujins
            )
        }

        item { Spacer(Modifier.height(18.dp)) }
    }
}
