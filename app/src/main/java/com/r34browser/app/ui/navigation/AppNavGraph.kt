package com.r34browser.app.ui.navigation

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoStories
import androidx.compose.material.icons.filled.CollectionsBookmark
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.r34browser.app.data.model.BooruSource
import com.r34browser.app.data.model.FormatFilter
import com.r34browser.app.data.model.StorageBreakdown
import com.r34browser.app.ui.screens.DoujinReaderScreen
import com.r34browser.app.ui.screens.DoujinScreen
import com.r34browser.app.ui.screens.DownloadsScreen
import com.r34browser.app.ui.screens.ExploreScreen
import com.r34browser.app.ui.screens.LibraryScreen
import com.r34browser.app.ui.screens.ReelsScreen
import com.r34browser.app.ui.screens.SearchScreen
import com.r34browser.app.ui.screens.SettingsScreen
import com.r34browser.app.ui.screens.ViewerScreen
import com.r34browser.app.ui.screens.WebModeScreen
import com.r34browser.app.ui.viewmodel.DoujinViewModel
import com.r34browser.app.ui.viewmodel.DownloadsViewModel
import com.r34browser.app.ui.viewmodel.ExploreViewModel
import com.r34browser.app.ui.viewmodel.LibraryViewModel
import com.r34browser.app.ui.viewmodel.ReelsViewModel
import com.r34browser.app.ui.viewmodel.SettingsViewModel
import com.r34browser.app.ui.viewmodel.VaultViewModel
import com.r34browser.app.ui.viewmodel.ViewerViewModel
import kotlinx.coroutines.flow.map

object Routes {
    const val EXPLORE = "explore"
    const val DOUJINS = "doujins"
    const val LIBRARY = "library"
    const val DOWNLOADS = "downloads"
    const val SETTINGS = "settings"
    const val SEARCH = "search"
    const val VIEWER = "viewer"
    const val REELS = "reels"
    const val DOUJIN_READER = "doujin_reader"
    const val WEB = "web"
    const val API_HELPER = "api_helper"
    const val CLOUDFLARE_WEB = "cloudflare_web"
}

/**
 * Root navigation shell.
 *
 * Notice that ONLY [isDecoySafeMode] and the current route are observed at the root level:
 * each destination composable collects ONLY its own feature ViewModel's StateFlows so
 * download ticks, autocomplete keystrokes, or cache scans never recompose the entire app.
 */
