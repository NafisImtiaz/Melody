package com.melody.app.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.core.content.FileProvider
import com.melody.app.BuildConfig
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import javax.inject.Inject
import javax.inject.Singleton

data class ReleaseInfo(
    val tagName: String,
    val displayVersion: String,
    val name: String,
    val changelog: String,
    val htmlUrl: String,
    val apkDownloadUrl: String?,
    val apkAssetName: String?,
    val apkSizeBytes: Long
)

data class DownloadProgress(
    val progress: Float,
    val downloadedBytes: Long,
    val totalBytes: Long
)

@Singleton
class AppUpdateManager @Inject constructor(
    @ApplicationContext private val context: Context
) {

    suspend fun fetchLatestRelease(): Result<ReleaseInfo> = withContext(Dispatchers.IO) {
        var connection: HttpURLConnection? = null
        try {
            val endpoint = "https://api.github.com/repos/${BuildConfig.GITHUB_REPO}/releases/latest"
            connection = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                instanceFollowRedirects = true
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("User-Agent", "Melody-Android/${BuildConfig.VERSION_NAME}")
                setRequestProperty("X-GitHub-Api-Version", "2022-11-28")
            }

            val statusCode = connection.responseCode
            if (statusCode == HttpURLConnection.HTTP_NOT_FOUND) {
                return@withContext Result.failure(IllegalStateException("no releases published yet"))
            }
            if (statusCode !in 200..299) {
                return@withContext Result.failure(IllegalStateException("update check failed (http $statusCode)"))
            }

            val bodyText = connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            val json = JSONObject(bodyText)
            val tagName = json.optString("tag_name").trim()
            if (tagName.isBlank()) {
                return@withContext Result.failure(IllegalStateException("invalid release metadata"))
            }
            val releaseName = json.optString("name").trim().ifBlank { tagName }
            val releaseBody = json.optString("body").orEmpty()
            val htmlUrl = json.optString("html_url").trim()
            val assets = json.optJSONArray("assets")

            val primaryAbi = Build.SUPPORTED_ABIS.firstOrNull()?.lowercase()
            var abiAsset: ApkAsset? = null
            var universalAsset: ApkAsset? = null
            var fallbackAsset: ApkAsset? = null

            if (assets != null) {
                for (i in 0 until assets.length()) {
                    val assetObj = assets.optJSONObject(i) ?: continue
                    val assetName = assetObj.optString("name").trim()
                    val downloadUrl = assetObj.optString("browser_download_url").trim()
                    if (!assetName.endsWith(".apk", ignoreCase = true) || downloadUrl.isBlank()) continue

                    val sizeBytes = assetObj.optLong("size", 0L).coerceAtLeast(0L)
                    val candidate = ApkAsset(assetName, downloadUrl, sizeBytes)
                    val lowerName = assetName.lowercase()

                    if (fallbackAsset == null) {
                        fallbackAsset = candidate
                    }
                    if (primaryAbi != null && lowerName.contains(primaryAbi) && abiAsset == null) {
                        abiAsset = candidate
                    }
                    if ((lowerName.contains("universal") || lowerName.contains("release")) && universalAsset == null) {
                        universalAsset = candidate
                    }
                }
            }

            val chosenAsset = abiAsset ?: universalAsset ?: fallbackAsset
            val displayVersion = normalizeVersionTag(tagName)

            Result.success(
                ReleaseInfo(
                    tagName = tagName,
                    displayVersion = displayVersion,
                    name = releaseName,
                    changelog = releaseBody,
                    htmlUrl = htmlUrl,
                    apkDownloadUrl = chosenAsset?.downloadUrl,
                    apkAssetName = chosenAsset?.name,
                    apkSizeBytes = chosenAsset?.sizeBytes ?: 0L
                )
            )
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            Result.failure(t)
        } finally {
            connection?.disconnect()
        }
    }

    suspend fun downloadApk(
        release: ReleaseInfo,
        onProgress: (DownloadProgress) -> Unit
    ): Result<File> = withContext(Dispatchers.IO) {
        val downloadUrl = release.apkDownloadUrl
        if (downloadUrl.isNullOrBlank()) {
            return@withContext Result.failure(IllegalStateException("no apk asset found in release"))
        }

        val updatesDir = File(context.cacheDir, "updates").apply { mkdirs() }
        updatesDir.listFiles()?.forEach { file ->
            runCatching { file.deleteRecursively() }
        }

        val partFile = File(updatesDir, "melody-update.apk.part")
        val targetFile = File(updatesDir, "melody-update.apk")
        var connection: HttpURLConnection? = null

        try {
            connection = openFollowingRedirects(downloadUrl)
            val statusCode = connection.responseCode
            if (statusCode !in 200..299) {
                return@withContext Result.failure(IllegalStateException("download failed (http $statusCode)"))
            }

            val reportedLength = connection.contentLengthLong
            val totalBytes = if (reportedLength > 0L) reportedLength else release.apkSizeBytes.coerceAtLeast(0L)
            var downloadedBytes = 0L
            var lastEmitMs = 0L

            onProgress(DownloadProgress(progress = 0f, downloadedBytes = 0L, totalBytes = totalBytes))

            connection.inputStream.use { input ->
                FileOutputStream(partFile).use { output ->
                    val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                    while (true) {
                        currentCoroutineContext().ensureActive()
                        val read = input.read(buffer)
                        if (read == -1) break
                        output.write(buffer, 0, read)
                        downloadedBytes += read

                        val nowMs = System.currentTimeMillis()
                        if (nowMs - lastEmitMs >= PROGRESS_EMIT_INTERVAL_MS) {
                            lastEmitMs = nowMs
                            val fraction = if (totalBytes > 0L) {
                                (downloadedBytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
                            } else {
                                0f
                            }
                            onProgress(
                                DownloadProgress(
                                    progress = fraction,
                                    downloadedBytes = downloadedBytes,
                                    totalBytes = totalBytes
                                )
                            )
                        }
                    }
                    output.flush()
                }
            }

            currentCoroutineContext().ensureActive()

            if (targetFile.exists()) {
                targetFile.delete()
            }
            if (!partFile.renameTo(targetFile)) {
                partFile.copyTo(targetFile, overwrite = true)
                partFile.delete()
            }

            val finalTotal = if (totalBytes > 0L) totalBytes else downloadedBytes
            onProgress(
                DownloadProgress(
                    progress = 1f,
                    downloadedBytes = downloadedBytes,
                    totalBytes = finalTotal
                )
            )
            Result.success(targetFile)
        } catch (ce: CancellationException) {
            runCatching { partFile.delete() }
            throw ce
        } catch (t: Throwable) {
            runCatching { partFile.delete() }
            Result.failure(t)
        } finally {
            connection?.disconnect()
        }
    }

    private fun openFollowingRedirects(startUrl: String): HttpURLConnection {
        var currentUrl = startUrl
        repeat(MAX_REDIRECTS + 1) {
            val conn = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = DOWNLOAD_READ_TIMEOUT_MS
                instanceFollowRedirects = false
                setRequestProperty("User-Agent", "Melody-Android/${BuildConfig.VERSION_NAME}")
                setRequestProperty("Accept", "application/octet-stream")
            }
            val code = conn.responseCode
            if (code in 300..399) {
                val location = conn.getHeaderField("Location")
                conn.disconnect()
                if (location.isNullOrBlank()) {
                    throw IllegalStateException("redirect missing location header")
                }
                currentUrl = URL(URL(currentUrl), location).toString()
            } else {
                return conn
            }
        }
        throw IllegalStateException("too many redirects")
    }

    private data class ApkAsset(
        val name: String,
        val downloadUrl: String,
        val sizeBytes: Long
    )

    companion object {
        private const val CONNECT_TIMEOUT_MS = 10_000
        private const val READ_TIMEOUT_MS = 15_000
        private const val DOWNLOAD_READ_TIMEOUT_MS = 30_000
        private const val PROGRESS_EMIT_INTERVAL_MS = 60L
        private const val MAX_REDIRECTS = 5

        private val NUMBER_REGEX = Regex("\\d+")
        private val POST_RELEASE_PREFIXES = listOf("hotfix", "patch", "fix", "rev", "hf")
        private val PRERELEASE_ALPHA_REGEX = Regex("^(?:alpha|a)(?:$|[0-9._-].*)")
        private val PRERELEASE_BETA_REGEX = Regex("^(?:beta|b)(?:$|[0-9._-].*)")
        private val PRERELEASE_PREVIEW_REGEX = Regex("^(?:preview|pre)(?:$|[0-9._-].*)")
        private val PRERELEASE_DEV_REGEX = Regex("^(?:dev|snapshot)(?:$|[0-9._-].*)")
        private val PRERELEASE_RC_REGEX = Regex("^rc(?:$|[0-9._-].*)")

        fun normalizeVersionTag(raw: String): String {
            val trimmed = raw.trim()
            return if (trimmed.startsWith("v", ignoreCase = true)) {
                trimmed.substring(1).trim()
            } else {
                trimmed
            }
        }

        fun isNewerVersion(remoteTag: String, currentVersion: String): Boolean {
            val remoteNorm = normalizeVersionTag(remoteTag)
            val currentNorm = normalizeVersionTag(currentVersion)
            if (remoteNorm.isBlank() || currentNorm.isBlank()) return false
            if (remoteNorm.equals(currentNorm, ignoreCase = true)) return false

            val remoteParsed = parseVersion(remoteNorm)
            val currentParsed = parseVersion(currentNorm)

            val maxCoreLen = maxOf(remoteParsed.core.size, currentParsed.core.size)
            for (i in 0 until maxCoreLen) {
                val rSeg = remoteParsed.core.getOrElse(i) { 0L }
                val cSeg = currentParsed.core.getOrElse(i) { 0L }
                if (rSeg != cSeg) {
                    return rSeg > cSeg
                }
            }

            if (remoteParsed.tier != currentParsed.tier) {
                return remoteParsed.tier > currentParsed.tier
            }

            if (remoteParsed.tier == -1 && remoteParsed.subRank != currentParsed.subRank) {
                return remoteParsed.subRank > currentParsed.subRank
            }

            val maxNumLen = maxOf(remoteParsed.suffixNumbers.size, currentParsed.suffixNumbers.size)
            for (i in 0 until maxNumLen) {
                val rNum = remoteParsed.suffixNumbers.getOrElse(i) { 0L }
                val cNum = currentParsed.suffixNumbers.getOrElse(i) { 0L }
                if (rNum != cNum) {
                    return rNum > cNum
                }
            }

            if (remoteParsed.suffix != currentParsed.suffix) {
                return remoteParsed.suffix > currentParsed.suffix
            }

            return false
        }

        fun formatChangelog(raw: String): String {
            val lines = raw
                .replace("\r\n", "\n")
                .replace("\r", "\n")
                .lines()
                .map { line ->
                    var cleaned = line.trim()
                    if (cleaned.startsWith("#")) {
                        cleaned = cleaned.trimStart('#').trim()
                    }
                    cleaned = cleaned
                        .replace("**", "")
                        .replace("__", "")
                    cleaned = when {
                        cleaned.startsWith("- ") -> "• " + cleaned.removePrefix("- ").trimStart()
                        cleaned.startsWith("* ") -> "• " + cleaned.removePrefix("* ").trimStart()
                        else -> cleaned
                    }
                    cleaned
                }

            val collapsed = buildList {
                var previousBlank = false
                for (line in lines) {
                    if (line.isBlank()) {
                        if (!previousBlank && isNotEmpty()) {
                            add("")
                            previousBlank = true
                        }
                    } else {
                        add(line)
                        previousBlank = false
                    }
                }
            }.joinToString("\n").trim()

            return collapsed.ifBlank { "bug fixes and improvements" }
        }

        fun installApk(context: Context, apkFile: File): Result<Unit> = runCatching {
            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                apkFile
            )
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }

        fun openReleasePage(context: Context, htmlUrl: String): Result<Unit> = runCatching {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(htmlUrl)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }

        private data class ParsedVersion(
            val core: List<Long>,
            val suffix: String,
            val tier: Int,
            val subRank: Int,
            val suffixNumbers: List<Long>
        )

        private fun parseVersion(normalized: String): ParsedVersion {
            val withoutBuild = normalized.substringBefore('+')
                .trim()
                .replace(Regex("\\s*\\((\\d+)\\)$"), "-$1")
            val dashIdx = withoutBuild.indexOf('-')
            val corePart = if (dashIdx >= 0) withoutBuild.substring(0, dashIdx) else withoutBuild
            val suffixPart = if (dashIdx >= 0) withoutBuild.substring(dashIdx + 1).trim().lowercase() else ""

            val coreSegments = corePart
                .split('.')
                .filter { it.isNotBlank() }
                .map { seg -> seg.toLongOrNull() ?: 0L }

            val tier: Int
            val subRank: Int
            when {
                suffixPart.isEmpty() -> {
                    tier = 0
                    subRank = 0
                }
                suffixPart.all { it.isDigit() } ||
                    POST_RELEASE_PREFIXES.any { prefix -> suffixPart.startsWith(prefix) } -> {
                    tier = 1
                    subRank = 0
                }
                else -> {
                    tier = -1
                    subRank = when {
                        PRERELEASE_DEV_REGEX.matches(suffixPart) -> 5
                        PRERELEASE_ALPHA_REGEX.matches(suffixPart) -> 10
                        PRERELEASE_BETA_REGEX.matches(suffixPart) -> 20
                        PRERELEASE_PREVIEW_REGEX.matches(suffixPart) -> 30
                        PRERELEASE_RC_REGEX.matches(suffixPart) -> 40
                        else -> 0
                    }
                }
            }

            val suffixNumbers = if (suffixPart.isEmpty()) {
                emptyList()
            } else {
                NUMBER_REGEX.findAll(suffixPart)
                    .mapNotNull { it.value.toLongOrNull() }
                    .toList()
            }

            return ParsedVersion(
                core = coreSegments,
                suffix = suffixPart,
                tier = tier,
                subRank = subRank,
                suffixNumbers = suffixNumbers
            )
        }
    }
}
