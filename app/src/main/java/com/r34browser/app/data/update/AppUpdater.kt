package com.r34browser.app.data.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import com.r34browser.app.data.model.AppReleaseUpdate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.IOException
import java.security.MessageDigest

sealed class UpdateInstallState {
    data object Idle : UpdateInstallState()
    data class Downloading(val progress: Float, val downloadedBytes: Long, val totalBytes: Long) : UpdateInstallState()
    data object Verifying : UpdateInstallState()
    data class ReadyToInstall(val apkFile: File, val sha256Verified: Boolean) : UpdateInstallState()
    data class Error(val message: String) : UpdateInstallState()
}

enum class InstallLaunchOutcome {
    LAUNCHED,
    NEEDS_PERMISSION
}

/**
 * Self-contained GitHub Release self-updater:
 * 1. Checks /releases/latest for a newer tag + APK + SHA256SUMS.txt
 * 2. Streams the APK into cacheDir/updates/ with real-time progress
 * 3. Verifies SHA-256 checksum (deletes APK immediately on mismatch)
 * 4. Launches Android's native package installer via FileProvider
 */
class AppUpdater(
    private val context: Context,
    private val okHttpClient: OkHttpClient
) {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    companion object {
        private const val LATEST_RELEASE_API =
            "https://api.github.com/repos/reynoldsenzobeta-dotcom/r34-browser-android/releases/latest"
    }

    suspend fun checkForUpdate(currentVersionName: String): Result<AppReleaseUpdate> = withContext(Dispatchers.IO) {
        runCatching {
            val req = Request.Builder()
                .url(LATEST_RELEASE_API)
                .header("Accept", "application/vnd.github+json")
                .get()
                .build()

            okHttpClient.newCall(req).execute().use { res ->
                val body = res.body?.string().orEmpty().trim()
                if (!res.isSuccessful) throw IOException("GitHub API HTTP ${res.code}")
                val obj = json.parseToJsonElement(body).jsonObject
                val tag = obj["tag_name"]?.jsonPrimitive?.contentOrNull.orEmpty()
                val name = obj["name"]?.jsonPrimitive?.contentOrNull.orEmpty().ifBlank { tag }
                val htmlUrl = obj["html_url"]?.jsonPrimitive?.contentOrNull.orEmpty()
                val notes = obj["body"]?.jsonPrimitive?.contentOrNull.orEmpty()
                val assets = obj["assets"] as? JsonArray

                var apkUrl: String? = null
                var apkName: String? = null
                var shaUrl: String? = null

                assets?.forEach { el ->
                    val a = el as? JsonObject ?: return@forEach
                    val assetName = a["name"]?.jsonPrimitive?.contentOrNull.orEmpty()
                    val dlUrl = a["browser_download_url"]?.jsonPrimitive?.contentOrNull.orEmpty()
                    if (assetName.endsWith(".apk", ignoreCase = true) && apkUrl == null) {
                        apkUrl = dlUrl
                        apkName = assetName
                    } else if (assetName.equals("SHA256SUMS.txt", ignoreCase = true)) {
                        shaUrl = dlUrl
                    }
                }

                AppReleaseUpdate(
                    tagName = tag,
                    releaseName = name,
                    htmlUrl = htmlUrl,
                    apkDownloadUrl = apkUrl,
                    apkFileName = apkName,
                    sha256Url = shaUrl,
                    notes = notes,
                    isNewer = isRemoteVersionNewer(currentVersionName, tag.removePrefix("v"))
                )
            }
        }
    }

    suspend fun downloadAndVerifyUpdate(
        update: AppReleaseUpdate,
        onState: (UpdateInstallState) -> Unit
    ): Result<Pair<File, Boolean>> = withContext(Dispatchers.IO) {
        runCatching {
            val downloadUrl = update.apkDownloadUrl
                ?: throw IOException("No APK file found in release ${update.tagName}")
            val fileName = update.apkFileName?.takeIf { it.endsWith(".apk", ignoreCase = true) }
                ?: "LewdBox-${update.tagName}.apk"

            val updatesDir = File(context.cacheDir, "updates")
            if (!updatesDir.exists()) updatesDir.mkdirs()
            // Clean up any older cached update APKs
            updatesDir.listFiles()?.forEach { old ->
                if (old.isFile && old.name != fileName) old.delete()
            }

            val tmpFile = File(updatesDir, "$fileName.part")
            val finalFile = File(updatesDir, fileName)
            if (tmpFile.exists()) tmpFile.delete()

            onState(UpdateInstallState.Downloading(0f, 0L, 0L))

            val req = Request.Builder().url(downloadUrl).get().build()
            okHttpClient.newCall(req).execute().use { res ->
                if (!res.isSuccessful) throw IOException("APK download failed (HTTP ${res.code})")
                val body = res.body ?: throw IOException("Empty APK response")
                val totalBytes = body.contentLength().coerceAtLeast(0L)
                var downloaded = 0L
                var lastEmitMs = 0L

                body.byteStream().use { input ->
                    tmpFile.outputStream().use { output ->
                        val buffer = ByteArray(16 * 1024)
                        var read = input.read(buffer)
                        while (read != -1) {
                            output.write(buffer, 0, read)
                            downloaded += read
                            val now = System.currentTimeMillis()
                            if (now - lastEmitMs >= 100L || read == 0) {
                                lastEmitMs = now
                                val progress = if (totalBytes > 0L) {
                                    (downloaded.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
                                } else {
                                    0f
                                }
                                onState(UpdateInstallState.Downloading(progress, downloaded, totalBytes))
                            }
                            read = input.read(buffer)
                        }
                    }
                }
                onState(UpdateInstallState.Downloading(1f, downloaded, totalBytes.coerceAtLeast(downloaded)))
            }

            if (finalFile.exists()) finalFile.delete()
            if (!tmpFile.renameTo(finalFile)) {
                tmpFile.copyTo(finalFile, overwrite = true)
                tmpFile.delete()
            }

            // Step 3: Verify SHA-256 integrity if SHA256SUMS.txt is published with the release
            var shaVerified = false
            val shaUrl = update.sha256Url
            if (!shaUrl.isNullOrBlank()) {
                onState(UpdateInstallState.Verifying)
                val expectedHash = fetchExpectedSha256(shaUrl, fileName)
                if (expectedHash != null) {
                    val actualHash = computeSha256(finalFile)
                    if (!actualHash.equals(expectedHash, ignoreCase = true)) {
                        finalFile.delete()
                        throw IOException("SHA-256 verification failed! The downloaded APK was deleted for your safety.")
                    }
                    shaVerified = true
                }
            }

            onState(UpdateInstallState.ReadyToInstall(finalFile, shaVerified))
            finalFile to shaVerified
        }.onFailure { err ->
            onState(UpdateInstallState.Error(err.message ?: "Update download failed"))
        }
    }

    fun launchApkInstaller(activityContext: Context, apkFile: File): InstallLaunchOutcome {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            !activityContext.packageManager.canRequestPackageInstalls()
        ) {
            val permIntent = Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${activityContext.packageName}")
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            activityContext.startActivity(permIntent)
            return InstallLaunchOutcome.NEEDS_PERMISSION
        }

        val apkUri = FileProvider.getUriForFile(
            activityContext,
            "${activityContext.packageName}.fileprovider",
            apkFile
        )
        val installIntent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(apkUri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        activityContext.startActivity(installIntent)
        return InstallLaunchOutcome.LAUNCHED
    }

    private fun fetchExpectedSha256(shaUrl: String, targetFileName: String): String? = runCatching {
        val req = Request.Builder().url(shaUrl).get().build()
        okHttpClient.newCall(req).execute().use { res ->
            if (!res.isSuccessful) return@use null
            val lines = res.body?.string().orEmpty().lines()
            for (line in lines) {
                val trimmed = line.trim()
                if (trimmed.isBlank()) continue
                val parts = trimmed.split(Regex("\\s+"))
                if (parts.size >= 2) {
                    val hash = parts[0]
                    val name = parts.last().removePrefix("*")
                    if (hash.length == 64 && (name.equals(targetFileName, ignoreCase = true) || name.endsWith(".apk", ignoreCase = true))) {
                        return@use hash
                    }
                }
            }
            null
        }
    }.getOrNull()

    private fun computeSha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buf = ByteArray(16 * 1024)
            var read = input.read(buf)
            while (read != -1) {
                digest.update(buf, 0, read)
                read = input.read(buf)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    private fun isRemoteVersionNewer(localVer: String, remoteVer: String): Boolean {
        val lParts = localVer.removePrefix("v").substringBefore("-").split(".").mapNotNull { it.toIntOrNull() }
        val rParts = remoteVer.removePrefix("v").substringBefore("-").split(".").mapNotNull { it.toIntOrNull() }
        val maxLen = maxOf(lParts.size, rParts.size)
        for (i in 0 until maxLen) {
            val l = lParts.getOrElse(i) { 0 }
            val r = rParts.getOrElse(i) { 0 }
            if (r > l) return true
            if (r < l) return false
        }
        return false
    }
}
