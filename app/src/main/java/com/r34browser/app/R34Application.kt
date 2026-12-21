package com.r34browser.app

import android.app.Application
import android.os.Build
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.decode.GifDecoder
import coil.decode.ImageDecoderDecoder
import coil.decode.VideoFrameDecoder
import coil.disk.DiskCache
import coil.memory.MemoryCache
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
import com.r34browser.app.data.update.AppUpdater
import okhttp3.OkHttpClient

class R34Application : Application(), ImageLoaderFactory {

    lateinit var okHttpClient: OkHttpClient
        private set
    lateinit var apiClient: Rule34ApiClient
        private set
    lateinit var redGifsApiClient: RedGifsApiClient
        private set
    lateinit var redditApiClient: RedditApiClient
        private set
    lateinit var kemonoApiClient: KemonoApiClient
        private set
    lateinit var webViewHttpBridge: WebViewHttpBridge
        private set
    lateinit var doujinApiClient: DoujinApiClient
        private set
    lateinit var database: AppDatabase
        private set
    lateinit var settingsRepository: SettingsRepository
        private set
    lateinit var mediaDownloader: MediaDownloader
        private set
    lateinit var backupManager: BackupManager
        private set
    lateinit var appUpdater: AppUpdater
        private set

    override fun onCreate() {
        super.onCreate()
        okHttpClient = NetworkConfig.createOkHttpClient()
        apiClient = Rule34ApiClient(okHttpClient)
        redGifsApiClient = RedGifsApiClient(okHttpClient)
        redditApiClient = RedditApiClient(okHttpClient, redGifsApiClient)
        kemonoApiClient = KemonoApiClient(okHttpClient)
        webViewHttpBridge = WebViewHttpBridge(this)
        doujinApiClient = DoujinApiClient(okHttpClient, webViewHttpBridge)
        database = AppDatabase.getInstance(this)
        settingsRepository = SettingsRepository(this)
        mediaDownloader = MediaDownloader(this, okHttpClient)
        backupManager = BackupManager(database.appDao(), settingsRepository)
        appUpdater = AppUpdater(this, okHttpClient)
    }

    override fun newImageLoader(): ImageLoader {
        return ImageLoader.Builder(this)
            .okHttpClient(okHttpClient)
            .components {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    add(ImageDecoderDecoder.Factory())
                } else {
                    add(GifDecoder.Factory())
                }
                add(VideoFrameDecoder.Factory())
            }
            .memoryCache {
                MemoryCache.Builder(this)
                    .maxSizePercent(0.25)
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(cacheDir.resolve("coil_media_cache"))
                    .maxSizeBytes(300L * 1024L * 1024L)
                    .build()
            }
            .crossfade(200)
            .build()
    }
}
