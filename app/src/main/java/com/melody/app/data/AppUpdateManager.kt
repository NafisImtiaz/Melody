package com.melody.app.data

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.core.content.FileProvider
import com.melody.app.BuildConfig
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLDecoder
import java.security.MessageDigest
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.ceil

data class ReleaseInfo(
    val tagName: String,
    val displayVersion: String,
    val name: String,
    val changelog: String,
    val htmlUrl: String,
    val apkDownloadUrl: String?,
    val apkAssetName: String?,
    val apkSizeBytes: Long,
    val versionCode: Int = 0,
    val apkSha256: String? = null
)

data class DownloadProgress(
    val progress: Float,
    val downloadedBytes: Long,
    val totalBytes: Long
)

data class UpdateHttpResponse(
    val statusCode: Int,
    val body: String,
    val headers: Map<String, String>
) {
    fun header(name: String): String? =
        headers.entries.firstOrNull { it.key.equals(name, ignoreCase = true) }?.value
}

fun interface UpdateHttpClient {
    fun execute(
        url: String,
        method: String,
        headers: Map<String, String>,
        followRedirects: Boolean
    ): UpdateHttpResponse
}

class GitHubRateLimitException(
    val resetAtEpochMs: Long,
    message: String
) : IllegalStateException(message)

sealed class FetchReleaseResult {
    data class Updated(
        val release: ReleaseInfo,
        val etag: String? = null,
        val lastModified: String? = null,
        val rateLimitedUntilEpochMs: Long = 0L
    ) : FetchReleaseResult()

    data class NotModified(
        val etag: String? = null,
        val lastModified: String? = null
    ) : FetchReleaseResult()

    data class Failure(
        val error: Throwable,
        val rateLimitedUntilEpochMs: Long = 0L
    ) : FetchReleaseResult()
}

/**
 * Pure-Kotlin policy helpers for update comparison, skip persistence, and cache cleanup.
 */
object AppUpdatePolicy {

    fun isRemoteNewer(
        release: ReleaseInfo,
        installedVersionName: String,
        installedVersionCode: Int
    ): Boolean {
        if (release.versionCode > 0 && installedVersionCode > 0) {
            return release.versionCode > installedVersionCode
        }
        return AppUpdateManager.isNewerVersion(release.tagName, installedVersionName)
    }

    fun shouldClearCachedRelease(
        cached: ReleaseInfo?,
        installedVersionName: String,
        installedVersionCode: Int
    ): Boolean {
        if (cached == null) return false
        return !isRemoteNewer(cached, installedVersionName, installedVersionCode)
    }

    fun isVersionSkipped(
        release: ReleaseInfo,
        skippedTag: String,
        skippedCode: Int
    ): Boolean {
        if (skippedTag.isNotBlank()) {
            val normSkipped = AppUpdateManager.normalizeVersionTag(skippedTag)
            if (release.tagName.equals(skippedTag, ignoreCase = true) ||
                release.displayVersion.equals(normSkipped, ignoreCase = true)
            ) {
                return true
            }
        }
        if (skippedCode > 0 && release.versionCode > 0 && release.versionCode <= skippedCode) {
            return true
        }
        return false
    }

    fun shouldPrompt(
        release: ReleaseInfo?,
        installedVersionName: String,
        installedVersionCode: Int,
        skippedTag: String,
        skippedCode: Int,
        sessionDismissedTag: String?
    ): Boolean {
        if (release == null) return false
        if (!isRemoteNewer(release, installedVersionName, installedVersionCode)) return false
        if (isVersionSkipped(release, skippedTag, skippedCode)) return false
        if (!sessionDismissedTag.isNullOrBlank()) {
            val normDismissed = AppUpdateManager.normalizeVersionTag(sessionDismissedTag)
            if (release.tagName.equals(sessionDismissedTag, ignoreCase = true) ||
                release.displayVersion.equals(normDismissed, ignoreCase = true)
            ) {
                return false
            }
        }
        return true
    }
}

