package com.r34browser.app.data.download

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import com.r34browser.app.data.model.MediaType
import com.r34browser.app.data.model.Post
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.IOException

class MediaDownloader(
    private val context: Context,
    private val okHttpClient: OkHttpClient
) {
    fun getPrivateDownloadsDir(): File {
        val dir = File(context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS), "R34Private")
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    suspend fun listPrivateDownloadsAsPosts(): List<Post> = withContext(Dispatchers.IO) {
        val dir = getPrivateDownloadsDir()
        val files = dir.listFiles()
            ?.filter { it.isFile && !it.name.startsWith(".") }
            ?.sortedByDescending { it.lastModified() }
            .orEmpty()

        files.mapNotNull { file ->
            val idMatch = Regex("r34_(\\d+)").find(file.nameWithoutExtension)
            val postId = idMatch?.groupValues?.getOrNull(1)?.toLongOrNull() ?: file.name.hashCode().toLong()
            val fileUri = Uri.fromFile(file).toString()
            Post(
                id = postId,
                previewUrl = fileUri,
                sampleUrl = fileUri,
                fileUrl = fileUri,
                width = 0,
                height = 0,
                owner = "Hors-ligne",
                rating = "local",
                score = 0,
                tags = listOf(file.name),
                source = file.absolutePath,
                isLocalFile = true
            )
        }
    }

    suspend fun deletePrivateFile(post: Post): Boolean = withContext(Dispatchers.IO) {
        if (!post.isLocalFile) return@withContext false
        val f = File(post.source)
        f.exists() && f.delete()
    }

    suspend fun prepareShareableMedia(post: Post): Result<Pair<Uri, String>> = withContext(Dispatchers.IO) {
        runCatching {
            val authority = "${context.packageName}.fileprovider"
            if (post.isLocalFile) {
                val file = File(post.source)
                if (!file.exists()) throw IOException("Fichier local introuvable")
                val mime = mimeTypeFromExtension(file.extension)
                val uri = FileProvider.getUriForFile(context, authority, file)
                uri to mime
            } else {
                val url = post.fileUrl
                val ext = url.substringBefore('?').substringAfterLast('.', "jpg").lowercase().take(5)
                val mime = mimeTypeFromExtension(ext)
                val cacheFolder = File(context.cacheDir, "shared_media")
                if (!cacheFolder.exists()) cacheFolder.mkdirs()
                // Clean old shared cache files (keep last 8)
                cacheFolder.listFiles()
                    ?.sortedByDescending { it.lastModified() }
                    ?.drop(8)
                    ?.forEach { it.delete() }

                val outFile = File(cacheFolder, "r34_${post.id}.$ext")
                if (!outFile.exists() || outFile.length() == 0L) {
                    val req = Request.Builder().url(url).get().build()
                    okHttpClient.newCall(req).execute().use { res ->
                        if (!res.isSuccessful) throw IOException("Téléchargement échoué (HTTP ${res.code})")
                        val stream = res.body?.byteStream() ?: throw IOException("Flux vide")
                        outFile.outputStream().use { stream.copyTo(it) }
                    }
                }
                val uri = FileProvider.getUriForFile(context, authority, outFile)
                uri to mime
            }
        }
    }

    private fun mimeTypeFromExtension(ext: String): String = when (ext.lowercase()) {
        "png" -> "image/png"
        "gif" -> "image/gif"
        "webp" -> "image/webp"
        "mp4" -> "video/mp4"
        "webm" -> "video/webm"
        "mov" -> "video/quicktime"
        else -> "image/jpeg"
    }

    suspend fun scanDownloadedPostIds(): Set<Long> = withContext(Dispatchers.IO) {
        val ids = mutableSetOf<Long>()
        val regex = Regex("r34_(\\d+)")

        // Check private dir
        getPrivateDownloadsDir().listFiles()?.forEach { file ->
            regex.find(file.name)?.groupValues?.getOrNull(1)?.toLongOrNull()?.let { ids.add(it) }
        }

        // Check MediaStore (Pictures/R34Browser and Movies/R34Browser)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val collections = listOf(
                MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY),
                MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
            )
            val projection = arrayOf(MediaStore.MediaColumns.DISPLAY_NAME)
            val selection = "${MediaStore.MediaColumns.DISPLAY_NAME} LIKE ?"
            val selectionArgs = arrayOf("r34_%")

            collections.forEach { uri ->
                runCatching {
                    context.contentResolver.query(uri, projection, selection, selectionArgs, null)?.use { cursor ->
                        val nameIdx = cursor.getColumnIndex(MediaStore.MediaColumns.DISPLAY_NAME)
                        if (nameIdx >= 0) {
                            while (cursor.moveToNext()) {
                                val name = cursor.getString(nameIdx).orEmpty()
                                regex.find(name)?.groupValues?.getOrNull(1)?.toLongOrNull()?.let { ids.add(it) }
                            }
                        }
                    }
                }
            }
        }
        ids
    }
    suspend fun downloadPost(post: Post, hideFromGallery: Boolean): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val url = post.fileUrl
            val ext = url.substringBefore('?').substringAfterLast('.', "jpg").lowercase().take(5)
            val mimeType = when (ext) {
                "png" -> "image/png"
                "gif" -> "image/gif"
                "webp" -> "image/webp"
                "mp4" -> "video/mp4"
                "webm" -> "video/webm"
                "mov" -> "video/quicktime"
                else -> "image/jpeg"
            }
            val fileName = "r34_${post.id}.$ext"

            val request = Request.Builder().url(url).get().build()
            okHttpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    throw IOException("Téléchargement échoué (HTTP ${response.code})")
                }
                val bodyStream = response.body?.byteStream()
                    ?: throw IOException("Réponse vide")

                if (hideFromGallery) {
                    val dir = File(context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS), "R34Private")
                    if (!dir.exists()) dir.mkdirs()
                    val nomedia = File(dir, ".nomedia")
                    if (!nomedia.exists()) nomedia.createNewFile()
                    val outFile = File(dir, fileName)
                    outFile.outputStream().use { output ->
                        bodyStream.copyTo(output)
                    }
                    "Enregistré en privé : ${outFile.name}"
                } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    val isVideo = post.mediaType == MediaType.VIDEO
                    val collection = if (isVideo) {
                        MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
                    } else {
                        MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
                    }
                    val relativePath = if (isVideo) {
                        "${Environment.DIRECTORY_MOVIES}/R34Browser"
                    } else {
                        "${Environment.DIRECTORY_PICTURES}/R34Browser"
                    }

                    val values = ContentValues().apply {
                        put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
                        put(MediaStore.MediaColumns.MIME_TYPE, mimeType)
                        put(MediaStore.MediaColumns.RELATIVE_PATH, relativePath)
                        put(MediaStore.MediaColumns.IS_PENDING, 1)
                    }

                    val resolver = context.contentResolver
                    val uri = resolver.insert(collection, values)
                        ?: throw IOException("Impossible de créer le fichier dans la Galerie")

                    try {
                        resolver.openOutputStream(uri)?.use { output ->
                            bodyStream.copyTo(output)
                        } ?: throw IOException("Flux de sortie indisponible")

                        values.clear()
                        values.put(MediaStore.MediaColumns.IS_PENDING, 0)
                        resolver.update(uri, values, null, null)
                    } catch (e: Exception) {
                        resolver.delete(uri, null, null)
                        throw e
                    }

                    "Enregistré dans $relativePath/$fileName"
                } else {
                    @Suppress("DEPRECATION")
                    val rootDir = Environment.getExternalStoragePublicDirectory(
                        if (post.mediaType == MediaType.VIDEO) Environment.DIRECTORY_MOVIES else Environment.DIRECTORY_PICTURES
                    )
                    val targetDir = File(rootDir, "R34Browser")
                    if (!targetDir.exists()) targetDir.mkdirs()
                    val outFile = File(targetDir, fileName)
                    outFile.outputStream().use { output ->
                        bodyStream.copyTo(output)
                    }
                    "Enregistré : ${outFile.absolutePath}"
                }
            }
        }
    }
}
