package com.example.updater

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.text.Html
import androidx.core.content.FileProvider
import com.example.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.util.concurrent.TimeUnit

data class ReleaseInfo(
    val tagName: String,
    val versionName: String,
    val title: String,
    val releaseNotes: String,
    val apkDownloadUrl: String,
    val apkFileName: String,
    val apkSizeBytes: Long,
    val htmlUrl: String
)

sealed interface UpdateUiState {
    data object Idle : UpdateUiState
    data object Checking : UpdateUiState
    data class UpToDate(val currentVersion: String) : UpdateUiState
    data class NotConfigured(val message: String) : UpdateUiState
    data class Available(val release: ReleaseInfo) : UpdateUiState
    data class Downloading(
        val release: ReleaseInfo,
        val downloadedBytes: Long,
        val totalBytes: Long,
        val speedBytesPerSec: Long
    ) : UpdateUiState {
        val progress: Float
            get() = if (totalBytes > 0L) (downloadedBytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f) else 0f
    }
    data class PermissionRequired(val release: ReleaseInfo, val apkFile: File) : UpdateUiState
    data class ReadyToInstall(val release: ReleaseInfo, val apkFile: File) : UpdateUiState
    data class Error(val message: String, val release: ReleaseInfo? = null) : UpdateUiState
}

class UpdateManager(context: Context) {
    private val appContext = context.applicationContext
    private val updatesDir = File(appContext.cacheDir, "updates").apply { mkdirs() }
    private val userAgent = "QuantumDownloader/${BuildConfig.VERSION_NAME} (Android)"

    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    // Used for rate-limit-free release tag discovery via the HTTP 302 Location header
    private val noRedirectClient = client.newBuilder()
        .followRedirects(false)
        .followSslRedirects(false)
        .build()

    private val _state = MutableStateFlow<UpdateUiState>(UpdateUiState.Idle)
    val state: StateFlow<UpdateUiState> = _state.asStateFlow()

    private var pendingApkFile: File? = null
    private var pendingRelease: ReleaseInfo? = null

    val isRepoConfigured: Boolean
        get() = BuildConfig.GITHUB_REPO.isNotBlank() && BuildConfig.GITHUB_REPO.contains("/")

    suspend fun checkForUpdates(silentIfUpToDate: Boolean = false) {
        if (!isRepoConfigured) {
            if (!silentIfUpToDate) {
                _state.value = UpdateUiState.NotConfigured(
                    "GitHub repository auto-populates automatically when built by GitHub Actions (-PGITHUB_REPO)."
                )
            }
            return
        }

        if (!silentIfUpToDate) {
            _state.value = UpdateUiState.Checking
        }

        val repo = BuildConfig.GITHUB_REPO.trim()

        val result = withContext(Dispatchers.IO) {
            // 1. Primary path: GitHub REST API with explicit User-Agent + Accept headers
            val apiAttempt = runCatching { fetchFromGitHubApi(repo) }
            val apiRelease = apiAttempt.getOrNull()
            if (apiAttempt.isSuccess && apiRelease != null) {
                return@withContext Result.success(apiRelease)
            }

            // 2. Rate-limit-free fallback: github.com/<repo>/releases/latest Location header (no API quota!)
            val fallbackAttempt = runCatching { fetchFromReleasesRedirect(repo) }
            if (fallbackAttempt.isSuccess) {
                return@withContext fallbackAttempt
            }

            // Both API and redirect fallback failed — report the cleanest actionable message
            val fallbackError = fallbackAttempt.exceptionOrNull()
            val apiError = apiAttempt.exceptionOrNull()
            Result.failure(
                fallbackError ?: apiError ?: IOException("Unable to reach GitHub Releases.")
            )
        }

        result.fold(
            onSuccess = { release ->
                if (release == null) {
                    _state.value = if (silentIfUpToDate) {
                        UpdateUiState.Idle
                    } else {
                        UpdateUiState.UpToDate(BuildConfig.VERSION_NAME)
                    }
                } else if (isNewerVersion(release.versionName, BuildConfig.VERSION_NAME, BuildConfig.VERSION_CODE)) {
                    _state.value = UpdateUiState.Available(release)
                } else {
                    _state.value = if (silentIfUpToDate) {
                        UpdateUiState.Idle
                    } else {
                        UpdateUiState.UpToDate(BuildConfig.VERSION_NAME)
                    }
                }
            },
            onFailure = { error ->
                // Never show an error dialog on automatic background launch checks
                _state.value = if (silentIfUpToDate) {
                    UpdateUiState.Idle
                } else {
                    UpdateUiState.Error(error.message ?: "Unable to check for updates.")
                }
            }
        )
    }

