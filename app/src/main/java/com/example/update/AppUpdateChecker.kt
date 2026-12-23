package com.example.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.util.Log
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.TimeUnit

object AppUpdateChecker {
    private const val TAG = "AppUpdateChecker"
    private const val LATEST_RELEASE_URL =
        "https://api.github.com/repos/xxspokiixx/animeKingdom/releases/latest"

    private val json = Json { ignoreUnknownKeys = true }
    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    @Serializable
    private data class GitHubAsset(
        val name: String = "",
        @SerialName("browser_download_url") val downloadUrl: String = "",
    )

    @Serializable
    private data class GitHubRelease(
        @SerialName("tag_name") val tagName: String = "",
        val body: String? = null,
        @SerialName("html_url") val htmlUrl: String = "",
        val assets: List<GitHubAsset> = emptyList(),
    )

    data class ReleaseAsset(val name: String, val downloadUrl: String)

    data class UpdateInfo(
        val version: String,
        val releaseNotes: String,
        val htmlUrl: String,
        val assets: List<ReleaseAsset>,
    )

    // Process-scoped: the check runs once and "Later" never re-prompts until the process dies.
    @Volatile
    var dismissedThisProcess = false
    private var checkedThisProcess = false

    suspend fun checkOnce(context: Context, currentVersion: String): UpdateInfo? {
        if (checkedThisProcess) return null
        checkedThisProcess = true
        return withContext(Dispatchers.IO) {
            runCatching { cleanupStaleApks(context) }
                .onFailure { Log.w(TAG, "Could not clean old APKs", it) }
            checkForUpdate(currentVersion)
        }
    }

    /** Deletes APKs left behind by past in-app updates in private cache and files dirs. */
    internal fun cleanupStaleApks(context: Context): Int {
        var removed = 0
        for (dir in listOf(context.cacheDir, context.filesDir)) {
            dir.walkTopDown().filter { it.isFile && it.name.endsWith(".apk", ignoreCase = true) }
                .forEach { if (runCatching { it.delete() }.getOrDefault(false)) removed++ }
        }
        return removed
    }

    private suspend fun checkForUpdate(currentVersion: String): UpdateInfo? =
        withContext(Dispatchers.IO) {
            runCatching {
                val request = Request.Builder()
                    .url(LATEST_RELEASE_URL)
                    .header("Accept", "application/vnd.github+json")
                    .header("User-Agent", "animeKingdom-update-check")
                    .get()
                    .build()
                val body = client.newCall(request).execute().use { response ->
                    if (response.isSuccessful) response.body?.string() else null
                } ?: return@withContext null

                val release = json.decodeFromString<GitHubRelease>(body)
                if (release.tagName.isBlank() || !isNewer(release.tagName, currentVersion)) {
                    return@withContext null
                }
                UpdateInfo(
                    version = release.tagName,
                    releaseNotes = release.body.orEmpty(),
                    htmlUrl = release.htmlUrl,
                    assets = release.assets.map { ReleaseAsset(it.name, it.downloadUrl) },
                )
            }.onFailure { Log.w(TAG, "Update check failed", it) }.getOrNull()
        }

    /** Numeric comparison of dot-separated segments; "v0.1.4" > "0.1.3", suffixes ignored. */
    internal fun isNewer(remote: String, current: String): Boolean {
        val r = segments(remote)
        val c = segments(current)
        if (r.isEmpty() || c.isEmpty()) return false
        for (i in 0 until maxOf(r.size, c.size)) {
            val a = r.getOrElse(i) { 0 }
            val b = c.getOrElse(i) { 0 }
            if (a != b) return a > b
        }
        return false
    }

    private fun segments(version: String): List<Int> {
        val cleaned = version.trim().removePrefix("v").removePrefix("V")
        if (cleaned.isEmpty()) return emptyList()
        return cleaned.split('.').map { token ->
            token.takeWhile { it.isDigit() }.toIntOrNull() ?: 0
        }
    }

    /** Prefer a release-signed ABI APK for this device, then a release universal APK. */
    internal fun selectAsset(assets: List<ReleaseAsset>): ReleaseAsset? {
        // Debug APKs use a different signing key; installing one over a release build
        // fails with INSTALL_FAILED_UPDATE_INCOMPATIBLE.
        val apks = assets.filter {
            it.name.endsWith(".apk", ignoreCase = true) &&
                it.downloadUrl.isNotBlank() &&
                !it.name.contains("debug", ignoreCase = true)
        }
        for (abi in Build.SUPPORTED_ABIS) {
            apks.firstOrNull { it.name.contains(abi, ignoreCase = true) }?.let { return it }
        }
        return apks.firstOrNull { it.name.contains("universal", ignoreCase = true) }
    }

    /** Downloads and opens the installer; falls back to the release page. Never throws. */
    suspend fun applyUpdate(context: Context, update: UpdateInfo): Boolean {
        val asset = selectAsset(update.assets)
        val apk = if (asset != null) {
            withContext(Dispatchers.IO) {
                runCatching { downloadApk(context, asset) }
                    .onFailure { Log.w(TAG, "APK download failed", it) }
                    .getOrNull()
            }
        } else {
            null
        }

        return withContext(Dispatchers.Main) {
            runCatching {
                val intent = if (apk != null) {
                    installIntent(context, apk)
                } else {
                    browserIntent(update.htmlUrl)
                }
                context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                true
            }.onFailure { Log.w(TAG, "Could not open update", it) }.getOrDefault(false)
        }
    }

    private fun downloadApk(context: Context, asset: ReleaseAsset): File {
        val file = File(context.cacheDir, "kuro-update.apk")
        val request = Request.Builder().url(asset.downloadUrl).get().build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw IllegalStateException("HTTP ${response.code} downloading APK")
            }
            val body = response.body ?: throw IllegalStateException("Empty APK response")
            FileOutputStream(file).use { out -> body.byteStream().use { it.copyTo(out) } }
        }
        if (file.length() == 0L) throw IllegalStateException("Empty APK file")
        return file
    }

    private fun installIntent(context: Context, apk: File): Intent {
        val uri = FileProvider.getUriForFile(context, context.packageName + ".fileprovider", apk)
        return Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }

    private fun browserIntent(url: String): Intent {
        require(url.startsWith("https://") || url.startsWith("http://")) {
            "Unsafe release URL: $url"
        }
        return Intent(Intent.ACTION_VIEW, Uri.parse(url))
    }
}
