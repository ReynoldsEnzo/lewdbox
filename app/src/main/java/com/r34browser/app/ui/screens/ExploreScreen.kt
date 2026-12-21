package com.r34browser.app.ui.screens

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridItemSpan
import androidx.compose.foundation.lazy.staggeredgrid.itemsIndexed
import androidx.compose.foundation.lazy.staggeredgrid.rememberLazyStaggeredGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Collections
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.DownloadDone
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.ViewAgenda
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material3.AlertDialog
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
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.r34browser.app.R34Application
import com.r34browser.app.data.local.CollectionEntity
import com.r34browser.app.data.local.FollowedCreatorEntity
import com.r34browser.app.data.local.SavedSearchEntity
import com.r34browser.app.data.model.BooruSource
import com.r34browser.app.data.model.FormatFilter
import com.r34browser.app.data.model.LayoutMode
import com.r34browser.app.data.model.MediaFilter
import com.r34browser.app.data.model.MediaType
import com.r34browser.app.data.model.Post
import com.r34browser.app.data.model.SearchPreset
import com.r34browser.app.data.model.SortMode
import com.r34browser.app.data.prefs.AppSettings
import com.r34browser.app.ui.ExploreUiState
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExploreScreen(
    state: ExploreUiState,
    settings: AppSettings,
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
        AlertDialog(
            onDismissRequest = { showBatchCollectionDialog = false },
            title = { Text("Add ${selectedIds.size} post(s) to Collection") },
            text = {
                if (collections.isEmpty()) {
                    Text(
                        "Create a collection in the Library tab first.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        collections.forEach { col ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable {
                                        val chosen = visiblePosts.filter { selectedIds.contains(it.postKey) }
                                        onBatchAddToCollection(chosen, col.id, col.name)
                                        selectedIds = emptySet()
                                        showBatchCollectionDialog = false
                                    }
                                    .padding(horizontal = 10.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Default.Collections, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(10.dp))
                                Text(col.name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showBatchCollectionDialog = false }) { Text("Close") }
            }
        )
    }

    if (showSavePresetDialog) {
        AlertDialog(
            onDismissRequest = { showSavePresetDialog = false },
            title = { Text("Save Quick Preset") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Saves current tags (${state.displayQuery.ifBlank { "All" }}), filter (${state.mediaFilter.label}), and sort (${state.sortMode.label}) as a 1-tap shortcut.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = newPresetLabel,
                        onValueChange = { newPresetLabel = it },
                        placeholder = { Text("e.g. Top 3D Loops") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (newPresetLabel.isNotBlank()) {
                            onSaveSearchPreset(newPresetLabel)
                            newPresetLabel = ""
                            showSavePresetDialog = false
                        }
                    }
                ) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { showSavePresetDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (showFollowedDialog) {
        AlertDialog(
            onDismissRequest = { showFollowedDialog = false },
            title = { Text("Following (${followedCreators.size})") },
            text = {
                if (followedCreators.isEmpty()) {
                    Text(
                        "You aren't following any artists or tags yet. Open a post → Tags → tap a tag → \"Follow\".",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        followedCreators.forEach { creator ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable {
                                        showFollowedDialog = false
                                        onOpenFollowedCreator(creator)
                                    }
                                    .padding(horizontal = 8.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(creator.label, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                                    Text(
                                        BooruSource.fromName(creator.source).label,
                                        fontSize = 11.sp,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                                IconButton(
                                    onClick = { onDeleteFollowedCreator(creator.uniqueKey) },
                                    modifier = Modifier.size(30.dp)
                                ) {
                                    Icon(Icons.Default.Delete, contentDescription = "Unfollow", modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showFollowedDialog = false }) { Text("Close") }
            }
        )
    }

    if (showAddSubDialog) {
        AlertDialog(
            onDismissRequest = { showAddSubDialog = false },
            title = { Text("Add a subreddit") },
            text = {
                OutlinedTextField(
                    value = newSubInput,
                    onValueChange = { newSubInput = it },
                    placeholder = { Text("e.g. hentai, nsfw_gif, rule34...") },
                    prefix = { Text("r/") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (newSubInput.isNotBlank()) {
                            onAddSubreddit(newSubInput)
                            newSubInput = ""
                            showAddSubDialog = false
                        }
                    }
                ) { Text("Open") }
            },
            dismissButton = {
                TextButton(onClick = { showAddSubDialog = false }) { Text("Cancel") }
            }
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
                    IconButton(
                        onClick = {
                            showBatchCollectionDialog = true
                        }
                    ) {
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
            // Top Search Pill & Quick Actions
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

                // Reels vertical video feed button
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primaryContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f))
                ) {
                    IconButton(
                        onClick = onOpenReels,
                        modifier = Modifier.size(46.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.PlayCircle,
                            contentDescription = "Video Reels",
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                }

                // Layout toggle (Grid vs Feed)
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                ) {
                    IconButton(
                        onClick = onToggleLayout,
                        modifier = Modifier.size(46.dp)
                    ) {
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

                // Sort menu button
                Box {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                    ) {
                        IconButton(
                            onClick = { showSortMenu = true },
                            modifier = Modifier.size(46.dp)
                        ) {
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

        // Multi-Booru source selector row (with Cross-Search chip)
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
                        Icon(
                            Icons.Default.Public,
                            contentDescription = null,
                            modifier = Modifier.size(14.dp)
                        )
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

        // Reddit Subreddit Picker Bar when Reddit source is active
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

        // Media Filter Chips + Surprise Random + Format Filters + Quick Presets
        LazyRow(
            contentPadding = PaddingValues(horizontal = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(bottom = 4.dp)
        ) {
            item {
                AssistChip(
                    onClick = onTriggerSurpriseRandom,
                    leadingIcon = {
                        Icon(
                            Icons.Default.Shuffle,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(14.dp)
                        )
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
            // Quick Format Filters (Vertical, Landscape, Long Comic, With Sound, HD+)
            items(FormatFilter.entries.filter { it != FormatFilter.ALL }) { fmt ->
                val isSelected = state.formatFilter == fmt
                FilterChip(
                    selected = isSelected,
                    onClick = {
                        onFormatFilterChange(if (isSelected) FormatFilter.ALL else fmt)
                    },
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
                        Icon(
                            Icons.Default.AutoAwesome,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(14.dp)
                        )
                    },
                    label = { Text("For You", fontSize = 12.sp) }
                )
            }
            item {
                AssistChip(
                    onClick = { showFollowedDialog = true },
                    leadingIcon = {
                        Icon(
                            Icons.Default.Notifications,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(14.dp)
                        )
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
            // Pinned Quick Presets
            items(settings.searchPresets, key = { "preset_${it.id}" }) { preset ->
                InputChip(
                    selected = false,
                    onClick = { onApplySearchPreset(preset) },
                    leadingIcon = {
                        Icon(
                            Icons.Default.Bolt,
                            contentDescription = null,
                            tint = Color(0xFFFDE047),
                            modifier = Modifier.size(14.dp)
                        )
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
                        Icon(
                            Icons.Default.Bookmark,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(14.dp)
                        )
                    },
                    label = {
                        Text(
                            text = saved.label,
                            fontSize = 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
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
                            Text(
                                "No results found",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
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

private fun isOnWifi(context: Context): Boolean {
    val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return false
    val network = cm.activeNetwork ?: return false
    val caps = cm.getNetworkCapabilities(network) ?: return false
    return caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
        caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
}

@Composable
private fun rememberIsOnWifi(context: Context): Boolean {
    var onWifi by remember(context) { mutableStateOf(isOnWifi(context)) }
    DisposableEffect(context) {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        if (cm == null) {
            onDispose { }
        } else {
            val callback = object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: Network) {
                    onWifi = isOnWifi(context)
                }

                override fun onLost(network: Network) {
                    onWifi = isOnWifi(context)
                }

                override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) {
                    onWifi = caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
                        caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
                }
            }
            val registered = runCatching {
                cm.registerDefaultNetworkCallback(callback)
                true
            }.getOrDefault(false)
            onDispose {
                if (registered) runCatching { cm.unregisterNetworkCallback(callback) }
            }
        }
    }
    return onWifi
}

@androidx.annotation.OptIn(UnstableApi::class)
@Composable
fun PostsStaggeredGrid(
    posts: List<Post>,
    columns: Int,
    favoriteIds: Set<String>,
    downloadedIds: Set<String> = emptySet(),
    selectedIds: Set<String> = emptySet(),
    showSourceBadge: Boolean = false,
    enableVideoPreview: Boolean = false,
    videoPreviewWifiOnly: Boolean = true,
    isLoadingMore: Boolean,
    endReached: Boolean,
    scrollToTopTrigger: Int = 0,
    showScrollToTopButton: Boolean = false,
    onPostClick: (Int) -> Unit,
    onPostLongClick: ((Post) -> Unit)? = null,
    onLoadMore: () -> Unit,
    modifier: Modifier = Modifier
) {
    val gridState = rememberLazyStaggeredGridState()
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val config = LocalConfiguration.current

    // Adaptive columns for Landscape, Tablets, Foldables, and Samsung DeX
    val adaptiveColumns = remember(columns, config.screenWidthDp) {
        val base = columns.coerceIn(2, 4)
        when {
            config.screenWidthDp >= 900 -> (base + 3).coerceIn(4, 6)
            config.screenWidthDp >= 600 -> (base + 2).coerceIn(3, 5)
            else -> base
        }
    }

    val isWifiConnected = if (enableVideoPreview && videoPreviewWifiOnly) {
        rememberIsOnWifi(context)
    } else {
        true
    }
    val previewAllowed = enableVideoPreview && (!videoPreviewWifiOnly || isWifiConnected)

    val previewPlayer = remember(previewAllowed) {
        if (!previewAllowed) {
            null
        } else {
            val appClient = (context.applicationContext as? R34Application)?.okHttpClient
            val builder = ExoPlayer.Builder(context)
            if (appClient != null) {
                builder.setMediaSourceFactory(DefaultMediaSourceFactory(OkHttpDataSource.Factory(appClient)))
            }
            builder.build().apply {
                volume = 0f
                repeatMode = Player.REPEAT_MODE_ONE
                playWhenReady = true
            }
        }
    }

    DisposableEffect(lifecycleOwner, previewPlayer) {
        val player = previewPlayer
        if (player == null) {
            onDispose { }
        } else {
            val observer = LifecycleEventObserver { _, event ->
                if (event == Lifecycle.Event.ON_PAUSE) {
                    player.pause()
                }
            }
            lifecycleOwner.lifecycle.addObserver(observer)
            onDispose {
                lifecycleOwner.lifecycle.removeObserver(observer)
                player.release()
            }
        }
    }

    val activePreviewPostId by remember(posts, previewAllowed) {
        derivedStateOf {
            if (!previewAllowed || gridState.isScrollInProgress) return@derivedStateOf null
            val visibleIndices = gridState.layoutInfo.visibleItemsInfo.map { it.index }
            visibleIndices.firstNotNullOfOrNull { idx ->
                val p = posts.getOrNull(idx)
                if (p != null && p.mediaType == MediaType.VIDEO && !p.fileUrl.contains(".m3u8", ignoreCase = true)) {
                    p.id
                } else {
                    null
                }
            }
        }
    }

    LaunchedEffect(activePreviewPostId, previewPlayer) {
        val player = previewPlayer ?: return@LaunchedEffect
        val target = posts.firstOrNull { it.id == activePreviewPostId }
        if (target != null) {
            val url = target.sampleUrl.ifBlank { target.fileUrl }
            player.setMediaItem(MediaItem.fromUri(url))
            player.prepare()
            player.playWhenReady = true
        } else {
            player.pause()
        }
    }

    val showBackToTop by remember {
        derivedStateOf { gridState.firstVisibleItemIndex >= 6 }
    }

    LaunchedEffect(scrollToTopTrigger) {
        if (scrollToTopTrigger > 0 && posts.isNotEmpty()) {
            gridState.animateScrollToItem(0)
        }
    }

    val shouldLoadMore by remember(posts.size, isLoadingMore, endReached) {
        derivedStateOf {
            val lastVisible = gridState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
            posts.isNotEmpty() && !isLoadingMore && !endReached && lastVisible >= posts.size - 10
        }
    }

    LaunchedEffect(shouldLoadMore) {
        if (shouldLoadMore) onLoadMore()
    }

    Box(modifier = modifier.fillMaxSize()) {
        LazyVerticalStaggeredGrid(
            columns = StaggeredGridCells.Fixed(adaptiveColumns),
            state = gridState,
            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalItemSpacing = 6.dp,
            modifier = Modifier.fillMaxSize()
        ) {
            itemsIndexed(posts, key = { _, post -> "${post.booruSource.name}_${post.id}_${post.isLocalFile}" }) { index, post ->
                PostGridCard(
                    post = post,
                    isFavorite = favoriteIds.contains(post.postKey),
                    isDownloaded = !post.isLocalFile && downloadedIds.contains(post.postKey),
                    isSelected = selectedIds.contains(post.postKey),
                    showSourceBadge = showSourceBadge,
                    previewPlayer = if (activePreviewPostId == post.id) previewPlayer else null,
                    onClick = { onPostClick(index) },
                    onLongClick = onPostLongClick?.let { handler -> { handler(post) } }
                )
            }

            if (isLoadingMore) {
                item(span = StaggeredGridItemSpan.FullLine) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(28.dp),
                            strokeWidth = 2.5.dp,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        }

        if (showScrollToTopButton) {
            AnimatedVisibility(
                visible = showBackToTop,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(16.dp)
            ) {
                SmallFloatingActionButton(
                    onClick = { scope.launch { gridState.animateScrollToItem(0) } },
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    shape = CircleShape
                ) {
                    Icon(Icons.Default.KeyboardArrowUp, contentDescription = "Scroll to top")
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@androidx.annotation.OptIn(UnstableApi::class)
@Composable
fun PostGridCard(
    post: Post,
    isFavorite: Boolean,
    isDownloaded: Boolean = false,
    isSelected: Boolean = false,
    showSourceBadge: Boolean = false,
    previewPlayer: ExoPlayer? = null,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null
) {
    val context = LocalContext.current
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(post.aspectRatio)
            .clip(RoundedCornerShape(12.dp))
            .then(
                if (isSelected) {
                    Modifier.border(2.5.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(12.dp))
                } else {
                    Modifier
                }
            )
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick
            )
    ) {
        AsyncImage(
            model = ImageRequest.Builder(context)
                .data(post.bestPreviewUrl)
                .crossfade(true)
                .build(),
            contentDescription = "Post #${post.id}",
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )

        if (previewPlayer != null) {
            AndroidView(
                factory = { ctx ->
                    PlayerView(ctx).apply {
                        useController = false
                        resizeMode = AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                        player = previewPlayer
                    }
                },
                update = { view ->
                    if (view.player !== previewPlayer) view.player = previewPlayer
                },
                modifier = Modifier.fillMaxSize()
            )
        }

        if (showSourceBadge && !isSelected) {
            Surface(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(6.dp),
                shape = RoundedCornerShape(6.dp),
                color = Color.Black.copy(alpha = 0.72f)
            ) {
                Text(
                    text = post.booruSource.shortLabel,
                    color = MaterialTheme.colorScheme.secondary,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                )
            }
        }

        if (isSelected) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.28f))
            )
            Icon(
                imageVector = Icons.Default.CheckCircle,
                contentDescription = "Selected",
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(6.dp)
                    .size(24.dp)
            )
        }

        // Subtle bottom gradient
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(34.dp)
                .align(Alignment.BottomCenter)
                .background(
                    Brush.verticalGradient(
                        listOf(Color.Transparent, Color.Black.copy(alpha = 0.72f))
                    )
                )
        )

        // Top-right media type + sound + gallery badge
        if (post.mediaType != MediaType.IMAGE || post.hasSound || post.galleryUrls.size > 1) {
            Surface(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(6.dp),
                shape = RoundedCornerShape(8.dp),
                color = Color.Black.copy(alpha = 0.74f)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    if (post.galleryUrls.size > 1) {
                        Icon(
                            imageVector = Icons.Default.Collections,
                            contentDescription = "Gallery",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(12.dp)
                        )
                        Text("${post.galleryUrls.size}", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    } else if (post.mediaType == MediaType.VIDEO) {
                        Icon(
                            imageVector = Icons.Default.PlayArrow,
                            contentDescription = "Video",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(13.dp)
                        )
                        Text("VID", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    } else if (post.mediaType == MediaType.GIF) {
                        Text("GIF", color = MaterialTheme.colorScheme.secondary, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    }
                    if (post.hasSound) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.VolumeUp,
                            contentDescription = "With sound",
                            tint = Color(0xFFFDE047),
                            modifier = Modifier.size(12.dp)
                        )
                    }
                }
            }
        }

        // Bottom-left score or Local badge
        Text(
            text = if (post.isLocalFile) "Local" else "★ ${post.score}",
            color = Color.White.copy(alpha = 0.92f),
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(horizontal = 7.dp, vertical = 4.dp)
        )

        // Bottom-right status icons
        Row(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(6.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (isDownloaded) {
                Icon(
                    imageVector = Icons.Default.DownloadDone,
                    contentDescription = "Downloaded",
                    tint = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.size(15.dp)
                )
            }
            if (isFavorite) {
                Icon(
                    imageVector = Icons.Default.Favorite,
                    contentDescription = "Favorite",
                    tint = Color(0xFFFF5C8A),
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}

@Composable
private fun PostsVerticalFeed(
    posts: List<Post>,
    dataSaver: Boolean,
    favoriteIds: Set<String>,
    downloadingIds: Set<String>,
    downloadedIds: Set<String>,
    isLoadingMore: Boolean,
    endReached: Boolean,
    scrollToTopTrigger: Int,
    onPostClick: (Int) -> Unit,
    onToggleFavorite: (Post) -> Unit,
    onDownloadPost: (Post) -> Unit,
    onLoadMore: () -> Unit
) {
    val listState = rememberLazyListState()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val showBackToTop by remember {
        derivedStateOf { listState.firstVisibleItemIndex >= 4 }
    }

    LaunchedEffect(scrollToTopTrigger) {
        if (scrollToTopTrigger > 0 && posts.isNotEmpty()) {
            listState.animateScrollToItem(0)
        }
    }

    val shouldLoadMore by remember(posts.size, isLoadingMore, endReached) {
        derivedStateOf {
            val lastVisible = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
            posts.isNotEmpty() && !isLoadingMore && !endReached && lastVisible >= posts.size - 5
        }
    }

    LaunchedEffect(shouldLoadMore) {
        if (shouldLoadMore) onLoadMore()
    }

    Box(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            state = listState,
            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            itemsIndexed(posts, key = { _, p -> "${p.booruSource.name}_${p.id}_${p.isLocalFile}" }) { index, post ->
                val isFav = favoriteIds.contains(post.postKey)
                val isDownloading = downloadingIds.contains(post.postKey)
                val isDownloaded = downloadedIds.contains(post.postKey)
                val imgUrl = when {
                    post.mediaType == MediaType.VIDEO -> post.bestPreviewUrl
                    post.mediaType == MediaType.GIF -> post.fileUrl
                    dataSaver -> post.sampleUrl.ifBlank { post.bestPreviewUrl }
                    else -> post.fileUrl
                }

                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.7f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(post.aspectRatio.coerceIn(0.6f, 1.7f))
                                .background(MaterialTheme.colorScheme.surfaceVariant)
                                .clickable { onPostClick(index) }
                        ) {
                            AsyncImage(
                                model = ImageRequest.Builder(context)
                                    .data(imgUrl)
                                    .crossfade(true)
                                    .build(),
                                contentDescription = "Post #${post.id}",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                            if (post.mediaType == MediaType.VIDEO) {
                                Surface(
                                    shape = CircleShape,
                                    color = Color.Black.copy(alpha = 0.65f),
                                    modifier = Modifier
                                        .align(Alignment.Center)
                                        .size(56.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = Icons.Default.PlayArrow,
                                            contentDescription = "Play video",
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(34.dp)
                                        )
                                    }
                                }
                            }
                            if (post.mediaType != MediaType.IMAGE || post.hasSound) {
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = Color.Black.copy(alpha = 0.74f),
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(10.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        if (post.mediaType == MediaType.VIDEO) {
                                            Text("VIDEO", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 11.sp)
                                        } else if (post.mediaType == MediaType.GIF) {
                                            Text("GIF", color = MaterialTheme.colorScheme.secondary, fontWeight = FontWeight.Bold, fontSize = 11.sp)
                                        }
                                        if (post.hasSound) {
                                            Icon(
                                                imageVector = Icons.AutoMirrored.Filled.VolumeUp,
                                                contentDescription = "Sound",
                                                tint = Color(0xFFFDE047),
                                                modifier = Modifier.size(14.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "#${post.id}  •  ★ ${post.score}  •  ${post.width}×${post.height}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = post.tags.take(6).joinToString("  "),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            IconButton(onClick = { onToggleFavorite(post) }) {
                                Icon(
                                    imageVector = if (isFav) Icons.Default.Favorite else Icons.Outlined.FavoriteBorder,
                                    contentDescription = "Favorite",
                                    tint = if (isFav) Color(0xFFFF5C8A) else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }

                            IconButton(
                                onClick = { onDownloadPost(post) },
                                enabled = !isDownloading
                            ) {
                                if (isDownloading) {
                                    CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                                } else {
                                    Icon(
                                        imageVector = if (isDownloaded) Icons.Default.DownloadDone else Icons.Default.Download,
                                        contentDescription = "Download",
                                        tint = if (isDownloaded) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (isLoadingMore) {
                item {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(28.dp),
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        }

        AnimatedVisibility(
            visible = showBackToTop,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(16.dp)
        ) {
            SmallFloatingActionButton(
                onClick = { scope.launch { listState.animateScrollToItem(0) } },
                containerColor = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                shape = CircleShape
            ) {
                Icon(Icons.Default.KeyboardArrowUp, contentDescription = "Back to top")
            }
        }
    }
}

@Composable
private fun ApiSetupPromptCard(
    message: String?,
    showWebMode: Boolean,
    onOpenApiSetup: () -> Unit,
    onOpenWebMode: () -> Unit,
    onRetry: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(20.dp),
        contentAlignment = Alignment.Center
    ) {
        Card(
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f))
        ) {
            Column(
                modifier = Modifier.padding(22.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primaryContainer,
                        modifier = Modifier.size(42.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Default.Key,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text(
                            text = "Rule34 API Key (100% Free)",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "No subscription required",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }

                Text(
                    text = message ?: "rule34.xxx now requires a free User ID + API Key to access its fast API.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Text(
                    text = "1. Sign in to your free rule34.xxx account\n2. The app auto-detects your key in 1 tap\n3. Enjoy fast browsing, HD videos, favorites, and unlimited downloads!",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface
                )

                Button(
                    onClick = onOpenApiSetup,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(Icons.Default.Key, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Get Free API Key")
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (showWebMode) {
                        OutlinedButton(
                            onClick = onOpenWebMode,
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Default.Language, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Web Mode", maxLines = 1)
                        }
                    }
                    OutlinedButton(
                        onClick = onRetry,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Retry", maxLines = 1)
                    }
                }
            }
        }
    }
}
