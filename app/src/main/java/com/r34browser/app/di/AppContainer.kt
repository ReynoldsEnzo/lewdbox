package com.r34browser.app.di

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import coil.annotation.ExperimentalCoilApi
import coil.imageLoader
import com.r34browser.app.data.api.DoujinApiClient
import com.r34browser.app.data.api.KemonoApiClient
import com.r34browser.app.data.api.NetworkConfig
import com.r34browser.app.data.api.RedGifsApiClient
import com.r34browser.app.data.api.RedditApiClient
import com.r34browser.app.data.api.Rule34ApiClient
import com.r34browser.app.data.api.WebViewHttpBridge
import com.r34browser.app.data.backup.BackupManager
import com.r34browser.app.data.download.MediaDownloader
import com.r34browser.app.data.local.AppDatabase
import com.r34browser.app.data.prefs.SettingsRepository
import com.r34browser.app.data.repository.BooruRepository
import com.r34browser.app.data.repository.DoujinRepository
import com.r34browser.app.data.repository.LibraryRepository
import com.r34browser.app.data.session.VaultSessionManager
import com.r34browser.app.data.update.AppUpdater
import com.r34browser.app.ui.AppEvents
import com.r34browser.app.ui.viewmodel.DoujinViewModel
import com.r34browser.app.ui.viewmodel.DownloadsViewModel
import com.r34browser.app.ui.viewmodel.ExploreViewModel
import com.r34browser.app.ui.viewmodel.LibraryViewModel
import com.r34browser.app.ui.viewmodel.ReelsViewModel
import com.r34browser.app.ui.viewmodel.SettingsViewModel
import com.r34browser.app.ui.viewmodel.VaultViewModel
import com.r34browser.app.ui.viewmodel.ViewerViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import okhttp3.OkHttpClient

/**
 * Manual dependency injection container owning all app singletons and providing
 * constructor-injected ViewModels via [viewModelFactory].
 */
@OptIn(ExperimentalCoilApi::class)
class AppContainer(appContext: Context) {
    private val context = appContext.applicationContext
    private val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    val okHttpClient: OkHttpClient = NetworkConfig.createOkHttpClient()
    private val rule34ApiClient = Rule34ApiClient(okHttpClient)
    private val redGifsApiClient = RedGifsApiClient(okHttpClient)
    private val redditApiClient = RedditApiClient(okHttpClient, redGifsApiClient)
    private val kemonoApiClient = KemonoApiClient(okHttpClient)
    private val webViewHttpBridge = WebViewHttpBridge(context)
    private val doujinApiClient = DoujinApiClient(okHttpClient, webViewHttpBridge)

    val database: AppDatabase = AppDatabase.getInstance(context)
    val settingsRepository: SettingsRepository = SettingsRepository(context)
    val mediaDownloader: MediaDownloader = MediaDownloader(context, okHttpClient)
    val backupManager: BackupManager = BackupManager(database, settingsRepository)
    val appUpdater: AppUpdater = AppUpdater(context, okHttpClient)

    val appEvents: AppEvents = AppEvents()
    val vaultSessionManager: VaultSessionManager = VaultSessionManager(
        settingsRepo = settingsRepository,
        applicationScope = applicationScope,
        onClearImageMemoryCache = { context.imageLoader.memoryCache?.clear() }
    )

    val booruRepository: BooruRepository = BooruRepository(
        rule34Api = rule34ApiClient,
        redGifsApi = redGifsApiClient,
        redditApi = redditApiClient,
        kemonoApi = kemonoApiClient
    )
    val libraryRepository: LibraryRepository = LibraryRepository(
        database = database,
        downloader = mediaDownloader,
        booruRepository = booruRepository
    )
    val doujinRepository: DoujinRepository = DoujinRepository(
        doujinApi = doujinApiClient,
        database = database,
        downloader = mediaDownloader,
        libraryRepository = libraryRepository
    )

    val viewModelFactory: ViewModelProvider.Factory = object : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T = when {
            modelClass.isAssignableFrom(VaultViewModel::class.java) -> VaultViewModel(
                vaultSession = vaultSessionManager,
                appEvents = appEvents,
                okHttpClient = okHttpClient
            ) as T

            modelClass.isAssignableFrom(ExploreViewModel::class.java) -> ExploreViewModel(
                booruRepository = booruRepository,
                libraryRepository = libraryRepository,
                settingsRepo = settingsRepository,
                vaultSession = vaultSessionManager,
                appEvents = appEvents,
                okHttpClient = okHttpClient
            ) as T

            modelClass.isAssignableFrom(ViewerViewModel::class.java) -> ViewerViewModel(
                booruRepository = booruRepository,
                libraryRepository = libraryRepository,
                settingsRepo = settingsRepository,
                vaultSession = vaultSessionManager,
                appEvents = appEvents,
                okHttpClient = okHttpClient
            ) as T

            modelClass.isAssignableFrom(ReelsViewModel::class.java) -> ReelsViewModel(
                booruRepository = booruRepository,
                libraryRepository = libraryRepository,
                vaultSession = vaultSessionManager,
                appEvents = appEvents,
                okHttpClient = okHttpClient
            ) as T

            modelClass.isAssignableFrom(DoujinViewModel::class.java) -> DoujinViewModel(
                doujinRepository = doujinRepository,
                libraryRepository = libraryRepository,
                settingsRepo = settingsRepository,
                vaultSession = vaultSessionManager,
                appEvents = appEvents
            ) as T

            modelClass.isAssignableFrom(LibraryViewModel::class.java) -> LibraryViewModel(
                libraryRepository = libraryRepository,
                doujinRepository = doujinRepository,
                vaultSession = vaultSessionManager,
                appEvents = appEvents
            ) as T

            modelClass.isAssignableFrom(DownloadsViewModel::class.java) -> DownloadsViewModel(
                libraryRepository = libraryRepository,
                doujinRepository = doujinRepository,
                vaultSession = vaultSessionManager,
                appEvents = appEvents
            ) as T

            modelClass.isAssignableFrom(SettingsViewModel::class.java) -> SettingsViewModel(
                appContext = context,
                settingsRepo = settingsRepository,
                booruRepository = booruRepository,
                libraryRepository = libraryRepository,
                doujinRepository = doujinRepository,
                backupManager = backupManager,
                appUpdater = appUpdater,
                vaultSession = vaultSessionManager,
                appEvents = appEvents,
                onClearCoilMemoryCache = { context.imageLoader.memoryCache?.clear() },
                onClearCoilDiskCache = { context.imageLoader.diskCache?.clear() }
            ) as T

            else -> throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
        }
    }
}
