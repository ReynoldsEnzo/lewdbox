package com.r34browser.app.ui.screens

import android.app.Activity
import android.content.Intent
import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AutoStories
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.DownloadDone
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.OpenInBrowser
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import coil.compose.SubcomposeAsyncImage
import coil.imageLoader
import coil.request.ImageRequest
import coil.size.Precision
import coil.size.Scale
import coil.size.Size
import com.r34browser.app.data.model.DoujinDetail
import com.r34browser.app.data.model.DoujinSummary
import com.r34browser.app.data.model.DownloadTaskProgress
import com.r34browser.app.data.model.ReadingMode
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun DoujinReaderScreen(
    detail: DoujinDetail?,
    isLoading: Boolean,
    errorMessage: String?,
    cloudflareUrl: String?,
    initialPage: Int,
    readingMode: ReadingMode,
    isFavorite: Boolean,
    isDownloaded: Boolean,
    activeDownload: DownloadTaskProgress?,
    volumeKeyEvents: Flow<Int>,
    onResolvePageUrl: suspend (String) -> String,
    onSetReadingMode: (ReadingMode) -> Unit,
    onPageChanged: (Int, Int) -> Unit,
    onToggleFavorite: (DoujinSummary) -> Unit,
    onDownloadDoujin: (DoujinDetail) -> Unit,
    onSearchTagInDoujins: (String) -> Unit,
    onOpenCloudflare: (String) -> Unit,
    onRetry: () -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var showOverlay by remember { mutableStateOf(true) }
    var showModeMenu by remember { mutableStateOf(false) }
    var showInfoSheet by remember { mutableStateOf(false) }
    var currentPageIdx by remember(detail?.summary?.uniqueKey) {
        mutableIntStateOf(initialPage.coerceAtLeast(0))
    }

    // Immersive fullscreen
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
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        when {
            isLoading -> {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.height(12.dp))
                        Text("Loading pages...", color = Color.White)
                    }
                }
            }

            cloudflareUrl != null -> {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.padding(24.dp)
                    ) {
                        Text("Cloudflare verification required", color = Color.White, style = MaterialTheme.typography.titleMedium)
                        Button(onClick = { onOpenCloudflare(cloudflareUrl) }) {
                            Text("Open in built-in browser")
                        }
                        Button(onClick = onRetry) { Text("Retry") }
                    }
                }
            }

            errorMessage != null || detail == null || detail.pages.isEmpty() -> {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.padding(24.dp)
                    ) {
                        Text("Unable to load manga", color = Color.White, style = MaterialTheme.typography.titleMedium)
                        Text(errorMessage ?: "No pages found", color = Color.White.copy(alpha = 0.7f), fontSize = 13.sp)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(onClick = onRetry) { Text("Retry") }
                            Button(onClick = onBack) { Text("Back") }
                        }
                    }
                }
            }

            else -> {
                val pages = detail.pages
                val safeInitial = initialPage.coerceIn(0, pages.lastIndex)

                if (readingMode == ReadingMode.WEBTOON) {
                    val listState = rememberLazyListState(initialFirstVisibleItemIndex = safeInitial)
                    val firstVisible by remember { derivedStateOf { listState.firstVisibleItemIndex } }
                    var isAutoScrolling by remember(detail.summary.uniqueKey) { mutableStateOf(false) }
                    var autoScrollSpeedIdx by remember(detail.summary.uniqueKey) { mutableIntStateOf(1) }
                    val autoScrollSpeeds = remember { listOf(0.5f, 1.0f, 1.5f, 2.0f, 3.0f) }

                    LaunchedEffect(isAutoScrolling, autoScrollSpeedIdx) {
                        if (!isAutoScrolling) return@LaunchedEffect
                        val speed = autoScrollSpeeds[autoScrollSpeedIdx]
                        while (isAutoScrolling) {
                            if (!listState.isScrollInProgress) {
                                if (!listState.canScrollForward) {
                                    isAutoScrolling = false
                                    break
                                }
                                listState.scrollBy(2.8f * speed)
                            }
                            delay(16L)
                        }
                    }

                    LaunchedEffect(volumeKeyEvents, pages.size) {
                        volumeKeyEvents.collect { dir ->
                            val target = (listState.firstVisibleItemIndex + dir).coerceIn(0, pages.lastIndex)
                            listState.animateScrollToItem(target)
                        }
                    }

                    LaunchedEffect(firstVisible) {
                        currentPageIdx = firstVisible
                        onPageChanged(firstVisible, pages.size)
                    }

                    // Preload next 2 direct pages in Webtoon mode
                    LaunchedEffect(firstVisible) {
                        listOf(firstVisible + 1, firstVisible + 2).forEach { idx ->
                            val raw = pages.getOrNull(idx) ?: return@forEach
                            if (!raw.startsWith("ehpage:")) {
                                context.imageLoader.enqueue(ImageRequest.Builder(context).data(raw).build())
                            }
                        }
                    }

                    LazyColumn(
                        state = listState,
                        modifier = Modifier
                            .fillMaxSize()
                            .clickable { showOverlay = !showOverlay }
                    ) {
                        itemsIndexed(pages, key = { idx, _ -> idx }) { idx, rawRef ->
                            DoujinPageItem(
                                rawPageRef = rawRef,
                                pageNumber = idx + 1,
                                fillWidthOnly = true,
                                onResolvePageUrl = onResolvePageUrl,
                                onTap = { showOverlay = !showOverlay }
                            )
                        }
                    }

                    // Hands-free Auto-Scroll pill for Webtoon reading
                    if (showOverlay || isAutoScrolling) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .statusBarsPadding()
                                .padding(top = 60.dp, end = 12.dp)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = if (isAutoScrolling) {
                                    MaterialTheme.colorScheme.primary.copy(alpha = 0.28f)
                                } else {
                                    Color.Black.copy(alpha = 0.72f)
                                },
                                modifier = Modifier.clickable { isAutoScrolling = !isAutoScrolling }
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                ) {
                                    Icon(
                                        imageVector = if (isAutoScrolling) Icons.Default.Pause else Icons.Default.PlayArrow,
                                        contentDescription = "Auto-scroll",
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Spacer(Modifier.width(4.dp))
                                    Text(
                                        text = if (isAutoScrolling) "Auto-scroll" else "Auto",
                                        color = Color.White,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                            Surface(
                                shape = RoundedCornerShape(14.dp),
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
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
                                )
                            }
                        }
                    }

                    // Bottom slider in Webtoon mode
                    DoujinReaderOverlay(
                        detail = detail,
                        currentPage = currentPageIdx,
                        totalPages = pages.size,
                        showOverlay = showOverlay,
                        readingMode = readingMode,
                        isFavorite = isFavorite,
                        isDownloaded = isDownloaded,
                        activeDownload = activeDownload,
                        showModeMenu = showModeMenu,
                        onToggleModeMenu = { showModeMenu = it },
                        onSelectMode = {
                            showModeMenu = false
                            onSetReadingMode(it)
                        },
                        onSeekToPage = { target ->
                            scope.launch { listState.scrollToItem(target.coerceIn(0, pages.lastIndex)) }
                        },
                        onToggleFavorite = { onToggleFavorite(detail.summary) },
                        onDownload = { onDownloadDoujin(detail) },
                        onOpenInfo = { showInfoSheet = true },
                        onBack = onBack
                    )
                } else {
                    val isRtl = readingMode == ReadingMode.MANGA_RTL
                    val pagerState = rememberPagerState(
                        initialPage = safeInitial,
                        pageCount = { pages.size }
                    )
                    var isZoomed by remember { mutableStateOf(false) }

                    LaunchedEffect(volumeKeyEvents, pages.size) {
                        volumeKeyEvents.collect { dir ->
                            val target = (pagerState.currentPage + dir).coerceIn(0, pages.lastIndex)
                            if (target != pagerState.currentPage) {
                                pagerState.animateScrollToPage(target)
                            }
                        }
                    }

                    LaunchedEffect(pagerState.currentPage) {
                        isZoomed = false
                        currentPageIdx = pagerState.currentPage
                        onPageChanged(pagerState.currentPage, pages.size)
                        listOf(pagerState.currentPage + 1, pagerState.currentPage + 2).forEach { idx ->
                            val raw = pages.getOrNull(idx) ?: return@forEach
                            if (!raw.startsWith("ehpage:")) {
                                context.imageLoader.enqueue(ImageRequest.Builder(context).data(raw).build())
                            }
                        }
                    }

                    HorizontalPager(
                        state = pagerState,
                        reverseLayout = isRtl,
                        userScrollEnabled = !isZoomed,
                        beyondViewportPageCount = 1,
                        modifier = Modifier.fillMaxSize()
                    ) { pageIdx ->
                        DoujinZoomablePage(
                            rawPageRef = pages[pageIdx],
                            pageNumber = pageIdx + 1,
                            onResolvePageUrl = onResolvePageUrl,
                            onZoomChanged = { zoomed ->
                                if (pagerState.currentPage == pageIdx) isZoomed = zoomed
                            },
                            onTap = { showOverlay = !showOverlay }
                        )
                    }

                    DoujinReaderOverlay(
                        detail = detail,
                        currentPage = currentPageIdx,
                        totalPages = pages.size,
                        showOverlay = showOverlay,
                        readingMode = readingMode,
                        isFavorite = isFavorite,
                        isDownloaded = isDownloaded,
                        activeDownload = activeDownload,
                        showModeMenu = showModeMenu,
                        onToggleModeMenu = { showModeMenu = it },
                        onSelectMode = {
                            showModeMenu = false
                            onSetReadingMode(it)
                        },
                        onSeekToPage = { target ->
                            scope.launch { pagerState.scrollToPage(target.coerceIn(0, pages.lastIndex)) }
                        },
                        onToggleFavorite = { onToggleFavorite(detail.summary) },
                        onDownload = { onDownloadDoujin(detail) },
                        onOpenInfo = { showInfoSheet = true },
                        onBack = onBack
                    )
                }

                // Info & Tags Bottom Sheet
                if (showInfoSheet) {
                    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
                    ModalBottomSheet(
                        onDismissRequest = { showInfoSheet = false },
                        sheetState = sheetState,
                        containerColor = MaterialTheme.colorScheme.surface
                    ) {
                        LazyColumn(
                            contentPadding = PaddingValues(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .navigationBarsPadding()
                        ) {
                            item {
                                Text(detail.summary.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                Text(
                                    text = "${detail.summary.source.label} #${detail.summary.id} • ${detail.pages.size} pages",
                                    color = MaterialTheme.colorScheme.primary,
                                    style = MaterialTheme.typography.labelMedium
                                )
                            }
                            if (detail.artists.isNotEmpty()) {
                                item {
                                    Text("Artists", style = MaterialTheme.typography.labelMedium, color = Color(0xFFFDBA74))
                                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        detail.artists.forEach { a ->
                                            AssistChip(
                                                onClick = { showInfoSheet = false; onSearchTagInDoujins(a) },
                                                label = { Text(a, fontSize = 12.sp) }
                                            )
                                        }
                                    }
                                }
                            }
                            if (detail.parodies.isNotEmpty()) {
                                item {
                                    Text("Series / Parodies", style = MaterialTheme.typography.labelMedium, color = Color(0xFFD8B4FE))
                                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        detail.parodies.forEach { p ->
                                            AssistChip(
                                                onClick = { showInfoSheet = false; onSearchTagInDoujins(p) },
                                                label = { Text(p, fontSize = 12.sp) }
                                            )
                                        }
                                    }
                                }
                            }
                            if (detail.tags.isNotEmpty()) {
                                item {
                                    Text("Tags", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        detail.tags.forEach { t ->
                                            AssistChip(
                                                onClick = { showInfoSheet = false; onSearchTagInDoujins(t) },
                                                label = { Text(t, fontSize = 12.sp) }
                                            )
                                        }
                                    }
                                }
                            }
                            item { Spacer(Modifier.height(16.dp)) }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DoujinReaderOverlay(
    detail: DoujinDetail,
    currentPage: Int,
    totalPages: Int,
    showOverlay: Boolean,
    readingMode: ReadingMode,
    isFavorite: Boolean,
    isDownloaded: Boolean,
    activeDownload: DownloadTaskProgress?,
    showModeMenu: Boolean,
    onToggleModeMenu: (Boolean) -> Unit,
    onSelectMode: (ReadingMode) -> Unit,
    onSeekToPage: (Int) -> Unit,
    onToggleFavorite: () -> Unit,
    onDownload: () -> Unit,
    onOpenInfo: () -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current

    Box(Modifier.fillMaxSize()) {
        // Top bar
        AnimatedVisibility(
            visible = showOverlay,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.TopCenter)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.88f), Color.Transparent)))
                    .statusBarsPadding()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 6.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = Color.White)
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = detail.summary.title,
                            color = Color.White,
                            style = MaterialTheme.typography.titleSmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "Page ${currentPage + 1} / $totalPages  •  ${readingMode.label}",
                            color = MaterialTheme.colorScheme.primary,
                            fontSize = 11.sp
                        )
                    }

                    // Reading mode dropdown
                    Box {
                        IconButton(onClick = { onToggleModeMenu(true) }) {
                            Icon(Icons.Default.AutoStories, contentDescription = "Reading mode", tint = MaterialTheme.colorScheme.primary)
                        }
                        DropdownMenu(expanded = showModeMenu, onDismissRequest = { onToggleModeMenu(false) }) {
                            ReadingMode.entries.forEach { mode ->
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = mode.label,
                                            fontWeight = if (mode == readingMode) FontWeight.Bold else FontWeight.Normal,
                                            color = if (mode == readingMode) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                                        )
                                    },
                                    onClick = { onSelectMode(mode) }
                                )
                            }
                        }
                    }

                    IconButton(onClick = onToggleFavorite) {
                        Icon(
                            imageVector = if (isFavorite) Icons.Default.Favorite else Icons.Outlined.FavoriteBorder,
                            contentDescription = "Favorite",
                            tint = if (isFavorite) Color(0xFFFF5C8A) else Color.White
                        )
                    }

                    if (!detail.summary.isOffline) {
                        IconButton(onClick = onDownload, enabled = activeDownload == null) {
                            Icon(
                                imageVector = if (isDownloaded) Icons.Default.DownloadDone else Icons.Default.Download,
                                contentDescription = "Download offline",
                                tint = if (isDownloaded) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.primary
                            )
                        }
                    }

                    IconButton(onClick = onOpenInfo) {
                        Icon(Icons.Default.Info, contentDescription = "Info", tint = Color.White)
                    }

                    if (!detail.summary.isOffline) {
                        IconButton(onClick = {
                            runCatching {
                                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(detail.summary.webUrl)))
                            }
                        }) {
                            Icon(Icons.Default.OpenInBrowser, contentDescription = "Web", tint = Color.White)
                        }
                    }
                }

                if (activeDownload != null && activeDownload.total > 0) {
                    Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
                        Text(
                            text = "Downloading offline: ${activeDownload.current}/${activeDownload.total} pages",
                            color = MaterialTheme.colorScheme.primary,
                            fontSize = 11.sp
                        )
                        LinearProgressIndicator(
                            progress = { activeDownload.current.toFloat() / activeDownload.total.toFloat() },
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 3.dp)
                        )
                    }
                }
            }
        }

        // Bottom page scrubber
        AnimatedVisibility(
            visible = showOverlay && totalPages > 1,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.BottomCenter)
        ) {
            Surface(
                color = Color.Black.copy(alpha = 0.82f),
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("${currentPage + 1}", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    Slider(
                        value = currentPage.toFloat(),
                        onValueChange = { onSeekToPage(it.toInt()) },
                        valueRange = 0f..(totalPages - 1).coerceAtLeast(1).toFloat(),
                        colors = SliderDefaults.colors(
                            thumbColor = MaterialTheme.colorScheme.primary,
                            activeTrackColor = MaterialTheme.colorScheme.primary
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .padding(horizontal = 10.dp)
                    )
                    Text("$totalPages", color = Color.White.copy(alpha = 0.75f), fontSize = 12.sp)
                }
            }
        }
    }
}

