package com.r34browser.app.ui.screens

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapRegionDecoder
import android.graphics.Rect
import android.net.Uri
import android.os.Build
import android.util.LruCache
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import androidx.compose.ui.unit.sp
import com.r34browser.app.data.download.MediaDownloader
import com.r34browser.app.data.model.Post
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.IOException

private data class ComicTileSpec(
    val index: Int,
    val rect: Rect,
    val aspectRatio: Float
)

private class DecodedComicSession(
    val width: Int,
    val height: Int,
    val sampleSize: Int,
    val tiles: List<ComicTileSpec>,
    private val decoder: BitmapRegionDecoder
) {
    private val lock = Any()
    private val maxCacheKb = ((Runtime.getRuntime().maxMemory() / 1024L).toInt() / 16)
        .coerceIn(10 * 1024, 20 * 1024)
    private val tileCache = object : LruCache<Int, Bitmap>(maxCacheKb) {
        override fun sizeOf(key: Int, value: Bitmap): Int = value.byteCount / 1024
    }

    fun decodeTile(spec: ComicTileSpec): Bitmap? {
        tileCache.get(spec.index)?.let { cached ->
            if (!cached.isRecycled) return cached
        }
        return synchronized(lock) {
            tileCache.get(spec.index)?.let { cached ->
                if (!cached.isRecycled) return@synchronized cached
            }
            if (decoder.isRecycled) return@synchronized null
            val opts = BitmapFactory.Options().apply {
                inSampleSize = sampleSize
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            val bmp = runCatching { decoder.decodeRegion(spec.rect, opts) }.getOrNull()
            if (bmp != null) {
                tileCache.put(spec.index, bmp)
            }
            bmp
        }
    }

    fun close() {
        synchronized(lock) {
            tileCache.evictAll()
            runCatching {
                if (!decoder.isRecycled) decoder.recycle()
            }
        }
    }
}

private suspend fun ensureComicFile(
    context: Context,
    cacheDir: File,
    okHttpClient: OkHttpClient,
    post: Post,
    onProgress: (Float) -> Unit
): File = withContext(Dispatchers.IO) {
    val safePostKey = post.postKey.replace(Regex("[^A-Za-z0-9._\\-]"), "_")
    if (post.isLocalFile) {
        if (post.fileUrl.startsWith("content://")) {
            val dir = File(cacheDir, "comic_hd_cache")
            if (!dir.exists()) dir.mkdirs()
            val target = File(dir, "local_$safePostKey.img")
            if (!target.exists() || target.length() == 0L) {
                context.contentResolver.openInputStream(Uri.parse(post.fileUrl))?.use { input ->
                    target.outputStream().use { output -> input.copyTo(output) }
                } ?: throw IOException("Unable to read Gallery file")
            }
            onProgress(1f)
            return@withContext target
        }
        val localPath = if (post.source.startsWith("file://")) {
            Uri.parse(post.source).path.orEmpty()
        } else {
            post.source
        }
        val local = File(localPath)
        if (!local.exists()) throw IOException("Local file not found")
        return@withContext local
    }

    val dir = File(cacheDir, "comic_hd_cache")
    if (!dir.exists()) dir.mkdirs()

    val ext = MediaDownloader.resolveFileExtension(post.fileUrl, fallbackMediaType = post.mediaType)
    val target = File(dir, "comic_$safePostKey.$ext")
    if (target.exists() && target.length() > 1024L) {
        target.setLastModified(System.currentTimeMillis())
        onProgress(1f)
        return@withContext target
    }

    // Keep disk cache clean (max 15 comics)
    dir.listFiles()
        ?.sortedByDescending { it.lastModified() }
        ?.drop(15)
        ?.forEach { it.delete() }

    val tmp = File(dir, "comic_$safePostKey.tmp")
    val req = Request.Builder().url(post.fileUrl).get().build()
    okHttpClient.newCall(req).execute().use { res ->
        if (!res.isSuccessful) throw IOException("HTTP ${res.code}")
        val body = res.body ?: throw IOException("Empty response")
        val total = body.contentLength()
        body.byteStream().use { input ->
            tmp.outputStream().use { output ->
                val buffer = ByteArray(16 * 1024)
                var downloaded = 0L
                var read = input.read(buffer)
                while (read != -1) {
                    output.write(buffer, 0, read)
                    downloaded += read
                    if (total > 0L) {
                        onProgress((downloaded.toFloat() / total.toFloat()).coerceIn(0f, 1f))
                    }
                    read = input.read(buffer)
                }
            }
        }
    }

    if (target.exists()) target.delete()
    if (!tmp.renameTo(target)) {
        tmp.copyTo(target, overwrite = true)
        tmp.delete()
    }
    onProgress(1f)
    target
}

@Suppress("DEPRECATION")
private fun openComicSession(file: File): DecodedComicSession? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(file.absolutePath, bounds)
    val w = bounds.outWidth
    val h = bounds.outHeight
    if (w <= 0 || h <= 0) return null

    val decoder = runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            BitmapRegionDecoder.newInstance(file.absolutePath)
        } else {
            BitmapRegionDecoder.newInstance(file.absolutePath, false)
        }
    }.getOrNull() ?: return null

    // Keep native 1:1 sharpness up to 2400px width; only subsample if absurdly wide
    var sampleSize = 1
    while (w / sampleSize > 2400) {
        sampleSize *= 2
    }

    val tileSourceHeight = 1600 * sampleSize
    val tiles = mutableListOf<ComicTileSpec>()
    var top = 0
    var idx = 0
    while (top < h) {
        val bottom = (top + tileSourceHeight).coerceAtMost(h)
        val stripH = (bottom - top).coerceAtLeast(1)
        tiles.add(
            ComicTileSpec(
                index = idx++,
                rect = Rect(0, top, w, bottom),
                aspectRatio = (w.toFloat() / stripH.toFloat()).coerceIn(0.05f, 20f)
            )
        )
        top = bottom
    }

    return DecodedComicSession(
        width = w,
        height = h,
        sampleSize = sampleSize,
        tiles = tiles,
        decoder = decoder
    )
}

