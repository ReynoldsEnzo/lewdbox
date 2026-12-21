package com.r34browser.app.ui.screens

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.media.AudioManager
import android.net.Uri
import android.view.WindowManager
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoStories
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Brightness6
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.DownloadDone
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Hd
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.OpenInBrowser
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.ScreenRotation
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.Slideshow
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import coil.compose.AsyncImage
import coil.compose.SubcomposeAsyncImage
import coil.imageLoader
import coil.request.ImageRequest
import coil.size.Precision
import coil.size.Scale
import coil.size.Size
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
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.random.Random

private val PLAYBACK_SPEEDS = listOf(0.5f, 1.0f, 1.5f, 2.0f)
private val SLIDESHOW_SECONDS = listOf(0, 3, 5, 8)

private fun tagCategoryColors(cat: TagCategory): Pair<Color, Color> = when (cat) {
    TagCategory.ARTIST -> Color(0xFF3A2013) to Color(0xFFFDBA74)
    TagCategory.COPYRIGHT -> Color(0xFF2B1B3D) to Color(0xFFD8B4FE)
    TagCategory.CHARACTER -> Color(0xFF123020) to Color(0xFF86EFAC)
    TagCategory.META -> Color(0xFF15283F) to Color(0xFF93C5FD)
    TagCategory.GENERAL -> Color(0xFF1D242E) to Color(0xFFE2E8F0)
}