@Singleton
class AppUpdateManager @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private val downloadMutex = Mutex()

    suspend fun fetchLatestRelease(): Result<ReleaseInfo> {
        return when (val result = fetchLatestReleaseWithCache()) {
            is FetchReleaseResult.Updated -> Result.success(result.release)
            is FetchReleaseResult.NotModified -> Result.failure(IllegalStateException("not modified"))
            is FetchReleaseResult.Failure -> Result.failure(result.error)
        }
    }

    suspend fun fetchLatestReleaseWithCache(
        cachedETag: String? = null,
        cachedLastModified: String? = null,
        rateLimitedUntilEpochMs: Long = 0L,
        skipApiIfRateLimited: Boolean = true,
        nowMs: Long = System.currentTimeMillis()
    ): FetchReleaseResult = withContext(Dispatchers.IO) {
        val primaryAbi = Build.SUPPORTED_ABIS.firstOrNull()?.lowercase()
        fetchLatestReleaseCore(
            repo = BuildConfig.GITHUB_REPO,
            currentVersionName = BuildConfig.VERSION_NAME,
            primaryAbi = primaryAbi,
            cachedETag = cachedETag,
            cachedLastModified = cachedLastModified,
            rateLimitedUntilEpochMs = rateLimitedUntilEpochMs,
            skipApiIfRateLimited = skipApiIfRateLimited,
            nowMs = nowMs,
            httpClient = DEFAULT_HTTP_CLIENT
        )
    }

    suspend fun downloadApk(
        release: ReleaseInfo,
        onProgress: (DownloadProgress) -> Unit
    ): Result<File> = withContext(Dispatchers.IO) {
        downloadMutex.withLock {
            val downloadUrl = release.apkDownloadUrl
            if (downloadUrl.isNullOrBlank()) {
                return@withLock Result.failure(IllegalStateException("no apk asset found in release"))
            }

            val updatesDir = File(context.cacheDir, "updates").apply { mkdirs() }
            val stamp = System.currentTimeMillis()
            val partFile = File(updatesDir, "melody-update-$stamp.apk.part")
            val targetFile = File(updatesDir, "melody-update-$stamp.apk")
            updatesDir.listFiles()?.forEach { existing ->
                if (existing.name != partFile.name && existing.name != targetFile.name) {
                    runCatching { existing.deleteRecursively() }
                }
            }

            var connection: HttpURLConnection? = null

            try {
                connection = openFollowingRedirects(downloadUrl)
                val statusCode = connection.responseCode
                if (statusCode !in 200..299) {
                    return@withLock Result.failure(IllegalStateException("download failed (http $statusCode)"))
                }

                val reportedLength = connection.contentLengthLong
                val totalBytes = if (reportedLength > 0L) reportedLength else release.apkSizeBytes.coerceAtLeast(0L)
                val expectedSha256 = release.apkSha256?.trim()?.lowercase()?.takeIf { it.length == 64 }
                val digest = if (expectedSha256 != null) MessageDigest.getInstance("SHA-256") else null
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
                            digest?.update(buffer, 0, read)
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

                if (downloadedBytes <= 0L) {
                    throw IllegalStateException("downloaded apk is empty")
                }
                if (totalBytes > 0L && downloadedBytes != totalBytes) {
                    throw IllegalStateException("download truncated ($downloadedBytes/$totalBytes bytes)")
                }
                if (expectedSha256 != null && digest != null) {
                    val actualSha256 = digest.digest().joinToString("") { "%02x".format(it) }
                    if (actualSha256 != expectedSha256) {
                        throw IllegalStateException("apk checksum verification failed")
                    }
                }

                if (targetFile.exists()) {
                    targetFile.delete()
                }
                if (!partFile.renameTo(targetFile)) {
                    partFile.copyTo(targetFile, overwrite = true)
                    partFile.delete()
                }

                if (!isValidAppApkArchive(targetFile)) {
                    throw IllegalStateException("downloaded file is not a valid melody apk")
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
                runCatching { targetFile.delete() }
                throw ce
            } catch (t: Throwable) {
                runCatching { partFile.delete() }
                runCatching { targetFile.delete() }
                Result.failure(t)
            } finally {
                connection?.disconnect()
            }
        }
    }

    private fun isValidAppApkArchive(apkFile: File): Boolean {
        val pm = context.packageManager
        val archiveInfo = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getPackageArchiveInfo(
                    apkFile.absolutePath,
                    PackageManager.PackageInfoFlags.of(PackageManager.GET_SIGNING_CERTIFICATES.toLong())
                )
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                @Suppress("DEPRECATION")
                pm.getPackageArchiveInfo(apkFile.absolutePath, PackageManager.GET_SIGNING_CERTIFICATES)
            } else {
                @Suppress("DEPRECATION")
                pm.getPackageArchiveInfo(apkFile.absolutePath, PackageManager.GET_SIGNATURES)
            }
        }.getOrNull() ?: return false
        if (archiveInfo.packageName != context.packageName) return false

        val archiveVersionCode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            archiveInfo.longVersionCode
        } else {
            @Suppress("DEPRECATION")
            archiveInfo.versionCode.toLong()
        }
        val installedInfo = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getPackageInfo(
                    context.packageName,
                    PackageManager.PackageInfoFlags.of(PackageManager.GET_SIGNING_CERTIFICATES.toLong())
                )
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                @Suppress("DEPRECATION")
                pm.getPackageInfo(context.packageName, PackageManager.GET_SIGNING_CERTIFICATES)
            } else {
                @Suppress("DEPRECATION")
                pm.getPackageInfo(context.packageName, PackageManager.GET_SIGNATURES)
            }
        }.getOrNull()

        if (installedInfo != null) {
            val installedVersionCode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                installedInfo.longVersionCode
            } else {
                @Suppress("DEPRECATION")
                installedInfo.versionCode.toLong()
            }
            if (archiveVersionCode < installedVersionCode) return false

            val installedSigners = extractSignerDigests(installedInfo)
            val archiveSigners = extractSignerDigests(archiveInfo)
            if (installedSigners.isNotEmpty() && archiveSigners.isNotEmpty() &&
                installedSigners.intersect(archiveSigners).isEmpty()
            ) {
                return false
            }
        }
        return true
    }

    private fun extractSignerDigests(info: android.content.pm.PackageInfo): Set<String> {
        val signatures = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val si = info.signingInfo
            if (si == null) emptyArray()
            else if (si.hasMultipleSigners()) si.apkContentsSigners else si.signingCertificateHistory
        } else {
            @Suppress("DEPRECATION")
            info.signatures ?: emptyArray()
        } ?: emptyArray()
        if (signatures.isEmpty()) return emptySet()
        return signatures.mapNotNull { sig ->
            runCatching {
                MessageDigest.getInstance("SHA-256")
                    .digest(sig.toByteArray())
                    .joinToString("") { "%02x".format(it) }
            }.getOrNull()
        }.toSet()
    }

    private fun openFollowingRedirects(startUrl: String): HttpURLConnection {
        var currentUrl = startUrl
        repeat(MAX_REDIRECTS + 1) {
            val parsedUrl = URL(currentUrl)
            if (!parsedUrl.protocol.equals("https", ignoreCase = true)) {
                throw SecurityException("refused non-https update url")
            }
            val conn = (parsedUrl.openConnection() as HttpURLConnection).apply {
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
                val resolved = URL(parsedUrl, location)
                if (!resolved.protocol.equals("https", ignoreCase = true)) {
                    throw SecurityException("refused https-to-${resolved.protocol} redirect")
                }
                currentUrl = resolved.toString()
            } else {
                return conn
            }
        }
        throw IllegalStateException("too many redirects")
    }

    private data class ApkAsset(
        val name: String,
        val downloadUrl: String,
        val sizeBytes: Long,
        val sha256: String? = null
    )

    companion object {
        private const val CONNECT_TIMEOUT_MS = 10_000
        private const val READ_TIMEOUT_MS = 15_000
        private const val DOWNLOAD_READ_TIMEOUT_MS = 30_000
        private const val PROGRESS_EMIT_INTERVAL_MS = 60L
        private const val MAX_REDIRECTS = 5
        private const val MAX_HTTP_BODY_BYTES = 2 * 1024 * 1024
        private const val DEFAULT_RATE_LIMIT_BACKOFF_MS = 15L * 60L * 1000L

        private val NUMBER_REGEX = Regex("\\d+")
        private val POST_RELEASE_PREFIXES = listOf("hotfix", "patch", "fix", "rev", "hf")
        private val PRERELEASE_ALPHA_REGEX = Regex("^(?:alpha|a)(?:$|[0-9._-].*)")
        private val PRERELEASE_BETA_REGEX = Regex("^(?:beta|b)(?:$|[0-9._-].*)")
        private val PRERELEASE_PREVIEW_REGEX = Regex("^(?:preview|pre)(?:$|[0-9._-].*)")
        private val PRERELEASE_DEV_REGEX = Regex("^(?:dev|snapshot)(?:$|[0-9._-].*)")
        private val PRERELEASE_RC_REGEX = Regex("^rc(?:$|[0-9._-].*)")
        private val APK_HREF_REGEX = Regex("""href\s*=\s*["']([^"']*\.apk(?:\?[^"']*)?)["']""", RegexOption.IGNORE_CASE)

        val DEFAULT_HTTP_CLIENT = UpdateHttpClient { url, method, headers, followRedirects ->
            var connection: HttpURLConnection? = null
            try {
                connection = (URL(url).openConnection() as HttpURLConnection).apply {
                    requestMethod = method
                    connectTimeout = CONNECT_TIMEOUT_MS
                    readTimeout = READ_TIMEOUT_MS
                    instanceFollowRedirects = followRedirects
                    headers.forEach { (k, v) -> setRequestProperty(k, v) }
                }
                val code = connection.responseCode
                val responseHeaders = LinkedHashMap<String, String>()
                connection.headerFields.forEach { (k, values) ->
                    if (k != null && !values.isNullOrEmpty()) {
                        responseHeaders[k] = values.first()
                    }
                }
                val body = if (method == "HEAD" || code == HttpURLConnection.HTTP_NOT_MODIFIED || code in 300..399) {
                    ""
                } else {
                    val stream = if (code in 200..299) connection.inputStream else connection.errorStream
                    stream?.use { readTextBounded(it, MAX_HTTP_BODY_BYTES) }.orEmpty()
                }
                UpdateHttpResponse(statusCode = code, body = body, headers = responseHeaders)
            } finally {
                connection?.disconnect()
            }
        }

        private fun readTextBounded(stream: InputStream, maxBytes: Int): String {
            val out = ByteArrayOutputStream()
            val buf = ByteArray(8192)
            var total = 0
            while (total < maxBytes) {
                val toRead = minOf(buf.size, maxBytes - total)
                val n = stream.read(buf, 0, toRead)
                if (n <= 0) break
                out.write(buf, 0, n)
                total += n
            }
            return out.toString(Charsets.UTF_8.name())
        }

        fun fetchLatestReleaseCore(
            repo: String,
            currentVersionName: String,
            primaryAbi: String?,
            cachedETag: String? = null,
            cachedLastModified: String? = null,
            rateLimitedUntilEpochMs: Long = 0L,
            skipApiIfRateLimited: Boolean = true,
            nowMs: Long = System.currentTimeMillis(),
            httpClient: UpdateHttpClient
        ): FetchReleaseResult {
            val userAgent = "Melody-Android/$currentVersionName"

            if (skipApiIfRateLimited && rateLimitedUntilEpochMs > nowMs) {
                val fallback = fetchViaWebRedirect(
                    repo = repo,
                    userAgent = userAgent,
                    primaryAbi = primaryAbi,
                    httpClient = httpClient
                )
                return if (fallback != null) {
                    FetchReleaseResult.Updated(
                        release = fallback,
                        etag = cachedETag,
                        lastModified = cachedLastModified,
                        rateLimitedUntilEpochMs = rateLimitedUntilEpochMs
                    )
                } else {
                    FetchReleaseResult.Failure(
                        error = GitHubRateLimitException(
                            resetAtEpochMs = rateLimitedUntilEpochMs,
                            message = formatRateLimitMessage(rateLimitedUntilEpochMs, nowMs)
                        ),
                        rateLimitedUntilEpochMs = rateLimitedUntilEpochMs
                    )
                }
            }

            return try {
                val apiUrl = "https://api.github.com/repos/$repo/releases/latest"
                val requestHeaders = LinkedHashMap<String, String>().apply {
                    put("Accept", "application/vnd.github+json")
                    put("User-Agent", userAgent)
                    put("X-GitHub-Api-Version", "2022-11-28")
                    if (!cachedETag.isNullOrBlank()) {
                        put("If-None-Match", cachedETag)
                    }
                    if (!cachedLastModified.isNullOrBlank()) {
                        put("If-Modified-Since", cachedLastModified)
                    }
                }

                val response = httpClient.execute(
                    url = apiUrl,
                    method = "GET",
                    headers = requestHeaders,
                    followRedirects = true
                )

                val responseEtag = response.header("ETag")?.takeIf { it.isNotBlank() } ?: cachedETag
                val responseLastMod = response.header("Last-Modified")?.takeIf { it.isNotBlank() } ?: cachedLastModified

                if (response.statusCode == HttpURLConnection.HTTP_NOT_MODIFIED) {
                    return FetchReleaseResult.NotModified(
                        etag = responseEtag,
                        lastModified = responseLastMod
                    )
                }

                val remainingHeader = response.header("x-ratelimit-remaining")?.trim()
                val isRateLimited = response.statusCode == HttpURLConnection.HTTP_FORBIDDEN ||
                    response.statusCode == 429 ||
                    (remainingHeader == "0" && response.statusCode !in 200..299)

                if (isRateLimited) {
                    val resetMs = parseRateLimitResetMs(response, nowMs)
                    val fallback = fetchViaWebRedirect(
                        repo = repo,
                        userAgent = userAgent,
                        primaryAbi = primaryAbi,
                        httpClient = httpClient
                    )
                    return if (fallback != null) {
                        FetchReleaseResult.Updated(
                            release = fallback,
                            etag = cachedETag,
                            lastModified = cachedLastModified,
                            rateLimitedUntilEpochMs = resetMs
                        )
                    } else {
                        FetchReleaseResult.Failure(
                            error = GitHubRateLimitException(
                                resetAtEpochMs = resetMs,
                                message = formatRateLimitMessage(resetMs, nowMs)
                            ),
                            rateLimitedUntilEpochMs = resetMs
                        )
                    }
                }

                if (response.statusCode == HttpURLConnection.HTTP_NOT_FOUND) {
                    return FetchReleaseResult.Failure(IllegalStateException("no releases published yet"))
                }
                if (response.statusCode !in 200..299) {
                    return FetchReleaseResult.Failure(IllegalStateException("update check failed (http ${response.statusCode})"))
                }

                val release = parseApiReleaseJson(response.body, primaryAbi)
                    ?: return FetchReleaseResult.Failure(IllegalStateException("invalid release metadata"))

                FetchReleaseResult.Updated(
                    release = release,
                    etag = responseEtag,
                    lastModified = responseLastMod,
                    rateLimitedUntilEpochMs = 0L
                )
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                FetchReleaseResult.Failure(t)
            }
        }

        private fun fetchViaWebRedirect(
            repo: String,
            userAgent: String,
            primaryAbi: String?,
            httpClient: UpdateHttpClient
        ): ReleaseInfo? {
            return runCatching {
                val latestUrl = "https://github.com/$repo/releases/latest"
                val headers = mapOf(
                    "User-Agent" to userAgent,
                    "Accept" to "text/html"
                )
                var redirectResp = httpClient.execute(
                    url = latestUrl,
                    method = "HEAD",
                    headers = headers,
                    followRedirects = false
                )
                if (redirectResp.statusCode !in 300..399) {
                    redirectResp = httpClient.execute(
                        url = latestUrl,
                        method = "GET",
                        headers = headers,
                        followRedirects = false
                    )
                }
                if (redirectResp.statusCode !in 300..399) return null
                val location = redirectResp.header("Location") ?: return null
                val tag = extractTagFromLocation(location) ?: return null
                val htmlUrl = "https://github.com/$repo/releases/tag/$tag"

                val expandedUrl = "https://github.com/$repo/releases/expanded_assets/$tag"
                val assetsResp = runCatching {
                    httpClient.execute(
                        url = expandedUrl,
                        method = "GET",
                        headers = headers,
                        followRedirects = true
                    )
                }.getOrNull()

                val chosenAsset = if (assetsResp != null && assetsResp.statusCode in 200..299) {
                    selectBestApkFromExpandedAssetsHtml(assetsResp.body, primaryAbi)
                } else {
                    null
                }

                ReleaseInfo(
                    tagName = tag,
                    displayVersion = normalizeVersionTag(tag),
                    name = tag,
                    changelog = "",
                    htmlUrl = htmlUrl,
                    apkDownloadUrl = chosenAsset?.downloadUrl,
                    apkAssetName = chosenAsset?.name,
                    apkSizeBytes = 0L
                )
            }.getOrNull()
        }

        fun extractTagFromLocation(location: String): String? {
            val marker = "/releases/tag/"
            val idx = location.indexOf(marker, ignoreCase = true)
            if (idx < 0) return null
            val rawTag = location.substring(idx + marker.length)
                .substringBefore('?')
                .substringBefore('#')
                .trim('/')
                .trim()
            if (rawTag.isBlank()) return null
            return runCatching { URLDecoder.decode(rawTag, "UTF-8") }.getOrDefault(rawTag)
        }

        private fun selectBestApkFromExpandedAssetsHtml(html: String, primaryAbi: String?): ApkAsset? {
            var abiAsset: ApkAsset? = null
            var universalAsset: ApkAsset? = null
            var fallbackAsset: ApkAsset? = null

            for (match in APK_HREF_REGEX.findAll(html)) {
                val rawHref = match.groupValues[1].trim().replace("&amp;", "&")
                if (rawHref.isBlank()) continue
                val absoluteUrl = when {
                    rawHref.startsWith("https://", ignoreCase = true) -> rawHref
                    rawHref.startsWith("http://", ignoreCase = true) -> continue
                    rawHref.contains("://") -> continue
                    else -> "https://github.com${if (rawHref.startsWith("/")) rawHref else "/$rawHref"}"
                }
                val assetName = absoluteUrl.substringBefore('?').substringAfterLast('/')
                if (!assetName.endsWith(".apk", ignoreCase = true)) continue

                val candidate = ApkAsset(assetName, absoluteUrl, 0L)
                val lowerName = assetName.lowercase()
                if (fallbackAsset == null) fallbackAsset = candidate
                if (primaryAbi != null && lowerName.contains(primaryAbi) && abiAsset == null) {
                    abiAsset = candidate
                }
                if ((lowerName.contains("universal") || lowerName.contains("release")) && universalAsset == null) {
                    universalAsset = candidate
                }
            }

            return abiAsset ?: universalAsset ?: fallbackAsset
        }

        private fun parseApiReleaseJson(bodyText: String, primaryAbi: String?): ReleaseInfo? {
            val json = JSONObject(bodyText)
            val tagName = json.optString("tag_name").trim()
            if (tagName.isBlank()) return null
            val releaseName = json.optString("name").trim().ifBlank { tagName }
            val releaseBody = json.optString("body").orEmpty()
            val htmlUrl = json.optString("html_url").trim()
            val assets = json.optJSONArray("assets")

            var abiAsset: ApkAsset? = null
            var universalAsset: ApkAsset? = null
            var fallbackAsset: ApkAsset? = null

            if (assets != null) {
                for (i in 0 until assets.length()) {
                    val assetObj = assets.optJSONObject(i) ?: continue
                    val assetName = assetObj.optString("name").trim()
                    val downloadUrl = assetObj.optString("browser_download_url").trim()
                    if (!assetName.endsWith(".apk", ignoreCase = true) ||
                        !downloadUrl.startsWith("https://", ignoreCase = true)
                    ) continue

                    val sizeBytes = assetObj.optLong("size", 0L).coerceAtLeast(0L)
                    val digestRaw = assetObj.optString("digest").trim()
                    val sha256 = if (digestRaw.startsWith("sha256:", ignoreCase = true)) {
                        digestRaw.substring(7).trim().lowercase().takeIf { it.length == 64 }
                    } else null
                    val candidate = ApkAsset(assetName, downloadUrl, sizeBytes, sha256)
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

            return ReleaseInfo(
                tagName = tagName,
                displayVersion = displayVersion,
                name = releaseName,
                changelog = releaseBody,
                htmlUrl = htmlUrl,
                apkDownloadUrl = chosenAsset?.downloadUrl,
                apkAssetName = chosenAsset?.name,
                apkSizeBytes = chosenAsset?.sizeBytes ?: 0L,
                apkSha256 = chosenAsset?.sha256
            )
        }

        private fun parseRateLimitResetMs(response: UpdateHttpResponse, nowMs: Long): Long {
            val resetEpochSec = response.header("x-ratelimit-reset")?.trim()?.toLongOrNull()
            if (resetEpochSec != null && resetEpochSec > 0L) {
                val ms = resetEpochSec * 1000L
                if (ms > nowMs) return ms
            }
            val retryAfterSec = response.header("retry-after")?.trim()?.toLongOrNull()
            if (retryAfterSec != null && retryAfterSec > 0L) {
                return nowMs + retryAfterSec * 1000L
            }
            return nowMs + DEFAULT_RATE_LIMIT_BACKOFF_MS
        }

        fun formatRateLimitMessage(resetAtEpochMs: Long, nowMs: Long = System.currentTimeMillis()): String {
            val remainingMs = (resetAtEpochMs - nowMs).coerceAtLeast(60_000L)
            val remainingMin = ceil(remainingMs / 60_000.0).toInt().coerceAtLeast(1)
            return "github rate limit reached — try again in $remainingMin min"
        }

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
            val uri = Uri.parse(htmlUrl)
            require(uri.scheme.equals("https", ignoreCase = true)) {
                "refused non-https release url"
            }
            val intent = Intent(Intent.ACTION_VIEW, uri).apply {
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
