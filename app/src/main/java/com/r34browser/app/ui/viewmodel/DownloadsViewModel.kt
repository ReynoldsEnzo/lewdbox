package com.r34browser.app.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.r34browser.app.data.local.DownloadedDoujinEntity
import com.r34browser.app.data.local.DownloadedMediaEntity
import com.r34browser.app.data.model.DownloadTaskProgress
import com.r34browser.app.data.prefs.AppSettings
import com.r34browser.app.data.repository.DoujinRepository
import com.r34browser.app.data.repository.LibraryRepository
import com.r34browser.app.data.session.VaultSessionManager
import com.r34browser.app.ui.AppEvents
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * Owns the offline Downloads tab: indexed Gallery/private files, offline manga chapters,
 * active download progress banner, rescanning, and offline manga deletion.
 */
class DownloadsViewModel(
    private val libraryRepository: LibraryRepository,
    private val doujinRepository: DoujinRepository,
    private val vaultSession: VaultSessionManager,
    private val appEvents: AppEvents
) : ViewModel() {

    val settings: StateFlow<AppSettings> = vaultSession.effectiveSettings
    val isDecoySafeMode: StateFlow<Boolean> = vaultSession.isDecoySafeMode

    val downloadedMedia: StateFlow<List<DownloadedMediaEntity>> = libraryRepository.observeDownloadedMedia()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val downloadedDoujins: StateFlow<List<DownloadedDoujinEntity>> = doujinRepository.observeDownloadedDoujins()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val activeDownloadTasks: StateFlow<List<DownloadTaskProgress>> = libraryRepository.activeDownloadTasksFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    init {
        viewModelScope.launch {
            vaultSession.sessionBootstrapEvents.collect { isDecoy ->
                if (!isDecoy) {
                    syncExistingDownloads()
                }
            }
        }
    }

    fun syncExistingDownloads() {
        if (isDecoySafeMode.value) return
        viewModelScope.launch { libraryRepository.syncExistingDownloads() }
    }

    fun deleteOfflineDoujin(entity: DownloadedDoujinEntity) {
        if (isDecoySafeMode.value) return
        viewModelScope.launch {
            doujinRepository.deleteOfflineDoujin(entity)
            appEvents.showMessage("Deleted offline manga")
        }
    }
}
