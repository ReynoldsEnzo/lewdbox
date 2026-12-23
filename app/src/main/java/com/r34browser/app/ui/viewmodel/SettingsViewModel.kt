package com.r34browser.app.ui.viewmodel

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.r34browser.app.BuildConfig
import com.r34browser.app.data.api.DohDns
import com.r34browser.app.data.backup.BackupManager
import com.r34browser.app.data.model.AccentTheme
import com.r34browser.app.data.model.AppReleaseUpdate
import com.r34browser.app.data.model.BooruSource
import com.r34browser.app.data.model.LayoutMode
import com.r34browser.app.data.model.StorageBreakdown
import com.r34browser.app.data.prefs.AppSettings
import com.r34browser.app.data.prefs.SettingsRepository
import com.r34browser.app.data.repository.BooruRepository
import com.r34browser.app.data.repository.DoujinRepository
import com.r34browser.app.data.repository.LibraryRepository
import com.r34browser.app.data.security.SecretCipherException
import com.r34browser.app.data.session.VaultSessionManager
import com.r34browser.app.data.update.AppUpdater
import com.r34browser.app.data.update.InstallLaunchOutcome
import com.r34browser.app.data.update.UpdateInstallState
import com.r34browser.app.ui.AppEvents
import com.r34browser.app.ui.PinVerifyResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Owns Settings mutations (with strict Decoy Safe Mode ephemeral isolation),
 * API credentials, PIN management, backup import/export, storage/cache cleanup,
 * discreet launcher icon toggling, and the GitHub self-updater.
 */
