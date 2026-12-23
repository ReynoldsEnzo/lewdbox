package com.r34browser.app.data.download

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import com.r34browser.app.data.api.DoujinApiClient
import com.r34browser.app.data.local.DownloadedDoujinEntity
import com.r34browser.app.data.local.DownloadedMediaEntity
import com.r34browser.app.data.local.toSummary
import com.r34browser.app.data.model.BooruSource
import com.r34browser.app.data.model.DoujinDetail
import com.r34browser.app.data.model.MediaType
import com.r34browser.app.data.model.Post
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileInputStream
import java.io.IOException
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong

data class DownloadOutcome(
    val entity: DownloadedMediaEntity,
    val message: String
)

class MediaDownloader(
    private val context: Context,
    private val okHttpClient: OkHttpClient
) {
    fun getPrivateDownloadsDir(): File {
        val dir = File(context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS), "R34Private")
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    fun getDoujinsRootDir(): File {
        val dir = File(context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS), "R34Doujins")
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    suspend fun downloadPost(post: Post, hideFromGallery: Boolean): Result<DownloadOutcome> = withContext(Dispatchers.IO) {
        try {
            val rawUrl = post.fileUrl
            val url = if (rawUrl.lowercase().substringBefore('#').substringBefore('?').endsWith(".m3u8") &&
                post.sampleUrl.isNotBlank() && !post.sampleUrl.contains(".m3u8", ignoreCase = true)
            ) {
                post.sampleUrl
            } else {
                rawUrl
            }

            val request = Request.Builder().url(url).get().build()
            okHttpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    throw IOException("Download failed (HTTP ${response.code})")
                }
                val bodyStream = response.body?.byteStream()
                    ?: throw IOException("Empty response")

                val ext = resolveFileExtension(
                    url = url,
                    contentType = response.header("Content-Type"),
                    fallbackMediaType = post.mediaType
                )
                val mimeType = mimeTypeFromExtension(ext)
                val resolvedMediaType = when {
                    ext in VIDEO_EXTENSIONS || post.mediaType == MediaType.VIDEO -> MediaType.VIDEO
                    ext == "gif" -> MediaType.GIF
                    else -> MediaType.IMAGE
                }
                val isVideo = resolvedMediaType == MediaType.VIDEO
                val fileName = "${post.booruSource.shortLabel.lowercase()}_${post.id}.$ext"

                var savedUri: String
                var savedPath = ""
                var fileSize = 0L
                val message: String

                if (hideFromGallery) {
                    val dir = getPrivateDownloadsDir()
                    val nomedia = File(dir, ".nomedia")
                    if (!nomedia.exists()) nomedia.createNewFile()
                    val outFile = File(dir, fileName)
                    outFile.outputStream().use { output ->
                        fileSize = bodyStream.copyTo(output)
                    }
                    savedUri = Uri.fromFile(outFile).toString()
                    savedPath = outFile.absolutePath
                    message = "Saved privately: ${outFile.name}"
                } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    val collection = if (isVideo) {
                        MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
                    } else {
                        MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
                    }
                    val relativePath = if (isVideo) {
                        "${Environment.DIRECTORY_MOVIES}/LewdBox"
                    } else {
                        "${Environment.DIRECTORY_PICTURES}/LewdBox"
                    }

                    val values = ContentValues().apply {
                        put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
                        put(MediaStore.MediaColumns.MIME_TYPE, mimeType)
                        put(MediaStore.MediaColumns.RELATIVE_PATH, relativePath)
                        put(MediaStore.MediaColumns.IS_PENDING, 1)
                    }

                    val resolver = context.contentResolver
                    val uri = resolver.insert(collection, values)
                        ?: throw IOException("Unable to create file in Gallery")

                    try {
                        resolver.openOutputStream(uri)?.use { output ->
                            fileSize = bodyStream.copyTo(output)
                        } ?: throw IOException("Output stream unavailable")

                        values.clear()
                        values.put(MediaStore.MediaColumns.IS_PENDING, 0)
                        resolver.update(uri, values, null, null)
                    } catch (e: Exception) {
                        resolver.delete(uri, null, null)
                        throw e
                    }

                    savedUri = uri.toString()
                    message = "Saved to $relativePath/$fileName"
                } else {
                    @Suppress("DEPRECATION")
                    val rootDir = Environment.getExternalStoragePublicDirectory(
                        if (isVideo) Environment.DIRECTORY_MOVIES else Environment.DIRECTORY_PICTURES
                    )
                    val targetDir = File(rootDir, "LewdBox")
                    if (!targetDir.exists()) targetDir.mkdirs()
                    val outFile = File(targetDir, fileName)
                    outFile.outputStream().use { output ->
                        fileSize = bodyStream.copyTo(output)
                    }
                    savedUri = Uri.fromFile(outFile).toString()
                    savedPath = outFile.absolutePath
                    message = "Saved: ${outFile.name}"
                }

                val entity = DownloadedMediaEntity(
                    postKey = post.postKey,
                    id = post.id,
                    booruSource = post.booruSource.name,
                    fileName = fileName,
                    localUri = savedUri,
                    localPath = savedPath,
                    mediaType = resolvedMediaType.name,
                    width = post.width,
                    height = post.height,
                    score = post.score,
                    tags = post.rawTags,
                    isPrivate = hideFromGallery,
                    fileSizeBytes = fileSize
                )
                Result.success(DownloadOutcome(entity = entity, message = message))
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            Result.failure(e)
        }
    }

    /**
     * Extracts a full-resolution PNG snapshot from a video at the given playback timestamp (ms)
     * and saves it to Gallery or the Private Vault so it appears in the Downloads tab.
     */
    suspend fun saveVideoFrameSnapshot(
        post: Post,
        positionMs: Long,
        hideFromGallery: Boolean
    ): Result<DownloadOutcome> = withContext(Dispatchers.IO) {
        var tempVideoFile: File? = null
        try {
            val rawUrl = post.fileUrl
            val targetUrl = if (rawUrl.lowercase().substringBefore('#').substringBefore('?').endsWith(".m3u8") &&
                post.sampleUrl.isNotBlank() && !post.sampleUrl.contains(".m3u8", ignoreCase = true)
            ) {
                post.sampleUrl
            } else {
                rawUrl
            }
            if (!post.isLocalFile && targetUrl.lowercase().substringBefore('#').substringBefore('?').endsWith(".m3u8")) {
                throw IOException("Cannot capture snapshot from an HLS (.m3u8) stream without a direct video fallback")
            }

            val retriever = MediaMetadataRetriever()
            val bitmap: Bitmap = try {
                if (post.isLocalFile) {
                    if (targetUrl.startsWith("content://")) {
                        retriever.setDataSource(context, Uri.parse(targetUrl))
                    } else {
                        val localPath = if (targetUrl.startsWith("file://")) {
                            Uri.parse(targetUrl).path.orEmpty()
                        } else {
                            targetUrl
                        }
                        val localFile = File(localPath)
                        if (!localFile.exists()) throw IOException("Local video file not found")
                        FileInputStream(localFile).use { fis ->
                            retriever.setDataSource(fis.fd)
                        }
                    }
                } else {
                    // Download via OkHttp (honors DoH, Referer, and cookies) into a temp cache file
                    val snapCacheDir = File(context.cacheDir, "snap_tmp").apply { if (!exists()) mkdirs() }
                    val staleCutoff = System.currentTimeMillis() - 10 * 60 * 1000L
                    snapCacheDir.listFiles()?.forEach { f ->
                        if (f.lastModified() < staleCutoff) f.delete()
                    }
                    val req = Request.Builder().url(targetUrl).get().build()
                    val downloadedTmp = okHttpClient.newCall(req).execute().use { res ->
                        if (!res.isSuccessful) throw IOException("Video download HTTP ${res.code}")
                        val tmpExt = resolveFileExtension(
                            url = targetUrl,
                            contentType = res.header("Content-Type"),
                            fallbackMediaType = MediaType.VIDEO
                        )
                        val tmp = File(snapCacheDir, "vid_${System.nanoTime()}.$tmpExt")
                        tempVideoFile = tmp
                        val stream = res.body?.byteStream() ?: throw IOException("Empty video stream")
                        val written = tmp.outputStream().use { out -> stream.copyTo(out) }
                        if (written <= 0L) throw IOException("Empty video stream")
                        tmp
                    }
                    FileInputStream(downloadedTmp).use { fis ->
                        retriever.setDataSource(fis.fd)
                    }
                }
                val durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                    ?.toLongOrNull()
                    ?.takeIf { it > 0L }
                val clampedMs = if (durationMs != null) {
                    positionMs.coerceIn(0L, (durationMs - 1L).coerceAtLeast(0L))
                } else {
                    positionMs.coerceAtLeast(0L)
                }
                val timeUs = clampedMs * 1000L
                retriever.getFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST)
                    ?: retriever.getFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                    ?: retriever.getFrameAtTime(0L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                    ?: retriever.getFrameAtTime(-1L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                    ?: throw IOException("Unable to extract video frame")
            } finally {
                runCatching { retriever.release() }
                tempVideoFile?.delete()
            }

            val (snapId, snapshotPostKey, fileName) = generateSnapshotIdentity(
                source = post.booruSource,
                postId = post.id,
                positionMs = positionMs
            )
            var savedUri: String
            var savedPath = ""
            var fileSize = 0L
            val message: String

            try {
                if (hideFromGallery) {
                    val dir = getPrivateDownloadsDir()
                    val nomedia = File(dir, ".nomedia")
                    if (!nomedia.exists()) nomedia.createNewFile()
                    val outFile = File(dir, fileName)
                    val encoded = outFile.outputStream().use { out ->
                        bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
                    }
                    if (!encoded) {
                        outFile.delete()
                        throw IOException("Failed to encode snapshot PNG")
                    }
                    fileSize = outFile.length()
                    savedUri = Uri.fromFile(outFile).toString()
                    savedPath = outFile.absolutePath
                    message = "Snapshot saved privately: $fileName"
                } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    val collection = MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
                    val relativePath = "${Environment.DIRECTORY_PICTURES}/LewdBox"
                    val values = ContentValues().apply {
                        put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
                        put(MediaStore.MediaColumns.MIME_TYPE, "image/png")
                        put(MediaStore.MediaColumns.RELATIVE_PATH, relativePath)
                        put(MediaStore.MediaColumns.IS_PENDING, 1)
                    }
                    val resolver = context.contentResolver
                    val uri = resolver.insert(collection, values)
                        ?: throw IOException("Unable to create snapshot in Gallery")
                    try {
                        val encoded = resolver.openOutputStream(uri)?.use { out ->
                            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
                        } ?: throw IOException("Output stream unavailable")
                        if (!encoded) throw IOException("Failed to encode snapshot PNG")
                        values.clear()
                        values.put(MediaStore.MediaColumns.IS_PENDING, 0)
                        resolver.update(uri, values, null, null)
                        fileSize = resolver.openAssetFileDescriptor(uri, "r")?.use { it.length }?.coerceAtLeast(0L) ?: 0L
                    } catch (e: Exception) {
                        resolver.delete(uri, null, null)
                        throw e
                    }
                    savedUri = uri.toString()
                    message = "HD snapshot saved to $relativePath"
                } else {
                    @Suppress("DEPRECATION")
                    val rootDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES)
                    val targetDir = File(rootDir, "LewdBox")
                    if (!targetDir.exists()) targetDir.mkdirs()
                    val outFile = File(targetDir, fileName)
                    val encoded = outFile.outputStream().use { out ->
                        bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
                    }
                    if (!encoded) {
                        outFile.delete()
                        throw IOException("Failed to encode snapshot PNG")
                    }
                    fileSize = outFile.length()
                    savedUri = Uri.fromFile(outFile).toString()
                    savedPath = outFile.absolutePath
                    message = "HD snapshot saved: $fileName"
                }

                val entity = DownloadedMediaEntity(
                    postKey = snapshotPostKey,
                    id = snapId,
                    booruSource = post.booruSource.name,
                    fileName = fileName,
                    localUri = savedUri,
                    localPath = savedPath,
                    mediaType = MediaType.IMAGE.name,
                    width = bitmap.width,
                    height = bitmap.height,
                    score = post.score,
                    tags = (post.tags + "snapshot").distinct().joinToString(" "),
                    isPrivate = hideFromGallery,
                    fileSizeBytes = fileSize
                )
                Result.success(DownloadOutcome(entity = entity, message = message))
            } finally {
                bitmap.recycle()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            Result.failure(e)
        }
    }

    suspend fun deleteDownloadedMedia(entity: DownloadedMediaEntity): Boolean = withContext(Dispatchers.IO) {
        var deleted = false
        if (entity.localPath.isNotBlank()) {
            val f = File(entity.localPath)
            if (f.exists()) deleted = f.delete()
        }
        if (!deleted && entity.localUri.startsWith("content://")) {
            deleted = runCatching {
                context.contentResolver.delete(Uri.parse(entity.localUri), null, null) > 0
            }.getOrDefault(false)
        }
        if (!deleted && entity.localUri.startsWith("file://")) {
            val f = File(Uri.parse(entity.localUri).path.orEmpty())
            if (f.exists()) deleted = f.delete()
        }
        deleted
    }

    /**
     * Discovers existing downloaded files (from R34Private and Pictures/Movies/R34Browser)
     * so older downloads appear automatically inside the dedicated Downloads tab.
     */
    suspend fun discoverExistingDownloads(): List<DownloadedMediaEntity> = withContext(Dispatchers.IO) {
        val found = mutableListOf<DownloadedMediaEntity>()

        // 1. Private .nomedia folder
        getPrivateDownloadsDir().listFiles()
            ?.filter { it.isFile && !it.name.startsWith(".") }
            ?.forEach { file ->
                val detectedSource = inferSourceFromFileName(file.name)
                val (postKey, postId) = discoveredPostKeyAndId(
                    fileName = file.name,
                    detectedSource = detectedSource,
                    fallbackId = file.name.hashCode().toLong()
                )
                found.add(
                    DownloadedMediaEntity(
                        postKey = postKey,
                        id = postId,
                        booruSource = detectedSource.name,
                        fileName = file.name,
                        localUri = Uri.fromFile(file).toString(),
                        localPath = file.absolutePath,
                        mediaType = mediaTypeFromExt(file.extension).name,
                        width = 0,
                        height = 0,
                        score = 0,
                        tags = file.nameWithoutExtension,
                        isPrivate = true,
                        fileSizeBytes = file.length(),
                        downloadedAt = file.lastModified()
                    )
                )
            }

        // 2. Public MediaStore (Pictures/LewdBox & Movies/LewdBox, plus legacy R34Browser folder)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val collections = listOf(
                MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY) to MediaType.IMAGE,
                MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY) to MediaType.VIDEO
            )
            val projection = arrayOf(
                MediaStore.MediaColumns._ID,
                MediaStore.MediaColumns.DISPLAY_NAME,
                MediaStore.MediaColumns.SIZE,
                MediaStore.MediaColumns.DATE_ADDED,
                MediaStore.MediaColumns.RELATIVE_PATH
            )
            collections.forEach { (collectionUri, defaultType) ->
                runCatching {
                    val selection = "${MediaStore.MediaColumns.RELATIVE_PATH} LIKE ? OR ${MediaStore.MediaColumns.RELATIVE_PATH} LIKE ?"
                    val args = arrayOf("%LewdBox%", "%R34Browser%")
                    context.contentResolver.query(collectionUri, projection, selection, args, null)?.use { cursor ->
                        val idIdx = cursor.getColumnIndex(MediaStore.MediaColumns._ID)
                        val nameIdx = cursor.getColumnIndex(MediaStore.MediaColumns.DISPLAY_NAME)
                        val sizeIdx = cursor.getColumnIndex(MediaStore.MediaColumns.SIZE)
                        val dateIdx = cursor.getColumnIndex(MediaStore.MediaColumns.DATE_ADDED)
                        while (cursor.moveToNext()) {
                            val rowId = cursor.getLong(idIdx)
                            val name = cursor.getString(nameIdx).orEmpty()
                            val size = if (sizeIdx >= 0) cursor.getLong(sizeIdx) else 0L
                            val dateMs = if (dateIdx >= 0) cursor.getLong(dateIdx) * 1000L else System.currentTimeMillis()
                            val contentUri = ContentUris.withAppendedId(collectionUri, rowId)
                            val ext = name.substringAfterLast('.', "jpg")
                            val mType = if (defaultType == MediaType.VIDEO) MediaType.VIDEO else mediaTypeFromExt(ext)
                            val detectedSource = inferSourceFromFileName(name)
                            val (postKey, postId) = discoveredPostKeyAndId(
                                fileName = name,
                                detectedSource = detectedSource,
                                fallbackId = rowId
                            )
                            found.add(
                                DownloadedMediaEntity(
                                    postKey = postKey,
                                    id = postId,
                                    booruSource = detectedSource.name,
                                    fileName = name,
                                    localUri = contentUri.toString(),
                                    localPath = "",
                                    mediaType = mType.name,
                                    width = 0,
                                    height = 0,
                                    score = 0,
                                    tags = name.substringBeforeLast('.'),
                                    isPrivate = false,
                                    fileSizeBytes = size,
                                    downloadedAt = dateMs
                                )
                            )
                        }
                    }
                }
            }
        }
        found
    }

    // ==================== DOUJINSHI OFFLINE DOWNLOADER ====================

    suspend fun downloadDoujin(
        detail: DoujinDetail,
        doujinApiClient: DoujinApiClient,
        onProgress: (current: Int, total: Int) -> Unit
    ): Result<DownloadedDoujinEntity> = withContext(Dispatchers.IO) {
        try {
            val summary = detail.summary
            val rootDir = getDoujinsRootDir()
            val nomedia = File(rootDir, ".nomedia")
            if (!nomedia.exists()) nomedia.createNewFile()

            val safeFolderName = summary.uniqueKey.replace(Regex("[^A-Za-z0-9._\\-]"), "_").ifBlank { "gallery" }
            val folder = File(rootDir, safeFolderName)
            val canonicalRoot = rootDir.canonicalPath + File.separator
            if (!folder.canonicalPath.startsWith(canonicalRoot)) {
                throw SecurityException("Invalid offline manga folder path")
            }
            if (!folder.exists()) folder.mkdirs()

            val totalPages = detail.pages.size.coerceAtLeast(1)
            val completedCount = AtomicInteger(0)
            val failedCount = AtomicInteger(0)
            val totalBytes = AtomicLong(0L)
            val coverUriRef = arrayOfNulls<String>(1)
            val semaphore = Semaphore(permits = 3)

            onProgress(0, totalPages)

            coroutineScope {
                detail.pages.mapIndexed { idx, rawRef ->
                    async {
                        semaphore.withPermit {
                            var downloadedFile: File? = null
                            var lastError: Throwable? = null
                            for (attempt in 0 until 3) {
                                try {
                                    val pagePrefix = "%04d.".format(idx + 1)
                                    val existing = folder.listFiles()?.firstOrNull {
                                        it.isFile &&
                                            it.name.startsWith(pagePrefix) &&
                                            !it.name.endsWith(".part", ignoreCase = true) &&
                                            it.length() > 0L
                                    }
                                    if (existing != null) {
                                        totalBytes.addAndGet(existing.length())
                                        downloadedFile = existing
                                        break
                                    }
                                    val resolvedUrl = doujinApiClient.resolvePageImageUrl(rawRef)
                                    val req = Request.Builder().url(resolvedUrl).get().build()
                                    okHttpClient.newCall(req).execute().use { res ->
                                        if (!res.isSuccessful) {
                                            throw IOException("Page ${idx + 1} HTTP ${res.code}")
                                        }
                                        val ext = resolveFileExtension(
                                            url = resolvedUrl,
                                            contentType = res.header("Content-Type"),
                                            fallbackMediaType = MediaType.IMAGE
                                        )
                                        val pageFile = File(folder, "%04d.%s".format(idx + 1, ext))
                                        val tmpFile = File(folder, "%04d.%s.part".format(idx + 1, ext))
                                        val bodyStream = res.body?.byteStream()
                                            ?: throw IOException("Page ${idx + 1} empty body")
                                        val written = bodyStream.use { input ->
                                            tmpFile.outputStream().use { out -> input.copyTo(out) }
                                        }
                                        if (written <= 0L) {
                                            tmpFile.delete()
                                            throw IOException("Page ${idx + 1} empty file")
                                        }
                                        if (pageFile.exists()) pageFile.delete()
                                        if (!tmpFile.renameTo(pageFile)) {
                                            tmpFile.copyTo(pageFile, overwrite = true)
                                            tmpFile.delete()
                                        }
                                        totalBytes.addAndGet(written)
                                        downloadedFile = pageFile
                                    }
                                    break
                                } catch (e: CancellationException) {
                                    throw e
                                } catch (e: Exception) {
                                    lastError = e
                                    if (attempt < 2) {
                                        delay((attempt + 1) * 500L)
                                    }
                                }
                            }
                            if (downloadedFile == null) {
                                failedCount.incrementAndGet()
                            } else if (idx == 0) {
                                coverUriRef[0] = Uri.fromFile(downloadedFile).toString()
                            }
                            val done = completedCount.incrementAndGet()
                            onProgress(done.coerceAtMost(totalPages), totalPages)
                        }
                    }
                }.awaitAll()
            }

            val failures = failedCount.get()
            if (failures > 0) {
                throw IOException("Incomplete download: $failures of $totalPages page(s) failed — tap Download again to resume")
            }

            onProgress(totalPages, totalPages)

            Result.success(
                DownloadedDoujinEntity(
                    uniqueKey = summary.uniqueKey,
                    id = summary.id,
                    source = summary.source.name,
                    title = summary.title,
                    coverPath = coverUriRef[0]?.takeIf { it.isNotBlank() } ?: summary.coverUrl,
                    folderPath = folder.absolutePath,
                    pageCount = detail.pages.size,
                    language = summary.language,
                    tags = (detail.artists + detail.parodies + detail.tags).distinct().joinToString(", "),
                    totalSizeBytes = totalBytes.get()
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            Result.failure(e)
        }
    }

    fun loadOfflineDoujinDetail(entity: DownloadedDoujinEntity): DoujinDetail {
        val folder = File(entity.folderPath)
        val localPages = folder.listFiles()
            ?.filter { it.isFile && !it.name.startsWith(".") && !it.name.endsWith(".part", ignoreCase = true) }
            ?.sortedBy { it.name }
            ?.map { Uri.fromFile(it).toString() }
            .orEmpty()
        return DoujinDetail(
            summary = entity.toSummary().copy(pageCount = localPages.size.coerceAtLeast(entity.pageCount)),
            pages = localPages,
            tags = entity.tags.split(",").map { it.trim() }.filter { it.isNotBlank() }
        )
    }

    suspend fun deleteOfflineDoujin(entity: DownloadedDoujinEntity): Boolean = withContext(Dispatchers.IO) {
        val folder = File(entity.folderPath)
        if (folder.exists()) folder.deleteRecursively() else true
    }

    suspend fun prepareShareableMedia(post: Post): Result<Pair<Uri, String>> = withContext(Dispatchers.IO) {
        try {
            val authority = "${context.packageName}.fileprovider"
            if (post.isLocalFile) {
                if (post.fileUrl.startsWith("content://")) {
                    val mime = context.contentResolver.getType(Uri.parse(post.fileUrl)) ?: "image/*"
                    return@withContext Result.success(Uri.parse(post.fileUrl) to mime)
                }
                val localPath = if (post.source.startsWith("file://")) {
                    Uri.parse(post.source).path.orEmpty()
                } else {
                    post.source
                }
                val file = File(localPath)
                if (!file.exists()) throw IOException("Local file not found")
                val mime = mimeTypeFromExtension(file.extension)
                val uri = FileProvider.getUriForFile(context, authority, file)
                Result.success(uri to mime)
            } else {
                // Reddit HLS (.m3u8) streams cannot be shared as a single media file; fall back to direct MP4 sampleUrl
                val url = if (post.fileUrl.contains(".m3u8", ignoreCase = true) && post.sampleUrl.isNotBlank()) {
                    post.sampleUrl
                } else {
                    post.fileUrl
                }
                val cacheFolder = File(context.cacheDir, "shared_media")
                if (!cacheFolder.exists()) cacheFolder.mkdirs()
                cacheFolder.listFiles()
                    ?.sortedByDescending { it.lastModified() }
                    ?.drop(8)
                    ?.forEach { it.delete() }

                val filePrefix = "${post.booruSource.shortLabel.lowercase()}_${post.id}."
                val cachedExisting = cacheFolder.listFiles()?.firstOrNull {
                    it.isFile && it.name.startsWith(filePrefix) && it.length() > 0L
                }
                val outFile = if (cachedExisting != null) {
                    cachedExisting
                } else {
                    val req = Request.Builder().url(url).get().build()
                    okHttpClient.newCall(req).execute().use { res ->
                        if (!res.isSuccessful) throw IOException("Download failed (HTTP ${res.code})")
                        val ext = resolveFileExtension(
                            url = url,
                            contentType = res.header("Content-Type"),
                            fallbackMediaType = post.mediaType
                        )
                        val target = File(cacheFolder, "$filePrefix$ext")
                        val stream = res.body?.byteStream() ?: throw IOException("Empty stream")
                        target.outputStream().use { stream.copyTo(it) }
                        target
                    }
                }
                val mime = mimeTypeFromExtension(outFile.extension)
                val uri = FileProvider.getUriForFile(context, authority, outFile)
                Result.success(uri to mime)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            Result.failure(e)
        }
    }

    private fun inferSourceFromFileName(fileName: String): BooruSource {
        val prefix = fileName.substringBefore('_').lowercase()
        return BooruSource.entries.firstOrNull {
            it.shortLabel.lowercase() == prefix || it.name.lowercase() == prefix
        } ?: BooruSource.RULE34
    }

    private fun mediaTypeFromExt(ext: String): MediaType = when (ext.lowercase()) {
        in VIDEO_EXTENSIONS -> MediaType.VIDEO
        "gif" -> MediaType.GIF
        else -> MediaType.IMAGE
    }

    companion object {
        private const val SNAPSHOT_ID_NAMESPACE = 7L shl 60
        private val snapshotSeq = AtomicLong(0L)
        private val DISCOVER_ID_REGEX = Regex("_(\\d+)")
        private val VIDEO_EXTENSIONS = setOf("mp4", "webm", "mov", "mkv", "m4v")
        private val VALID_MEDIA_EXTENSIONS = setOf(
            "jpg", "jpeg", "png", "gif", "webp", "bmp", "avif",
            "mp4", "webm", "mov", "mkv", "m4v"
        )

        /**
         * Safely resolves a file extension from the URL's final path segment (ignoring host dots,
         * query strings, and fragments), falling back to HTTP Content-Type and MediaType.
         */
        internal fun resolveFileExtension(
            url: String,
            contentType: String? = null,
            fallbackMediaType: MediaType = MediaType.IMAGE
        ): String {
            val clean = url.substringBefore('#').substringBefore('?')
            val withoutScheme = clean.substringAfter("://", clean)
            val pathPart = withoutScheme.substringAfter('/', "")
            val lastSegment = pathPart.substringAfterLast('/')
            if (lastSegment.contains('.')) {
                val candidate = lastSegment.substringAfterLast('.').lowercase()
                if (candidate in VALID_MEDIA_EXTENSIONS) {
                    return candidate
                }
            }
            extensionFromContentType(contentType)?.let { return it }
            return when (fallbackMediaType) {
                MediaType.VIDEO -> "mp4"
                MediaType.GIF -> "gif"
                MediaType.IMAGE -> "jpg"
            }
        }

        internal fun extensionFromContentType(contentType: String?): String? {
            val mime = contentType?.substringBefore(';')?.trim()?.lowercase().orEmpty()
            return when (mime) {
                "image/jpeg", "image/jpg" -> "jpg"
                "image/png" -> "png"
                "image/gif" -> "gif"
                "image/webp" -> "webp"
                "image/bmp" -> "bmp"
                "image/avif" -> "avif"
                "video/mp4" -> "mp4"
                "video/webm" -> "webm"
                "video/quicktime" -> "mov"
                "video/x-matroska" -> "mkv"
                "video/x-m4v" -> "m4v"
                else -> null
            }
        }

        internal fun mimeTypeFromExtension(ext: String): String = when (ext.lowercase()) {
            "png" -> "image/png"
            "gif" -> "image/gif"
            "webp" -> "image/webp"
            "bmp" -> "image/bmp"
            "avif" -> "image/avif"
            "mp4" -> "video/mp4"
            "webm" -> "video/webm"
            "mov" -> "video/quicktime"
            "mkv" -> "video/x-matroska"
            "m4v" -> "video/x-m4v"
            else -> "image/jpeg"
        }

        internal fun isSnapshotFileName(fileName: String): Boolean =
            fileName.contains("_frame_", ignoreCase = true)

        /**
         * Generates a globally unique, monotonic snapshot ID, postKey, and filename that never
         * collide with regular post downloads or rapid consecutive snapshots.
         */
        internal fun generateSnapshotIdentity(
            source: BooruSource,
            postId: Long,
            positionMs: Long,
            nowMs: Long = System.currentTimeMillis()
        ): Triple<Long, String, String> {
            val seq = snapshotSeq.incrementAndGet() and 0xFFFFL
            val timeBits = (nowMs and 0xFFFFFFFFFFFL) shl 16
            val snapId = SNAPSHOT_ID_NAMESPACE or timeBits or seq
            val timestampSec = (positionMs / 1000L).coerceAtLeast(0L)
            val suffix = (snapId and 0xFFFFFFL).toString(16)
            val fileName = "${source.shortLabel.lowercase()}_${postId}_frame_${timestampSec}s_$suffix.png"
            val postKey = "SNAPSHOT:${source.name}:$postId:$snapId"
            return Triple(snapId, postKey, fileName)
        }

        /**
         * Assigns a collision-free postKey/id when discovering files already on disk/MediaStore,
         * keeping video frame snapshots in the SNAPSHOT namespace so they never overwrite videos.
         */
        internal fun discoveredPostKeyAndId(
            fileName: String,
            detectedSource: BooruSource,
            fallbackId: Long
        ): Pair<String, Long> {
            if (isSnapshotFileName(fileName)) {
                val baseName = fileName.substringBeforeLast('.')
                val h1 = baseName.hashCode().toLong() and 0xFFFFFFFFL
                val h2 = baseName.reversed().hashCode().toLong() and 0xFFFFFFFL
                val snapId = SNAPSHOT_ID_NAMESPACE or (h1 shl 28) or h2
                return "SNAPSHOT:${detectedSource.name}:$baseName" to snapId
            }
            val postId = DISCOVER_ID_REGEX.find(fileName.substringBeforeLast('.'))
                ?.groupValues?.getOrNull(1)?.toLongOrNull()
                ?: fallbackId
            return "${detectedSource.name}:$postId" to postId
        }
    }
}