@kotlin.OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ViewerScreen(
    viewerContext: ViewerContext,
    settings: AppSettings,
    okHttpClient: OkHttpClient,
    favoriteIds: Set<String>,
    downloadingIds: Set<String>,
    downloadedIds: Set<String>,
    collections: List<CollectionEntity>,
    commentsMap: Map<Long, List<PostComment>>,
    notesMap: Map<Long, List<PostNote>>,
    tagCategoryCache: Map<String, TagCategory>,
    loadingCommentsPostId: Long?,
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
    var slideshowIdx by remember { mutableIntStateOf(0) } // 0 = off
    var comicModeOverrides by remember { mutableStateOf<Map<Long, Boolean>>(emptyMap()) }
    var isLandscapeLocked by remember { mutableStateOf(false) }
    var galleryPageIndex by remember { mutableIntStateOf(0) }

    val slideshowIntervalSec = SLIDESHOW_SECONDS[slideshowIdx]
    val currentPost = posts.getOrNull(pagerState.currentPage) ?: posts.first()
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()

    // Reset orientation on exit
    DisposableEffect(Unit) {
        onDispose {
            (context as? Activity)?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
    }

    // Volume buttons navigate posts when enabled
    LaunchedEffect(volumeKeyEvents, posts.size) {
        volumeKeyEvents.collect { dir ->
            val target = (pagerState.currentPage + dir).coerceIn(0, posts.lastIndex)
            if (target != pagerState.currentPage) {
                pagerState.animateScrollToPage(target)
            }
        }
    }

    // True AMOLED immersive fullscreen toggling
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
            // Reset screen brightness override if video brightness gesture changed it
            window?.let { w ->
                val lp = w.attributes
                if (lp.screenBrightness >= 0f) {
                    lp.screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
                    w.attributes = lp
                }
            }
        }
    }

    // Record view, trigger pagination, and preload next 2 images in Coil cache for instant swiping!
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
        // Preload page + 1 and page + 2
        listOf(pagerState.currentPage + 1, pagerState.currentPage + 2).forEach { nextIdx ->
            val nextPost = posts.getOrNull(nextIdx)
            if (nextPost != null && nextPost.mediaType != MediaType.VIDEO && !nextPost.isLocalFile) {
                val url = when {
                    nextPost.mediaType == MediaType.GIF -> nextPost.fileUrl
                    forceHd -> nextPost.fileUrl
                    else -> nextPost.sampleUrl.ifBlank { nextPost.fileUrl }
                }
                context.imageLoader.enqueue(
                    ImageRequest.Builder(context)
                        .data(url)
                        .build()
                )
            }
        }
    }

    // Slideshow auto-advance loop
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

    LaunchedEffect(showDetailsSheet, currentPost.id) {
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
                (comicModeOverrides[post.id] ?: post.isLongStripComic)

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
                            comicModeOverrides = comicModeOverrides + (post.id to false)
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
                    .background(
                        Brush.verticalGradient(
                            listOf(Color.Black.copy(alpha = 0.84f), Color.Transparent)
                        )
                    )
                    .statusBarsPadding()
                    .padding(horizontal = 6.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBack) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Back",
                        tint = Color.White
                    )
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

                // Random post jump button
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
                        Icon(
                            imageVector = Icons.Default.Shuffle,
                            contentDescription = "Random post",
                            tint = Color.White.copy(alpha = 0.85f)
                        )
                    }
                }

                // Quick Landscape / Portrait rotation toggle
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

                // Slideshow toggle button
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (slideshowIntervalSec > 0) {
                        MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)
                    } else {
                        Color.Transparent
                    },
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .clickable {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            slideshowIdx = (slideshowIdx + 1) % SLIDESHOW_SECONDS.size
                            val sec = SLIDESHOW_SECONDS[slideshowIdx]
                            onShowMessage(
                                if (sec > 0) "Slideshow enabled (${sec}s)" else "Slideshow stopped"
                            )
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
                    val isComicActive = comicModeOverrides[currentPost.id] ?: currentPost.isLongStripComic
                    IconButton(
                        onClick = {
                            val next = !isComicActive
                            comicModeOverrides = comicModeOverrides + (currentPost.id to next)
                            onShowMessage(
                                if (next) "HD Comic mode enabled (vertical scroll)" else "Standard image mode"
                            )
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

                // Share dropdown (Media file OR URL link)
                Box {
                    IconButton(
                        onClick = { showShareMenu = true },
                        enabled = !isPreparingShare
                    ) {
                        if (isPreparingShare) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = Color.White
                            )
                        } else {
                            Icon(Icons.Default.Share, contentDescription = "Share", tint = Color.White)
                        }
                    }
                    DropdownMenu(
                        expanded = showShareMenu,
                        onDismissRequest = { showShareMenu = false }
                    ) {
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

        // Reddit multi-image Gallery switcher pill above bottom bar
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
                    .background(
                        Brush.verticalGradient(
                            listOf(Color.Transparent, Color.Black.copy(alpha = 0.85f))
                        )
                    )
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

    // Collection assignment dialog
    if (showCollectionDialog && !currentPost.isLocalFile) {
        val postCollectionIds by remember(currentPost.postKey) {
            observeCollectionIdsForPost(currentPost.postKey)
        }.collectAsState(initial = emptySet())
        var newColName by remember { mutableStateOf("") }

        AlertDialog(
            onDismissRequest = { showCollectionDialog = false },
            title = { Text("Add to Collection") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (collections.isEmpty()) {
                        Text(
                            "No collections created yet. Create one below:",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        collections.forEach { col ->
                            val checked = postCollectionIds.contains(col.id)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onTogglePostInCollection(currentPost, col.id, checked) }
                                    .padding(vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Checkbox(
                                    checked = checked,
                                    onCheckedChange = { onTogglePostInCollection(currentPost, col.id, checked) }
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(col.name, style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        OutlinedTextField(
                            value = newColName,
                            onValueChange = { newColName = it },
                            placeholder = { Text("New collection...") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(
                            onClick = {
                                if (newColName.isNotBlank()) {
                                    onCreateCollection(newColName)
                                    newColName = ""
                                }
                            }
                        ) {
                            Icon(Icons.Default.Add, contentDescription = "Create")
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showCollectionDialog = false }) {
                    Text("Close")
                }
            }
        )
    }

    // Details + Color-Coded Tags + Related Posts + Comments Bottom Sheet
    if (showDetailsSheet && !currentPost.isLocalFile) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        val comments = commentsMap[currentPost.id].orEmpty()
        val notes = notesMap[currentPost.id].orEmpty()
        val isLoadingComments = loadingCommentsPostId == currentPost.id

        val sortedTags = remember(currentPost.tags, tagCategoryCache) {
            currentPost.tags.sortedWith(
                compareBy<String> { (tagCategoryCache[it] ?: TagCategory.GENERAL).sortOrder }
                    .thenBy { it }
            )
        }

        ModalBottomSheet(
            onDismissRequest = { showDetailsSheet = false },
            sheetState = sheetState,
            containerColor = MaterialTheme.colorScheme.surface
        ) {
            LazyColumn(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
            ) {
                item {
                    Text(
                        text = "Post #${currentPost.id}",
                        style = MaterialTheme.typography.titleLarge
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "Score: ${currentPost.score}  •  ${currentPost.width}×${currentPost.height}  •  Type: ${currentPost.mediaType.name}" +
                            if (currentPost.hasSound) "  •  Sound" else "",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                    if (currentPost.owner.isNotBlank()) {
                        Text(
                            text = "Posted by: ${currentPost.owner}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (currentPost.source.isNotBlank()) {
                        Text(
                            text = "Source: ${currentPost.source}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.tertiary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .padding(top = 4.dp)
                                .clickable {
                                    if (currentPost.source.startsWith("http")) {
                                        runCatching {
                                            context.startActivity(
                                                Intent(Intent.ACTION_VIEW, Uri.parse(currentPost.source))
                                            )
                                        }
                                    }
                                }
                        )
                    }

                    // Related / Parent variations button
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (currentPost.parentId > 0L) {
                            OutlinedButton(
                                onClick = {
                                    showDetailsSheet = false
                                    onSearchTag("parent:${currentPost.parentId}")
                                },
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Icon(Icons.Default.Link, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Series / Parent #${currentPost.parentId}", fontSize = 12.sp)
                            }
                        } else {
                            OutlinedButton(
                                onClick = {
                                    showDetailsSheet = false
                                    onSearchTag("parent:${currentPost.id}")
                                },
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Icon(Icons.Default.Link, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("View related variations", fontSize = 12.sp)
                            }
                        }
                    }
                }

                item {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = "Tags (${currentPost.tags.size}) — tap a tag for actions",
                        style = MaterialTheme.typography.titleMedium
                    )
                    Spacer(Modifier.height(6.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        listOf(
                            TagCategory.ARTIST,
                            TagCategory.COPYRIGHT,
                            TagCategory.CHARACTER,
                            TagCategory.META
                        ).forEach { cat ->
                            val (_, fg) = tagCategoryColors(cat)
                            Text(
                                text = "● ${cat.label}",
                                color = fg,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        sortedTags.forEach { tag ->
                            val cat = tagCategoryCache[tag] ?: TagCategory.GENERAL
                            val (bg, fg) = tagCategoryColors(cat)
                            AssistChip(
                                onClick = { selectedTagForAction = tag },
                                label = { Text(tag, fontSize = 12.sp, color = fg) },
                                colors = AssistChipDefaults.assistChipColors(containerColor = bg),
                                border = BorderStroke(1.dp, fg.copy(alpha = 0.25f))
                            )
                        }
                    }
                }

                if (notes.isNotEmpty()) {
                    item {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = "Translations / Danbooru Notes (${notes.size})",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    items(notes, key = { "note_${it.id}" }) { note ->
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = note.body,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }
                }

                item {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = "Comments (${comments.size})",
                        style = MaterialTheme.typography.titleMedium
                    )
                }

                if (isLoadingComments) {
                    item {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(24.dp))
                        }
                    }
                } else if (comments.isEmpty()) {
                    item {
                        Text(
                            text = "No comments on this post.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(bottom = 16.dp)
                        )
                    }
                } else {
                    items(comments, key = { it.id }) { comment ->
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = comment.creator,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.primary,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = comment.createdAt,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = comment.body,
                                    style = MaterialTheme.typography.bodyMedium
                                )
                            }
                        }
                    }
                }

                item { Spacer(Modifier.height(20.dp)) }
            }
        }
    }

    // Tag Action Dialog
    val tagAction = selectedTagForAction
    if (tagAction != null) {
        AlertDialog(
            onDismissRequest = { selectedTagForAction = null },
            title = { Text(tagAction) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    TagActionOption(Icons.Default.Search, "Search this tag") {
                        selectedTagForAction = null
                        showDetailsSheet = false
                        onSearchTag(tagAction)
                    }
                    TagActionOption(Icons.Default.Add, "Add to current search") {
                        selectedTagForAction = null
                        showDetailsSheet = false
                        onAddTagToSearch(tagAction)
                    }
                    TagActionOption(Icons.Default.Remove, "Exclude from search (-$tagAction)") {
                        selectedTagForAction = null
                        showDetailsSheet = false
                        onAddTagToSearch("-$tagAction")
                    }
                    TagActionOption(Icons.Default.PersonAdd, "Follow this tag / artist") {
                        selectedTagForAction = null
                        onFollowCreator(currentPost.booruSource, tagAction, tagAction)
                    }
                    TagActionOption(Icons.Default.Block, "Add to global blacklist") {
                        selectedTagForAction = null
                        onBlacklistTag(tagAction)
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { selectedTagForAction = null }) {
                    Text("Close")
                }
            }
        )
    }
}

@Composable
private fun ViewerActionButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    tint: Color,
    onClick: () -> Unit
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 6.dp)
    ) {
        Icon(imageVector = icon, contentDescription = label, tint = tint, modifier = Modifier.size(24.dp))
        Spacer(Modifier.height(3.dp))
        Text(label, color = Color.White, fontSize = 11.sp)
    }
}

@Composable
private fun TagActionOption(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(12.dp))
        Text(label, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun ZoomableImagePage(
    post: Post,
    forceHd: Boolean,
    onZoomChanged: (Boolean) -> Unit,
    onDismissProgress: (Float) -> Unit,
    onSwipeDismiss: () -> Unit,
    onTap: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val scaleAnim = remember(post.id) { Animatable(1f) }
    val offsetXAnim = remember(post.id) { Animatable(0f) }
    val offsetYAnim = remember(post.id) { Animatable(0f) }
    var dismissOffsetY by remember(post.id) { mutableFloatStateOf(0f) }

    val imageUrl = when {
        post.isLocalFile -> post.fileUrl
        post.mediaType == MediaType.GIF -> post.fileUrl
        forceHd -> post.fileUrl
        else -> post.sampleUrl.ifBlank { post.fileUrl }
    }

    val decodeSize = when {
        post.mediaType == MediaType.GIF -> Size.ORIGINAL
        forceHd || post.isLocalFile -> Size(3072, 3072)
        else -> Size(2048, 2048)
    }

    LaunchedEffect(scaleAnim.value) {
        onZoomChanged(scaleAnim.value > 1.05f)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(post.id) {
                detectTapGestures(
                    onTap = { onTap() },
                    onDoubleTap = { tapOffset ->
                        scope.launch {
                            if (scaleAnim.value > 1.15f) {
                                launch { scaleAnim.animateTo(1f, spring(stiffness = Spring.StiffnessMediumLow)) }
                                launch { offsetXAnim.animateTo(0f, spring(stiffness = Spring.StiffnessMediumLow)) }
                                launch { offsetYAnim.animateTo(0f, spring(stiffness = Spring.StiffnessMediumLow)) }
                            } else {
                                val targetScale = 2.6f
                                val centerX = size.width / 2f
                                val centerY = size.height / 2f
                                val maxX = (size.width * (targetScale - 1f)) / 2f
                                val maxY = (size.height * (targetScale - 1f)) / 2f
                                val targetX = ((centerX - tapOffset.x) * (targetScale - 1f)).coerceIn(-maxX, maxX)
                                val targetY = ((centerY - tapOffset.y) * (targetScale - 1f)).coerceIn(-maxY, maxY)
                                launch { scaleAnim.animateTo(targetScale, spring(stiffness = Spring.StiffnessMediumLow)) }
                                launch { offsetXAnim.animateTo(targetX, spring(stiffness = Spring.StiffnessMediumLow)) }
                                launch { offsetYAnim.animateTo(targetY, spring(stiffness = Spring.StiffnessMediumLow)) }
                            }
                        }
                    }
                )
            }
            .pointerInput(post.id) {
                val touchSlop = viewConfiguration.touchSlop
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    var isDraggingDownToDismiss = false
                    var panStarted = false
                    var totalDragX = 0f
                    var totalDragY = 0f

                    do {
                        val event = awaitPointerEvent()
                        val pressedPointers = event.changes.count { it.pressed }
                        val zoomChange = event.calculateZoom()
                        val panChange = event.calculatePan()

                        if (pressedPointers >= 2) {
                            val newScale = (scaleAnim.value * zoomChange).coerceIn(1f, 8f)
                            scope.launch {
                                scaleAnim.snapTo(newScale)
                                if (newScale > 1.02f) {
                                    val maxX = (size.width * (newScale - 1f)) / 2f
                                    val maxY = (size.height * (newScale - 1f)) / 2f
                                    offsetXAnim.snapTo((offsetXAnim.value + panChange.x).coerceIn(-maxX, maxX))
                                    offsetYAnim.snapTo((offsetYAnim.value + panChange.y).coerceIn(-maxY, maxY))
                                } else {
                                    offsetXAnim.snapTo(0f)
                                    offsetYAnim.snapTo(0f)
                                }
                            }
                            event.changes.forEach { it.consume() }
                        } else if (scaleAnim.value > 1.02f) {
                            totalDragX += panChange.x
                            totalDragY += panChange.y
                            if (!panStarted && kotlin.math.hypot(totalDragX, totalDragY) > touchSlop) {
                                panStarted = true
                            }
                            // Only consume once finger drags past touchSlop so double-tap zoom out & single tap ALWAYS work!
                            if (panStarted) {
                                val maxX = (size.width * (scaleAnim.value - 1f)) / 2f
                                val maxY = (size.height * (scaleAnim.value - 1f)) / 2f
                                scope.launch {
                                    offsetXAnim.snapTo((offsetXAnim.value + panChange.x).coerceIn(-maxX, maxX))
                                    offsetYAnim.snapTo((offsetYAnim.value + panChange.y).coerceIn(-maxY, maxY))
                                }
                                event.changes.forEach { it.consume() }
                            }
                        } else {
                            if (!isDraggingDownToDismiss && panChange.y > touchSlop && abs(panChange.y) > abs(panChange.x) * 1.4f) {
                                isDraggingDownToDismiss = true
                            }
                            if (isDraggingDownToDismiss) {
                                dismissOffsetY = (dismissOffsetY + panChange.y).coerceAtLeast(0f)
                                onDismissProgress((dismissOffsetY / 380f).coerceIn(0f, 1f))
                                event.changes.forEach { it.consume() }
                            }
                        }
                    } while (event.changes.any { it.pressed })

                    if (isDraggingDownToDismiss) {
                        if (dismissOffsetY > 210f) {
                            onSwipeDismiss()
                        } else {
                            dismissOffsetY = 0f
                            onDismissProgress(0f)
                        }
                    }
                }
            },
        contentAlignment = Alignment.Center
    ) {
        SubcomposeAsyncImage(
            model = ImageRequest.Builder(context)
                .data(imageUrl)
                .size(decodeSize)
                .precision(Precision.INEXACT)
                .scale(Scale.FIT)
                .crossfade(true)
                .build(),
            contentDescription = "Post #${post.id}",
            contentScale = ContentScale.Fit,
            loading = {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                }
            },
            error = {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text("Failed to load image", color = Color.White)
                }
            },
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer(
                    scaleX = scaleAnim.value * (1f - (dismissOffsetY / 1600f).coerceIn(0f, 0.25f)),
                    scaleY = scaleAnim.value * (1f - (dismissOffsetY / 1600f).coerceIn(0f, 0.25f)),
                    translationX = offsetXAnim.value,
                    translationY = offsetYAnim.value + dismissOffsetY
                )
        )
    }
}

@OptIn(UnstableApi::class)
@Composable
private fun VideoPostPage(
    post: Post,
    isActive: Boolean,
    autoPlay: Boolean,
    muteByDefault: Boolean,
    okHttpClient: OkHttpClient,
    showOverlay: Boolean,
    onCaptureSnapshot: (Long) -> Unit,
    onShowMessage: (String) -> Unit,
    onToggleOverlay: () -> Unit
) {
    val context = LocalContext.current
    if (!isActive) {
        // Inactive adjacent pager page: show cached thumbnail instead of allocating a
        // simultaneous MediaCodec hardware decoder (keeps max 1 active ExoPlayer).
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black),
            contentAlignment = Alignment.Center
        ) {
            AsyncImage(
                model = ImageRequest.Builder(context)
                    .data(post.bestPreviewUrl)
                    .crossfade(false)
                    .build(),
                contentDescription = null,
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize()
            )
        }
        return
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    val audioManager = remember { context.getSystemService(Context.AUDIO_SERVICE) as AudioManager }

    var isPlaying by remember(post.id) { mutableStateOf(autoPlay && isActive) }
    var isMuted by remember(post.id) { mutableStateOf(muteByDefault) }
    var isBuffering by remember(post.id) { mutableStateOf(true) }
    var videoError by remember(post.id) { mutableStateOf<String?>(null) }
    var currentPosMs by remember(post.id) { mutableLongStateOf(0L) }
    var durationMs by remember(post.id) { mutableLongStateOf(0L) }
    var speedIndex by remember(post.id) { mutableIntStateOf(1) }
    var loopStartMs by remember(post.id) { mutableStateOf<Long?>(null) }
    var loopEndMs by remember(post.id) { mutableStateOf<Long?>(null) }
    var seekFeedback by remember(post.id) { mutableStateOf<String?>(null) }
    var gestureHudText by remember(post.id) { mutableStateOf<String?>(null) }
    var gestureHudIsBrightness by remember(post.id) { mutableStateOf(true) }

    val currentIsActive by rememberUpdatedState(isActive)
    val currentAutoPlay by rememberUpdatedState(autoPlay)
    val currentVideoError by rememberUpdatedState(videoError)

    val exoPlayer = remember(post.id) {
        val dataSourceFactory = if (post.isLocalFile) {
            DefaultDataSource.Factory(context)
        } else {
            OkHttpDataSource.Factory(okHttpClient)
        }
        ExoPlayer.Builder(context)
            .setMediaSourceFactory(DefaultMediaSourceFactory(dataSourceFactory))
            .build()
            .apply {
                repeatMode = Player.REPEAT_MODE_ONE
                volume = if (muteByDefault) 0f else 1f
                setMediaItem(MediaItem.fromUri(post.fileUrl))
                prepare()
            }
    }

    DisposableEffect(lifecycleOwner, exoPlayer) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_PAUSE -> exoPlayer.pause()
                Lifecycle.Event.ON_RESUME -> {
                    if (currentIsActive && currentAutoPlay && currentVideoError == null) {
                        exoPlayer.play()
                    }
                }
                else -> {}
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    DisposableEffect(exoPlayer) {
        val listener = object : Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                isBuffering = playbackState == Player.STATE_BUFFERING
                if (playbackState == Player.STATE_READY) {
                    videoError = null
                    durationMs = exoPlayer.duration.coerceAtLeast(0L)
                }
            }

            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
            }

            override fun onPlayerError(error: PlaybackException) {
                isBuffering = false
                videoError = error.localizedMessage ?: "Video playback error"
            }
        }
        exoPlayer.addListener(listener)
        onDispose {
            exoPlayer.removeListener(listener)
            exoPlayer.release()
        }
    }

    LaunchedEffect(isActive, autoPlay) {
        if (isActive && autoPlay && videoError == null) {
            exoPlayer.playWhenReady = true
            exoPlayer.play()
        } else if (!isActive) {
            exoPlayer.pause()
        }
    }

    LaunchedEffect(isMuted) {
        exoPlayer.volume = if (isMuted) 0f else 1f
    }

    LaunchedEffect(speedIndex) {
        exoPlayer.setPlaybackSpeed(PLAYBACK_SPEEDS[speedIndex])
    }

    LaunchedEffect(seekFeedback) {
        if (seekFeedback != null) {
            delay(750)
            seekFeedback = null
        }
    }

    LaunchedEffect(isActive, isPlaying, loopStartMs, loopEndMs) {
        while (isActive) {
            val pos = exoPlayer.currentPosition.coerceAtLeast(0L)
            currentPosMs = pos
            if (exoPlayer.duration > 0) durationMs = exoPlayer.duration
            val start = loopStartMs
            val end = loopEndMs
            if (start != null && end != null && end > start + 250L && pos >= end) {
                exoPlayer.seekTo(start)
                currentPosMs = start
            }
            delay(if (start != null && end != null) 100L else 250L)
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(post.id) {
                detectTapGestures(
                    onTap = { onToggleOverlay() },
                    onDoubleTap = { tapOffset ->
                        val w = size.width.toFloat()
                        if (tapOffset.x < w * 0.42f) {
                            val target = (exoPlayer.currentPosition - 5000L).coerceAtLeast(0L)
                            exoPlayer.seekTo(target)
                            currentPosMs = target
                            seekFeedback = "« -5s"
                        } else if (tapOffset.x > w * 0.58f) {
                            val maxDur = exoPlayer.duration.takeIf { it > 0L } ?: Long.MAX_VALUE
                            val target = (exoPlayer.currentPosition + 5000L).coerceAtMost(maxDur)
                            exoPlayer.seekTo(target)
                            currentPosMs = target
                            seekFeedback = "+5s »"
                        } else {
                            if (exoPlayer.isPlaying) exoPlayer.pause() else exoPlayer.play()
                        }
                    }
                )
            }
            // Left-side vertical drag = Brightness, Right-side vertical drag = Volume (horizontal passes to pager!)
            .pointerInput(post.id) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val isLeftSide = down.position.x < size.width / 2f
                    var verticalLocked = false
                    val window = (context as? Activity)?.window
                    var currentBrightness = window?.attributes?.screenBrightness
                        ?.takeIf { it in 0f..1f } ?: 0.5f
                    val maxVol = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
                    var currentVolFloat = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat() / maxVol.toFloat()

                    do {
                        val event = awaitPointerEvent()
                        val pan = event.calculatePan()
                        if (!verticalLocked && abs(pan.y) > 12f && abs(pan.y) > abs(pan.x) * 1.5f) {
                            verticalLocked = true
                        }
                        if (verticalLocked) {
                            val deltaFraction = -pan.y / (size.height * 0.65f)
                            if (isLeftSide) {
                                currentBrightness = (currentBrightness + deltaFraction).coerceIn(0.05f, 1f)
                                window?.let { w ->
                                    val lp = w.attributes
                                    lp.screenBrightness = currentBrightness
                                    w.attributes = lp
                                }
                                gestureHudIsBrightness = true
                                gestureHudText = "${(currentBrightness * 100).roundToInt()}%"
                            } else {
                                currentVolFloat = (currentVolFloat + deltaFraction).coerceIn(0f, 1f)
                                val targetVol = (currentVolFloat * maxVol).roundToInt().coerceIn(0, maxVol)
                                audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, targetVol, 0)
                                if (targetVol > 0 && isMuted) isMuted = false
                                gestureHudIsBrightness = false
                                gestureHudText = "${(currentVolFloat * 100).roundToInt()}%"
                            }
                            event.changes.forEach { it.consume() }
                        }
                    } while (event.changes.any { it.pressed })

                    if (verticalLocked) {
                        gestureHudText = null
                    }
                }
            },
        contentAlignment = Alignment.Center
    ) {
        AndroidView(
            factory = { ctx ->
                PlayerView(ctx).apply {
                    player = exoPlayer
                    useController = false
                    resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                    keepScreenOn = true
                }
            },
            modifier = Modifier.fillMaxSize()
        )

        if (isBuffering && videoError == null) {
            CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
        }

        // Brightness / Volume gesture HUD
        AnimatedVisibility(
            visible = gestureHudText != null,
            enter = fadeIn(),
            exit = fadeOut()
        ) {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = Color.Black.copy(alpha = 0.78f)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = if (gestureHudIsBrightness) Icons.Default.Brightness6 else Icons.AutoMirrored.Filled.VolumeUp,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = gestureHudText.orEmpty(),
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp
                    )
                }
            }
        }

        // Error overlay with Retry button
        videoError?.let { err ->
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = Color.Black.copy(alpha = 0.85f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.6f))
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text("Unable to play video", color = Color.White, fontWeight = FontWeight.Bold)
                    Text(err, color = Color.White.copy(alpha = 0.7f), fontSize = 12.sp)
                    Button(
                        onClick = {
                            videoError = null
                            isBuffering = true
                            exoPlayer.setMediaItem(MediaItem.fromUri(post.fileUrl))
                            exoPlayer.prepare()
                            exoPlayer.play()
                        }
                    ) {
                        Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Retry")
                    }
                }
            }
        }

        // Seek feedback badge (-5s / +5s)
        AnimatedVisibility(
            visible = seekFeedback != null,
            enter = fadeIn(),
            exit = fadeOut()
        ) {
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = Color.Black.copy(alpha = 0.75f)
            ) {
                Text(
                    text = seekFeedback.orEmpty(),
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Bold,
                    fontSize = 18.sp,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp)
                )
            }
        }

        // Video controls overlay
        AnimatedVisibility(
            visible = showOverlay && videoError == null,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = 86.dp, start = 16.dp, end = 16.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = Color.Black.copy(alpha = 0.75f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        IconButton(
                            onClick = {
                                if (exoPlayer.isPlaying) exoPlayer.pause() else exoPlayer.play()
                            },
                            modifier = Modifier.size(36.dp)
                        ) {
                            Icon(
                                imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                                contentDescription = "Play/Pause",
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }

                        Text(
                            text = "${formatMs(currentPosMs)} / ${formatMs(durationMs)}",
                            color = Color.White,
                            fontSize = 11.sp,
                            modifier = Modifier.padding(horizontal = 6.dp)
                        )

                        Spacer(Modifier.weight(1f))

                        // A-B Segment Loop button
                        val abLabel = when {
                            loopStartMs == null -> "A-B"
                            loopEndMs == null -> "A:${formatMs(loopStartMs!!)}"
                            else -> "A-B ✓"
                        }
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = if (loopStartMs != null) {
                                MaterialTheme.colorScheme.primary.copy(alpha = 0.28f)
                            } else {
                                Color.White.copy(alpha = 0.14f)
                            },
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable {
                                    when {
                                        loopStartMs == null -> {
                                            val cur = exoPlayer.currentPosition.coerceAtLeast(0L)
                                            loopStartMs = cur
                                            loopEndMs = null
                                            onShowMessage("Loop point A set at ${formatMs(cur)} — tap again to set B")
                                        }
                                        loopEndMs == null -> {
                                            val cur = exoPlayer.currentPosition.coerceAtLeast(0L)
                                            val start = loopStartMs!!
                                            if (cur > start + 300L) {
                                                loopEndMs = cur
                                                exoPlayer.seekTo(start)
                                                onShowMessage("A-B Loop active: ${formatMs(start)} → ${formatMs(cur)}")
                                            } else {
                                                onShowMessage("Point B must be after point A")
                                            }
                                        }
                                        else -> {
                                            loopStartMs = null
                                            loopEndMs = null
                                            onShowMessage("A-B Loop cleared")
                                        }
                                    }
                                }
                                .padding(horizontal = 7.dp, vertical = 4.dp)
                        ) {
                            Text(
                                text = abLabel,
                                color = if (loopStartMs != null) MaterialTheme.colorScheme.primary else Color.White,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }

                        Spacer(Modifier.width(4.dp))

                        // HD Frame Snapshot button
                        IconButton(
                            onClick = { onCaptureSnapshot(exoPlayer.currentPosition.coerceAtLeast(0L)) },
                            modifier = Modifier.size(34.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.CameraAlt,
                                contentDescription = "Capture HD frame",
                                tint = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.size(18.dp)
                            )
                        }

                        Spacer(Modifier.width(2.dp))

                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = Color.White.copy(alpha = 0.14f),
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable {
                                    speedIndex = (speedIndex + 1) % PLAYBACK_SPEEDS.size
                                }
                                .padding(horizontal = 7.dp, vertical = 4.dp)
                        ) {
                            Text(
                                text = "${PLAYBACK_SPEEDS[speedIndex]}×",
                                color = if (speedIndex != 1) MaterialTheme.colorScheme.primary else Color.White,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }

                        Spacer(Modifier.width(4.dp))

                        IconButton(
                            onClick = { isMuted = !isMuted },
                            modifier = Modifier.size(36.dp)
                        ) {
                            Icon(
                                imageVector = if (isMuted) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp,
                                contentDescription = "Sound",
                                tint = Color.White
                            )
                        }
                    }

                    if (durationMs > 0L) {
                        Slider(
                            value = (currentPosMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f),
                            onValueChange = { fraction ->
                                val target = (fraction * durationMs).toLong()
                                currentPosMs = target
                                exoPlayer.seekTo(target)
                            },
                            colors = SliderDefaults.colors(
                                thumbColor = MaterialTheme.colorScheme.primary,
                                activeTrackColor = MaterialTheme.colorScheme.primary
                            ),
                            modifier = Modifier.height(24.dp)
                        )
                    }
                }
            }
        }
    }
}

private fun formatMs(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val min = totalSec / 60L
    val sec = totalSec % 60L
    return "%d:%02d".format(min, sec)
}