class SettingsViewModel(
    private val appContext: Context,
    private val settingsRepo: SettingsRepository,
    private val booruRepository: BooruRepository,
    private val libraryRepository: LibraryRepository,
    private val doujinRepository: DoujinRepository,
    private val backupManager: BackupManager,
    private val appUpdater: AppUpdater,
    private val vaultSession: VaultSessionManager,
    private val appEvents: AppEvents,
    private val onClearCoilMemoryCache: () -> Unit,
    private val onClearCoilDiskCache: () -> Unit
) : ViewModel() {

    val settings: StateFlow<AppSettings> = vaultSession.effectiveSettings
    val isDecoySafeMode: StateFlow<Boolean> = vaultSession.isDecoySafeMode
    val isImportingFavorites: StateFlow<Boolean> = libraryRepository.isImportingFavorites

    private val _cacheSizeBytes = MutableStateFlow(0L)

    private val _availableUpdate = MutableStateFlow<AppReleaseUpdate?>(null)
    val availableUpdate: StateFlow<AppReleaseUpdate?> = _availableUpdate.asStateFlow()

    private val _updateInstallState = MutableStateFlow<UpdateInstallState>(UpdateInstallState.Idle)
    val updateInstallState: StateFlow<UpdateInstallState> = _updateInstallState.asStateFlow()

    val storageBreakdown: StateFlow<StorageBreakdown> = combine(
        _cacheSizeBytes,
        libraryRepository.observeDownloadedMedia(),
        doujinRepository.observeDownloadedDoujins()
    ) { cacheBytes, mediaList, doujinList ->
        val publicFiles = mediaList.filterNot { it.isPrivate }
        val privateFiles = mediaList.filter { it.isPrivate }
        StorageBreakdown(
            cacheBytes = cacheBytes,
            publicDownloadsBytes = publicFiles.sumOf { it.fileSizeBytes.coerceAtLeast(0L) },
            publicDownloadsCount = publicFiles.size,
            privateDownloadsBytes = privateFiles.sumOf { it.fileSizeBytes.coerceAtLeast(0L) },
            privateDownloadsCount = privateFiles.size,
            doujinsBytes = doujinList.sumOf { it.totalSizeBytes.coerceAtLeast(0L) },
            doujinsCount = doujinList.size
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), StorageBreakdown())

    init {
        viewModelScope.launch {
            vaultSession.sessionBootstrapEvents.collect { isDecoy ->
                if (isDecoy) {
                    _cacheSizeBytes.value = 0L
                } else {
                    refreshCacheSize()
                    appUpdater.checkForUpdate(BuildConfig.VERSION_NAME).onSuccess { info ->
                        _availableUpdate.value = info
                        if (info.isNewer) {
                            appEvents.showMessage("Update ${info.tagName} available! Open Settings → App Updates.")
                        }
                    }
                }
            }
        }
    }

    // ==================== CREDENTIALS & IMPORT ====================

    fun saveApiCredentials(userId: String, apiKey: String, reloadAfter: Boolean = true) {
        if (isDecoySafeMode.value) return
        viewModelScope.launch {
            try {
                settingsRepo.setApiCredentials(userId, apiKey)
                appEvents.showMessage("Rule34 credentials saved")
                if (reloadAfter) appEvents.requestExploreReload()
            } catch (e: SecretCipherException) {
                appEvents.showMessage("Unable to encrypt Rule34 API key securely: ${e.message}")
            }
        }
    }

    fun saveGelbooruCredentials(userId: String, apiKey: String) {
        if (isDecoySafeMode.value) return
        viewModelScope.launch {
            try {
                settingsRepo.setGelbooruCredentials(userId, apiKey)
                appEvents.showMessage("Gelbooru credentials saved")
                if (vaultSession.currentPersistedSettings().activeBooru == BooruSource.GELBOORU) {
                    appEvents.requestExploreReload()
                }
            } catch (e: SecretCipherException) {
                appEvents.showMessage("Unable to encrypt Gelbooru API key securely: ${e.message}")
            }
        }
    }

    suspend fun testApiConnection(userId: String, apiKey: String): Result<Int> =
        booruRepository.testRule34Connection(userId, apiKey)

    fun importRule34AccountFavorites() {
        if (isDecoySafeMode.value) return
        val persisted = vaultSession.persistedSettings.value ?: return
        val uid = persisted.userId.trim()
        if (uid.isBlank() || persisted.apiKey.isBlank()) {
            appEvents.showMessage("Configure your User ID and API key in Settings first.")
            return
        }
        if (isImportingFavorites.value) return
        viewModelScope.launch {
            appEvents.showMessage("Importing favorites from account #$uid...")
            val res = libraryRepository.importRule34AccountFavorites(uid, persisted.apiKey)
            res.onSuccess { count ->
                appEvents.showMessage(
                    if (count > 0) "Imported $count favorite(s) from rule34.xxx!"
                    else "No public favorites found on account #$uid."
                )
            }.onFailure { err ->
                appEvents.showMessage("Favorites import error: ${err.message}")
            }
        }
    }

    // ==================== PREFERENCES ====================

    fun addBlacklistTag(tag: String) {
        val clean = tag.trim().lowercase().removePrefix("-")
        if (clean.isBlank()) return
        if (isDecoySafeMode.value) {
            vaultSession.updateDecoySettings { cur ->
                if (cur.blacklist.any { it.equals(clean, ignoreCase = true) }) cur
                else cur.copy(blacklist = cur.blacklist + clean)
            }
            appEvents.showMessage("Added \"$clean\" to blacklist")
            appEvents.requestExploreReload()
            return
        }
        viewModelScope.launch {
            settingsRepo.addBlacklistTag(clean)
            appEvents.showMessage("Added \"$clean\" to blacklist")
            appEvents.requestExploreReload()
        }
    }

    fun removeBlacklistTag(tag: String) {
        if (isDecoySafeMode.value) {
            vaultSession.updateDecoySettings { cur ->
                cur.copy(blacklist = cur.blacklist.filterNot { it.equals(tag, ignoreCase = true) })
            }
            appEvents.requestExploreReload()
            return
        }
        viewModelScope.launch {
            settingsRepo.removeBlacklistTag(tag)
            appEvents.requestExploreReload()
        }
    }

    fun setGridColumns(cols: Int) {
        if (isDecoySafeMode.value) {
            vaultSession.updateDecoySettings { it.copy(gridColumns = cols.coerceIn(2, 4)) }
            return
        }
        viewModelScope.launch { settingsRepo.setGridColumns(cols) }
    }

    fun setLayoutMode(mode: LayoutMode) {
        if (isDecoySafeMode.value) {
            vaultSession.updateDecoySettings { it.copy(layoutMode = mode) }
            return
        }
        viewModelScope.launch { settingsRepo.setLayoutMode(mode) }
    }

    fun setAccentTheme(theme: AccentTheme) {
        if (isDecoySafeMode.value) {
            vaultSession.updateDecoySettings { it.copy(accentTheme = theme) }
            return
        }
        viewModelScope.launch { settingsRepo.setAccentTheme(theme) }
    }

    fun setPureAmoledBlack(enabled: Boolean) {
        if (isDecoySafeMode.value) {
            vaultSession.updateDecoySettings { it.copy(pureAmoledBlack = enabled) }
            return
        }
        viewModelScope.launch { settingsRepo.setPureAmoledBlack(enabled) }
    }

    fun setDataSaver(enabled: Boolean) {
        if (isDecoySafeMode.value) {
            vaultSession.updateDecoySettings { it.copy(dataSaver = enabled) }
            return
        }
        viewModelScope.launch { settingsRepo.setDataSaver(enabled) }
    }

    fun setAutoPlayVideos(enabled: Boolean) {
        if (isDecoySafeMode.value) {
            vaultSession.updateDecoySettings { it.copy(autoPlayVideos = enabled) }
            return
        }
        viewModelScope.launch { settingsRepo.setAutoPlayVideos(enabled) }
    }

    fun setMuteVideosByDefault(enabled: Boolean) {
        if (isDecoySafeMode.value) {
            vaultSession.updateDecoySettings { it.copy(muteVideosByDefault = enabled) }
            return
        }
        viewModelScope.launch { settingsRepo.setMuteVideosByDefault(enabled) }
    }

    fun setGridVideoPreview(enabled: Boolean) {
        if (isDecoySafeMode.value) {
            vaultSession.updateDecoySettings { it.copy(gridVideoPreview = enabled) }
            return
        }
        viewModelScope.launch { settingsRepo.setGridVideoPreview(enabled) }
    }

    fun setGridVideoPreviewWifiOnly(enabled: Boolean) {
        if (isDecoySafeMode.value) {
            vaultSession.updateDecoySettings { it.copy(gridVideoPreviewWifiOnly = enabled) }
            return
        }
        viewModelScope.launch { settingsRepo.setGridVideoPreviewWifiOnly(enabled) }
    }

    fun setUseDohDns(enabled: Boolean) {
        viewModelScope.launch {
            DohDns.enabled = enabled
            DohDns.clearCache()
            if (isDecoySafeMode.value) {
                vaultSession.updateDecoySettings { it.copy(useDohDns = enabled) }
            } else {
                settingsRepo.setUseDohDns(enabled)
            }
            appEvents.showMessage(
                if (enabled) "Encrypted DNS (Cloudflare 1.1.1.1 DoH) enabled" else "Switched back to System DNS"
            )
        }
    }

    fun setRecordHistory(enabled: Boolean) {
        if (isDecoySafeMode.value) {
            vaultSession.updateDecoySettings { it.copy(recordHistory = enabled) }
            return
        }
        viewModelScope.launch { settingsRepo.setRecordHistory(enabled) }
    }

    fun setBiometricLock(enabled: Boolean) {
        if (isDecoySafeMode.value) return
        viewModelScope.launch { settingsRepo.setBiometricLock(enabled) }
    }

    fun setPrivacyScreen(enabled: Boolean) {
        if (isDecoySafeMode.value) {
            vaultSession.updateDecoySettings { it.copy(privacyScreen = enabled) }
            return
        }
        viewModelScope.launch { settingsRepo.setPrivacyScreen(enabled) }
    }

    fun setHideFromGallery(enabled: Boolean) {
        if (isDecoySafeMode.value) {
            vaultSession.updateDecoySettings { it.copy(hideFromGallery = enabled) }
            return
        }
        viewModelScope.launch { settingsRepo.setHideFromGallery(enabled) }
    }

    fun setShowWebMode(enabled: Boolean) {
        if (isDecoySafeMode.value) return
        viewModelScope.launch { settingsRepo.setShowWebMode(enabled) }
    }

    fun setVolumeButtonNav(enabled: Boolean) {
        if (isDecoySafeMode.value) {
            vaultSession.updateDecoySettings { it.copy(volumeButtonNav = enabled) }
            return
        }
        viewModelScope.launch { settingsRepo.setVolumeButtonNav(enabled) }
    }

    fun setPanicShakeEnabled(enabled: Boolean) {
        if (isDecoySafeMode.value) {
            vaultSession.updateDecoySettings { it.copy(panicShakeEnabled = enabled) }
            return
        }
        viewModelScope.launch { settingsRepo.setPanicShakeEnabled(enabled) }
    }

    fun setDefaultMinScore(score: Int) {
        if (isDecoySafeMode.value) {
            vaultSession.updateDecoySettings { it.copy(defaultMinScore = score.coerceAtLeast(0)) }
            appEvents.requestExploreReload()
            return
        }
        viewModelScope.launch {
            settingsRepo.setDefaultMinScore(score)
            appEvents.requestExploreReload()
        }
    }

    fun setDiscreetIcon(enabled: Boolean) {
        if (isDecoySafeMode.value) return
        viewModelScope.launch {
            settingsRepo.setDiscreetIcon(enabled)
            val pm = appContext.packageManager
            val defaultAlias = ComponentName(appContext.packageName, "com.r34browser.app.DefaultLauncherAlias")
            val discreetAlias = ComponentName(appContext.packageName, "com.r34browser.app.DiscreetLauncherAlias")
            pm.setComponentEnabledSetting(
                if (enabled) discreetAlias else defaultAlias,
                PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
                PackageManager.DONT_KILL_APP
            )
            pm.setComponentEnabledSetting(
                if (enabled) defaultAlias else discreetAlias,
                PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                PackageManager.DONT_KILL_APP
            )
            appEvents.showMessage(
                if (enabled) "Discreet \"Notes\" icon enabled (launcher may take 2-3s to refresh)"
                else "Restored \"LewdBox\" icon"
            )
        }
    }

    // ==================== VAULT PINS ====================

    suspend fun verifyCurrentPrimaryPin(candidate: String): PinVerifyResult =
        vaultSession.verifyVaultPin(candidate, allowDecoy = false)

    fun setVaultPins(realPin: String, decoyPin: String, keepExistingDecoyIfBlank: Boolean = false) {
        if (isDecoySafeMode.value) return
        viewModelScope.launch {
            try {
                settingsRepo.setVaultPins(realPin, decoyPin, keepExistingDecoyIfBlank)
                settingsRepo.clearPinFailures()
                appEvents.showMessage(if (realPin.isBlank()) "PIN lock disabled" else "PIN codes saved")
            } catch (e: IllegalArgumentException) {
                appEvents.showMessage(e.message ?: "Invalid PIN configuration")
            }
        }
    }

    // ==================== BACKUP ====================

    fun exportBackupToUri(uri: Uri) {
        if (isDecoySafeMode.value) return
        viewModelScope.launch {
            runCatching {
                val jsonString = backupManager.exportToJson()
                withContext(Dispatchers.IO) {
                    appContext.contentResolver.openOutputStream(uri)?.use { out ->
                        out.write(jsonString.toByteArray(Charsets.UTF_8))
                    } ?: error("Unable to write to file")
                }
            }.onSuccess {
                appEvents.showMessage("Backup exported successfully!")
            }.onFailure { err ->
                appEvents.showMessage("Export error: ${err.message}")
            }
        }
    }

    fun importBackupFromUri(uri: Uri) {
        if (isDecoySafeMode.value) return
        viewModelScope.launch {
            runCatching {
                val content = withContext(Dispatchers.IO) {
                    appContext.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
                        ?: error("Unable to read file")
                }
                backupManager.importFromJson(content).getOrThrow()
            }.onSuccess { summary ->
                appEvents.showMessage(summary)
                appEvents.requestExploreReload()
            }.onFailure { err ->
                appEvents.showMessage("Import error: ${err.message}")
            }
        }
    }

    // ==================== STORAGE & CACHE ====================

    fun refreshCacheSize() {
        if (isDecoySafeMode.value) {
            _cacheSizeBytes.value = 0L
            return
        }
        viewModelScope.launch(Dispatchers.IO) {
            val dirs = listOf(
                File(appContext.cacheDir, "coil_media_cache"),
                File(appContext.cacheDir, "comic_hd_cache"),
                File(appContext.cacheDir, "shared_media"),
                File(appContext.cacheDir, "updates")
            )
            val bytes = dirs.sumOf { dir ->
                if (dir.exists()) dir.walkTopDown().filter { it.isFile }.sumOf { it.length() } else 0L
            }
            _cacheSizeBytes.value = bytes
        }
    }

    fun clearMediaCache() {
        if (isDecoySafeMode.value) {
            runCatching { onClearCoilMemoryCache() }
            _cacheSizeBytes.value = 0L
            appEvents.showMessage("Media cache cleared")
            return
        }
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                onClearCoilMemoryCache()
                onClearCoilDiskCache()
                File(appContext.cacheDir, "comic_hd_cache").deleteRecursively()
                File(appContext.cacheDir, "shared_media").deleteRecursively()
                File(appContext.cacheDir, "updates").deleteRecursively()
            }
            refreshCacheSize()
            appEvents.showMessage("Media cache cleared")
        }
    }

    fun deleteLargestDownloads(limit: Int = 10) {
        if (isDecoySafeMode.value) return
        viewModelScope.launch {
            val (count, freed) = libraryRepository.deleteLargestDownloads(limit)
            if (count == 0) {
                appEvents.showMessage("No downloaded files to delete")
            } else {
                appEvents.showMessage("Deleted $count largest file(s) (${freed / (1024 * 1024)} MB freed)")
            }
        }
    }

    fun deleteOldDownloads(olderThanDays: Int = 30) {
        if (isDecoySafeMode.value) return
        viewModelScope.launch {
            val count = libraryRepository.deleteOldDownloads(olderThanDays)
            if (count == 0) {
                appEvents.showMessage("No downloads older than $olderThanDays days")
            } else {
                appEvents.showMessage("Cleaned up $count file(s) older than $olderThanDays days")
            }
        }
    }

    fun clearAllOfflineDoujins() {
        if (isDecoySafeMode.value) return
        viewModelScope.launch {
            val count = doujinRepository.clearAllOfflineDoujins()
            if (count == 0) {
                appEvents.showMessage("No offline manga to delete")
            } else {
                appEvents.showMessage("Deleted $count offline manga(s)")
            }
        }
    }

    // ==================== GITHUB SELF-UPDATER ====================

    suspend fun checkForGithubUpdate(): Result<AppReleaseUpdate> {
        val res = appUpdater.checkForUpdate(BuildConfig.VERSION_NAME)
        res.onSuccess { info ->
            _availableUpdate.value = info
            if (info.isNewer && _updateInstallState.value is UpdateInstallState.Error) {
                _updateInstallState.value = UpdateInstallState.Idle
            }
        }
        return res
    }

    fun downloadAndInstallUpdate(update: AppReleaseUpdate) {
        if (_updateInstallState.value is UpdateInstallState.Downloading ||
            _updateInstallState.value is UpdateInstallState.Verifying
        ) return
        viewModelScope.launch {
            val res = appUpdater.downloadAndVerifyUpdate(update) { st ->
                _updateInstallState.value = st
            }
            res.onSuccess { (apkFile, shaVerified) ->
                when (appUpdater.launchApkInstaller(appContext, apkFile)) {
                    InstallLaunchOutcome.LAUNCHED -> appEvents.showMessage(
                        if (shaVerified) "SHA-256 verified ✓ Launching installer..."
                        else "Launching Android installer..."
                    )
                    InstallLaunchOutcome.NEEDS_PERMISSION -> appEvents.showMessage(
                        "Enable 'Allow from this source', then tap Install Now."
                    )
                }
            }.onFailure { err ->
                appEvents.showMessage(err.message ?: "Update download error")
            }
        }
    }

    fun launchReadyUpdateInstall(apkFile: File) {
        if (!apkFile.exists()) {
            _updateInstallState.value = UpdateInstallState.Idle
            appEvents.showMessage("Cached APK expired — tap Download & Install again.")
            return
        }
        val outcome = appUpdater.launchApkInstaller(appContext, apkFile)
        if (outcome == InstallLaunchOutcome.NEEDS_PERMISSION) {
            appEvents.showMessage("Enable 'Allow from this source', then return and tap Install Now.")
        }
    }
}