@Composable
private fun DoujinPageItem(
    rawPageRef: String,
    pageNumber: Int,
    fillWidthOnly: Boolean,
    onResolvePageUrl: suspend (String) -> String,
    onTap: () -> Unit
) {
    val context = LocalContext.current
    var resolvedUrl by remember(rawPageRef) {
        mutableStateOf(if (rawPageRef.startsWith("ehpage:")) null else rawPageRef)
    }
    LaunchedEffect(rawPageRef) {
        if (rawPageRef.startsWith("ehpage:")) {
            resolvedUrl = runCatching { onResolvePageUrl(rawPageRef) }.getOrNull()
        }
    }

    val url = resolvedUrl
    if (url == null) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(420.dp)
                .background(Color(0xFF0C0E12)),
            contentAlignment = Alignment.Center
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                CircularProgressIndicator(modifier = Modifier.size(26.dp), color = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.height(6.dp))
                Text("Page $pageNumber...", color = Color.White.copy(alpha = 0.6f), fontSize = 12.sp)
            }
        }
    } else {
        SubcomposeAsyncImage(
            model = ImageRequest.Builder(context)
                .data(url)
                .size(Size(2200, 3200))
                .precision(Precision.INEXACT)
                .scale(Scale.FIT)
                .crossfade(true)
                .build(),
            contentDescription = "Page $pageNumber",
            contentScale = if (fillWidthOnly) ContentScale.FillWidth else ContentScale.Fit,
            loading = {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(420.dp),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(26.dp), color = MaterialTheme.colorScheme.primary)
                }
            },
            error = {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(220.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text("Error loading page $pageNumber", color = Color.White.copy(alpha = 0.7f), fontSize = 12.sp)
                }
            },
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onTap)
        )
    }
}

