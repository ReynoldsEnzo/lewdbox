package com.r34browser.app.ui.screens

import android.app.Activity
import android.content.Context
import android.media.AudioManager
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
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Brightness6
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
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
import coil.compose.SubcomposeAsyncImage
import coil.request.ImageRequest
import coil.size.Precision
import coil.size.Scale
import coil.size.Size
import com.r34browser.app.data.model.MediaType
import com.r34browser.app.data.model.Post
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.roundToInt

private val VIEWER_PLAYBACK_SPEEDS = listOf(0.5f, 1.0f, 1.5f, 2.0f)

@Composable
internal fun ZoomableImagePage(
    post: Post,
    forceHd: Boolean,
    onZoomChanged: (Boolean) -> Unit,
    onDismissProgress: (Float) -> Unit,
    onSwipeDismiss: () -> Unit,
    onTap: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val scaleAnim = remember(post.postKey) { Animatable(1f) }
    val offsetXAnim = remember(post.postKey) { Animatable(0f) }
    val offsetYAnim = remember(post.postKey) { Animatable(0f) }
    var dismissOffsetY by remember(post.postKey) { mutableFloatStateOf(0f) }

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
            .pointerInput(post.postKey) {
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
            .pointerInput(post.postKey) {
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
                            if (!panStarted && hypot(totalDragX, totalDragY) > touchSlop) {
                                panStarted = true
                            }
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
internal fun VideoPostPage(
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

    var isPlaying by remember(post.postKey) { mutableStateOf(autoPlay && isActive) }
    var isMuted by remember(post.postKey) { mutableStateOf(muteByDefault) }
    var isBuffering by remember(post.postKey) { mutableStateOf(true) }
    var videoError by remember(post.postKey) { mutableStateOf<String?>(null) }
    var currentPosMs by remember(post.postKey) { mutableLongStateOf(0L) }
    var durationMs by remember(post.postKey) { mutableLongStateOf(0L) }
    var speedIndex by remember(post.postKey) { mutableIntStateOf(1) }
    var loopStartMs by remember(post.postKey) { mutableStateOf<Long?>(null) }
    var loopEndMs by remember(post.postKey) { mutableStateOf<Long?>(null) }
    var seekFeedback by remember(post.postKey) { mutableStateOf<String?>(null) }
    var gestureHudText by remember(post.postKey) { mutableStateOf<String?>(null) }
    var gestureHudIsBrightness by remember(post.postKey) { mutableStateOf(true) }

    val currentIsActive by rememberUpdatedState(isActive)
    val currentAutoPlay by rememberUpdatedState(autoPlay)
    val currentVideoError by rememberUpdatedState(videoError)

    val exoPlayer = remember(post.postKey) {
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
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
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

    LaunchedEffect(isMuted) { exoPlayer.volume = if (isMuted) 0f else 1f }
    LaunchedEffect(speedIndex) { exoPlayer.setPlaybackSpeed(VIEWER_PLAYBACK_SPEEDS[speedIndex]) }
    LaunchedEffect(seekFeedback) {
        if (seekFeedback != null) {
            delay(750)
            seekFeedback = null
        }
    }

    LaunchedEffect(isActive, isPlaying, loopStartMs, loopEndMs) {
        while (isActive && isPlaying) {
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
            .pointerInput(post.postKey) {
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

        AnimatedVisibility(
            visible = gestureHudText != null,
            enter = fadeIn(),
            exit = fadeOut()
        ) {
            Surface(shape = RoundedCornerShape(18.dp), color = Color.Black.copy(alpha = 0.78f)) {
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

        AnimatedVisibility(
            visible = seekFeedback != null,
            enter = fadeIn(),
            exit = fadeOut()
        ) {
            Surface(shape = RoundedCornerShape(24.dp), color = Color.Black.copy(alpha = 0.75f)) {
                Text(
                    text = seekFeedback.orEmpty(),
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Bold,
                    fontSize = 18.sp,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp)
                )
            }
        }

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
                                .clickable { speedIndex = (speedIndex + 1) % VIEWER_PLAYBACK_SPEEDS.size }
                                .padding(horizontal = 7.dp, vertical = 4.dp)
                        ) {
                            Text(
                                text = "${VIEWER_PLAYBACK_SPEEDS[speedIndex]}×",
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
