package com.r34browser.app.ui.screens

import android.content.Intent
import android.net.Uri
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.r34browser.app.BuildConfig
import com.r34browser.app.data.model.AccentTheme
import com.r34browser.app.data.model.AppReleaseUpdate
import com.r34browser.app.data.model.LayoutMode
import com.r34browser.app.data.prefs.AppSettings
import com.r34browser.app.data.prefs.SettingsRepository
import kotlinx.coroutines.launch

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    settings: AppSettings,
    cacheSizeBytes: Long,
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
    onSetRecordHistory: (Boolean) -> Unit,
    onSetBiometricLock: (Boolean) -> Unit,
    onSetPrivacyScreen: (Boolean) -> Unit,
    onSetHideFromGallery: (Boolean) -> Unit,
    onSetDiscreetIcon: (Boolean) -> Unit,
    onSetShowWebMode: (Boolean) -> Unit,
    onSetVolumeButtonNav: (Boolean) -> Unit,
    onSetPanicShake: (Boolean) -> Unit,
    onSaveVaultPins: (String, String) -> Unit,
    onCheckGithubUpdate: suspend () -> Result<AppReleaseUpdate>,
    onSetDefaultMinScore: (Int) -> Unit,
    onExportBackup: (Uri) -> Unit,
    onImportBackup: (Uri) -> Unit,
    onClearCache: () -> Unit
) {
    val context = LocalContext.current
    var userIdInput by remember(settings.userId) { mutableStateOf(settings.userId) }
    var apiKeyInput by remember(settings.apiKey) { mutableStateOf(settings.apiKey) }
    var gelUserIdInput by remember(settings.gelbooruUserId) { mutableStateOf(settings.gelbooruUserId) }
    var gelApiKeyInput by remember(settings.gelbooruApiKey) { mutableStateOf(settings.gelbooruApiKey) }
    var realPinInput by remember(settings.customPin) { mutableStateOf(settings.customPin) }
    var decoyPinInput by remember(settings.decoyPin) { mutableStateOf(settings.decoyPin) }
    var smartPasteInput by remember { mutableStateOf("") }
    var blacklistInput by remember { mutableStateOf("") }
    var isTesting by remember { mutableStateOf(false) }
    var testStatus by remember { mutableStateOf<String?>(null) }
    var isCheckingUpdate by remember { mutableStateOf(false) }
    var updateInfo by remember { mutableStateOf<AppReleaseUpdate?>(null) }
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

        // Section 1: Rule34 API
        item {
            SettingsCard(title = "Rule34 API Key (Free)", icon = Icons.Default.Key) {
                Text(
                    text = "rule34.xxx requires a free User ID + API Key (found at the bottom of Account → Options). Auto-detect them in 1 tap or paste them below.",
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
                    if (settings.showWebMode) {
                        OutlinedButton(
                            onClick = onOpenWebMode,
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Icon(Icons.Default.Language, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Web Mode", fontSize = 12.sp)
                        }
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
                    "RedGIFs, Reddit, Danbooru, Yande.re, e621, Realbooru, and Paheal work without an API key. If you use Gelbooru, enter your free key below.",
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
                    title = "Biometric / Device Lock",
                    subtitle = "Require fingerprint or device unlock on app launch",
                    checked = settings.biometricLock,
                    onCheckedChange = onSetBiometricLock
                )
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

                Text(
                    "Double-PIN Vault (Optional)",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    "Set a primary PIN, plus an optional decoy PIN that opens an empty SFW (Safe) session.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = realPinInput,
                        onValueChange = { if (it.length <= 8 && it.all(Char::isDigit)) realPinInput = it },
                        label = { Text("Primary PIN") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = decoyPinInput,
                        onValueChange = { if (it.length <= 8 && it.all(Char::isDigit)) decoyPinInput = it },
                        label = { Text("Decoy PIN (Safe)") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                OutlinedButton(
                    onClick = { onSaveVaultPins(realPinInput, decoyPinInput) },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text(if (realPinInput.isBlank()) "Disable PIN Lock" else "Save PIN Codes")
                }
            }
        }

        // GitHub Release Auto-Updater card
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
                            res.onSuccess { info -> updateInfo = info }
                                .onFailure { err -> updateError = err.message }
                        }
                    },
                    enabled = !isCheckingUpdate,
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
                updateInfo?.let { info ->
                    if (info.isNewer) {
                        Text(
                            text = "New version available: ${info.tagName}!",
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp
                        )
                        OutlinedButton(
                            onClick = {
                                val target = info.apkDownloadUrl ?: info.htmlUrl
                                if (target.isNotBlank()) {
                                    runCatching {
                                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(target)))
                                    }
                                }
                            },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Text("Download ${info.tagName} (APK)")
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

        // Section 6: Backup Export / Import
        item {
            SettingsCard(title = "Backup (Favorites & Collections)", icon = Icons.Default.Save) {
                Text(
                    "Export your favorites, collections, saved searches, and blacklist to a JSON file so you never lose your data when switching devices.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = { exportLauncher.launch("r34browser_backup.json") },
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

        // Section 7: Cache & Storage
        item {
            SettingsCard(title = "Storage & Cache", icon = Icons.Default.DeleteSweep) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column {
                        Text("Thumbnails & media cache", style = MaterialTheme.typography.bodyMedium)
                        Text(
                            text = formatFileSize(cacheSizeBytes),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    OutlinedButton(onClick = onClearCache) {
                        Text("Clear Cache")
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

private fun formatFileSize(bytes: Long): String {
    if (bytes < 1024L) return "$bytes B"
    val kb = bytes / 1024.0
    if (kb < 1024.0) return "%.1f KB".format(kb)
    val mb = kb / 1024.0
    return "%.1f MB".format(mb)
}
