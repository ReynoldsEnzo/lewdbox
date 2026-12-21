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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.r34browser.app.data.local.DownloadedDoujinEntity
import com.r34browser.app.data.local.DownloadedMediaEntity
import com.r34browser.app.data.local.toPost
import com.r34browser.app.data.local.toSummary
import com.r34browser.app.data.model.DownloadTaskProgress
import com.r34browser.app.data.model.MediaType
import com.r34browser.app.data.model.Post

private enum class DownloadFilter(val label: String) {
    ALL("Tout"),
    IMAGES("Images"),
    VIDEOS("Vidéos"),
    GIFS("GIF"),
    MANGAS("Mangas")
}

@Composable
fun DownloadsScreen(
    downloadedMedia: List<DownloadedMediaEntity>,
    downloadedDoujins: List<DownloadedDoujinEntity>,
    activeTasks: List<DownloadTaskProgress>,
    gridColumns: Int,
    onRefreshScan: () -> Unit,
    onOpenMedia: (List<Post>, Int) -> Unit,
    onOpenOfflineDoujin: (DownloadedDoujinEntity) -> Unit,
    onDeleteDoujin: (DownloadedDoujinEntity) -> Unit
) {
    var searchQuery by remember { mutableStateOf("") }
    var filter by remember { mutableStateOf(DownloadFilter.ALL) }

    LaunchedEffect(Unit) {
        onRefreshScan()
    }

    val totalBytes = remember(downloadedMedia, downloadedDoujins) {
        downloadedMedia.sumOf { it.fileSizeBytes } + downloadedDoujins.sumOf { it.totalSizeBytes }
    }

    val filteredMediaPosts = remember(downloadedMedia, searchQuery, filter) {
        val q = searchQuery.trim().lowercase()
        downloadedMedia
            .filter { item ->
                val typeOk = when (filter) {
                    DownloadFilter.ALL -> true
                    DownloadFilter.IMAGES -> item.mediaType == MediaType.IMAGE.name
                    DownloadFilter.VIDEOS -> item.mediaType == MediaType.VIDEO.name
                    DownloadFilter.GIFS -> item.mediaType == MediaType.GIF.name
                    DownloadFilter.MANGAS -> false
                }
                val queryOk = q.isBlank() ||
                    item.tags.lowercase().contains(q) ||
                    item.fileName.lowercase().contains(q) ||
                    item.id.toString().contains(q)
                typeOk && queryOk
            }
            .map { it.toPost() }
    }

    val filteredDoujins = remember(downloadedDoujins, searchQuery, filter) {
        val q = searchQuery.trim().lowercase()
        if (filter != DownloadFilter.ALL && filter != DownloadFilter.MANGAS) return@remember emptyList()
        downloadedDoujins.filter { d ->
            q.isBlank() ||
                d.title.lowercase().contains(q) ||
                d.tags.lowercase().contains(q)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        // Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column {
                Text("Téléchargements", style = MaterialTheme.typography.titleLarge)
                Text(
                    text = "${downloadedMedia.size} média(s) • ${downloadedDoujins.size} manga(s) • ${formatBytes(totalBytes)}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            IconButton(onClick = onRefreshScan) {
                Icon(Icons.Default.Refresh, contentDescription = "Rescanner les fichiers")
            }
        }

        // Active download queue banner
        if (activeTasks.isNotEmpty()) {
            Card(
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 4.dp)
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    activeTasks.forEach { task ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = task.title,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "${task.current}/${task.total}",
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                fontSize = 11.sp
                            )
                        }
                        if (task.total > 0) {
                            LinearProgressIndicator(
                                progress = { (task.current.toFloat() / task.total.toFloat()).coerceIn(0f, 1f) },
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }
            }
        }

        // Offline search bar
        OutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            placeholder = { Text("Rechercher hors-ligne par tag, titre ou #ID...", fontSize = 13.sp) },
            singleLine = true,
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
            trailingIcon = {
                if (searchQuery.isNotBlank()) {
                    IconButton(onClick = { searchQuery = "" }) {
                        Icon(Icons.Default.Close, contentDescription = "Effacer", modifier = Modifier.size(18.dp))
                    }
                }
            },
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 4.dp)
        )

        // Filter chips
        LazyRow(
            contentPadding = PaddingValues(horizontal = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.padding(bottom = 6.dp)
        ) {
            items(DownloadFilter.entries) { f ->
                val countLabel = when (f) {
                    DownloadFilter.MANGAS -> "${f.label} (${downloadedDoujins.size})"
                    DownloadFilter.ALL -> "${f.label} (${downloadedMedia.size + downloadedDoujins.size})"
                    else -> f.label
                }
                FilterChip(
                    selected = filter == f,
                    onClick = { filter = f },
                    label = { Text(countLabel, fontSize = 12.sp) }
                )
            }
        }

        // Content
        if (filter == DownloadFilter.MANGAS) {
            if (filteredDoujins.isEmpty()) {
                EmptyDownloadsView(
                    title = "Aucun manga téléchargé",
                    subtitle = "Ouvre un doujinshi dans l'onglet Mangas et touche l'icône Télécharger pour le lire 100 % hors-ligne ici."
                )
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(2),
                    contentPadding = PaddingValues(10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    items(filteredDoujins, key = { it.uniqueKey }) { d ->
                        Box {
                            DoujinCoverCard(
                                item = d.toSummary(),
                                isFavorite = false,
                                isDownloaded = true,
                                onClick = { onOpenOfflineDoujin(d) }
                            )
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.9f),
                                modifier = Modifier
                                    .align(Alignment.BottomEnd)
                                    .padding(8.dp)
                                    .clickable { onDeleteDoujin(d) }
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Delete,
                                    contentDescription = "Supprimer",
                                    tint = MaterialTheme.colorScheme.onErrorContainer,
                                    modifier = Modifier
                                        .padding(4.dp)
                                        .size(16.dp)
                                )
                            }
                        }
                    }
                }
            }
        } else if (filteredMediaPosts.isEmpty() && filteredDoujins.isEmpty()) {
            EmptyDownloadsView(
                title = "Aucun téléchargement trouvé",
                subtitle = "Tous tes téléchargements (Galerie Samsung ET mode Privé .nomedia) apparaissent automatiquement ici, consultables même hors-ligne."
            )
        } else {
            Column(modifier = Modifier.fillMaxSize()) {
                // Horizontal carousel of offline mangas at top when in ALL mode
                if (filter == DownloadFilter.ALL && filteredDoujins.isNotEmpty()) {
                    Text(
                        text = "Mangas hors-ligne (${filteredDoujins.size})",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 4.dp)
                    )
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 8.dp)
                    ) {
                        items(filteredDoujins, key = { "row_${it.uniqueKey}" }) { d ->
                            Box(modifier = Modifier.width(126.dp)) {
                                DoujinCoverCard(
                                    item = d.toSummary(),
                                    isFavorite = false,
                                    isDownloaded = true,
                                    onClick = { onOpenOfflineDoujin(d) }
                                )
                            }
                        }
                    }
                }

                if (filteredMediaPosts.isNotEmpty()) {
                    PostsStaggeredGrid(
                        posts = filteredMediaPosts,
                        columns = gridColumns,
                        favoriteIds = emptySet(),
                        downloadedIds = emptySet(),
                        isLoadingMore = false,
                        endReached = true,
                        showScrollToTopButton = true,
                        onPostClick = { idx -> onOpenMedia(filteredMediaPosts, idx) },
                        onLoadMore = {}
                    )
                }
            }
        }
    }
}

@Composable
private fun EmptyDownloadsView(title: String, subtitle: String) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(28.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = Icons.Default.Download,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.7f),
                modifier = Modifier.size(48.dp)
            )
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

private fun formatBytes(bytes: Long): String {
    if (bytes < 1024L) return "$bytes o"
    val kb = bytes / 1024.0
    if (kb < 1024.0) return "%.1f Ko".format(kb)
    val mb = kb / 1024.0
    if (mb < 1024.0) return "%.1f Mo".format(mb)
    return "%.2f Go".format(mb / 1024.0)
}