@Composable
private fun DoujinZoomablePage(
    rawPageRef: String,
    pageNumber: Int,
    onResolvePageUrl: suspend (String) -> String,
    onZoomChanged: (Boolean) -> Unit,
    onTap: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val scaleAnim = remember(rawPageRef) { Animatable(1f) }
    val offsetXAnim = remember(rawPageRef) { Animatable(0f) }
    val offsetYAnim = remember(rawPageRef) { Animatable(0f) }

    var resolvedUrl by remember(rawPageRef) {
        mutableStateOf(if (rawPageRef.startsWith("ehpage:")) null else rawPageRef)
    }
    LaunchedEffect(rawPageRef) {
        if (rawPageRef.startsWith("ehpage:")) {
            resolvedUrl = runCatching { onResolvePageUrl(rawPageRef) }.getOrNull()
        }
    }

    LaunchedEffect(scaleAnim.value) {
        onZoomChanged(scaleAnim.value > 1.05f)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(rawPageRef) {
                detectTapGestures(
                    onTap = { onTap() },
                    onDoubleTap = { tapOffset ->
                        scope.launch {
                            if (scaleAnim.value > 1.15f) {
                                launch { scaleAnim.animateTo(1f, spring(stiffness = Spring.StiffnessMediumLow)) }
                                launch { offsetXAnim.animateTo(0f, spring(stiffness = Spring.StiffnessMediumLow)) }
                                launch { offsetYAnim.animateTo(0f, spring(stiffness = Spring.StiffnessMediumLow)) }
                            } else {
                                val target = 2.4f
                                val maxX = (size.width * (target - 1f)) / 2f
                                val maxY = (size.height * (target - 1f)) / 2f
                                val tx = ((size.width / 2f - tapOffset.x) * (target - 1f)).coerceIn(-maxX, maxX)
                                val ty = ((size.height / 2f - tapOffset.y) * (target - 1f)).coerceIn(-maxY, maxY)
                                launch { scaleAnim.animateTo(target, spring(stiffness = Spring.StiffnessMediumLow)) }
                                launch { offsetXAnim.animateTo(tx, spring(stiffness = Spring.StiffnessMediumLow)) }
                                launch { offsetYAnim.animateTo(ty, spring(stiffness = Spring.StiffnessMediumLow)) }
                            }
                        }
                    }
                )
            }
            .pointerInput(rawPageRef) {
                val touchSlop = viewConfiguration.touchSlop
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    var panStarted = false
                    var dragX = 0f
                    var dragY = 0f
                    do {
                        val event = awaitPointerEvent()
                        val pressed = event.changes.count { it.pressed }
                        val zoom = event.calculateZoom()
                        val pan = event.calculatePan()
                        if (pressed >= 2) {
                            val ns = (scaleAnim.value * zoom).coerceIn(1f, 6f)
                            scope.launch {
                                scaleAnim.snapTo(ns)
                                if (ns > 1.02f) {
                                    val mx = (size.width * (ns - 1f)) / 2f
                                    val my = (size.height * (ns - 1f)) / 2f
                                    offsetXAnim.snapTo((offsetXAnim.value + pan.x).coerceIn(-mx, mx))
                                    offsetYAnim.snapTo((offsetYAnim.value + pan.y).coerceIn(-my, my))
                                } else {
                                    offsetXAnim.snapTo(0f); offsetYAnim.snapTo(0f)
                                }
                            }
                            event.changes.forEach { it.consume() }
                        } else if (scaleAnim.value > 1.02f) {
                            dragX += pan.x
                            dragY += pan.y
                            if (!panStarted && kotlin.math.hypot(dragX, dragY) > touchSlop) panStarted = true
                            if (panStarted) {
                                val mx = (size.width * (scaleAnim.value - 1f)) / 2f
                                val my = (size.height * (scaleAnim.value - 1f)) / 2f
                                scope.launch {
                                    offsetXAnim.snapTo((offsetXAnim.value + pan.x).coerceIn(-mx, mx))
                                    offsetYAnim.snapTo((offsetYAnim.value + pan.y).coerceIn(-my, my))
                                }
                                event.changes.forEach { it.consume() }
                            }
                        }
                    } while (event.changes.any { it.pressed })
                }
            },
        contentAlignment = Alignment.Center
    ) {
        val url = resolvedUrl
        if (url == null) {
            CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
        } else {
            SubcomposeAsyncImage(
                model = ImageRequest.Builder(context)
                    .data(url)
                    .size(Size(2400, 3400))
                    .precision(Precision.INEXACT)
                    .scale(Scale.FIT)
                    .crossfade(true)
                    .build(),
                contentDescription = "Page $pageNumber",
                contentScale = ContentScale.Fit,
                loading = {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                    }
                },
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer(
                        scaleX = scaleAnim.value,
                        scaleY = scaleAnim.value,
                        translationX = offsetXAnim.value,
                        translationY = offsetYAnim.value
                    )
            )
        }
    }
}
