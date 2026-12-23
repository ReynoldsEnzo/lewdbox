package com.r34browser.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.ViewAgenda
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.r34browser.app.data.local.CollectionEntity
import com.r34browser.app.data.local.FollowedCreatorEntity
import com.r34browser.app.data.local.SavedSearchEntity
import com.r34browser.app.data.model.BooruSource
import com.r34browser.app.data.model.FormatFilter
import com.r34browser.app.data.model.LayoutMode
import com.r34browser.app.data.model.MediaFilter
import com.r34browser.app.data.model.Post
import com.r34browser.app.data.model.SearchPreset
import com.r34browser.app.data.model.SortMode
import com.r34browser.app.data.prefs.AppSettings
import com.r34browser.app.ui.ExploreUiState
import okhttp3.OkHttpClient

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExploreScreen(
    state: ExploreUiState,
    settings: AppSettings,
    okHttpClient: OkHttpClient,
    savedSearches: List<SavedSearchEntity>,
    followedCreators: List<FollowedCreatorEntity>,
    collections: List<CollectionEntity>,
    favoriteIds: Set<String>,
    downloadingIds: Set<String>,
    downloadedIds: Set<String>,
    scrollToTopTrigger: Int,
    onSelectBooru: (BooruSource) -> Unit,
    onToggleCrossSearch: () -> Unit,
    onSelectSubreddit: (String) -> Unit,
    onAddSubreddit: (String) -> Unit,
    onRemoveSubreddit: (String) -> Unit,
    onOpenForYou: () -> Unit,
    onTriggerSurpriseRandom: () -> Unit,
    onOpenFollowedCreator: (FollowedCreatorEntity) -> Unit,
    onDeleteFollowedCreator: (String) -> Unit,
    onOpenReels: () -> Unit,
    onOpenSearch: () -> Unit,
    onApplyQuickQuery: (String) -> Unit,
    onApplySearchPreset: (SearchPreset) -> Unit,
    onSaveSearchPreset: (String) -> Unit,
    onRemoveSearchPreset: (String) -> Unit,
    onClearSearch: () -> Unit,
    onRefresh: () -> Unit,
    onLoadMore: () -> Unit,
    onPostClick: (Int) -> Unit,
    onToggleFavorite: (Post) -> Unit,
    onDownloadPost: (Post) -> Unit,
    onBatchFavorite: (List<Post>) -> Unit,
    onBatchDownload: (List<Post>) -> Unit,
    onBatchAddToCollection: (List<Post>, Long, String) -> Unit,
    onSortChange: (SortMode) -> Unit,
    onMediaFilterChange: (MediaFilter) -> Unit,
    onFormatFilterChange: (FormatFilter) -> Unit,
    onToggleLayout: () -> Unit,
    onOpenApiSetup: () -> Unit,
    onOpenWebMode: () -> Unit
) {
    var showSortMenu by remember { mutableStateOf(false) }
    var showAddSubDialog by remember { mutableStateOf(false) }
    var showFollowedDialog by remember { mutableStateOf(false) }
    var showBatchCollectionDialog by remember { mutableStateOf(false) }
    var showSavePresetDialog by remember { mutableStateOf(false) }
    var newSubInput by remember { mutableStateOf("") }
    var newPresetLabel by remember { mutableStateOf("") }
    var selectedIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    val isSelectionMode = selectedIds.isNotEmpty()
    val haptic = LocalHapticFeedback.current
    val visiblePosts = state.visiblePosts

    if (showBatchCollectionDialog) {
        BatchCollectionDialog(
            selectedCount = selectedIds.size,
            collections = collections,
            onSelectCollection = { col ->
                val chosen = visiblePosts.filter { selectedIds.contains(it.postKey) }
                onBatchAddToCollection(chosen, col.id, col.name)
                selectedIds = emptySet()
                showBatchCollectionDialog = false
            },
            onDismiss = { showBatchCollectionDialog = false }
        )
    }

    if (showSavePresetDialog) {
        SavePresetDialog(
            state = state,
            label = newPresetLabel,
            onLabelChange = { newPresetLabel = it },
            onConfirm = {
                if (newPresetLabel.isNotBlank()) {
                    onSaveSearchPreset(newPresetLabel)
                    newPresetLabel = ""
                    showSavePresetDialog = false
                }
            },
            onDismiss = { showSavePresetDialog = false }
        )
    }

    if (showFollowedDialog) {
        FollowedCreatorsDialog(
            followedCreators = followedCreators,
            onOpenCreator = { creator ->
                showFollowedDialog = false
                onOpenFollowedCreator(creator)
            },
            onDeleteCreator = onDeleteFollowedCreator,
            onDismiss = { showFollowedDialog = false }
        )
    }

    if (showAddSubDialog) {
        AddSubredditDialog(
            subredditInput = newSubInput,
            onInputChange = { newSubInput = it },
            onConfirm = {
                if (newSubInput.isNotBlank()) {
                    onAddSubreddit(newSubInput)
                    newSubInput = ""
                    showAddSubDialog = false
                }
            },
            onDismiss = { showAddSubDialog = false }
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        if (isSelectionMode) {
            Surface(
                color = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = { selectedIds = emptySet() }) {
                        Icon(Icons.Default.Close, contentDescription = "Cancel", tint = MaterialTheme.colorScheme.onPrimaryContainer)
                    }
                    Text(
                        text = "${selectedIds.size} selected",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(
                        onClick = {
                            selectedIds = if (selectedIds.size == visiblePosts.size) {
                                emptySet()
                            } else {
                                visiblePosts.map { it.postKey }.toSet()
                            }
                        }
                    ) {
                        Icon(Icons.Default.SelectAll, contentDescription = "Select all", tint = MaterialTheme.colorScheme.onPrimaryContainer)
                    }
                    IconButton(onClick = { showBatchCollectionDialog = true }) {
                        Icon(Icons.Default.CreateNewFolder, contentDescription = "Add to collection", tint = MaterialTheme.colorScheme.onPrimaryContainer)
                    }
                    IconButton(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            val chosen = visiblePosts.filter { selectedIds.contains(it.postKey) }
                            onBatchFavorite(chosen)
                            selectedIds = emptySet()
                        }
                    ) {
                        Icon(Icons.Default.Favorite, contentDescription = "Add to favorites", tint = Color(0xFFFF5C8A))
                    }
                    IconButton(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            val chosen = visiblePosts.filter { selectedIds.contains(it.postKey) }
                            onBatchDownload(chosen)
                            selectedIds = emptySet()
                        }
                    ) {
                        Icon(Icons.Default.Download, contentDescription = "Download selected", tint = MaterialTheme.colorScheme.primary)
                    }
                }
            }
        } else {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .clip(RoundedCornerShape(24.dp))
                        .clickable(onClick = onOpenSearch),
                    shape = RoundedCornerShape(24.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.Search,
                            contentDescription = "Search",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = state.displayQuery.ifBlank {
                                if (state.isCrossSearch) {
                                    "Cross-Search across 6 sources..."
                                } else {
                                    when (settings.activeBooru) {
                                        BooruSource.REDDIT -> "Search in r/${settings.activeSubreddit}..."
                                        BooruSource.REDGIFS -> "Search on RedGIFs..."
                                        BooruSource.KEMONO -> "Search Kemono creators/posts..."
                                        BooruSource.COOMER -> "Search Coomer creators/posts..."
                                        else -> "Search ${settings.activeBooru.shortLabel} tags..."
                                    }
                                }
                            },
                            color = if (state.displayQuery.isBlank()) {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            } else {
                                MaterialTheme.colorScheme.onSurface
                            },
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.weight(1f)
                        )
                        if (state.queryTags.isNotEmpty()) {
                            IconButton(
                                onClick = onClearSearch,
                                modifier = Modifier.size(28.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = "Clear search",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }

                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primaryContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f))
                ) {
                    IconButton(onClick = onOpenReels, modifier = Modifier.size(46.dp)) {
                        Icon(
                            imageVector = Icons.Default.PlayCircle,
                            contentDescription = "Video Reels",
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                }

                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                ) {
                    IconButton(onClick = onToggleLayout, modifier = Modifier.size(46.dp)) {
                        Icon(
                            imageVector = if (settings.layoutMode == LayoutMode.GRID) {
                                Icons.Default.ViewAgenda
                            } else {
                                Icons.Default.GridView
                            },
                            contentDescription = "Toggle layout",
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                }

                Box {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                    ) {
                        IconButton(onClick = { showSortMenu = true }, modifier = Modifier.size(46.dp)) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.Sort,
                                contentDescription = "Sort",
                                tint = if (state.sortMode != SortMode.RECENT) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurface
                                }
                            )
                        }
                    }
                    DropdownMenu(
                        expanded = showSortMenu,
                        onDismissRequest = { showSortMenu = false }
                    ) {
                        SortMode.entries.forEach { mode ->
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = mode.label,
                                        fontWeight = if (state.sortMode == mode) FontWeight.Bold else FontWeight.Normal,
                                        color = if (state.sortMode == mode) {
                                            MaterialTheme.colorScheme.primary
                                        } else {
                                            MaterialTheme.colorScheme.onSurface
                                        }
                                    )
                                },
                                onClick = {
                                    showSortMenu = false
                                    onSortChange(mode)
                                }
                            )
                        }
                    }
                }
            }
        }

        // Multi-Booru source selector row
        LazyRow(
            contentPadding = PaddingValues(horizontal = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.padding(bottom = 2.dp)
        ) {
            item {
                FilterChip(
                    selected = state.isCrossSearch,
                    onClick = onToggleCrossSearch,
                    leadingIcon = {
                        Icon(Icons.Default.Public, contentDescription = null, modifier = Modifier.size(14.dp))
                    },
                    label = { Text("All", fontSize = 11.sp, fontWeight = FontWeight.Bold) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.secondary,
                        selectedLabelColor = MaterialTheme.colorScheme.onSecondary,
                        selectedLeadingIconColor = MaterialTheme.colorScheme.onSecondary
                    )
                )
            }
            items(BooruSource.entries) { src ->
                FilterChip(
                    selected = !state.isCrossSearch && settings.activeBooru == src,
                    onClick = { onSelectBooru(src) },
                    label = { Text(src.shortLabel, fontSize = 11.sp, fontWeight = FontWeight.SemiBold) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.primary,
                        selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                    )
                )
            }
        }

        if (!state.isCrossSearch && settings.activeBooru == BooruSource.REDDIT) {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.padding(bottom = 4.dp)
            ) {
                item {
                    AssistChip(
                        onClick = { showAddSubDialog = true },
                        leadingIcon = { Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp)) },
                        label = { Text("r/...", fontSize = 12.sp, fontWeight = FontWeight.Bold) }
                    )
                }
                items(settings.savedSubreddits, key = { "sub_$it" }) { sub ->
                    val isSelected = settings.activeSubreddit.equals(sub, ignoreCase = true)
                    InputChip(
                        selected = isSelected,
                        onClick = { onSelectSubreddit(sub) },
                        label = { Text("r/$sub", fontSize = 12.sp) },
                        trailingIcon = if (!isSelected && settings.savedSubreddits.size > 1) {
                            {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = "Remove",
                                    modifier = Modifier
                                        .size(14.dp)
                                        .clickable { onRemoveSubreddit(sub) }
                                )
                            }
                        } else null
                    )
                }
            }
        }

        // Filter & Quick Presets row
        LazyRow(
            contentPadding = PaddingValues(horizontal = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(bottom = 4.dp)
        ) {
            item {
                AssistChip(
                    onClick = onTriggerSurpriseRandom,
                    leadingIcon = {
                        Icon(Icons.Default.Shuffle, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(14.dp))
                    },
                    label = { Text("Random", fontSize = 12.sp, fontWeight = FontWeight.SemiBold) }
                )
            }
            if (settings.activeBooru != BooruSource.REDGIFS || state.isCrossSearch) {
                items(MediaFilter.entries) { filter ->
                    FilterChip(
                        selected = state.mediaFilter == filter,
                        onClick = { onMediaFilterChange(filter) },
                        label = { Text(filter.label, fontSize = 12.sp) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    )
                }
            }
            items(FormatFilter.entries.filter { it != FormatFilter.ALL }) { fmt ->
                val isSelected = state.formatFilter == fmt
                FilterChip(
                    selected = isSelected,
                    onClick = { onFormatFilterChange(if (isSelected) FormatFilter.ALL else fmt) },
                    label = { Text(fmt.label, fontSize = 11.sp) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                        selectedLabelColor = MaterialTheme.colorScheme.onSecondaryContainer
                    )
                )
            }
            item {
                AssistChip(
                    onClick = onOpenForYou,
                    leadingIcon = {
                        Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(14.dp))
                    },
                    label = { Text("For You", fontSize = 12.sp) }
                )
            }
            item {
                AssistChip(
                    onClick = { showFollowedDialog = true },
                    leadingIcon = {
                        Icon(Icons.Default.Notifications, contentDescription = null, tint = MaterialTheme.colorScheme.secondary, modifier = Modifier.size(14.dp))
                    },
                    label = { Text("Following (${followedCreators.size})", fontSize = 12.sp) }
                )
            }
            item {
                FilterChip(
                    selected = true,
                    onClick = { showSortMenu = true },
                    label = { Text("Sort: ${state.sortMode.label}", fontSize = 12.sp) }
                )
            }
            items(settings.searchPresets, key = { "preset_${it.id}" }) { preset ->
                InputChip(
                    selected = false,
                    onClick = { onApplySearchPreset(preset) },
                    leadingIcon = {
                        Icon(Icons.Default.Bolt, contentDescription = null, tint = Color(0xFFFDE047), modifier = Modifier.size(14.dp))
                    },
                    label = { Text(preset.label, fontSize = 11.sp, maxLines = 1) },
                    trailingIcon = {
                        Icon(
                            Icons.Default.Close,
                            contentDescription = "Remove preset",
                            modifier = Modifier
                                .size(13.dp)
                                .clickable { onRemoveSearchPreset(preset.id) }
                        )
                    }
                )
            }
            item {
                AssistChip(
                    onClick = { showSavePresetDialog = true },
                    leadingIcon = { Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(14.dp)) },
                    label = { Text("Preset", fontSize = 11.sp) }
                )
            }
            items(savedSearches.take(6), key = { "quick_saved_${it.id}" }) { saved ->
                AssistChip(
                    onClick = { onApplyQuickQuery(saved.query) },
                    leadingIcon = {
                        Icon(Icons.Default.Bookmark, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(14.dp))
                    },
                    label = {
                        Text(text = saved.label, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                )
            }
        }

        // Content area
        PullToRefreshBox(
            isRefreshing = state.isRefreshing,
            onRefresh = onRefresh,
            modifier = Modifier.fillMaxSize()
        ) {
            when {
                state.needsApiAuth -> {
                    ApiSetupPromptCard(
                        message = state.errorMessage,
                        showWebMode = settings.showWebMode,
                        onOpenApiSetup = onOpenApiSetup,
                        onOpenWebMode = onOpenWebMode,
                        onRetry = onRefresh
                    )
                }

                state.isLoading && state.posts.isEmpty() -> {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                            Spacer(Modifier.height(12.dp))
                            Text("Loading posts...", color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }

                state.errorMessage != null && state.posts.isEmpty() -> {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                        ) {
                            Column(
                                modifier = Modifier.padding(20.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Text(
                                    text = "Unable to load feed",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.error
                                )
                                Text(
                                    text = state.errorMessage,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Button(onClick = onRefresh) {
                                        Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("Retry")
                                    }
                                    if (settings.showWebMode) {
                                        OutlinedButton(onClick = onOpenWebMode) {
                                            Icon(Icons.Default.Language, contentDescription = null, modifier = Modifier.size(18.dp))
                                            Spacer(Modifier.width(6.dp))
                                            Text("Web Mode")
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                visiblePosts.isEmpty() -> {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text("No results found", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                            Text(
                                if (state.formatFilter != FormatFilter.ALL) {
                                    "No loaded posts match the \"${state.formatFilter.label}\" filter."
                                } else {
                                    "Try different tags or check your blacklist in Settings."
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (state.formatFilter != FormatFilter.ALL) {
                                OutlinedButton(onClick = { onFormatFilterChange(FormatFilter.ALL) }) {
                                    Text("Reset format filter")
                                }
                            } else if (state.queryTags.isNotEmpty()) {
                                OutlinedButton(onClick = onClearSearch) {
                                    Text("Reset search")
                                }
                            }
                        }
                    }
                }

                settings.layoutMode == LayoutMode.GRID -> {
                    PostsStaggeredGrid(
                        posts = visiblePosts,
                        columns = settings.gridColumns,
                        favoriteIds = favoriteIds,
                        downloadedIds = downloadedIds,
                        selectedIds = selectedIds,
                        showSourceBadge = state.isCrossSearch,
                        enableVideoPreview = settings.gridVideoPreview,
                        videoPreviewWifiOnly = settings.gridVideoPreviewWifiOnly,
                        okHttpClient = okHttpClient,
                        isLoadingMore = state.isLoadingMore,
                        endReached = state.endReached,
                        scrollToTopTrigger = scrollToTopTrigger,
                        showScrollToTopButton = true,
                        onPostClick = { idx ->
                            val clickedPost = visiblePosts[idx]
                            if (isSelectionMode) {
                                selectedIds = if (selectedIds.contains(clickedPost.postKey)) {
                                    selectedIds - clickedPost.postKey
                                } else {
                                    selectedIds + clickedPost.postKey
                                }
                            } else {
                                onPostClick(idx)
                            }
                        },
                        onPostLongClick = { post ->
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            selectedIds = if (selectedIds.contains(post.postKey)) {
                                selectedIds - post.postKey
                            } else {
                                selectedIds + post.postKey
                            }
                        },
                        onLoadMore = onLoadMore
                    )
                }

                else -> {
                    PostsVerticalFeed(
                        posts = visiblePosts,
                        dataSaver = settings.dataSaver,
                        favoriteIds = favoriteIds,
                        downloadingIds = downloadingIds,
                        downloadedIds = downloadedIds,
                        isLoadingMore = state.isLoadingMore,
                        endReached = state.endReached,
                        scrollToTopTrigger = scrollToTopTrigger,
                        onPostClick = onPostClick,
                        onToggleFavorite = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            onToggleFavorite(it)
                        },
                        onDownloadPost = onDownloadPost,
                        onLoadMore = onLoadMore
                    )
                }
            }
        }
    }
}
