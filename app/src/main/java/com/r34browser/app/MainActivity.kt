package com.r34browser.app

import android.os.Bundle
import android.view.WindowManager
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CollectionsBookmark
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.r34browser.app.data.model.LayoutMode
import com.r34browser.app.ui.MainViewModel
import com.r34browser.app.ui.screens.ExploreScreen
import com.r34browser.app.ui.screens.LibraryScreen
import com.r34browser.app.ui.screens.SearchScreen
import com.r34browser.app.ui.screens.SettingsScreen
import com.r34browser.app.ui.screens.ViewerScreen
import com.r34browser.app.ui.screens.WebModeScreen
import com.r34browser.app.ui.theme.R34BrowserTheme

private object Routes {
    const val EXPLORE = "explore"
    const val LIBRARY = "library"
    const val WEB = "web"
    const val SETTINGS = "settings"
    const val SEARCH = "search"
    const val VIEWER = "viewer"
    const val API_HELPER = "api_helper"
}

class MainActivity : AppCompatActivity() {

    private val viewModel: MainViewModel by viewModels()
    private var isUnlocked by mutableStateOf(false)
    private var hasPromptedBiometric = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        setContent {
            val settings by viewModel.settings.collectAsState()
            R34BrowserTheme(
                accentTheme = settings.accentTheme,
                pureAmoledBlack = settings.pureAmoledBlack
            ) {
                // Apply or remove FLAG_SECURE dynamically
                LaunchedEffect(settings.privacyScreen) {
                    if (settings.privacyScreen) {
                        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
                    } else {
                        window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
                    }
                }

                // Trigger biometric prompt if lock enabled
                LaunchedEffect(settings.biometricLock) {
                    if (!settings.biometricLock) {
                        isUnlocked = true
                    } else if (!isUnlocked && !hasPromptedBiometric) {
                        hasPromptedBiometric = true
                        triggerBiometricAuth()
                    }
                }

                if (settings.biometricLock && !isUnlocked) {
                    BiometricLockGate(onUnlockClick = { triggerBiometricAuth() })
                } else {
                    R34BrowserRoot(viewModel = viewModel)
                }
            }
        }
    }

    private fun triggerBiometricAuth() {
        val manager = BiometricManager.from(this)
        val authenticators = BiometricManager.Authenticators.BIOMETRIC_WEAK or
            BiometricManager.Authenticators.DEVICE_CREDENTIAL

        if (manager.canAuthenticate(authenticators) != BiometricManager.BIOMETRIC_SUCCESS) {
            // Device has no lock screen configured; unlock gracefully
            isUnlocked = true
            return
        }

        val executor = ContextCompat.getMainExecutor(this)
        val prompt = BiometricPrompt(
            this,
            executor,
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    isUnlocked = true
                }
            }
        )
        val info = BiometricPrompt.PromptInfo.Builder()
            .setTitle("Déverrouiller R34 Browser")
            .setSubtitle("Utilise ton empreinte digitale ou ton code")
            .setAllowedAuthenticators(authenticators)
            .build()
        prompt.authenticate(info)
    }
}

@Composable
private fun BiometricLockGate(onUnlockClick: () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier.padding(24.dp)
        ) {
            Icon(
                imageVector = Icons.Default.Fingerprint,
                contentDescription = "Verrouillé",
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(64.dp)
            )
            Text("Application verrouillée", style = MaterialTheme.typography.titleLarge)
            Text(
                "Authentifie-toi pour accéder à R34 Browser.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(6.dp))
            Button(onClick = onUnlockClick) {
                Text("Déverrouiller")
            }
        }
    }
}

