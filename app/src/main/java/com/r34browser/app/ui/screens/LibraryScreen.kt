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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.r34browser.app.data.local.CollectionEntity
import com.r34browser.app.data.model.MediaType
import com.r34browser.app.data.model.Post
import kotlinx.coroutines.flow.Flow

private enum class LocalFavFilter(val label: String) {
    ALL("Tout"),
    IMAGES("Images"),
    VIDEOS("Vidéos"),
    GIFS("GIF")
}

@Composable
fun LibraryScreen(
    favorites: List<Post>,
    favoriteIds: Set<Long>,
    downloadedIds: Set<Long>,
    privateDownloads: List<Post>,
    collections: List<CollectionEntity>,
    viewHistory: List<Post>,
    gridColumns: Int,
    isImportingFavorites: Boolean,
    observeCollectionPosts: (Long) -> Flow<List<Post>>,
    onOpenPost: (List<Post>, Int, String) -> Unit,
    onCreateCollection: (String) -> Unit,
    onDeleteCollection: (Long) -> Unit,
    onDownloadCollection: (List<Post>) -> Unit,
    onImportAccountFavorites: () -> Unit,
    onClearHistory: () -> Unit,
    onRefreshPrivateDownloads: () -> Unit
) {
    var selectedTab by remember { mutableIntStateOf(0) }
    var activeCollection by remember { mutableStateOf<CollectionEntity?>(null) }
    var showCreateDialog by remember { mutableStateOf(false) }
    var newCollectionName by remember { mutableStateOf("") }

    // Local favorites filter & sort state
    var favSearchQuery by remember { mutableStateOf("") }
    var favTypeFilter by remember { mutableStateOf(LocalFavFilter.ALL) }
    var favSortByScore by remember { mutableStateOf(false) }

    val filteredFavorites = remember(favorites, favSearchQuery, favTypeFilter, favSortByScore) {
        val q = favSearchQuery.trim().lowercase()
        val base = favorites.filter { post ->
            val typeOk = when (favTypeFilter) {
                LocalFavFilter.ALL -> true
                LocalFavFilter.IMAGES -> post.mediaType == MediaType.IMAGE
                LocalFavFilter.VIDEOS -> post.mediaType == MediaType.VIDEO
                LocalFavFilter.GIFS -> post.mediaType == MediaType.GIF
            }
            val queryOk = q.isBlank() ||
                post.id.toString().contains(q) ||
                post.tags.any { it.lowercase().contains(q) }
            typeOk && queryOk
        }
        if (favSortByScore) base.sortedByDescending { it.score } else base
    }

    LaunchedEffect(selectedTab) {
        if (selectedTab == 3) {
            onRefreshPrivateDownloads()
        }
    }

    if (showCreateDialog) {
        AlertDialog(
            onDismissRequest = { showCreateDialog = false },
            title = { Text("Nouvelle collection") },
            text = {
                OutlinedTextField(
                    value = newCollectionName,
                    onValueChange = { newCollectionName = it },
                    placeholder = { Text("Nom du dossier (ex: Top, Vidéos...)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (newCollectionName.isNotBlank()) {
                            onCreateCollection(newCollectionName)
                            newCollectionName = ""
                            showCreateDialog = false
                        }
                    }
                ) {
                    Text("Créer")
                }
            },
            dismissButton = {
                TextButton(onClick = { showCreateDialog = false }) {
                    Text("Annuler")
                }
            }
        )
    }

    val openedCollection = activeCollection
    if (openedCollection != null) {
        val collectionPosts by remember(openedCollection.id) {
            observeCollectionPosts(openedCollection.id)
        }.collectAsState(initial = emptyList())

        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = { activeCollection = null }) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Retour")
                }
                Text(
                    text = "${openedCollection.name} (${collectionPosts.size})",
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f)
                )
                if (collectionPosts.isNotEmpty()) {
                    TextButton(onClick = { onDownloadCollection(collectionPosts) }) {
                        Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Tout DL", fontSize = 12.sp)
                    }
                }
            }
            if (collectionPosts.isEmpty()) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        "Aucun post dans cette collection.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                PostsStaggeredGrid(
                    posts = collectionPosts,
                    columns = gridColumns,
                    favoriteIds = favoriteIds,
                    downloadedIds = downloadedIds,
                    isLoadingMore = false,
                    endReached = true,
                    onPostClick = { idx -> onOpenPost(collectionPosts, idx, openedCollection.name) },
                    onLoadMore = {}
                )
            }
        }
        return
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text("Bibliothèque", style = MaterialTheme.typography.titleLarge)
            when (selectedTab) {
                0 -> TextButton(
                    onClick = onImportAccountFavorites,
                    enabled = !isImportingFavorites
                ) {
                    if (isImportingFavorites) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                    } else {
                        Icon(Icons.Default.CloudDownload, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Importer r34", fontSize = 12.sp)
                    }
                }
                1 -> TextButton(onClick = { showCreateDialog = true }) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Collection")
                }
                2 -> if (viewHistory.isNotEmpty()) {
                    TextButton(onClick = onClearHistory) {
                        Text("Effacer")
                    }
                }
                3 -> IconButton(onClick = onRefreshPrivateDownloads) {
                    Icon(Icons.Default.Refresh, contentDescription = "Actualiser")
                }
            }
        }

        ScrollableTabRow(
            selectedTabIndex = selectedTab,
            containerColor = MaterialTheme.colorScheme.surface,
            edgePadding = 8.dp
        ) {
            Tab(
                selected = selectedTab == 0,
                onClick = { selectedTab = 0 },
                text = { Text("Favoris (${favorites.size})") }
            )
            Tab(
                selected = selectedTab == 1,
                onClick = { selectedTab = 1 },
                text = { Text("Collections (${collections.size})") }
            )
            Tab(
                selected = selectedTab == 2,
                onClick = { selectedTab = 2 },
                text = { Text("Historique") }
            )
            Tab(
                selected = selectedTab == 3,
                onClick = { selectedTab = 3 },
                text = { Text("Hors-ligne (${privateDownloads.size})") }
            )
        }

        when (selectedTab) {
            0 -> {
                if (favorites.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text("Aucun favori pour l'instant", style = MaterialTheme.typography.titleMedium)
                            Text(
                                "Tous tes favoris sont stockés localement et sans limite. Tu peux aussi importer tes favoris existants depuis ton compte rule34.xxx !",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            OutlinedButton(
                                onClick = onImportAccountFavorites,
                                enabled = !isImportingFavorites
                            ) {
                                Icon(Icons.Default.CloudDownload, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Importer mes favoris rule34.xxx")
                            }
                        }
                    }
                } else {
                    Column(modifier = Modifier.fillMaxSize()) {
                        // Local Favorites Search & Filter bar
                        OutlinedTextField(
                            value = favSearchQuery,
                            onValueChange = { favSearchQuery = it },
                            placeholder = { Text("Filtrer mes favoris par tag ou #ID...", fontSize = 13.sp) },
                            singleLine = true,
                            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
                            trailingIcon = {
                                if (favSearchQuery.isNotBlank()) {
                                    IconButton(onClick = { favSearchQuery = "" }) {
                                        Icon(Icons.Default.Close, contentDescription = "Effacer", modifier = Modifier.size(18.dp))
                                    }
                                }
                            },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                        )

                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 10.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.padding(bottom = 4.dp)
                        ) {
                            items(LocalFavFilter.entries) { f ->
                                FilterChip(
                                    selected = favTypeFilter == f,
                                    onClick = { favTypeFilter = f },
                                    label = { Text(f.label, fontSize = 12.sp) }
                                )
                            }
                            item {
                                FilterChip(
                                    selected = favSortByScore,
                                    onClick = { favSortByScore = !favSortByScore },
                                    label = { Text(if (favSortByScore) "Tri: Score ★" else "Tri: Récents", fontSize = 12.sp) }
                                )
                            }
                        }

                        if (filteredFavorites.isEmpty()) {
                            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                Text("Aucun favori ne correspond à ce filtre.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        } else {
                            PostsStaggeredGrid(
                                posts = filteredFavorites,
                                columns = gridColumns,
                                favoriteIds = favoriteIds,
                                downloadedIds = downloadedIds,
                                isLoadingMore = false,
                                endReached = true,
                                showScrollToTopButton = true,
                                onPostClick = { idx -> onOpenPost(filteredFavorites, idx, "Favoris") },
                                onLoadMore = {}
                            )
                        }
                    }
                }
            }

            1 -> {
                if (collections.isEmpty()) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text("Aucune collection", style = MaterialTheme.typography.titleMedium)
                            Text(
                                "Crée des dossiers personnalisés pour trier tes favoris.",
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Button(onClick = { showCreateDialog = true }) {
                                Icon(Icons.Default.Add, contentDescription = null)
                                Spacer(Modifier.width(6.dp))
                                Text("Créer une collection")
                            }
                        }
                    }
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        items(collections, key = { it.id }) { col ->
                            val postsInCol by remember(col.id) {
                                observeCollectionPosts(col.id)
                            }.collectAsState(initial = emptyList())

                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.surface,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { activeCollection = col }
                            ) {
                                Row(
                                    modifier = Modifier.padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Folder,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(28.dp)
                                    )
                                    Spacer(Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = col.name,
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        Text(
                                            text = "${postsInCol.size} post(s)",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    if (postsInCol.isNotEmpty()) {
                                        IconButton(onClick = { onDownloadCollection(postsInCol) }) {
                                            Icon(
                                                imageVector = Icons.Default.Download,
                                                contentDescription = "Tout télécharger",
                                                tint = MaterialTheme.colorScheme.primary
                                            )
                                        }
                                    }
                                    IconButton(onClick = { onDeleteCollection(col.id) }) {
                                        Icon(
                                            imageVector = Icons.Default.Delete,
                                            contentDescription = "Supprimer",
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            2 -> {
                if (viewHistory.isEmpty()) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text(
                            "Historique vide",
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                } else {
                    PostsStaggeredGrid(
                        posts = viewHistory,
                        columns = gridColumns,
                        favoriteIds = favoriteIds,
                        downloadedIds = downloadedIds,
                        isLoadingMore = false,
                        endReached = true,
                        showScrollToTopButton = true,
                        onPostClick = { idx -> onOpenPost(viewHistory, idx, "Historique") },
                        onLoadMore = {}
                    )
                }
            }

            3 -> {
                if (privateDownloads.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text("Aucun fichier privé hors-ligne", style = MaterialTheme.typography.titleMedium)
                            Text(
                                "Active « Téléchargements privés (.nomedia) » dans Réglages pour enregistrer tes médias ici sans qu'ils apparaissent dans la Galerie Samsung.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                } else {
                    PostsStaggeredGrid(
                        posts = privateDownloads,
                        columns = gridColumns,
                        favoriteIds = emptySet(),
                        downloadedIds = emptySet(),
                        isLoadingMore = false,
                        endReached = true,
                        showScrollToTopButton = true,
                        onPostClick = { idx -> onOpenPost(privateDownloads, idx, "Hors-ligne") },
                        onLoadMore = {}
                    )
                }
            }
        }
    }
}