@Composable
fun TiledComicImagePage(
    post: Post,
    okHttpClient: OkHttpClient,
    showOverlay: Boolean,
    onZoomChanged: (Boolean) -> Unit,
    onFallbackToStandard: () -> Unit,
    onTap: () -> Unit
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()

    var downloadProgress by remember(post.postKey) { mutableFloatStateOf(0f) }
    var loadError by remember(post.postKey) { mutableStateOf<String?>(null) }
    var retryCounter by remember(post.postKey) { mutableIntStateOf(0) }
    var session by remember(post.postKey) { mutableStateOf<DecodedComicSession?>(null) }
    var isAutoScrolling by remember(post.postKey) { mutableStateOf(false) }
    var autoScrollSpeedIdx by remember(post.postKey) { mutableIntStateOf(1) }
    val autoScrollSpeeds = remember { listOf(0.5f, 1.0f, 1.5f, 2.0f, 3.0f) }

    val scaleAnim = remember(post.postKey) { Animatable(1f) }
    val offsetXAnim = remember(post.postKey) { Animatable(0f) }
    val offsetYAnim = remember(post.postKey) { Animatable(0f) }

    LaunchedEffect(scaleAnim.value) {
        onZoomChanged(scaleAnim.value > 1.05f)
    }

    // Hands-free smooth vertical auto-scroll (frame-rate and DPI independent)
    LaunchedEffect(isAutoScrolling, autoScrollSpeedIdx, session) {
        if (!isAutoScrolling || session == null) return@LaunchedEffect
        val speed = autoScrollSpeeds[autoScrollSpeedIdx]
        val basePxPerSecond = with(density) { 120.dp.toPx() }
        var lastFrameNanos = 0L
        while (isAutoScrolling) {
            withFrameNanos { frameNanos ->
                val dtSec = if (lastFrameNanos == 0L) {
                    0f
                } else {
                    ((frameNanos - lastFrameNanos) / 1_000_000_000f).coerceIn(0f, 0.05f)
                }
                lastFrameNanos = frameNanos
                if (dtSec > 0f && !listState.isScrollInProgress && scaleAnim.value <= 1.02f) {
                    if (!listState.canScrollForward) {
                        isAutoScrolling = false
                    } else {
                        listState.dispatchRawDelta(basePxPerSecond * speed * dtSec)
                    }
                }
            }
        }
    }

    LaunchedEffect(post.postKey, retryCounter) {
        loadError = null
        downloadProgress = 0f
        session?.close()
        session = null
        try {
            val file = ensureComicFile(
                context = context,
                cacheDir = context.cacheDir,
                okHttpClient = okHttpClient,
                post = post,
                onProgress = { p -> downloadProgress = p }
            )
            val opened = withContext(Dispatchers.IO) { openComicSession(file) }
            if (opened == null) {
                onFallbackToStandard()
            } else {
                session = opened
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            loadError = e.message ?: "HD download error"
        }
    }

    DisposableEffect(post.postKey) {
        onDispose {
            session?.close()
            session = null
        }
    }

    val activeSession = session
    val scrollPercent by remember(activeSession) {
        derivedStateOf {
            val total = activeSession?.tiles?.size ?: 1
            if (total <= 1) 100 else {
                val first = listState.firstVisibleItemIndex
                ((first.toFloat() / (total - 1).coerceAtLeast(1).toFloat()) * 100f)
                    .toInt()
                    .coerceIn(0, 100)
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black),
        contentAlignment = Alignment.Center
    ) {
        when {
            loadError != null -> {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.padding(24.dp)
                ) {
                    Text("Unable to load HD comic", color = Color.White, fontWeight = FontWeight.Bold)
                    Text(loadError.orEmpty(), color = Color.White.copy(alpha = 0.7f), fontSize = 12.sp)
                    Button(onClick = { retryCounter++ }) {
                        Text("Retry")
                    }
                }
            }

            activeSession == null -> {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.padding(32.dp)
                ) {
                    CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                    Text(
                        text = if (downloadProgress > 0.01f) {
                            "Loading HD Comic (${(downloadProgress * 100).toInt()}%)..."
                        } else {
                            "Loading HD Comic..."
                        },
                        color = Color.White,
                        style = MaterialTheme.typography.bodyMedium
                    )
                    if (downloadProgress > 0.01f) {
                        LinearProgressIndicator(
                            progress = { downloadProgress },
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier
                                .fillMaxWidth(0.6f)
                                .height(4.dp)
                        )
                    }
                }
            }

            else -> {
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
                                            val targetScale = 2.25f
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
                                var totalDragX = 0f
                                var totalDragY = 0f
                                var panStarted = false

                                do {
                                    val event = awaitPointerEvent()
                                    val pressedCount = event.changes.count { it.pressed }
                                    val zoomChange = event.calculateZoom()
                                    val panChange = event.calculatePan()

                                    if (pressedCount >= 2) {
                                        val newScale = (scaleAnim.value * zoomChange).coerceIn(1f, 4.5f)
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
                                        // ONLY consume once drag exceeds touchSlop so double-tap zoom out ALWAYS works!
                                        if (panStarted) {
                                            val maxX = (size.width * (scaleAnim.value - 1f)) / 2f
                                            val maxY = (size.height * (scaleAnim.value - 1f)) / 2f
                                            scope.launch {
                                                offsetXAnim.snapTo((offsetXAnim.value + panChange.x).coerceIn(-maxX, maxX))
                                                offsetYAnim.snapTo((offsetYAnim.value + panChange.y).coerceIn(-maxY, maxY))
                                            }
                                            event.changes.forEach { it.consume() }
                                        }
                                    }
                                } while (event.changes.any { it.pressed })
                            }
                        }
                ) {
                    LazyColumn(
                        state = listState,
                        userScrollEnabled = scaleAnim.value <= 1.02f,
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer(
                                scaleX = scaleAnim.value,
                                scaleY = scaleAnim.value,
                                translationX = offsetXAnim.value,
                                translationY = offsetYAnim.value
                            )
                    ) {
                        // Top breathing space so top bar doesn't permanently block top speech bubble
                        item(key = "top_spacer") {
                            Spacer(Modifier.height(48.dp))
                        }

                        itemsIndexed(activeSession.tiles, key = { _, tile -> tile.index }) { _, tile ->
                            ComicTileView(
                                session = activeSession,
                                tile = tile
                            )
                        }

                        item(key = "bottom_spacer") {
                            Spacer(Modifier.height(90.dp))
                        }
                    }

                    // Comic HD badge + Hands-Free Auto-Scroll controls
                    if (showOverlay || isAutoScrolling) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(top = 92.dp, end = 12.dp)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = if (isAutoScrolling) {
                                    MaterialTheme.colorScheme.primary.copy(alpha = 0.28f)
                                } else {
                                    Color.Black.copy(alpha = 0.72f)
                                },
                                modifier = Modifier.clickable { isAutoScrolling = !isAutoScrolling }
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                ) {
                                    Icon(
                                        imageVector = if (isAutoScrolling) Icons.Default.Pause else Icons.Default.PlayArrow,
                                        contentDescription = "Auto-scroll",
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Spacer(Modifier.width(3.dp))
                                    Text(
                                        text = if (isAutoScrolling) "Auto" else "Scroll",
                                        color = Color.White,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                            if (isAutoScrolling || showOverlay) {
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = Color.Black.copy(alpha = 0.72f),
                                    modifier = Modifier.clickable {
                                        autoScrollSpeedIdx = (autoScrollSpeedIdx + 1) % autoScrollSpeeds.size
                                    }
                                ) {
                                    Text(
                                        text = "${autoScrollSpeeds[autoScrollSpeedIdx]}×",
                                        color = MaterialTheme.colorScheme.secondary,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                            }
                            if (showOverlay) {
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = Color.Black.copy(alpha = 0.72f)
                                ) {
                                    Text(
                                        text = "HD • $scrollPercent%",
                                        color = MaterialTheme.colorScheme.primary,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ComicTileView(
    session: DecodedComicSession,
    tile: ComicTileSpec
) {
    var bitmap by remember(session, tile.index) { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(session, tile.index) {
        bitmap = withContext(Dispatchers.IO) {
            session.decodeTile(tile)
        }
    }

    val bmp = bitmap
    if (bmp != null && !bmp.isRecycled) {
        val imageBitmap = remember(bmp) { bmp.asImageBitmap() }
        Image(
            bitmap = imageBitmap,
            contentDescription = null,
            contentScale = ContentScale.FillWidth,
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(tile.aspectRatio)
        )
    } else {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(tile.aspectRatio)
                .background(Color(0xFF0E1116)),
            contentAlignment = Alignment.Center
        ) {
            CircularProgressIndicator(
                modifier = Modifier.size(22.dp),
                strokeWidth = 2.dp,
                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)
            )
        }
    }
}