@Composable
private fun R34BrowserRoot(viewModel: MainViewModel) {
    val navController = rememberNavController()
    val snackbarHostState = remember { SnackbarHostState() }

    val exploreState by viewModel.exploreState.collectAsState()
    val settings by viewModel.settings.collectAsState()
    val favoriteIds by viewModel.favoriteIds.collectAsState()
    val favorites by viewModel.favorites.collectAsState()
    val collections by viewModel.collections.collectAsState()
    val savedSearches by viewModel.savedSearches.collectAsState()
    val searchHistory by viewModel.searchHistory.collectAsState()
    val viewHistory by viewModel.viewHistory.collectAsState()
    val suggestions by viewModel.autocomplete.collectAsState()
    val isLoadingSuggestions by viewModel.isLoadingAutocomplete.collectAsState()
    val viewerContext by viewModel.viewerContext.collectAsState()
    val commentsMap by viewModel.commentsMap.collectAsState()
    val tagCategoryCache by viewModel.tagCategoryCache.collectAsState()
    val loadingCommentsPostId by viewModel.loadingCommentsPostId.collectAsState()
    val downloadingIds by viewModel.downloadingPostIds.collectAsState()
    val downloadedIds by viewModel.downloadedPostIds.collectAsState()
    val privateDownloads by viewModel.privateDownloads.collectAsState()
    val isImportingFavorites by viewModel.isImportingFavorites.collectAsState()
    val cacheSizeBytes by viewModel.cacheSizeBytes.collectAsState()
    var exploreScrollToTopTrigger by remember { mutableIntStateOf(0) }

    LaunchedEffect(Unit) {
        viewModel.snackbarEvents.collect { message ->
            snackbarHostState.showSnackbar(message)
        }
    }

    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route
    val showBottomBar = currentRoute in setOf(Routes.EXPLORE, Routes.LIBRARY, Routes.WEB, Routes.SETTINGS)

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        bottomBar = {
            if (showBottomBar) {
                NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                    NavigationBarItem(
                        selected = currentRoute == Routes.EXPLORE,
                        onClick = {
                            if (currentRoute == Routes.EXPLORE) {
                                exploreScrollToTopTrigger++
                            } else {
                                navController.navigate(Routes.EXPLORE) {
                                    popUpTo(Routes.EXPLORE) { saveState = true }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            }
                        },
                        icon = { Icon(Icons.Default.Explore, contentDescription = "Explorer") },
                        label = { Text("Explorer") }
                    )
                    NavigationBarItem(
                        selected = currentRoute == Routes.LIBRARY,
                        onClick = {
                            navController.navigate(Routes.LIBRARY) {
                                popUpTo(Routes.EXPLORE) { saveState = true }
                                launchSingleTop = true
                                restoreState = true
                            }
                        },
                        icon = { Icon(Icons.Default.CollectionsBookmark, contentDescription = "Bibliothèque") },
                        label = { Text("Favoris") }
                    )
                    NavigationBarItem(
                        selected = currentRoute == Routes.WEB,
                        onClick = {
                            navController.navigate(Routes.WEB) {
                                popUpTo(Routes.EXPLORE) { saveState = true }
                                launchSingleTop = true
                                restoreState = true
                            }
                        },
                        icon = { Icon(Icons.Default.Language, contentDescription = "Web") },
                        label = { Text("Web") }
                    )
                    NavigationBarItem(
                        selected = currentRoute == Routes.SETTINGS,
                        onClick = {
                            viewModel.refreshCacheSize()
                            navController.navigate(Routes.SETTINGS) {
                                popUpTo(Routes.EXPLORE) { saveState = true }
                                launchSingleTop = true
                                restoreState = true
                            }
                        },
                        icon = { Icon(Icons.Default.Settings, contentDescription = "Paramètres") },
                        label = { Text("Réglages") }
                    )
                }
            }
        }
    ) { innerPadding ->
        val contentModifier = if (currentRoute == Routes.VIEWER) {
            Modifier.fillMaxSize()
        } else {
            Modifier
                .fillMaxSize()
                .padding(innerPadding)
        }

        NavHost(
            navController = navController,
            startDestination = Routes.EXPLORE,
            modifier = contentModifier
        ) {
            composable(Routes.EXPLORE) {
                ExploreScreen(
                    state = exploreState,
                    settings = settings,
                    savedSearches = savedSearches,
                    favoriteIds = favoriteIds,
                    downloadingIds = downloadingIds,
                    downloadedIds = downloadedIds,
                    scrollToTopTrigger = exploreScrollToTopTrigger,
                    onOpenSearch = { navController.navigate(Routes.SEARCH) },
                    onApplyQuickQuery = { query ->
                        viewModel.applySearchTags(query.split(Regex("\\s+")).filter { it.isNotBlank() })
                    },
                    onClearSearch = { viewModel.applySearchTags(emptyList()) },
                    onRefresh = { viewModel.loadPosts(reset = true, isPullToRefresh = true) },
                    onLoadMore = { viewModel.loadPosts(reset = false) },
                    onPostClick = { index ->
                        viewModel.openViewer(
                            posts = exploreState.posts,
                            index = index,
                            sourceTitle = exploreState.displayQuery.ifBlank { "Explorer" },
                            fromExplore = true
                        )
                        navController.navigate(Routes.VIEWER)
                    },
                    onToggleFavorite = { viewModel.toggleFavorite(it) },
                    onDownloadPost = { viewModel.downloadPost(it) },
                    onBatchFavorite = { viewModel.addMultipleToFavorites(it) },
                    onBatchDownload = { viewModel.downloadMultiplePosts(it) },
                    onSortChange = { viewModel.setSortMode(it) },
                    onMediaFilterChange = { viewModel.setMediaFilter(it) },
                    onToggleLayout = {
                        val next = if (settings.layoutMode == LayoutMode.GRID) LayoutMode.FEED else LayoutMode.GRID
                        viewModel.setLayoutMode(next)
                    },
                    onOpenApiSetup = { navController.navigate(Routes.API_HELPER) },
                    onOpenWebMode = { navController.navigate(Routes.WEB) }
                )
            }

            composable(Routes.SEARCH) {
                SearchScreen(
                    initialTags = exploreState.queryTags,
                    suggestions = suggestions,
                    isLoadingSuggestions = isLoadingSuggestions,
                    savedSearches = savedSearches,
                    searchHistory = searchHistory,
                    onQueryInputChange = { viewModel.requestAutocomplete(it) },
                    onExecuteSearch = { tags ->
                        viewModel.clearAutocomplete()
                        viewModel.applySearchTags(tags)
                        navController.popBackStack(Routes.EXPLORE, inclusive = false)
                    },
                    onSaveSearch = { query -> viewModel.saveSearch(query, query) },
                    onDeleteSavedSearch = { viewModel.deleteSavedSearch(it) },
                    onDeleteHistoryItem = { viewModel.deleteSearchHistoryItem(it) },
                    onClearHistory = { viewModel.clearSearchHistory() },
                    onBack = {
                        viewModel.clearAutocomplete()
                        navController.popBackStack()
                    }
                )
            }

            composable(Routes.LIBRARY) {
                LibraryScreen(
                    favorites = favorites,
                    favoriteIds = favoriteIds,
                    downloadedIds = downloadedIds,
                    privateDownloads = privateDownloads,
                    collections = collections,
                    viewHistory = viewHistory,
                    gridColumns = settings.gridColumns,
                    isImportingFavorites = isImportingFavorites,
                    observeCollectionPosts = { viewModel.observePostsInCollection(it) },
                    onOpenPost = { list, idx, title ->
                        viewModel.openViewer(list, idx, title, fromExplore = false)
                        navController.navigate(Routes.VIEWER)
                    },
                    onCreateCollection = { viewModel.createCollection(it) },
                    onDeleteCollection = { viewModel.deleteCollection(it) },
                    onDownloadCollection = { viewModel.downloadMultiplePosts(it) },
                    onImportAccountFavorites = { viewModel.importRule34AccountFavorites() },
                    onClearHistory = { viewModel.clearViewHistory() },
                    onRefreshPrivateDownloads = { viewModel.refreshLocalDownloads() }
                )
            }

            composable(Routes.WEB) {
                WebModeScreen(
                    apiHelperMode = false,
                    onCredentialsDetected = { uid, key ->
                        viewModel.saveApiCredentials(uid, key)
                    },
                    onMessage = { viewModel.showMessage(it) },
                    onBack = { navController.navigate(Routes.EXPLORE) }
                )
            }

            composable(Routes.API_HELPER) {
                WebModeScreen(
                    apiHelperMode = true,
                    onCredentialsDetected = { uid, key ->
                        viewModel.saveApiCredentials(uid, key, reloadAfter = true)
                        navController.popBackStack()
                    },
                    onMessage = { viewModel.showMessage(it) },
                    onBack = { navController.popBackStack() }
                )
            }

            composable(Routes.SETTINGS) {
                SettingsScreen(
                    settings = settings,
                    cacheSizeBytes = cacheSizeBytes,
                    isImportingFavorites = isImportingFavorites,
                    onSaveApiCredentials = { uid, key -> viewModel.saveApiCredentials(uid, key) },
                    onTestConnection = { uid, key -> viewModel.testApiConnection(uid, key) },
                    onImportAccountFavorites = { viewModel.importRule34AccountFavorites() },
                    onOpenApiWebHelper = { navController.navigate(Routes.API_HELPER) },
                    onOpenWebMode = { navController.navigate(Routes.WEB) },
                    onAddBlacklistTag = { viewModel.addBlacklistTag(it) },
                    onRemoveBlacklistTag = { viewModel.removeBlacklistTag(it) },
                    onSetGridColumns = { viewModel.setGridColumns(it) },
                    onSetLayoutMode = { viewModel.setLayoutMode(it) },
                    onSetAccentTheme = { viewModel.setAccentTheme(it) },
                    onSetPureAmoledBlack = { viewModel.setPureAmoledBlack(it) },
                    onSetDataSaver = { viewModel.setDataSaver(it) },
                    onSetAutoPlayVideos = { viewModel.setAutoPlayVideos(it) },
                    onSetMuteVideos = { viewModel.setMuteVideosByDefault(it) },
                    onSetRecordHistory = { viewModel.setRecordHistory(it) },
                    onSetBiometricLock = { viewModel.setBiometricLock(it) },
                    onSetPrivacyScreen = { viewModel.setPrivacyScreen(it) },
                    onSetHideFromGallery = { viewModel.setHideFromGallery(it) },
                    onSetDiscreetIcon = { viewModel.setDiscreetIcon(it) },
                    onSetDefaultMinScore = { viewModel.setDefaultMinScore(it) },
                    onExportBackup = { viewModel.exportBackupToUri(it) },
                    onImportBackup = { viewModel.importBackupFromUri(it) },
                    onClearCache = { viewModel.clearMediaCache() }
                )
            }

            composable(Routes.VIEWER) {
                ViewerScreen(
                    viewerContext = viewerContext,
                    settings = settings,
                    okHttpClient = viewModel.okHttpClient,
                    favoriteIds = favoriteIds,
                    downloadingIds = downloadingIds,
                    downloadedIds = downloadedIds,
                    collections = collections,
                    commentsMap = commentsMap,
                    tagCategoryCache = tagCategoryCache,
                    loadingCommentsPostId = loadingCommentsPostId,
                    observeCollectionIdsForPost = { viewModel.observeCollectionIdsForPost(it) },
                    onPageChanged = { post -> viewModel.recordPostView(post) },
                    onRequestMorePosts = { viewModel.loadPosts(reset = false) },
                    onToggleFavorite = { viewModel.toggleFavorite(it) },
                    onTogglePostInCollection = { post, colId, inCol ->
                        viewModel.togglePostInCollection(post, colId, inCol)
                    },
                    onCreateCollection = { viewModel.createCollection(it) },
                    onDownloadPost = { viewModel.downloadPost(it) },
                    onDeletePrivateFile = { viewModel.deletePrivateDownload(it) },
                    onPrepareShareMedia = { viewModel.prepareShareableMedia(it) },
                    onLoadPostDetails = { viewModel.loadPostDetails(it) },
                    onSearchTag = { tag ->
                        viewModel.searchSingleTag(tag)
                        navController.popBackStack(Routes.EXPLORE, inclusive = false)
                    },
                    onAddTagToSearch = { tag ->
                        viewModel.addTagToCurrentSearch(tag)
                        navController.popBackStack(Routes.EXPLORE, inclusive = false)
                    },
                    onBlacklistTag = { tag -> viewModel.addBlacklistTag(tag) },
                    onShowMessage = { viewModel.showMessage(it) },
                    onBack = { navController.popBackStack() }
                )
            }
        }
    }
}
