package com.r34browser.app.ui.screens

import android.app.Activity
import android.content.Intent
import android.content.pm.ActivityInfo
import android.net.Uri
import android.view.WindowManager
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AutoStories
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.DownloadDone
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Hd
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.ScreenRotation
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.Slideshow
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import coil.imageLoader
import coil.request.ImageRequest
import com.r34browser.app.data.local.CollectionEntity
import com.r34browser.app.data.model.BooruSource
import com.r34browser.app.data.model.MediaType
import com.r34browser.app.data.model.Post
import com.r34browser.app.data.model.PostComment
import com.r34browser.app.data.model.PostNote
import com.r34browser.app.data.model.TagCategory
import com.r34browser.app.data.prefs.AppSettings
import com.r34browser.app.ui.ViewerContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import kotlin.random.Random

private val SLIDESHOW_SECONDS = listOf(0, 3, 5, 8)

@Composable
fun ViewerScreen(
    viewerContext: ViewerContext,
    settings: AppSettings,
    okHttpClient: OkHttpClient,
    favoriteIds: Set<String>,
    downloadingIds: Set<String>,
    downloadedIds: Set<String>,
    collections: List<CollectionEntity>,
    commentsMap: Map<String, List<PostComment>>,
    notesMap: Map<String, List<PostNote>>,
    tagCategoryCache: Map<String, TagCategory>,
    loadingCommentsPostKey: String?,
    volumeKeyEvents: Flow<Int>,
    observeCollectionIdsForPost: (String) -> Flow<Set<Long>>,
    onPageChanged: (Post) -> Unit,
    onRequestMorePosts: () -> Unit,
    onToggleFavorite: (Post) -> Unit,
    onTogglePostInCollection: (Post, Long, Boolean) -> Unit,
    onCreateCollection: (String) -> Unit,
    onDownloadPost: (Post) -> Unit,
    onCaptureSnapshot: (Post, Long) -> Unit,
    onDeletePrivateFile: (Post) -> Unit,
    onPrepareShareMedia: suspend (Post) -> Result<Pair<Uri, String>>,
    onLoadPostDetails: (Post) -> Unit,
    onSearchTag: (String) -> Unit,
    onAddTagToSearch: (String) -> Unit,
    onFollowCreator: (BooruSource, String, String) -> Unit,
    onBlacklistTag: (String) -> Unit,
    onShowMessage: (String) -> Unit,
    onBack: () -> Unit
) {
    val posts = viewerContext.posts
    if (posts.isEmpty()) {
        LaunchedEffect(Unit) { onBack() }
        Box(modifier = Modifier.fillMaxSize().background(Color.Black))
        return
    }

    val pagerState = rememberPagerState(
        initialPage = viewerContext.initialIndex.coerceIn(0, posts.lastIndex),
        pageCount = { posts.size }
    )
    var showOverlay by remember { mutableStateOf(true) }
    var forceHd by remember { mutableStateOf(!settings.dataSaver) }
    var showDetailsSheet by remember { mutableStateOf(false) }
    var showCollectionDialog by remember { mutableStateOf(false) }
    var showShareMenu by remember { mutableStateOf(false) }
    var isPreparingShare by remember { mutableStateOf(false) }
    var selectedTagForAction by remember { mutableStateOf<String?>(null) }
    var isCurrentPageZoomed by remember { mutableStateOf(false) }
    var dismissProgress by remember { mutableFloatStateOf(0f) }
    var slideshowIdx by remember { mutableIntStateOf(0) }
    var comicModeOverrides by remember { mutableStateOf<Map<String, Boolean>>(emptyMap()) }
    var isLandscapeLocked by remember { mutableStateOf(false) }
    var galleryPageIndex by remember { mutableIntStateOf(0) }

    val slideshowIntervalSec = SLIDESHOW_SECONDS[slideshowIdx]
    val currentPost = posts.getOrNull(pagerState.currentPage) ?: posts.first()
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()

    DisposableEffect(Unit) {
        onDispose {
            (context as? Activity)?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
    }

    LaunchedEffect(volumeKeyEvents, posts.size) {
        volumeKeyEvents.collect { dir ->
            val target = (pagerState.currentPage + dir).coerceIn(0, posts.lastIndex)
            if (target != pagerState.currentPage) {
                pagerState.animateScrollToPage(target)
            }
        }
    }

    DisposableEffect(showOverlay) {
        val window = (context as? Activity)?.window
        val controller = window?.let { WindowCompat.getInsetsController(it, it.decorView) }
        controller?.systemBarsBehavior =
            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        if (showOverlay) {
            controller?.show(WindowInsetsCompat.Type.systemBars())
        } else {
            controller?.hide(WindowInsetsCompat.Type.systemBars())
        }
        onDispose {
            controller?.show(WindowInsetsCompat.Type.systemBars())
            window?.let { w ->
                val lp = w.attributes
                if (lp.screenBrightness >= 0f) {
                    lp.screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
                    w.attributes = lp
                }
            }
        }
    }

    LaunchedEffect(pagerState.currentPage, posts.size, forceHd) {
        isCurrentPageZoomed = false
        dismissProgress = 0f
        galleryPageIndex = 0
        val post = posts.getOrNull(pagerState.currentPage)
        if (post != null) {
            onPageChanged(post)
        }
        if (viewerContext.canLoadMoreFromExplore && pagerState.currentPage >= posts.size - 5) {
            onRequestMorePosts()
        }
        listOf(pagerState.currentPage + 1, pagerState.currentPage + 2).forEach { nextIdx ->
            val nextPost = posts.getOrNull(nextIdx)
            if (nextPost != null && nextPost.mediaType != MediaType.VIDEO && !nextPost.isLocalFile) {
                val url = when {
                    nextPost.mediaType == MediaType.GIF -> nextPost.fileUrl
                    forceHd -> nextPost.fileUrl
                    else -> nextPost.sampleUrl.ifBlank { nextPost.fileUrl }
                }
                context.imageLoader.enqueue(ImageRequest.Builder(context).data(url).build())
            }
        }
    }

    LaunchedEffect(slideshowIntervalSec, pagerState.currentPage, posts.size) {
        if (slideshowIntervalSec > 0) {
            delay(slideshowIntervalSec * 1000L)
            val next = pagerState.currentPage + 1
            if (next < posts.size) {
                pagerState.animateScrollToPage(next)
            } else {
                slideshowIdx = 0
                onShowMessage("Slideshow finished")
            }
        }
    }

    LaunchedEffect(showDetailsSheet, currentPost.postKey) {
        if (showDetailsSheet) {
            onLoadPostDetails(currentPost)
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = (1f - dismissProgress * 0.5f).coerceIn(0.4f, 1f)))
    ) {
        HorizontalPager(
            state = pagerState,
            userScrollEnabled = !isCurrentPageZoomed,
            beyondViewportPageCount = 1,
            modifier = Modifier.fillMaxSize()
        ) { pageIdx ->
            val post = posts[pageIdx]
            val isActivePage = pagerState.currentPage == pageIdx
            val useComicReader = post.mediaType == MediaType.IMAGE &&
                (comicModeOverrides[post.postKey] ?: post.isLongStripComic)

            when {
                post.mediaType == MediaType.VIDEO -> {
                    VideoPostPage(
                        post = post,
                        isActive = isActivePage,
                        autoPlay = settings.autoPlayVideos,
                        muteByDefault = settings.muteVideosByDefault,
                        okHttpClient = okHttpClient,
                        showOverlay = showOverlay,
                        onCaptureSnapshot = { posMs -> onCaptureSnapshot(post, posMs) },
                        onShowMessage = onShowMessage,
                        onToggleOverlay = { showOverlay = !showOverlay }
                    )
                }

                useComicReader -> {
                    TiledComicImagePage(
                        post = post,
                        okHttpClient = okHttpClient,
                        showOverlay = showOverlay,
                        onZoomChanged = { zoomed ->
                            if (isActivePage) isCurrentPageZoomed = zoomed
                        },
                        onFallbackToStandard = {
                            comicModeOverrides = comicModeOverrides + (post.postKey to false)
                        },
                        onTap = { showOverlay = !showOverlay }
                    )
                }

                else -> {
                    val activePost = if (isActivePage && post.galleryUrls.size > 1) {
                        val gUrl = post.galleryUrls[galleryPageIndex.coerceIn(0, post.galleryUrls.lastIndex)]
                        post.copy(fileUrl = gUrl, sampleUrl = gUrl, previewUrl = gUrl)
                    } else post
                    ZoomableImagePage(
                        post = activePost,
                        forceHd = forceHd,
                        onZoomChanged = { zoomed ->
                            if (isActivePage) isCurrentPageZoomed = zoomed
                        },
                        onDismissProgress = { prog ->
                            if (isActivePage) dismissProgress = prog
                        },
                        onSwipeDismiss = onBack,
                        onTap = { showOverlay = !showOverlay }
                    )
                }
            }
        }

        // Top floating bar
        AnimatedVisibility(
            visible = showOverlay && dismissProgress < 0.1f,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.TopCenter)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.84f), Color.Transparent)))
                    .statusBarsPadding()
                    .padding(horizontal = 6.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = Color.White)
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (currentPost.isLocalFile) {
                            currentPost.tags.firstOrNull() ?: "Local file"
                        } else {
                            "#${currentPost.id}  (${pagerState.currentPage + 1}/${posts.size})"
                        },
                        color = Color.White,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = if (currentPost.isLocalFile) {
                            "Offline  •  ${pagerState.currentPage + 1}/${posts.size}"
                        } else {
                            "${currentPost.width}×${currentPost.height}  •  ★ ${currentPost.score}"
                        },
                        color = Color.White.copy(alpha = 0.78f),
                        style = MaterialTheme.typography.labelMedium
                    )
                }

                if (posts.size > 1) {
                    IconButton(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            val candidates = posts.indices.filter { it != pagerState.currentPage }
                            if (candidates.isNotEmpty()) {
                                val nextIdx = candidates[Random.nextInt(candidates.size)]
                                scope.launch { pagerState.scrollToPage(nextIdx) }
                            }
                        }
                    ) {
                        Icon(Icons.Default.Shuffle, contentDescription = "Random post", tint = Color.White.copy(alpha = 0.85f))
                    }
                }

                IconButton(
                    onClick = {
                        isLandscapeLocked = !isLandscapeLocked
                        (context as? Activity)?.requestedOrientation = if (isLandscapeLocked) {
                            ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                        } else {
                            ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                        }
                    }
                ) {
                    Icon(
                        imageVector = Icons.Default.ScreenRotation,
                        contentDescription = "Toggle Landscape/Portrait",
                        tint = if (isLandscapeLocked) MaterialTheme.colorScheme.primary else Color.White.copy(alpha = 0.8f)
                    )
                }

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (slideshowIntervalSec > 0) MaterialTheme.colorScheme.primary.copy(alpha = 0.25f) else Color.Transparent,
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .clickable {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            slideshowIdx = (slideshowIdx + 1) % SLIDESHOW_SECONDS.size
                            val sec = SLIDESHOW_SECONDS[slideshowIdx]
                            onShowMessage(if (sec > 0) "Slideshow enabled (${sec}s)" else "Slideshow stopped")
                        }
                        .padding(horizontal = 8.dp, vertical = 6.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.Slideshow,
                            contentDescription = "Slideshow",
                            tint = if (slideshowIntervalSec > 0) MaterialTheme.colorScheme.primary else Color.White,
                            modifier = Modifier.size(20.dp)
                        )
                        if (slideshowIntervalSec > 0) {
                            Spacer(Modifier.width(3.dp))
                            Text(
                                text = "${slideshowIntervalSec}s",
                                color = MaterialTheme.colorScheme.primary,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }

                if (currentPost.mediaType == MediaType.IMAGE) {
                    val isComicActive = comicModeOverrides[currentPost.postKey] ?: currentPost.isLongStripComic
                    IconButton(
                        onClick = {
                            val next = !isComicActive
                            comicModeOverrides = comicModeOverrides + (currentPost.postKey to next)
                            onShowMessage(if (next) "HD Comic mode enabled (vertical scroll)" else "Standard image mode")
                        }
                    ) {
                        Icon(
                            imageVector = Icons.Default.AutoStories,
                            contentDescription = "HD Comic Mode",
                            tint = if (isComicActive) MaterialTheme.colorScheme.primary else Color.White.copy(alpha = 0.65f)
                        )
                    }
                }

                if (!currentPost.isLocalFile && currentPost.mediaType == MediaType.IMAGE) {
                    IconButton(onClick = { forceHd = !forceHd }) {
                        Icon(
                            imageVector = Icons.Default.Hd,
                            contentDescription = "Toggle HD",
                            tint = if (forceHd) MaterialTheme.colorScheme.primary else Color.White.copy(alpha = 0.55f)
                        )
                    }
                }

                Box {
                    IconButton(onClick = { showShareMenu = true }, enabled = !isPreparingShare) {
                        if (isPreparingShare) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = Color.White)
                        } else {
                            Icon(Icons.Default.Share, contentDescription = "Share", tint = Color.White)
                        }
                    }
                    DropdownMenu(expanded = showShareMenu, onDismissRequest = { showShareMenu = false }) {
                        DropdownMenuItem(
                            text = { Text("Share media file (image / video)") },
                            onClick = {
                                showShareMenu = false
                                scope.launch {
                                    isPreparingShare = true
                                    val res = onPrepareShareMedia(currentPost)
                                    isPreparingShare = false
                                    res.onSuccess { (uri, mime) ->
                                        val intent = Intent(Intent.ACTION_SEND).apply {
                                            type = mime
                                            putExtra(Intent.EXTRA_STREAM, uri)
                                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                        }
                                        context.startActivity(Intent.createChooser(intent, "Share media"))
                                    }.onFailure { err ->
                                        onShowMessage("Share error: ${err.message}")
                                    }
                                }
                            }
                        )
                        if (!currentPost.isLocalFile) {
                            DropdownMenuItem(
                                text = { Text("Share web link") },
                                onClick = {
                                    showShareMenu = false
                                    val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                        type = "text/plain"
                                        putExtra(Intent.EXTRA_TEXT, currentPost.webUrl)
                                    }
                                    context.startActivity(Intent.createChooser(shareIntent, "Share link"))
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Open in browser") },
                                onClick = {
                                    showShareMenu = false
                                    runCatching {
                                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(currentPost.webUrl)))
                                    }
                                }
                            )
                        }
                    }
                }
            }
        }

        if (showOverlay && currentPost.galleryUrls.size > 1 && dismissProgress < 0.1f) {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = Color.Black.copy(alpha = 0.78f),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(bottom = 86.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    TextButton(
                        onClick = { galleryPageIndex = (galleryPageIndex - 1).coerceAtLeast(0) },
                        enabled = galleryPageIndex > 0
                    ) { Text("◀ Prev", color = Color.White, fontSize = 12.sp) }
                    Text(
                        text = "Gallery ${galleryPageIndex + 1} / ${currentPost.galleryUrls.size}",
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp
                    )
                    TextButton(
                        onClick = { galleryPageIndex = (galleryPageIndex + 1).coerceAtMost(currentPost.galleryUrls.lastIndex) },
                        enabled = galleryPageIndex < currentPost.galleryUrls.lastIndex
                    ) { Text("Next ▶", color = Color.White, fontSize = 12.sp) }
                }
            }
        }

        // Bottom floating action bar
        AnimatedVisibility(
            visible = showOverlay && dismissProgress < 0.1f,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.BottomCenter)
        ) {
            val isFav = favoriteIds.contains(currentPost.postKey)
            val isDownloading = downloadingIds.contains(currentPost.postKey)
            val isDownloaded = downloadedIds.contains(currentPost.postKey)

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.85f))))
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 14.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (currentPost.isLocalFile) {
                    ViewerActionButton(
                        icon = Icons.Default.Delete,
                        label = "Delete",
                        tint = MaterialTheme.colorScheme.error,
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            onDeletePrivateFile(currentPost)
                            onBack()
                        }
                    )
                } else {
                    ViewerActionButton(
                        icon = if (isFav) Icons.Default.Favorite else Icons.Outlined.FavoriteBorder,
                        label = if (isFav) "Liked" else "Favorite",
                        tint = if (isFav) Color(0xFFFF5C8A) else Color.White,
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            onToggleFavorite(currentPost)
                        }
                    )

                    ViewerActionButton(
                        icon = Icons.Default.CreateNewFolder,
                        label = "Collection",
                        tint = Color.White,
                        onClick = { showCollectionDialog = true }
                    )

                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .clickable(enabled = !isDownloading) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onDownloadPost(currentPost)
                            }
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        if (isDownloading) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(24.dp),
                                strokeWidth = 2.5.dp,
                                color = MaterialTheme.colorScheme.primary
                            )
                        } else {
                            Icon(
                                imageVector = if (isDownloaded) Icons.Default.DownloadDone else Icons.Default.Download,
                                contentDescription = "Download",
                                tint = if (isDownloaded) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                        Spacer(Modifier.height(3.dp))
                        Text(
                            text = if (isDownloaded) "Saved" else "Download",
                            color = Color.White,
                            fontSize = 11.sp
                        )
                    }

                    ViewerActionButton(
                        icon = Icons.Default.Info,
                        label = "Tags (${currentPost.tags.size})",
                        tint = Color.White,
                        onClick = { showDetailsSheet = true }
                    )
                }
            }
        }
    }

    if (showCollectionDialog && !currentPost.isLocalFile) {
        ViewerCollectionDialog(
            post = currentPost,
            collections = collections,
            observeCollectionIdsForPost = observeCollectionIdsForPost,
            onTogglePostInCollection = onTogglePostInCollection,
            onCreateCollection = onCreateCollection,
            onDismiss = { showCollectionDialog = false }
        )
    }

    if (showDetailsSheet && !currentPost.isLocalFile) {
        ViewerDetailsBottomSheet(
            post = currentPost,
            comments = commentsMap[currentPost.postKey].orEmpty(),
            notes = notesMap[currentPost.postKey].orEmpty(),
            tagCategoryCache = tagCategoryCache,
            isLoadingComments = loadingCommentsPostKey == currentPost.postKey,
            onSearchTag = onSearchTag,
            onSelectTag = { selectedTagForAction = it },
            onDismiss = { showDetailsSheet = false }
        )
    }

    val tagAction = selectedTagForAction
    if (tagAction != null) {
        ViewerTagActionDialog(
            tag = tagAction,
            booruSource = currentPost.booruSource,
            onSearchTag = {
                showDetailsSheet = false
                onSearchTag(it)
            },
            onAddTagToSearch = {
                showDetailsSheet = false
                onAddTagToSearch(it)
            },
            onFollowCreator = onFollowCreator,
            onBlacklistTag = onBlacklistTag,
            onDismiss = { selectedTagForAction = null }
        )
    }
}
