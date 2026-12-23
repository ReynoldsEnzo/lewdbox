package com.r34browser.app

import android.content.Context
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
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
import com.r34browser.app.data.model.AccentTheme
import com.r34browser.app.data.model.BooruSource
import com.r34browser.app.data.model.Post
import com.r34browser.app.data.prefs.SettingsRepository
import com.r34browser.app.data.repository.BooruRepository
import com.r34browser.app.data.repository.DoujinRepository
import com.r34browser.app.data.repository.LibraryRepository
import com.r34browser.app.data.session.VaultSessionManager
import com.r34browser.app.data.update.AppUpdater
import com.r34browser.app.ui.AppEvents
import com.r34browser.app.ui.viewmodel.ExploreViewModel
import com.r34browser.app.ui.viewmodel.SettingsViewModel
import com.r34browser.app.ui.viewmodel.ViewerViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.UUID
import java.util.concurrent.atomic.AtomicInteger

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ViewModelAndRepositoryTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private lateinit var context: Context
    private lateinit var appScope: CoroutineScope
    private lateinit var server: MockWebServer
    private lateinit var okHttpClient: OkHttpClient
    private lateinit var database: AppDatabase
    private lateinit var settingsRepo: SettingsRepository
    private lateinit var booruRepository: BooruRepository
    private lateinit var libraryRepository: LibraryRepository
    private lateinit var doujinRepository: DoujinRepository
    private lateinit var vaultSession: VaultSessionManager
    private lateinit var appEvents: AppEvents
    private val imageCacheClears = AtomicInteger(0)

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        context = ApplicationProvider.getApplicationContext()
        appScope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        server = MockWebServer()
        server.start()

        val baseClient = NetworkConfig.createOkHttpClient { null }
        okHttpClient = baseClient.newBuilder()
            .addInterceptor { chain ->
                val orig = chain.request()
                val redirected = orig.url.newBuilder()
                    .scheme(server.url("/").scheme)
                    .host(server.hostName)
                    .port(server.port)
                    .build()
                chain.proceed(
                    orig.newBuilder()
                        .url(redirected)
                        .header("X-Original-Host", orig.url.host)
                        .build()
                )
            }
            .build()

        database = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()

        val dataStore = PreferenceDataStoreFactory.create(scope = appScope) {
            tempFolder.newFile("settings_${UUID.randomUUID()}.preferences_pb")
        }
        settingsRepo = SettingsRepository(context, dataStoreOverride = dataStore)

        val rule34 = Rule34ApiClient(okHttpClient)
        val redGifs = RedGifsApiClient(okHttpClient)
        val reddit = RedditApiClient(okHttpClient, redGifs)
        val kemono = KemonoApiClient(okHttpClient)
        val doujinApi = DoujinApiClient(okHttpClient, WebViewHttpBridge(context))
        val downloader = MediaDownloader(context, okHttpClient)

        booruRepository = BooruRepository(rule34, redGifs, reddit, kemono)
        libraryRepository = LibraryRepository(database, downloader, booruRepository)
        doujinRepository = DoujinRepository(doujinApi, database, downloader, libraryRepository)
        appEvents = AppEvents()
        vaultSession = VaultSessionManager(
            settingsRepo = settingsRepo,
            applicationScope = appScope,
            onClearImageMemoryCache = { imageCacheClears.incrementAndGet() }
        )
    }

    @After
    fun tearDown() {
        database.close()
        server.shutdown()
        appScope.cancel()
        Dispatchers.resetMain()
    }

    private fun samplePost(id: Long, source: BooruSource) = Post(
        id = id,
        previewUrl = "https://img.example/$id.jpg",
        sampleUrl = "https://img.example/$id.jpg",
        fileUrl = "https://img.example/$id.jpg",
        width = 1000,
        height = 1000,
        owner = "artist",
        rating = "safe",
        score = 50,
        tags = listOf("tag_a"),
        source = "",
        booruSource = source
    )

    @Test
    fun libraryRepository_keepsSameNumericIdSeparateAcrossSourcesAndPreservesCollections() = runBlocking {
        val r34Post = samplePost(42L, BooruSource.RULE34)
        val danbooruPost = samplePost(42L, BooruSource.DANBOORU)

        libraryRepository.createCollection("Favorites")
        val colId = libraryRepository.observeCollections().first().first().id
        libraryRepository.togglePostInCollection(r34Post, colId, currentlyIn = false)
        libraryRepository.toggleFavorite(danbooruPost)

        val favKeys = libraryRepository.observeFavoriteKeys().first()
        assertEquals(setOf("RULE34:42", "DANBOORU:42"), favKeys)

        // Upserting an already-favorited post in a collection must NOT wipe its collection cross-ref via CASCADE
        libraryRepository.addMultipleToFavorites(listOf(r34Post))
        val colPosts = libraryRepository.observePostsInCollection(colId).first()
        assertEquals(listOf("RULE34:42"), colPosts.map { it.postKey })
    }

    @Test
    fun exploreViewModel_loadsPaginatedPostsEnforcesDecoyModeAndPurgesOnLock() = runBlocking {
        // Wait for DataStore initial emission
        withTimeout(5_000L) { vaultSession.persistedSettings.first { it != null } }

        // Switch to Danbooru so no Rule34 credentials are needed
        settingsRepo.setActiveBooru(BooruSource.DANBOORU)
        withTimeout(5_000L) {
            vaultSession.effectiveSettings.first { it.activeBooru == BooruSource.DANBOORU }
        }

        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """
                [
                  { "id": 1001, "preview_file_url": "https://cdn/1001.jpg", "large_file_url": "https://cdn/1001.jpg", "file_url": "https://cdn/1001.jpg", "image_width": 800, "image_height": 600, "rating": "g", "score": 50, "tag_string": "scenery" },
                  { "id": 1002, "preview_file_url": "https://cdn/1002.jpg", "large_file_url": "https://cdn/1002.jpg", "file_url": "https://cdn/1002.jpg", "image_width": 800, "image_height": 600, "rating": "g", "score": 60, "tag_string": "sky" }
                ]
                """.trimIndent()
            )
        )

        val exploreVm = ExploreViewModel(
            booruRepository = booruRepository,
            libraryRepository = libraryRepository,
            settingsRepo = settingsRepo,
            vaultSession = vaultSession,
            appEvents = appEvents,
            okHttpClient = okHttpClient
        )

        vaultSession.onVaultUnlocked(isDecoy = false)
        val loaded = withTimeout(5_000L) {
            exploreVm.exploreState.first { !it.isLoading && it.posts.size == 2 }
        }
        assertEquals(listOf("DANBOORU:1001", "DANBOORU:1002"), loaded.posts.map { it.postKey })

        // Locking the vault must purge sensitive posts and clear Coil image memory cache
        vaultSession.onVaultLocked()
        val purged = withTimeout(5_000L) {
            exploreVm.exploreState.first { it.posts.isEmpty() }
        }
        assertTrue(purged.posts.isEmpty())
        assertTrue(imageCacheClears.get() >= 1)

        // Unlocking in Decoy Safe Mode must reject unsupported sources (Reddit, Kemono, etc.)
        server.enqueue(MockResponse().setResponseCode(200).setBody("[]"))
        vaultSession.onVaultUnlocked(isDecoy = true)
        withTimeout(5_000L) { vaultSession.isDecoySafeMode.first { it } }

        val decoyBefore = vaultSession.effectiveSettings.value.activeBooru
        exploreVm.setActiveBooru(BooruSource.REDDIT)
        assertEquals(decoyBefore, vaultSession.effectiveSettings.value.activeBooru)
    }

    @Test
    fun viewerViewModel_isolatesCommentsAndNotesByPostKeyAndClearsOnLock() = runBlocking {
        withTimeout(5_000L) { vaultSession.persistedSettings.first { it != null } }

        // Route concurrent comments, tag category, and Danbooru notes requests deterministically
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val path = request.path.orEmpty()
                return when {
                    path.contains("s=comment") -> MockResponse().setResponseCode(200).setBody(
                        """[{"id": "1", "post_id": "77", "creator": "alice", "created_at": "2026-01-01", "body": "Nice!"}]"""
                    )
                    path.contains("s=tag") -> MockResponse().setResponseCode(200).setBody(
                        """[{"name": "tag_a", "type": 1}]"""
                    )
                    path.contains("notes.json") -> MockResponse().setResponseCode(200).setBody(
                        """[{"id": 9, "x": 10, "y": 20, "width": 50, "height": 30, "body": "Translated &amp; clean", "is_active": true}]"""
                    )
                    else -> MockResponse().setResponseCode(200).setBody("[]")
                }
            }
        }

        val viewerVm = ViewerViewModel(
            booruRepository = booruRepository,
            libraryRepository = libraryRepository,
            settingsRepo = settingsRepo,
            vaultSession = vaultSession,
            appEvents = appEvents,
            okHttpClient = okHttpClient
        )

        val r34Post = samplePost(77L, BooruSource.RULE34)
        val danbooruPost = samplePost(77L, BooruSource.DANBOORU)

        viewerVm.loadPostDetails(r34Post)
        val comments = withTimeout(5_000L) {
            viewerVm.commentsMap.first { it.containsKey("RULE34:77") }
        }
        assertEquals("Nice!", comments["RULE34:77"]?.first()?.body)

        viewerVm.loadPostDetails(danbooruPost)
        val notes = withTimeout(5_000L) {
            viewerVm.notesMap.first { it.containsKey("DANBOORU:77") }
        }
        assertEquals("Translated & clean", notes["DANBOORU:77"]?.first()?.body)

        // Both coexist without colliding on numeric ID 77, and purge on vault lock
        vaultSession.onVaultLocked()
        withTimeout(5_000L) {
            viewerVm.commentsMap.first { it.isEmpty() }
            viewerVm.notesMap.first { it.isEmpty() }
        }
        assertTrue(viewerVm.commentsMap.value.isEmpty())
        assertTrue(viewerVm.notesMap.value.isEmpty())
    }

    @Test
    fun settingsViewModel_decoyMutationsNeverTouchPersistedDataStore() = runBlocking {
        withTimeout(5_000L) { vaultSession.persistedSettings.first { it != null } }
        settingsRepo.setAccentTheme(AccentTheme.MINT)
        settingsRepo.setGridColumns(2)
        withTimeout(5_000L) {
            vaultSession.persistedSettings.first { it?.accentTheme == AccentTheme.MINT && it.gridColumns == 2 }
        }

        val settingsVm = SettingsViewModel(
            appContext = context,
            settingsRepo = settingsRepo,
            booruRepository = booruRepository,
            libraryRepository = libraryRepository,
            doujinRepository = doujinRepository,
            backupManager = BackupManager(database, settingsRepo),
            appUpdater = AppUpdater(context, okHttpClient),
            vaultSession = vaultSession,
            appEvents = appEvents,
            onClearCoilMemoryCache = {},
            onClearCoilDiskCache = {}
        )

        vaultSession.onVaultUnlocked(isDecoy = true)
        withTimeout(5_000L) { vaultSession.isDecoySafeMode.first { it } }

        settingsVm.setAccentTheme(AccentTheme.PURPLE)
        settingsVm.setGridColumns(4)
        settingsVm.addBlacklistTag("decoy_only_tag")

        // Ephemeral Decoy state reflects changes
        val decoyState = withTimeout(5_000L) {
            settingsVm.settings.first { it.accentTheme == AccentTheme.PURPLE && it.gridColumns == 4 }
        }
        assertTrue(decoyState.blacklist.contains("decoy_only_tag"))

        // Persisted DataStore remains completely untouched
        val persisted = settingsRepo.settingsFlow.first()
        assertEquals(AccentTheme.MINT, persisted.accentTheme)
        assertEquals(2, persisted.gridColumns)
        assertFalse(persisted.blacklist.contains("decoy_only_tag"))
    }
}
