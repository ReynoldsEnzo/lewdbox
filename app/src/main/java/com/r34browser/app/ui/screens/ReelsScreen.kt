package com.r34browser.app.ui.screens

import android.app.Activity
import android.content.Intent
import android.content.pm.ActivityInfo
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.DownloadDone
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.ScreenRotation
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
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
import coil.request.ImageRequest
import com.r34browser.app.data.model.Post
import com.r34browser.app.ui.ReelsUiState
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import okhttp3.OkHttpClient

private val REELS_SPEEDS = listOf(0.5f, 1.0f, 1.5f, 2.0f)

@Composable
fun ReelsScreen(
    state: ReelsUiState,
    okHttpClient: OkHttpClient,
    favoriteIds: Set<String>,
    downloadingIds: Set<String>,
    downloadedIds: Set<String>,
    muteByDefault: Boolean,
    volumeKeyEvents: Flow<Int>,
    onLoadMore: () -> Unit,
    onRefresh: () -> Unit,
    onToggleFavorite: (Post) -> Unit,
    onDownloadPost: (Post) -> Unit,
    onCaptureSnapshot: (Post, Long) -> Unit,
    onSearchTag: (String) -> Unit,
    onBack: () -> Unit
) {
    var globalMuted by remember { mutableStateOf(muteByDefault) }
    var isLandscapeLocked by remember { mutableStateOf(false) }
    val context = LocalContext.current

    DisposableEffect(Unit) {
        onDispose {
            (context as? Activity)?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        when {
            state.isLoading && state.videos.isEmpty() -> {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.height(10.dp))
                        Text("Loading videos...", color = Color.White)
                    }
                }
            }

            state.errorMessage != null && state.videos.isEmpty() -> {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.padding(24.dp)
                    ) {
                        Text("Video loading error", color = Color.White, style = MaterialTheme.typography.titleMedium)
                        Text(state.errorMessage, color = Color.White.copy(alpha = 0.7f), fontSize = 13.sp)
                        Button(onClick = onRefresh) {
                            Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Retry")
                        }
                    }
                }
            }

            state.videos.isEmpty() -> {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("No videos found for these tags.", color = Color.White)
                        Button(onClick = onBack) { Text("Back") }
                    }
                }
            }

            else -> {
                val pagerState = rememberPagerState(pageCount = { state.videos.size })

                LaunchedEffect(volumeKeyEvents, state.videos.size) {
                    volumeKeyEvents.collect { dir ->
                        val target = (pagerState.currentPage + dir).coerceIn(0, state.videos.lastIndex)
                        if (target != pagerState.currentPage) {
                            pagerState.animateScrollToPage(target)
                        }
                    }
                }

                LaunchedEffect(pagerState.currentPage, state.videos.size) {
                    if (pagerState.currentPage >= state.videos.size - 4) {
                        onLoadMore()
                    }
                }

                VerticalPager(
                    state = pagerState,
                    key = { idx -> state.videos[idx].postKey },
                    beyondViewportPageCount = 1,
                    modifier = Modifier.fillMaxSize()
                ) { pageIdx ->
                    val post = state.videos[pageIdx]
                    ReelVideoItem(
                        post = post,
                        isActive = pagerState.currentPage == pageIdx,
                        isMuted = globalMuted,
                        onToggleMute = { globalMuted = !globalMuted },
                        isFavorite = favoriteIds.contains(post.postKey),
                        isDownloading = downloadingIds.contains(post.postKey),
                        isDownloaded = downloadedIds.contains(post.postKey),
                        okHttpClient = okHttpClient,
                        onToggleFavorite = { onToggleFavorite(post) },
                        onDownload = { onDownloadPost(post) },
                        onCaptureSnapshot = { posMs -> onCaptureSnapshot(post, posMs) },
                        onSearchTag = onSearchTag
                    )
                }
            }
        }

        // Top back + title bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.75f), Color.Transparent)))
                .statusBarsPadding()
                .padding(horizontal = 8.dp, vertical = 8.dp)
                .align(Alignment.TopCenter),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = Color.White)
            }
            Text(
                text = "${state.title} (${state.videos.size})",
                color = Color.White,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f)
            )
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
                    contentDescription = "Rotation",
                    tint = if (isLandscapeLocked) MaterialTheme.colorScheme.primary else Color.White
                )
            }
        }
    }
}