@Composable
fun R34BrowserRoot(
    vaultViewModel: VaultViewModel,
    viewModelFactory: ViewModelProvider.Factory,
    onRouteChanged: (String) -> Unit
) {
    // Stable ViewModel instances scoped to the Activity; no screen StateFlows collected here!
    val exploreViewModel: ExploreViewModel = viewModel(factory = viewModelFactory)
    val viewerViewModel: ViewerViewModel = viewModel(factory = viewModelFactory)
    val reelsViewModel: ReelsViewModel = viewModel(factory = viewModelFactory)
    val doujinViewModel: DoujinViewModel = viewModel(factory = viewModelFactory)
    val libraryViewModel: LibraryViewModel = viewModel(factory = viewModelFactory)
    val downloadsViewModel: DownloadsViewModel = viewModel(factory = viewModelFactory)
    val settingsViewModel: SettingsViewModel = viewModel(factory = viewModelFactory)

    val navController = rememberNavController()
    val snackbarHostState = remember { SnackbarHostState() }
    val isDecoySafeMode by vaultViewModel.isDecoySafeMode.collectAsStateWithLifecycle()
    var exploreScrollToTopTrigger by remember { mutableIntStateOf(0) }

    LaunchedEffect(Unit) {
        vaultViewModel.snackbarEvents.collect { message ->
            snackbarHostState.showSnackbar(message)
        }
    }

    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route ?: Routes.EXPLORE
    LaunchedEffect(currentRoute) {
        onRouteChanged(currentRoute)
    }

    val showNavChrome = currentRoute in setOf(
        Routes.EXPLORE,
        Routes.DOUJINS,
        Routes.LIBRARY,
        Routes.DOWNLOADS,
        Routes.SETTINGS
    )
    val configuration = LocalConfiguration.current
    val useNavigationRail = configuration.screenWidthDp >= 600

    val navigateToTopTab: (String) -> Unit = { route ->
        when (route) {
            Routes.EXPLORE -> {
                if (currentRoute == Routes.EXPLORE) {
                    exploreScrollToTopTrigger++
                } else {
                    navController.navigate(Routes.EXPLORE) {
                        popUpTo(Routes.EXPLORE) { saveState = true }
                        launchSingleTop = true
                        restoreState = true
                    }
                }
            }
            Routes.DOUJINS -> {
                if (!isDecoySafeMode) {
                    doujinViewModel.ensureDoujinsLoaded()
                    navController.navigate(Routes.DOUJINS) {
                        popUpTo(Routes.EXPLORE) { saveState = true }
                        launchSingleTop = true
                        restoreState = true
                    }
                }
            }
            Routes.DOWNLOADS -> {
                downloadsViewModel.syncExistingDownloads()
                navController.navigate(Routes.DOWNLOADS) {
                    popUpTo(Routes.EXPLORE) { saveState = true }
                    launchSingleTop = true
                    restoreState = true
                }
            }
            Routes.SETTINGS -> {
                settingsViewModel.refreshCacheSize()
                navController.navigate(Routes.SETTINGS) {
                    popUpTo(Routes.EXPLORE) { saveState = true }
                    launchSingleTop = true
                    restoreState = true
                }
            }
            else -> {
                navController.navigate(route) {
                    popUpTo(Routes.EXPLORE) { saveState = true }
                    launchSingleTop = true
                    restoreState = true
                }
            }
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        bottomBar = {
            if (showNavChrome && !useNavigationRail) {
                NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                    NavigationBarItem(
                        selected = currentRoute == Routes.EXPLORE,
                        onClick = { navigateToTopTab(Routes.EXPLORE) },
                        icon = { Icon(Icons.Default.Explore, contentDescription = "Explore") },
                        label = { Text("Explore", fontSize = 11.sp) }
                    )
                    if (!isDecoySafeMode) {
                        NavigationBarItem(
                            selected = currentRoute == Routes.DOUJINS,
                            onClick = { navigateToTopTab(Routes.DOUJINS) },
                            icon = { Icon(Icons.Default.AutoStories, contentDescription = "Manga") },
                            label = { Text("Manga", fontSize = 11.sp) }
                        )
                    }
                    NavigationBarItem(
                        selected = currentRoute == Routes.LIBRARY,
                        onClick = { navigateToTopTab(Routes.LIBRARY) },
                        icon = { Icon(Icons.Default.CollectionsBookmark, contentDescription = "Favorites") },
                        label = { Text("Favorites", fontSize = 11.sp) }
                    )
                    NavigationBarItem(
                        selected = currentRoute == Routes.DOWNLOADS,
                        onClick = { navigateToTopTab(Routes.DOWNLOADS) },
                        icon = { Icon(Icons.Default.Download, contentDescription = "Downloads") },
                        label = { Text("Downloads", fontSize = 10.sp) }
                    )
                    NavigationBarItem(
                        selected = currentRoute == Routes.SETTINGS,
                        onClick = { navigateToTopTab(Routes.SETTINGS) },
                        icon = { Icon(Icons.Default.Settings, contentDescription = "Settings") },
                        label = { Text("Settings", fontSize = 11.sp) }
                    )
                }
            }
        }
    ) { innerPadding ->
        val isImmersiveRoute = currentRoute in setOf(Routes.VIEWER, Routes.REELS, Routes.DOUJIN_READER)
        val contentModifier = if (isImmersiveRoute) {
            Modifier.fillMaxSize()
        } else {
            Modifier
                .fillMaxSize()
                .padding(innerPadding)
        }

        Row(modifier = Modifier.fillMaxSize()) {
            if (showNavChrome && useNavigationRail) {
                NavigationRail(containerColor = MaterialTheme.colorScheme.surface) {
                    Spacer(Modifier.height(12.dp))
                    NavigationRailItem(
                        selected = currentRoute == Routes.EXPLORE,
                        onClick = { navigateToTopTab(Routes.EXPLORE) },
                        icon = { Icon(Icons.Default.Explore, contentDescription = "Explore") },
                        label = { Text("Explore", fontSize = 11.sp) }
                    )
                    if (!isDecoySafeMode) {
                        NavigationRailItem(
                            selected = currentRoute == Routes.DOUJINS,
                            onClick = { navigateToTopTab(Routes.DOUJINS) },
                            icon = { Icon(Icons.Default.AutoStories, contentDescription = "Manga") },
                            label = { Text("Manga", fontSize = 11.sp) }
                        )
                    }
                    NavigationRailItem(
                        selected = currentRoute == Routes.LIBRARY,
                        onClick = { navigateToTopTab(Routes.LIBRARY) },
                        icon = { Icon(Icons.Default.CollectionsBookmark, contentDescription = "Favorites") },
                        label = { Text("Favorites", fontSize = 11.sp) }
                    )
                    NavigationRailItem(
                        selected = currentRoute == Routes.DOWNLOADS,
                        onClick = { navigateToTopTab(Routes.DOWNLOADS) },
                        icon = { Icon(Icons.Default.Download, contentDescription = "Downloads") },
                        label = { Text("Downloads", fontSize = 10.sp) }
                    )
                    NavigationRailItem(
                        selected = currentRoute == Routes.SETTINGS,
                        onClick = { navigateToTopTab(Routes.SETTINGS) },
                        icon = { Icon(Icons.Default.Settings, contentDescription = "Settings") },
                        label = { Text("Settings", fontSize = 11.sp) }
                    )
                }
            }

            NavHost(
                navController = navController,
                startDestination = Routes.EXPLORE,
                modifier = contentModifier.weight(1f)
            ) {
                composable(Routes.EXPLORE) {
                    val exploreState by exploreViewModel.exploreState.collectAsStateWithLifecycle()
                    val settings by exploreViewModel.settings.collectAsStateWithLifecycle()
                    val savedSearches by exploreViewModel.savedSearches.collectAsStateWithLifecycle()
                    val followedCreators by exploreViewModel.followedCreators.collectAsStateWithLifecycle()
                    val collections by exploreViewModel.collections.collectAsStateWithLifecycle()
                    val favoriteIds by exploreViewModel.favoriteIds.collectAsStateWithLifecycle()
                    val downloadingIds by exploreViewModel.downloadingPostIds.collectAsStateWithLifecycle()
                    val downloadedIds by exploreViewModel.downloadedPostIds.collectAsStateWithLifecycle()

                    ExploreScreen(
                        state = exploreState,
                        settings = settings,
                        okHttpClient = exploreViewModel.okHttpClient,
                        savedSearches = if (isDecoySafeMode) emptyList() else savedSearches,
                        followedCreators = if (isDecoySafeMode) emptyList() else followedCreators,
                        collections = if (isDecoySafeMode) emptyList() else collections,
                        favoriteIds = if (isDecoySafeMode) emptySet() else favoriteIds,
                        downloadingIds = if (isDecoySafeMode) emptySet() else downloadingIds,
                        downloadedIds = if (isDecoySafeMode) emptySet() else downloadedIds,
                        scrollToTopTrigger = exploreScrollToTopTrigger,
                        onSelectBooru = exploreViewModel::setActiveBooru,
                        onToggleCrossSearch = { exploreViewModel.toggleCrossSearch() },
                        onSelectSubreddit = exploreViewModel::selectSubreddit,
                        onAddSubreddit = exploreViewModel::addSavedSubreddit,
                        onRemoveSubreddit = exploreViewModel::removeSavedSubreddit,
                        onOpenForYou = exploreViewModel::loadForYouRecommendations,
                        onTriggerSurpriseRandom = exploreViewModel::triggerSurpriseRandom,
                        onOpenFollowedCreator = exploreViewModel::openFollowedCreator,
                        onDeleteFollowedCreator = exploreViewModel::deleteFollowedCreator,
                        onOpenReels = {
                            reelsViewModel.openSourceReels(
                                queryTags = exploreState.queryTags,
                                displayQuery = exploreState.displayQuery,
                                sortMode = exploreState.sortMode
                            )
                            navController.navigate(Routes.REELS)
                        },
                        onOpenSearch = { navController.navigate(Routes.SEARCH) },
                        onApplyQuickQuery = { query ->
                            exploreViewModel.applySearchTags(query.split(Regex("\\s+")).filter { it.isNotBlank() })
                        },
                        onApplySearchPreset = exploreViewModel::applySearchPreset,
                        onSaveSearchPreset = exploreViewModel::saveCurrentAsPreset,
                        onRemoveSearchPreset = exploreViewModel::removeSearchPreset,
                        onClearSearch = { exploreViewModel.applySearchTags(emptyList()) },
                        onRefresh = { exploreViewModel.loadPosts(reset = true, isPullToRefresh = true) },
                        onLoadMore = { exploreViewModel.loadPosts(reset = false) },
                        onPostClick = { index ->
                            val activeList = exploreState.visiblePosts
                            viewerViewModel.openViewer(
                                posts = activeList,
                                index = index,
                                sourceTitle = exploreState.displayQuery.ifBlank {
                                    if (exploreState.isCrossSearch) "All Sources" else settings.activeBooru.label
                                },
                                fromExplore = exploreState.formatFilter == FormatFilter.ALL
                            )
                            navController.navigate(Routes.VIEWER)
                        },
                        onToggleFavorite = exploreViewModel::toggleFavorite,
                        onDownloadPost = exploreViewModel::downloadPost,
                        onBatchFavorite = exploreViewModel::addMultipleToFavorites,
                        onBatchDownload = exploreViewModel::downloadMultiplePosts,
                        onBatchAddToCollection = exploreViewModel::addMultipleToCollection,
                        onSortChange = exploreViewModel::setSortMode,
                        onMediaFilterChange = exploreViewModel::setMediaFilter,
                        onFormatFilterChange = exploreViewModel::setFormatFilter,
                        onToggleLayout = exploreViewModel::toggleLayoutMode,
                        onOpenApiSetup = { if (!isDecoySafeMode) navController.navigate(Routes.API_HELPER) },
                        onOpenWebMode = { if (!isDecoySafeMode) navController.navigate(Routes.WEB) }
                    )
                }

                composable(Routes.DOUJINS) {
                    if (isDecoySafeMode) {
                        LaunchedEffect(Unit) { navController.popBackStack(Routes.EXPLORE, inclusive = false) }
                        return@composable
                    }
                    val doujinState by doujinViewModel.doujinState.collectAsStateWithLifecycle()
                    val settings by doujinViewModel.settings.collectAsStateWithLifecycle()
                    val favoriteKeys by doujinViewModel.doujinFavoriteKeys.collectAsStateWithLifecycle()
                    val downloadedKeys by doujinViewModel.downloadedDoujinKeys.collectAsStateWithLifecycle()
                    val progressMap by doujinViewModel.doujinProgressMap.collectAsStateWithLifecycle()

                    DoujinScreen(
                        state = doujinState,
                        activeSource = settings.activeDoujinSource,
                        activeLanguage = settings.doujinLanguage,
                        activeSort = settings.doujinSort,
                        favoriteKeys = favoriteKeys,
                        downloadedKeys = downloadedKeys,
                        progressMap = progressMap,
                        onSourceChange = doujinViewModel::setActiveDoujinSource,
                        onLanguageChange = doujinViewModel::setDoujinLanguage,
                        onSortChange = doujinViewModel::setDoujinSort,
                        onSearchSubmit = { doujinViewModel.loadDoujins(reset = true, customQuery = it) },
                        onRefresh = { doujinViewModel.loadDoujins(reset = true, isPullToRefresh = true) },
                        onLoadMore = { doujinViewModel.loadDoujins(reset = false) },
                        onOpenDoujin = { summary ->
                            doujinViewModel.openDoujin(summary)
                            navController.navigate(Routes.DOUJIN_READER)
                        },
                        onOpenCloudflareWebView = { url ->
                            doujinViewModel.setCloudflareWebUrl(url)
                            navController.navigate(Routes.CLOUDFLARE_WEB)
                        }
                    )
                }

                composable(Routes.DOUJIN_READER) {
                    if (isDecoySafeMode) {
                        LaunchedEffect(Unit) { navController.popBackStack(Routes.EXPLORE, inclusive = false) }
                        return@composable
                    }
                    val readerState by doujinViewModel.doujinReaderState.collectAsStateWithLifecycle()
                    val settings by doujinViewModel.settings.collectAsStateWithLifecycle()
                    val favoriteKeys by doujinViewModel.doujinFavoriteKeys.collectAsStateWithLifecycle()
                    val downloadedKeys by doujinViewModel.downloadedDoujinKeys.collectAsStateWithLifecycle()
                    val activeTasks by doujinViewModel.activeDownloadTasks.collectAsStateWithLifecycle()

                    val activeKey = readerState.summary?.uniqueKey
                    val activeDl = activeTasks.firstOrNull { it.key == activeKey }
                    DoujinReaderScreen(
                        detail = readerState.detail,
                        isLoading = readerState.isLoading,
                        errorMessage = readerState.errorMessage,
                        cloudflareUrl = readerState.cloudflareUrl,
                        initialPage = readerState.initialPage,
                        readingMode = settings.readingMode,
                        isFavorite = activeKey != null && favoriteKeys.contains(activeKey),
                        isDownloaded = activeKey != null && downloadedKeys.contains(activeKey),
                        activeDownload = activeDl,
                        volumeKeyEvents = doujinViewModel.volumeKeyEvents,
                        onResolvePageUrl = doujinViewModel::resolveDoujinPageUrl,
                        onSetReadingMode = doujinViewModel::setReadingMode,
                        onPageChanged = { page, total ->
                            if (activeKey != null) doujinViewModel.saveDoujinProgress(activeKey, page, total)
                        },
                        onToggleFavorite = doujinViewModel::toggleDoujinFavorite,
                        onDownloadDoujin = doujinViewModel::downloadDoujinOffline,
                        onSearchTagInDoujins = { tag ->
                            doujinViewModel.loadDoujins(reset = true, customQuery = tag)
                            navController.popBackStack(Routes.DOUJINS, inclusive = false)
                        },
                        onOpenCloudflare = { url ->
                            doujinViewModel.setCloudflareWebUrl(url)
                            navController.navigate(Routes.CLOUDFLARE_WEB)
                        },
                        onRetry = doujinViewModel::retryOpenDoujin,
                        onBack = { navController.popBackStack() }
                    )
                }

                composable(Routes.REELS) {
                    val reelsState by reelsViewModel.reelsState.collectAsStateWithLifecycle()
                    val settings by reelsViewModel.settings.collectAsStateWithLifecycle()
                    val favoriteIds by reelsViewModel.favoriteIds.collectAsStateWithLifecycle()
                    val downloadingIds by reelsViewModel.downloadingPostIds.collectAsStateWithLifecycle()
                    val downloadedIds by reelsViewModel.downloadedPostIds.collectAsStateWithLifecycle()

                    ReelsScreen(
                        state = reelsState,
                        okHttpClient = reelsViewModel.okHttpClient,
                        favoriteIds = if (isDecoySafeMode) emptySet() else favoriteIds,
                        downloadingIds = if (isDecoySafeMode) emptySet() else downloadingIds,
                        downloadedIds = if (isDecoySafeMode) emptySet() else downloadedIds,
                        muteByDefault = settings.muteVideosByDefault,
                        volumeKeyEvents = reelsViewModel.volumeKeyEvents,
                        onLoadMore = { reelsViewModel.loadReels(reset = false) },
                        onRefresh = { reelsViewModel.loadReels(reset = true) },
                        onToggleFavorite = reelsViewModel::toggleFavorite,
                        onDownloadPost = reelsViewModel::downloadPost,
                        onCaptureSnapshot = reelsViewModel::captureVideoSnapshot,
                        onSearchTag = { tag ->
                            exploreViewModel.searchSingleTag(tag)
                            navController.popBackStack(Routes.EXPLORE, inclusive = false)
                        },
                        onBack = { navController.popBackStack() }
                    )
                }

                composable(Routes.SEARCH) {
                    val exploreState by exploreViewModel.exploreState.collectAsStateWithLifecycle()
                    val settings by exploreViewModel.settings.collectAsStateWithLifecycle()
                    val suggestions by exploreViewModel.autocomplete.collectAsStateWithLifecycle()
                    val isLoadingSuggestions by exploreViewModel.isLoadingAutocomplete.collectAsStateWithLifecycle()
                    val savedSearches by exploreViewModel.savedSearches.collectAsStateWithLifecycle()
                    val searchHistory by exploreViewModel.searchHistory.collectAsStateWithLifecycle()

                    val searchSourceLabel = when {
                        exploreState.isCrossSearch -> "All Sources"
                        settings.activeBooru == BooruSource.REDDIT -> "r/${settings.activeSubreddit}"
                        else -> settings.activeBooru.label
                    }
                    val isFreeTextSource = exploreState.isCrossSearch || settings.activeBooru in setOf(
                        BooruSource.REDGIFS,
                        BooruSource.REDDIT,
                        BooruSource.KEMONO,
                        BooruSource.COOMER
                    )
                    SearchScreen(
                        activeSourceLabel = searchSourceLabel,
                        useUnderscoreTags = !isFreeTextSource,
                        isRedGifsSource = !exploreState.isCrossSearch && settings.activeBooru == BooruSource.REDGIFS,
                        initialTags = exploreState.queryTags,
                        suggestions = suggestions,
                        isLoadingSuggestions = isLoadingSuggestions,
                        savedSearches = if (isDecoySafeMode) emptyList() else savedSearches,
                        searchHistory = if (isDecoySafeMode) emptyList() else searchHistory,
                        onQueryInputChange = exploreViewModel::requestAutocomplete,
                        onExecuteSearch = { tags ->
                            exploreViewModel.clearAutocomplete()
                            exploreViewModel.applySearchTags(tags)
                            navController.popBackStack(Routes.EXPLORE, inclusive = false)
                        },
                        onSaveSearch = { query -> exploreViewModel.saveSearch(query, query) },
                        onDeleteSavedSearch = exploreViewModel::deleteSavedSearch,
                        onDeleteHistoryItem = exploreViewModel::deleteSearchHistoryItem,
                        onClearHistory = exploreViewModel::clearSearchHistory,
                        onBack = {
                            exploreViewModel.clearAutocomplete()
                            navController.popBackStack()
                        }
                    )
                }

                composable(Routes.LIBRARY) {
                    val settings by libraryViewModel.settings.collectAsStateWithLifecycle()
                    val favorites by libraryViewModel.favorites.collectAsStateWithLifecycle()
                    val favoriteIds by libraryViewModel.favoriteIds.collectAsStateWithLifecycle()
                    val downloadedIds by libraryViewModel.downloadedIds.collectAsStateWithLifecycle()
                    val doujinFavorites by libraryViewModel.doujinFavorites.collectAsStateWithLifecycle()
                    val downloadedDoujinKeys by libraryViewModel.downloadedDoujinKeys.collectAsStateWithLifecycle()
                    val doujinProgressMap by libraryViewModel.doujinProgressMap.collectAsStateWithLifecycle()
                    val collections by libraryViewModel.collections.collectAsStateWithLifecycle()
                    val viewHistory by libraryViewModel.viewHistory.collectAsStateWithLifecycle()
                    val isImportingFavorites by libraryViewModel.isImportingFavorites.collectAsStateWithLifecycle()

                    LibraryScreen(
                        favorites = if (isDecoySafeMode) emptyList() else favorites,
                        favoriteIds = if (isDecoySafeMode) emptySet() else favoriteIds,
                        downloadedIds = if (isDecoySafeMode) emptySet() else downloadedIds,
                        doujinFavorites = if (isDecoySafeMode) emptyList() else doujinFavorites,
                        downloadedDoujinKeys = if (isDecoySafeMode) emptySet() else downloadedDoujinKeys,
                        doujinProgressMap = if (isDecoySafeMode) emptyMap() else doujinProgressMap,
                        collections = if (isDecoySafeMode) emptyList() else collections,
                        viewHistory = if (isDecoySafeMode) emptyList() else viewHistory,
                        gridColumns = settings.gridColumns,
                        isImportingFavorites = if (isDecoySafeMode) false else isImportingFavorites,
                        observeCollectionPosts = libraryViewModel::observePostsInCollection,
                        onOpenPost = { list, idx, title ->
                            viewerViewModel.openViewer(list, idx, title, fromExplore = false)
                            navController.navigate(Routes.VIEWER)
                        },
                        onOpenDoujin = { summary ->
                            if (!isDecoySafeMode) {
                                doujinViewModel.openDoujin(summary)
                                navController.navigate(Routes.DOUJIN_READER)
                            }
                        },
                        onCreateCollection = libraryViewModel::createCollection,
                        onDeleteCollection = libraryViewModel::deleteCollection,
                        onDownloadCollection = libraryViewModel::downloadCollectionPosts,
                        onPlayVideosAsReels = { posts, title ->
                            if (reelsViewModel.openReelsPlaylist(posts, title)) {
                                navController.navigate(Routes.REELS)
                            }
                        },
                        onImportAccountFavorites = libraryViewModel::importRule34AccountFavorites,
                        onClearHistory = libraryViewModel::clearViewHistory
                    )
                }

                composable(Routes.DOWNLOADS) {
                    val settings by downloadsViewModel.settings.collectAsStateWithLifecycle()
                    val downloadedMedia by downloadsViewModel.downloadedMedia.collectAsStateWithLifecycle()
                    val downloadedDoujins by downloadsViewModel.downloadedDoujins.collectAsStateWithLifecycle()
                    val activeTasks by downloadsViewModel.activeDownloadTasks.collectAsStateWithLifecycle()

                    DownloadsScreen(
                        downloadedMedia = if (isDecoySafeMode) emptyList() else downloadedMedia,
                        downloadedDoujins = if (isDecoySafeMode) emptyList() else downloadedDoujins,
                        activeTasks = if (isDecoySafeMode) emptyList() else activeTasks,
                        gridColumns = settings.gridColumns,
                        onRefreshScan = downloadsViewModel::syncExistingDownloads,
                        onOpenMedia = { list, idx ->
                            viewerViewModel.openViewer(list, idx, "Downloads", fromExplore = false)
                            navController.navigate(Routes.VIEWER)
                        },
                        onOpenOfflineDoujin = { entity ->
                            if (!isDecoySafeMode) {
                                doujinViewModel.openOfflineDoujin(entity)
                                navController.navigate(Routes.DOUJIN_READER)
                            }
                        },
                        onDeleteDoujin = downloadsViewModel::deleteOfflineDoujin
                    )
                }

                composable(Routes.WEB) {
                    if (isDecoySafeMode) {
                        LaunchedEffect(Unit) { navController.popBackStack(Routes.EXPLORE, inclusive = false) }
                        return@composable
                    }
                    WebModeScreen(
                        apiHelperMode = false,
                        onCredentialsDetected = { uid, key -> settingsViewModel.saveApiCredentials(uid, key) },
                        onMessage = vaultViewModel::showMessage,
                        onBack = { navController.popBackStack() }
                    )
                }

                composable(Routes.API_HELPER) {
                    if (isDecoySafeMode) {
                        LaunchedEffect(Unit) { navController.popBackStack(Routes.EXPLORE, inclusive = false) }
                        return@composable
                    }
                    WebModeScreen(
                        apiHelperMode = true,
                        onCredentialsDetected = { uid, key ->
                            settingsViewModel.saveApiCredentials(uid, key, reloadAfter = true)
                            navController.popBackStack()
                        },
                        onMessage = vaultViewModel::showMessage,
                        onBack = { navController.popBackStack() }
                    )
                }

                composable(Routes.CLOUDFLARE_WEB) {
                    if (isDecoySafeMode) {
                        LaunchedEffect(Unit) { navController.popBackStack(Routes.EXPLORE, inclusive = false) }
                        return@composable
                    }
                    val cloudflareUrl by doujinViewModel.cloudflareWebUrl.collectAsStateWithLifecycle()
                    WebModeScreen(
                        apiHelperMode = false,
                        initialUrl = cloudflareUrl,
                        cloudflareVerifyMode = true,
                        onCredentialsDetected = { _, _ -> },
                        onMessage = vaultViewModel::showMessage,
                        onBack = {
                            navController.popBackStack()
                            doujinViewModel.onCloudflareVerificationDone()
                        }
                    )
                }

                composable(Routes.SETTINGS) {
                    val settings by settingsViewModel.settings.collectAsStateWithLifecycle()
                    val storageBreakdown by settingsViewModel.storageBreakdown.collectAsStateWithLifecycle()
                    val isImportingFavorites by settingsViewModel.isImportingFavorites.collectAsStateWithLifecycle()
                    val availableUpdate by settingsViewModel.availableUpdate.collectAsStateWithLifecycle()
                    val updateInstallState by settingsViewModel.updateInstallState.collectAsStateWithLifecycle()

                    SettingsScreen(
                        settings = settings,
                        storageBreakdown = if (isDecoySafeMode) StorageBreakdown() else storageBreakdown,
                        isDecoySafeMode = isDecoySafeMode,
                        isImportingFavorites = if (isDecoySafeMode) false else isImportingFavorites,
                        onSaveApiCredentials = { uid, key -> settingsViewModel.saveApiCredentials(uid, key) },
                        onSaveGelbooruCredentials = settingsViewModel::saveGelbooruCredentials,
                        onTestConnection = settingsViewModel::testApiConnection,
                        onImportAccountFavorites = settingsViewModel::importRule34AccountFavorites,
                        onOpenApiWebHelper = { if (!isDecoySafeMode) navController.navigate(Routes.API_HELPER) },
                        onOpenWebMode = { if (!isDecoySafeMode) navController.navigate(Routes.WEB) },
                        onAddBlacklistTag = settingsViewModel::addBlacklistTag,
                        onRemoveBlacklistTag = settingsViewModel::removeBlacklistTag,
                        onSetGridColumns = settingsViewModel::setGridColumns,
                        onSetLayoutMode = settingsViewModel::setLayoutMode,
                        onSetAccentTheme = settingsViewModel::setAccentTheme,
                        onSetPureAmoledBlack = settingsViewModel::setPureAmoledBlack,
                        onSetDataSaver = settingsViewModel::setDataSaver,
                        onSetAutoPlayVideos = settingsViewModel::setAutoPlayVideos,
                        onSetMuteVideos = settingsViewModel::setMuteVideosByDefault,
                        onSetGridVideoPreview = settingsViewModel::setGridVideoPreview,
                        onSetGridVideoPreviewWifiOnly = settingsViewModel::setGridVideoPreviewWifiOnly,
                        onSetUseDohDns = settingsViewModel::setUseDohDns,
                        onSetRecordHistory = settingsViewModel::setRecordHistory,
                        onSetBiometricLock = settingsViewModel::setBiometricLock,
                        onSetPrivacyScreen = settingsViewModel::setPrivacyScreen,
                        onSetHideFromGallery = settingsViewModel::setHideFromGallery,
                        onSetDiscreetIcon = settingsViewModel::setDiscreetIcon,
                        onSetShowWebMode = settingsViewModel::setShowWebMode,
                        onSetVolumeButtonNav = settingsViewModel::setVolumeButtonNav,
                        onSetPanicShake = settingsViewModel::setPanicShakeEnabled,
                        onSaveVaultPins = settingsViewModel::setVaultPins,
                        onVerifyCurrentPrimaryPin = settingsViewModel::verifyCurrentPrimaryPin,
                        availableUpdate = availableUpdate,
                        updateInstallState = updateInstallState,
                        onCheckGithubUpdate = settingsViewModel::checkForGithubUpdate,
                        onDownloadAndInstallUpdate = { info, _ -> settingsViewModel.downloadAndInstallUpdate(info) },
                        onInstallReadyApk = { file, _ -> settingsViewModel.launchReadyUpdateInstall(file) },
                        onSetDefaultMinScore = settingsViewModel::setDefaultMinScore,
                        onExportBackup = settingsViewModel::exportBackupToUri,
                        onImportBackup = settingsViewModel::importBackupFromUri,
                        onClearCache = settingsViewModel::clearMediaCache,
                        onDeleteLargestDownloads = { settingsViewModel.deleteLargestDownloads() },
                        onDeleteOldDownloads = { settingsViewModel.deleteOldDownloads() },
                        onClearAllOfflineDoujins = settingsViewModel::clearAllOfflineDoujins
                    )
                }

                composable(Routes.VIEWER) {
                    val viewerContext by viewerViewModel.viewerContext.collectAsStateWithLifecycle()
                    val settings by viewerViewModel.settings.collectAsStateWithLifecycle()
                    val favoriteIds by viewerViewModel.favoriteIds.collectAsStateWithLifecycle()
                    val downloadingIds by viewerViewModel.downloadingPostIds.collectAsStateWithLifecycle()
                    val downloadedIds by viewerViewModel.downloadedPostIds.collectAsStateWithLifecycle()
                    val collections by viewerViewModel.collections.collectAsStateWithLifecycle()
                    val commentsMap by viewerViewModel.commentsMap.collectAsStateWithLifecycle()
                    val notesMap by viewerViewModel.notesMap.collectAsStateWithLifecycle()
                    val tagCategoryCache by viewerViewModel.tagCategoryCache.collectAsStateWithLifecycle()
                    val loadingCommentsPostKey by viewerViewModel.loadingCommentsPostKey.collectAsStateWithLifecycle()

                    // Sync newly paginated Explore posts into Viewer ONLY while Viewer is open in Explore mode
                    LaunchedEffect(viewerContext.canLoadMoreFromExplore) {
                        if (viewerContext.canLoadMoreFromExplore) {
                            exploreViewModel.exploreState
                                .map { it.posts }
                                .collect { posts -> viewerViewModel.syncExplorePosts(posts) }
                        }
                    }

                    ViewerScreen(
                        viewerContext = viewerContext,
                        settings = settings,
                        okHttpClient = viewerViewModel.okHttpClient,
                        favoriteIds = if (isDecoySafeMode) emptySet() else favoriteIds,
                        downloadingIds = if (isDecoySafeMode) emptySet() else downloadingIds,
                        downloadedIds = if (isDecoySafeMode) emptySet() else downloadedIds,
                        collections = if (isDecoySafeMode) emptyList() else collections,
                        commentsMap = commentsMap,
                        notesMap = notesMap,
                        tagCategoryCache = tagCategoryCache,
                        loadingCommentsPostKey = loadingCommentsPostKey,
                        volumeKeyEvents = viewerViewModel.volumeKeyEvents,
                        observeCollectionIdsForPost = viewerViewModel::observeCollectionIdsForPost,
                        onPageChanged = viewerViewModel::recordPostView,
                        onRequestMorePosts = { exploreViewModel.loadPosts(reset = false) },
                        onToggleFavorite = viewerViewModel::toggleFavorite,
                        onTogglePostInCollection = viewerViewModel::togglePostInCollection,
                        onCreateCollection = viewerViewModel::createCollection,
                        onDownloadPost = viewerViewModel::downloadPost,
                        onCaptureSnapshot = viewerViewModel::captureVideoSnapshot,
                        onDeletePrivateFile = viewerViewModel::deleteDownloadedPost,
                        onPrepareShareMedia = viewerViewModel::prepareShareableMedia,
                        onLoadPostDetails = viewerViewModel::loadPostDetails,
                        onSearchTag = { tag ->
                            exploreViewModel.searchSingleTag(tag)
                            navController.popBackStack(Routes.EXPLORE, inclusive = false)
                        },
                        onAddTagToSearch = { tag ->
                            exploreViewModel.addTagToCurrentSearch(tag)
                            navController.popBackStack(Routes.EXPLORE, inclusive = false)
                        },
                        onFollowCreator = viewerViewModel::toggleFollowCreator,
                        onBlacklistTag = viewerViewModel::addBlacklistTag,
                        onShowMessage = viewerViewModel::showMessage,
                        onBack = { navController.popBackStack() }
                    )
                }
            }
        }
    }
}