    private fun fetchFromGitHubApi(repo: String): ReleaseInfo? {
        val apiUrl = "https://api.github.com/repos/$repo/releases/latest"
        val request = Request.Builder()
            .url(apiUrl)
            .header("User-Agent", userAgent)
            .header("Accept", "application/vnd.github+json")
            .build()

        return client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw IOException("GitHub API returned HTTP ${response.code}.")
            }
            val bodyStr = response.body?.string().orEmpty()
            parseLatestRelease(JSONObject(bodyStr))
        }
    }

    /**
     * Bypasses api.github.com rate limits completely (critical on shared mobile CGNAT IPs).
     * Requests https://github.com/<repo>/releases/latest with followRedirects(false),
     * extracts the latest tag from the 302 Location header, verifies the direct APK asset URL,
     * and enriches title/notes from releases.atom if available.
     */
    private fun fetchFromReleasesRedirect(repo: String): ReleaseInfo? {
        val latestUrl = "https://github.com/$repo/releases/latest"
        val request = Request.Builder()
            .url(latestUrl)
            .header("User-Agent", userAgent)
            .header("Accept", "text/html,application/xhtml+xml")
            .build()

        val locationHeader = noRedirectClient.newCall(request).execute().use { response ->
            when (response.code) {
                in 300..399 -> response.header("Location")?.trim().orEmpty()
                404 -> throw IOException("No published GitHub Releases found yet for $repo.")
                else -> throw IOException("GitHub Releases redirect returned HTTP ${response.code}.")
            }
        }

        val latestTag = extractTagFromLocation(locationHeader)
            ?: throw IOException("Could not determine the latest release tag.")

        val normalizedVersion = latestTag.removePrefix("v").removePrefix("V").trim()
        val apkFileName = "QuantumDownloader-$latestTag.apk"
        val apkDownloadUrl = "https://github.com/$repo/releases/download/$latestTag/$apkFileName"
        val htmlUrl = "https://github.com/$repo/releases/tag/$latestTag"

        // Quick HEAD check verifies the APK URL and captures its exact size without downloading it
        val apkSizeBytes = probeApkContentLength(apkDownloadUrl)

        // Optional rate-limit-free changelog enrichment via GitHub's Atom feed
        val (atomTitle, atomNotes) = fetchReleaseNotesFromAtom(repo, latestTag)

        return ReleaseInfo(
            tagName = latestTag,
            versionName = normalizedVersion,
            title = atomTitle.ifBlank { "Quantum Downloader $latestTag" },
            releaseNotes = atomNotes.ifBlank { "Latest release $latestTag ready to install." },
            apkDownloadUrl = apkDownloadUrl,
            apkFileName = apkFileName,
            apkSizeBytes = apkSizeBytes,
            htmlUrl = htmlUrl
        )
    }

    private fun extractTagFromLocation(location: String): String? {
        if (location.isBlank()) return null
        val marker = "/releases/tag/"
        val idx = location.indexOf(marker, ignoreCase = true)
        if (idx == -1) return null
        val rawTag = location
            .substring(idx + marker.length)
            .substringBefore('?')
            .substringBefore('#')
            .trim('/')
            .trim()
        return rawTag.takeIf { it.isNotBlank() }
    }

    private fun probeApkContentLength(apkUrl: String): Long {
        return runCatching {
            val headReq = Request.Builder()
                .url(apkUrl)
                .head()
                .header("User-Agent", userAgent)
                .build()
            client.newCall(headReq).execute().use { response ->
                if (response.isSuccessful) {
                    response.header("Content-Length")?.toLongOrNull() ?: -1L
                } else {
                    -1L
                }
            }
        }.getOrDefault(-1L)
    }

    private fun fetchReleaseNotesFromAtom(repo: String, targetTag: String): Pair<String, String> {
        return runCatching {
            val atomUrl = "https://github.com/$repo/releases.atom"
            val req = Request.Builder()
                .url(atomUrl)
                .header("User-Agent", userAgent)
                .header("Accept", "application/atom+xml,application/xml,text/xml")
                .build()
            client.newCall(req).execute().use { response ->
                if (!response.isSuccessful) return@use Pair("", "")
                val xml = response.body?.string().orEmpty()
                val entryBlocks = Regex("<entry>([\\s\\S]*?)</entry>").findAll(xml)
                val matchingEntry = entryBlocks.firstOrNull { match ->
                    match.groupValues[1].contains("/releases/tag/$targetTag", ignoreCase = true)
                } ?: entryBlocks.firstOrNull()
                val entry = matchingEntry?.groupValues?.getOrNull(1).orEmpty()
                if (entry.isBlank()) return@use Pair("", "")

                val titleRaw = Regex("<title[^>]*>([\\s\\S]*?)</title>").find(entry)?.groupValues?.get(1).orEmpty()
                val contentRaw = Regex("<content[^>]*>([\\s\\S]*?)</content>").find(entry)?.groupValues?.get(1).orEmpty()
                val decodedContent = decodeHtmlEntities(contentRaw)
                val plainNotes = Html.fromHtml(decodedContent, Html.FROM_HTML_MODE_COMPACT)
                    .toString()
                    .replace(Regex("\\n{3,}"), "\n\n")
                    .trim()
                Pair(decodeHtmlEntities(titleRaw).trim(), plainNotes)
            }
        }.getOrDefault(Pair("", ""))
    }

    private fun decodeHtmlEntities(raw: String): String {
        return raw
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
            .replace("&amp;", "&")
    }

    suspend fun downloadAndInstall(release: ReleaseInfo) {
        val apkFile = File(updatesDir, "update.apk")
        if (apkFile.exists()) apkFile.delete()

        _state.value = UpdateUiState.Downloading(release, 0L, release.apkSizeBytes, 0L)

        val downloadResult = withContext(Dispatchers.IO) {
            runCatching {
                val request = Request.Builder()
                    .url(release.apkDownloadUrl)
                    .header("User-Agent", userAgent)
                    .header("Accept", "application/octet-stream")
                    .build()

                client.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) {
                        throw IOException("Failed to download APK (HTTP ${response.code}).")
                    }
                    val body = response.body ?: throw IOException("Empty APK response.")
                    val total = body.contentLength().takeIf { it > 0L } ?: release.apkSizeBytes
                    var downloaded = 0L
                    var windowBytes = 0L
                    var lastSampleNs = System.nanoTime()
                    val buffer = ByteArray(64 * 1024)

                    BufferedInputStream(body.byteStream(), 64 * 1024).use { input ->
                        FileOutputStream(apkFile).use { output ->
                            while (true) {
                                val read = input.read(buffer)
                                if (read == -1) break
                                output.write(buffer, 0, read)
                                downloaded += read
                                windowBytes += read

                                val nowNs = System.nanoTime()
                                val dtSec = (nowNs - lastSampleNs) / 1_000_000_000.0
                                if (dtSec >= 0.2) {
                                    val speedBps = (windowBytes / dtSec).toLong()
                                    windowBytes = 0L
                                    lastSampleNs = nowNs
                                    _state.value = UpdateUiState.Downloading(
                                        release = release,
                                        downloadedBytes = downloaded,
                                        totalBytes = total,
                                        speedBytesPerSec = speedBps
                                    )
                                }
                            }
                            output.flush()
                        }
                    }

                    if (!apkFile.exists() || apkFile.length() == 0L) {
                        throw IOException("Downloaded APK is empty.")
                    }
                    apkFile
                }
            }
        }

        downloadResult.fold(
            onSuccess = { file ->
                pendingApkFile = file
                pendingRelease = release
                if (canInstallPackages()) {
                    _state.value = UpdateUiState.ReadyToInstall(release, file)
                    launchPackageInstaller(file)
                } else {
                    _state.value = UpdateUiState.PermissionRequired(release, file)
                }
            },
            onFailure = { err ->
                _state.value = UpdateUiState.Error(
                    message = err.message ?: "APK download failed.",
                    release = release
                )
            }
        )
    }

    fun canInstallPackages(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            appContext.packageManager.canRequestPackageInstalls()
        } else {
            true
        }
    }

    fun openInstallPermissionSettings() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val intent = Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${appContext.packageName}")
            ).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            appContext.startActivity(intent)
        }
    }

    fun retryInstallIfPending() {
        val file = pendingApkFile ?: return
        val release = pendingRelease ?: return
        if (file.exists() && canInstallPackages()) {
            _state.value = UpdateUiState.ReadyToInstall(release, file)
            launchPackageInstaller(file)
        }
    }

    fun launchPackageInstaller(apkFile: File = File(updatesDir, "update.apk")) {
        if (!apkFile.exists()) return
        val authority = "${appContext.packageName}.fileprovider"
        val apkUri: Uri = FileProvider.getUriForFile(appContext, authority, apkFile)
        val installIntent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(apkUri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { appContext.startActivity(installIntent) }
            .onFailure { err ->
                _state.value = UpdateUiState.Error(
                    message = err.message ?: "Unable to launch package installer.",
                    release = pendingRelease
                )
            }
    }

    fun dismiss() {
        _state.value = UpdateUiState.Idle
    }

    private fun parseLatestRelease(json: JSONObject): ReleaseInfo? {
        val tagName = json.optString("tag_name", "").trim()
        if (tagName.isBlank()) return null

        val assets = json.optJSONArray("assets") ?: return null
        var apkUrl = ""
        var apkName = ""
        var apkSize = -1L

        for (i in 0 until assets.length()) {
            val asset = assets.optJSONObject(i) ?: continue
            val name = asset.optString("name", "")
            if (name.endsWith(".apk", ignoreCase = true)) {
                apkUrl = asset.optString("browser_download_url", "")
                apkName = name
                apkSize = asset.optLong("size", -1L)
                break
            }
        }
        if (apkUrl.isBlank()) return null

        val normalizedVersion = tagName.removePrefix("v").removePrefix("V").trim()
        return ReleaseInfo(
            tagName = tagName,
            versionName = normalizedVersion,
            title = json.optString("name", tagName).ifBlank { tagName },
            releaseNotes = json.optString("body", "Performance improvements and bug fixes.")
                .ifBlank { "Performance improvements and bug fixes." },
            apkDownloadUrl = apkUrl,
            apkFileName = apkName,
            apkSizeBytes = apkSize,
            htmlUrl = json.optString("html_url", "")
        )
    }

    /**
     * Compares semantic versions (e.g. "1.0.12" vs "1.0.5") and also checks patch/run_number
     * against BuildConfig.VERSION_CODE for reliable CI-numbered upgrades.
     */
    internal fun isNewerVersion(remote: String, local: String, localVersionCode: Int): Boolean {
        val remoteParts = remote.split('.').mapNotNull { it.filter(Char::isDigit).toIntOrNull() }
        val localParts = local.split('.').mapNotNull { it.filter(Char::isDigit).toIntOrNull() }
        val maxLen = maxOf(remoteParts.size, localParts.size)
        for (i in 0 until maxLen) {
            val r = remoteParts.getOrElse(i) { 0 }
            val l = localParts.getOrElse(i) { 0 }
            if (r != l) return r > l
        }
        if (remoteParts.size == 3 && remoteParts[2] > localVersionCode) {
            return true
        }
        return false
    }
}