@OptIn(UnstableApi::class)
@Composable
private fun ReelVideoItem(
    post: Post,
    isActive: Boolean,
    isMuted: Boolean,
    onToggleMute: () -> Unit,
    isFavorite: Boolean,
    isDownloading: Boolean,
    isDownloaded: Boolean,
    okHttpClient: OkHttpClient,
    onToggleFavorite: () -> Unit,
    onDownload: () -> Unit,
    onCaptureSnapshot: (Long) -> Unit,
    onSearchTag: (String) -> Unit
) {
    val context = LocalContext.current
    if (!isActive) {
        // Inactive adjacent reel page: render cached poster thumbnail instead of allocating
        // multiple simultaneous MediaCodec hardware decoders.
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
    val haptic = LocalHapticFeedback.current

    var isPlaying by remember(post.postKey) { mutableStateOf(isActive) }
    var isBuffering by remember(post.postKey) { mutableStateOf(true) }
    var hasError by remember(post.postKey) { mutableStateOf(false) }
    var showHeartAnim by remember(post.postKey) { mutableStateOf(false) }
    var currentPosMs by remember(post.postKey) { mutableLongStateOf(0L) }
    var durationMs by remember(post.postKey) { mutableLongStateOf(0L) }
    var isScrubbing by remember(post.postKey) { mutableStateOf(false) }
    var scrubFraction by remember(post.postKey) { mutableFloatStateOf(0f) }
    var speedIdx by remember(post.postKey) { mutableIntStateOf(1) }
    var loopStartMs by remember(post.postKey) { mutableStateOf<Long?>(null) }
    var loopEndMs by remember(post.postKey) { mutableStateOf<Long?>(null) }
    val currentIsActive by rememberUpdatedState(isActive)

    val exoPlayer = remember(post.postKey) {
        val dataSourceFactory = DefaultDataSource.Factory(context, OkHttpDataSource.Factory(okHttpClient))
        ExoPlayer.Builder(context)
            .setMediaSourceFactory(DefaultMediaSourceFactory(dataSourceFactory))
            .build()
            .apply {
                repeatMode = Player.REPEAT_MODE_ONE
                volume = if (isMuted) 0f else 1f
                setMediaItem(MediaItem.fromUri(post.fileUrl))
                prepare()
            }
    }

    DisposableEffect(lifecycleOwner, exoPlayer) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE) exoPlayer.pause()
            else if (event == Lifecycle.Event.ON_RESUME && currentIsActive) exoPlayer.play()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    DisposableEffect(exoPlayer) {
        val listener = object : Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                isBuffering = playbackState == Player.STATE_BUFFERING
                if (playbackState == Player.STATE_READY) {
                    hasError = false
                    durationMs = exoPlayer.duration.coerceAtLeast(0L)
                }
            }
            override fun onIsPlayingChanged(playing: Boolean) { isPlaying = playing }
            override fun onPlayerError(error: PlaybackException) {
                isBuffering = false
                hasError = true
            }
        }
        exoPlayer.addListener(listener)
        onDispose {
            exoPlayer.removeListener(listener)
            exoPlayer.release()
        }
    }

    LaunchedEffect(isActive) {
        if (isActive) {
            exoPlayer.playWhenReady = true
            exoPlayer.play()
        } else {
            exoPlayer.pause()
        }
    }

    LaunchedEffect(isMuted) { exoPlayer.volume = if (isMuted) 0f else 1f }
    LaunchedEffect(speedIdx) { exoPlayer.setPlaybackSpeed(REELS_SPEEDS[speedIdx]) }
    LaunchedEffect(showHeartAnim) {
        if (showHeartAnim) {
            delay(750)
            showHeartAnim = false
        }
    }
    LaunchedEffect(isActive, isPlaying, loopStartMs, loopEndMs) {
        if (!isActive) return@LaunchedEffect
        currentPosMs = exoPlayer.currentPosition.coerceAtLeast(0L)
        if (exoPlayer.duration > 0) durationMs = exoPlayer.duration
        if (!isPlaying) return@LaunchedEffect
        while (this.coroutineContext[kotlinx.coroutines.Job]?.isActive == true && isPlaying) {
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
            .pointerInput(post.postKey) {
                detectTapGestures(
                    onTap = {
                        if (exoPlayer.isPlaying) exoPlayer.pause() else exoPlayer.play()
                    },
                    onDoubleTap = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        if (!isFavorite) onToggleFavorite()
                        showHeartAnim = true
                    }
                )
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
            update = { view ->
                if (view.player !== exoPlayer) {
                    view.player = exoPlayer
                }
            },
            modifier = Modifier.fillMaxSize()
        )

        if (isBuffering && !hasError) {
            CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
        }

        if (hasError) {
            Button(onClick = {
                hasError = false
                isBuffering = true
                exoPlayer.setMediaItem(MediaItem.fromUri(post.fileUrl))
                exoPlayer.prepare()
                exoPlayer.play()
            }) {
                Text("Retry video")
            }
        }

        if (!isPlaying && !isBuffering && !hasError) {
            Surface(shape = CircleShape, color = Color.Black.copy(alpha = 0.6f), modifier = Modifier.size(64.dp)) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(Icons.Default.PlayArrow, contentDescription = "Play", tint = Color.White, modifier = Modifier.size(38.dp))
                }
            }
        }

        AnimatedVisibility(visible = showHeartAnim, enter = fadeIn(), exit = fadeOut()) {
            Icon(Icons.Default.Favorite, contentDescription = null, tint = Color(0xFFFF5C8A), modifier = Modifier.size(86.dp))
        }

        // Right-side TikTok action rail
        Column(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .navigationBarsPadding()
                .padding(end = 12.dp, bottom = 76.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            ReelRailButton(
                icon = if (isFavorite) Icons.Default.Favorite else Icons.Outlined.FavoriteBorder,
                label = "${post.score}",
                tint = if (isFavorite) Color(0xFFFF5C8A) else Color.White,
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    onToggleFavorite()
                }
            )
            ReelRailButton(
                icon = if (isDownloaded) Icons.Default.DownloadDone else Icons.Default.Download,
                label = if (isDownloading) "..." else if (isDownloaded) "OK" else "DL",
                tint = if (isDownloaded) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.primary,
                onClick = onDownload
            )
            ReelRailButton(
                icon = if (isMuted) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp,
                label = if (isMuted) "Muted" else "Sound",
                tint = Color.White,
                onClick = onToggleMute
            )
            ReelRailButton(
                icon = Icons.Default.CameraAlt,
                label = "Snap",
                tint = MaterialTheme.colorScheme.secondary,
                onClick = { onCaptureSnapshot(exoPlayer.currentPosition.coerceAtLeast(0L)) }
            )
            Surface(
                shape = CircleShape,
                color = if (loopStartMs != null) MaterialTheme.colorScheme.primary.copy(alpha = 0.35f) else Color.Black.copy(alpha = 0.55f),
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .clickable {
                        when {
                            loopStartMs == null -> {
                                loopStartMs = exoPlayer.currentPosition.coerceAtLeast(0L)
                                loopEndMs = null
                            }
                            loopEndMs == null -> {
                                val cur = exoPlayer.currentPosition.coerceAtLeast(0L)
                                val start = loopStartMs!!
                                if (cur > start + 300L) {
                                    loopEndMs = cur
                                    exoPlayer.seekTo(start)
                                }
                            }
                            else -> {
                                loopStartMs = null
                                loopEndMs = null
                            }
                        }
                    }
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        text = when {
                            loopStartMs == null -> "A-B"
                            loopEndMs == null -> "A…"
                            else -> "A-B✓"
                        },
                        color = if (loopStartMs != null) MaterialTheme.colorScheme.primary else Color.White,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
            Surface(
                shape = CircleShape,
                color = Color.Black.copy(alpha = 0.55f),
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .clickable { speedIdx = (speedIdx + 1) % REELS_SPEEDS.size }
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        "${REELS_SPEEDS[speedIdx]}×",
                        color = if (speedIdx != 1) MaterialTheme.colorScheme.primary else Color.White,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
            ReelRailButton(
                icon = Icons.Default.Share,
                label = "Link",
                tint = Color.White,
                onClick = {
                    val shareIntent = Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_TEXT, post.webUrl)
                    }
                    context.startActivity(Intent.createChooser(shareIntent, "Share"))
                }
            )
        }

        // Bottom metadata & progress slider
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.BottomStart)
                .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.85f))))
                .navigationBarsPadding()
                .padding(start = 14.dp, end = 72.dp, bottom = 12.dp, top = 12.dp)
        ) {
            Text(
                text = "${post.booruSource.shortLabel} #${post.id}" + if (post.hasSound) "  🔊" else "",
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.Bold,
                fontSize = 13.sp
            )
            Spacer(Modifier.height(4.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                post.tags.take(4).forEach { tag ->
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = Color.White.copy(alpha = 0.14f),
                        modifier = Modifier.clickable { onSearchTag(tag) }
                    ) {
                        Text(
                            text = "#$tag",
                            color = Color.White,
                            fontSize = 11.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                        )
                    }
                }
            }
            if (durationMs > 0L) {
                Spacer(Modifier.height(6.dp))
                val displayedFrac = if (isScrubbing) {
                    scrubFraction
                } else {
                    (currentPosMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
                }
                Slider(
                    value = displayedFrac,
                    onValueChange = { frac ->
                        isScrubbing = true
                        scrubFraction = frac.coerceIn(0f, 1f)
                    },
                    onValueChangeFinished = {
                        val targetMs = (scrubFraction * durationMs).toLong()
                        currentPosMs = targetMs
                        exoPlayer.seekTo(targetMs)
                        isScrubbing = false
                    },
                    colors = SliderDefaults.colors(
                        thumbColor = MaterialTheme.colorScheme.primary,
                        activeTrackColor = MaterialTheme.colorScheme.primary
                    ),
                    modifier = Modifier.height(22.dp)
                )
            }
        }
    }
}

@Composable
private fun ReelRailButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    tint: Color,
    onClick: () -> Unit
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.clickable(onClick = onClick)
    ) {
        Surface(
            shape = CircleShape,
            color = Color.Black.copy(alpha = 0.55f),
            modifier = Modifier.size(44.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.size(23.dp))
            }
        }
        Spacer(Modifier.height(2.dp))
        Text(label, color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Medium)
    }
}
