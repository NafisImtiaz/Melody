package com.melody.app.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.core.content.FileProvider
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.melody.app.BuildConfig
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLDecoder
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.ceil

private val Context.updateDataStore by preferencesDataStore(name = "app_update_prefs")

data class ReleaseInfo(
    val tagName: String,
    val displayVersion: String,
    val name: String,
    val changelog: String,
    val htmlUrl: String,
    val apkDownloadUrl: String?,
    val apkAssetName: String?,
    val apkSizeBytes: Long,
    val versionCode: Int = 0
)

data class DownloadProgress(
    val progress: Float,
    val downloadedBytes: Long,
    val totalBytes: Long
)

data class CachedUpdateState(
    val etag: String = "",
    val cachedRelease: ReleaseInfo? = null,
    val rateLimitedUntilEpochMs: Long = 0L,
    val skippedVersionTag: String = "",
    val lastSuccessfulCheckMs: Long = 0L
)

interface UpdateCacheStore {
    suspend fun read(): CachedUpdateState
    suspend fun update(transform: (CachedUpdateState) -> CachedUpdateState)
}

data class UpdateHttpResponse(
    val statusCode: Int,
    val statusMessage: String = "",
    val headers: Map<String, String> = emptyMap(),
    val body: String = ""
) {
    fun header(name: String): String? =
        headers.entries.firstOrNull { it.key.equals(name, ignoreCase = true) }?.value
}

interface UpdateHttpTransport {
    suspend fun execute(
        method: String,
        url: String,
        headers: Map<String, String> = emptyMap(),
        followRedirects: Boolean = true
    ): UpdateHttpResponse
}

class RateLimitException(
    message: String,
    val rateLimitedUntilEpochMs: Long
) : IllegalStateException(message)

@Singleton
class AppUpdateManager internal constructor(
    private val context: Context?,
    private val cacheStore: UpdateCacheStore,
    private val transport: UpdateHttpTransport,
    private val githubRepo: String,
    private val currentVersionName: String,
    private val primaryAbi: String?,
    private val clockMs: () -> Long
) {

    @Inject
    constructor(@ApplicationContext context: Context) : this(
        context = context,
        cacheStore = DataStoreUpdateCacheStore(context),
        transport = UrlConnectionUpdateTransport(),
        githubRepo = BuildConfig.GITHUB_REPO,
        currentVersionName = BuildConfig.VERSION_NAME,
        primaryAbi = defaultPrimaryAbi(),
        clockMs = { System.currentTimeMillis() }
    )

    suspend fun getCachedState(): CachedUpdateState = cacheStore.read()

    suspend fun getCachedPendingUpdate(dismissedForSession: Boolean): ReleaseInfo? {
        if (dismissedForSession) return null
        val state = cacheStore.read()
        val cached = state.cachedRelease ?: return null
        if (!isNewerVersion(cached.tagName, currentVersionName)) return null
        if (isVersionSkipped(cached, state.skippedVersionTag)) return null
        return cached
    }

    suspend fun skipVersion(release: ReleaseInfo) {
        val tagToSkip = release.displayVersion.ifBlank { normalizeVersionTag(release.tagName) }
        if (tagToSkip.isBlank()) return
        cacheStore.update { it.copy(skippedVersionTag = tagToSkip) }
    }

    suspend fun isVersionSkipped(release: ReleaseInfo): Boolean {
        val skipped = cacheStore.read().skippedVersionTag
        return isVersionSkipped(release, skipped)
    }

    suspend fun fetchLatestRelease(bypassRateLimitBackoff: Boolean = false): Result<ReleaseInfo> =
        withContext(Dispatchers.IO) {
            try {
                val state = cacheStore.read()
                val nowMs = clockMs()

                if (!bypassRateLimitBackoff && nowMs < state.rateLimitedUntilEpochMs) {
                    val fallback = fetchViaGithubWebFallback(state, nowMs)
                    if (fallback.isSuccess) return@withContext fallback
                    val msg = formatRateLimitMessage(state.rateLimitedUntilEpochMs, nowMs, 403, "")
                    return@withContext Result.failure(RateLimitException(msg, state.rateLimitedUntilEpochMs))
                }

                val endpoint = "https://api.github.com/repos/$githubRepo/releases/latest"
                val reqHeaders = buildMap {
                    put("Accept", "application/vnd.github+json")
                    put("User-Agent", "Melody-Android/$currentVersionName")
                    put("X-GitHub-Api-Version", "2022-11-28")
                    if (state.etag.isNotBlank()) {
                        put("If-None-Match", state.etag)
                    }
                }

                val response = transport.execute(
                    method = "GET",
                    url = endpoint,
                    headers = reqHeaders,
                    followRedirects = true
                )

                if (response.statusCode == HTTP_NOT_MODIFIED) {
                    val cached = state.cachedRelease
                    if (cached != null) {
                        cacheStore.update {
                            it.copy(
                                lastSuccessfulCheckMs = nowMs,
                                rateLimitedUntilEpochMs = 0L
                            )
                        }
                        return@withContext Result.success(cached)
                    }
                    val fallback = fetchViaGithubWebFallback(state, nowMs)
                    if (fallback.isSuccess) return@withContext fallback
                    return@withContext Result.failure(IllegalStateException("cached release unavailable"))
                }

                if (response.statusCode == HttpURLConnection.HTTP_NOT_FOUND) {
                    return@withContext Result.failure(IllegalStateException("no releases published yet"))
                }

                val remaining = response.header("x-ratelimit-remaining")?.trim()
                val isRateLimited = response.statusCode == HttpURLConnection.HTTP_FORBIDDEN ||
                    response.statusCode == HTTP_TOO_MANY_REQUESTS ||
                    (remaining == "0" && response.statusCode !in 200..299)

                if (isRateLimited) {
                    val untilMs = computeRateLimitResetMs(response, nowMs)
                    cacheStore.update { it.copy(rateLimitedUntilEpochMs = untilMs) }
                    val fallback = fetchViaGithubWebFallback(state, nowMs)
                    if (fallback.isSuccess) return@withContext fallback
                    val msg = formatRateLimitMessage(
                        untilMs = untilMs,
                        nowMs = nowMs,
                        statusCode = response.statusCode,
                        statusMessage = response.statusMessage
                    )
                    return@withContext Result.failure(RateLimitException(msg, untilMs))
                }

                if (response.statusCode !in 200..299) {
                    val reason = response.statusMessage.trim().lowercase()
                    val detail = if (reason.isNotBlank()) "$reason (http ${response.statusCode})" else "http ${response.statusCode}"
                    return@withContext Result.failure(IllegalStateException("update check failed ($detail)"))
                }

                val release = parseReleaseJson(response.body, primaryAbi)
                    ?: return@withContext Result.failure(IllegalStateException("invalid release metadata"))
                val etag = response.header("ETag").orEmpty().trim()
                cacheStore.update {
                    it.copy(
                        etag = etag,
                        cachedRelease = release,
                        lastSuccessfulCheckMs = nowMs,
                        rateLimitedUntilEpochMs = 0L
                    )
                }
                Result.success(release)
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                Result.failure(t)
            }
        }

    private suspend fun fetchViaGithubWebFallback(
        state: CachedUpdateState,
        nowMs: Long
    ): Result<ReleaseInfo> {
        val latestUrl = "https://github.com/$githubRepo/releases/latest"
        val webHeaders = mapOf(
            "User-Agent" to "Melody-Android/$currentVersionName",
            "Accept" to "text/html,application/xhtml+xml"
        )
        var redirectResponse = transport.execute(
            method = "HEAD",
            url = latestUrl,
            headers = webHeaders,
            followRedirects = false
        )
        if (redirectResponse.statusCode !in 300..399 || redirectResponse.header("Location").isNullOrBlank()) {
            redirectResponse = transport.execute(
                method = "GET",
                url = latestUrl,
                headers = webHeaders,
                followRedirects = false
            )
        }

        val location = redirectResponse.header("Location")?.trim().orEmpty()
        val tagName = extractTagFromLocation(location)
        if (tagName.isBlank()) {
            return Result.failure(IllegalStateException("github web fallback failed (http ${redirectResponse.statusCode})"))
        }

        val releasePageUrl = "https://github.com/$githubRepo/releases/tag/$tagName"
        val expandedAssetsUrl = "https://github.com/$githubRepo/releases/expanded_assets/$tagName"
        val assetsResponse = runCatching {
            transport.execute(
                method = "GET",
                url = expandedAssetsUrl,
                headers = webHeaders,
                followRedirects = true
            )
        }.getOrNull()

        val chosenAsset = if (assetsResponse != null && assetsResponse.statusCode in 200..299) {
            parseApkAssetFromExpandedAssetsHtml(assetsResponse.body, primaryAbi)
        } else {
            null
        }

        val existingSameTag = state.cachedRelease?.takeIf { it.tagName == tagName }
        val release = ReleaseInfo(
            tagName = tagName,
            displayVersion = normalizeVersionTag(tagName),
            name = existingSameTag?.name?.takeIf { it.isNotBlank() } ?: tagName,
            changelog = existingSameTag?.changelog.orEmpty(),
            htmlUrl = releasePageUrl,
            apkDownloadUrl = chosenAsset?.downloadUrl ?: existingSameTag?.apkDownloadUrl,
            apkAssetName = chosenAsset?.name ?: existingSameTag?.apkAssetName,
            apkSizeBytes = chosenAsset?.sizeBytes ?: existingSameTag?.apkSizeBytes ?: 0L,
            versionCode = existingSameTag?.versionCode ?: 0
        )

        cacheStore.update {
            it.copy(
                cachedRelease = release,
                lastSuccessfulCheckMs = nowMs
            )
        }
        return Result.success(release)
    }

    suspend fun downloadApk(
        release: ReleaseInfo,
        onProgress: (DownloadProgress) -> Unit
    ): Result<File> = withContext(Dispatchers.IO) {
        val appContext = context ?: return@withContext Result.failure(IllegalStateException("context unavailable"))
        val downloadUrl = release.apkDownloadUrl
        if (downloadUrl.isNullOrBlank()) {
            return@withContext Result.failure(IllegalStateException("no apk asset found in release"))
        }

        val updatesDir = File(appContext.cacheDir, "updates").apply { mkdirs() }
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
                setRequestProperty("User-Agent", "Melody-Android/$currentVersionName")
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

    internal data class ApkAsset(
        val name: String,
        val downloadUrl: String,
        val sizeBytes: Long
    )

    companion object {
        private fun defaultPrimaryAbi(): String? =
            try {
                Build.SUPPORTED_ABIS?.firstOrNull()?.lowercase()
            } catch (_: Throwable) {
                null
            }

        private const val CONNECT_TIMEOUT_MS = 10_000
        private const val READ_TIMEOUT_MS = 15_000
        private const val DOWNLOAD_READ_TIMEOUT_MS = 30_000
        private const val PROGRESS_EMIT_INTERVAL_MS = 60L
        private const val MAX_REDIRECTS = 5
        private const val HTTP_NOT_MODIFIED = 304
        private const val HTTP_TOO_MANY_REQUESTS = 429
        private const val DEFAULT_RATE_LIMIT_BACKOFF_MS = 15L * 60L * 1000L

        private val NUMBER_REGEX = Regex("\\d+")
        private val HREF_REGEX = Regex("""href\s*=\s*["']([^"']+)["']""", RegexOption.IGNORE_CASE)
        private val POST_RELEASE_PREFIXES = listOf("hotfix", "patch", "fix", "rev", "hf")
        private val PRERELEASE_ALPHA_REGEX = Regex("^(?:alpha|a)(?:$|[0-9._-].*)")
        private val PRERELEASE_BETA_REGEX = Regex("^(?:beta|b)(?:$|[0-9._-].*)")
        private val PRERELEASE_PREVIEW_REGEX = Regex("^(?:preview|pre)(?:$|[0-9._-].*)")
        private val PRERELEASE_DEV_REGEX = Regex("^(?:dev|snapshot)(?:$|[0-9._-].*)")
        private val PRERELEASE_RC_REGEX = Regex("^rc(?:$|[0-9._-].*)")

        internal fun isVersionSkipped(release: ReleaseInfo, skippedTag: String): Boolean {
            if (skippedTag.isBlank()) return false
            return release.displayVersion.equals(skippedTag, ignoreCase = true) ||
                release.tagName.equals(skippedTag, ignoreCase = true) ||
                normalizeVersionTag(release.tagName).equals(normalizeVersionTag(skippedTag), ignoreCase = true)
        }

        internal fun computeRateLimitResetMs(response: UpdateHttpResponse, nowMs: Long): Long {
            val retryAfterSec = response.header("Retry-After")?.trim()?.toLongOrNull()
            if (retryAfterSec != null && retryAfterSec > 0L) {
                return nowMs + retryAfterSec * 1000L
            }
            val resetEpochSec = response.header("X-RateLimit-Reset")?.trim()?.toLongOrNull()
            if (resetEpochSec != null && resetEpochSec > 0L) {
                val resetMs = resetEpochSec * 1000L
                if (resetMs > nowMs) return resetMs
            }
            return nowMs + DEFAULT_RATE_LIMIT_BACKOFF_MS
        }

        internal fun formatRateLimitMessage(
            untilMs: Long,
            nowMs: Long,
            statusCode: Int = 403,
            statusMessage: String = ""
        ): String {
            val remainingMs = (untilMs - nowMs).coerceAtLeast(0L)
            if (remainingMs > 0L) {
                val minutes = ceil(remainingMs / 60_000.0).toLong().coerceAtLeast(1L)
                return "github rate limit reached — try again in $minutes min"
            }
            val reason = statusMessage.trim().lowercase()
            return if (reason.isNotBlank()) {
                "github rate limit reached ($reason)"
            } else {
                "github rate limit reached (http $statusCode)"
            }
        }

        internal fun extractTagFromLocation(location: String): String {
            if (location.isBlank()) return ""
            val clean = location.substringBefore('?').substringBefore('#').trimEnd('/')
            val marker = "/releases/tag/"
            val idx = clean.indexOf(marker)
            if (idx < 0) return ""
            val rawTag = clean.substring(idx + marker.length)
            return runCatching { URLDecoder.decode(rawTag, "UTF-8") }.getOrDefault(rawTag).trim()
        }

        internal fun parseReleaseJson(bodyText: String, primaryAbi: String?): ReleaseInfo? {
            if (bodyText.isBlank()) return null
            val json = JSONObject(bodyText)
            val tagName = json.optString("tag_name").trim()
            if (tagName.isBlank()) return null

            val releaseName = json.optString("name").trim().ifBlank { tagName }
            val releaseBody = json.optString("body").orEmpty()
            val htmlUrl = json.optString("html_url").trim()
            val assets = json.optJSONArray("assets")

            val candidates = buildList {
                if (assets != null) {
                    for (i in 0 until assets.length()) {
                        val assetObj = assets.optJSONObject(i) ?: continue
                        val assetName = assetObj.optString("name").trim()
                        val downloadUrl = assetObj.optString("browser_download_url").trim()
                        if (!assetName.endsWith(".apk", ignoreCase = true) || downloadUrl.isBlank()) continue
                        val sizeBytes = assetObj.optLong("size", 0L).coerceAtLeast(0L)
                        add(ApkAsset(assetName, downloadUrl, sizeBytes))
                    }
                }
            }
            val chosenAsset = selectBestApkAsset(candidates, primaryAbi)
            return ReleaseInfo(
                tagName = tagName,
                displayVersion = normalizeVersionTag(tagName),
                name = releaseName,
                changelog = releaseBody,
                htmlUrl = htmlUrl,
                apkDownloadUrl = chosenAsset?.downloadUrl,
                apkAssetName = chosenAsset?.name,
                apkSizeBytes = chosenAsset?.sizeBytes ?: 0L
            )
        }

        internal fun parseApkAssetFromExpandedAssetsHtml(html: String, primaryAbi: String?): ApkAsset? {
            if (html.isBlank()) return null
            val candidates = HREF_REGEX.findAll(html).mapNotNull { match ->
                val rawHref = match.groupValues[1].trim()
                val cleanPath = rawHref.substringBefore('?').substringBefore('#')
                if (!cleanPath.endsWith(".apk", ignoreCase = true)) return@mapNotNull null
                val fullUrl = when {
                    rawHref.startsWith("http://", ignoreCase = true) ||
                        rawHref.startsWith("https://", ignoreCase = true) -> rawHref
                    rawHref.startsWith("/") -> "https://github.com$rawHref"
                    else -> "https://github.com/$rawHref"
                }
                val fileName = cleanPath.substringAfterLast('/')
                ApkAsset(name = fileName, downloadUrl = fullUrl, sizeBytes = 0L)
            }.toList()
            return selectBestApkAsset(candidates, primaryAbi)
        }

        private fun selectBestApkAsset(candidates: List<ApkAsset>, primaryAbi: String?): ApkAsset? {
            var abiAsset: ApkAsset? = null
            var universalAsset: ApkAsset? = null
            var fallbackAsset: ApkAsset? = null
            for (candidate in candidates) {
                val lowerName = candidate.name.lowercase()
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

private class DataStoreUpdateCacheStore(
    private val context: Context
) : UpdateCacheStore {

    override suspend fun read(): CachedUpdateState {
        val prefs = context.updateDataStore.data.first()
        val tagName = prefs[KEY_CACHED_TAG_NAME].orEmpty()
        val cachedRelease = if (tagName.isNotBlank()) {
            ReleaseInfo(
                tagName = tagName,
                displayVersion = prefs[KEY_CACHED_VERSION_NAME].orEmpty()
                    .ifBlank { AppUpdateManager.normalizeVersionTag(tagName) },
                name = prefs[KEY_CACHED_RELEASE_NAME].orEmpty().ifBlank { tagName },
                changelog = prefs[KEY_CACHED_RELEASE_NOTES].orEmpty(),
                htmlUrl = prefs[KEY_CACHED_RELEASE_PAGE_URL].orEmpty(),
                apkDownloadUrl = prefs[KEY_CACHED_APK_URL]?.takeIf { it.isNotBlank() },
                apkAssetName = prefs[KEY_CACHED_APK_NAME]?.takeIf { it.isNotBlank() },
                apkSizeBytes = prefs[KEY_CACHED_APK_SIZE] ?: 0L,
                versionCode = (prefs[KEY_CACHED_VERSION_CODE] ?: 0L).toInt()
            )
        } else {
            null
        }
        return CachedUpdateState(
            etag = prefs[KEY_ETAG].orEmpty(),
            cachedRelease = cachedRelease,
            rateLimitedUntilEpochMs = prefs[KEY_RATE_LIMITED_UNTIL_MS] ?: 0L,
            skippedVersionTag = prefs[KEY_SKIPPED_VERSION_TAG].orEmpty(),
            lastSuccessfulCheckMs = prefs[KEY_LAST_SUCCESSFUL_CHECK_MS] ?: 0L
        )
    }

    override suspend fun update(transform: (CachedUpdateState) -> CachedUpdateState) {
        val current = read()
        val next = transform(current)
        context.updateDataStore.edit { prefs ->
            prefs[KEY_ETAG] = next.etag
            prefs[KEY_RATE_LIMITED_UNTIL_MS] = next.rateLimitedUntilEpochMs
            prefs[KEY_SKIPPED_VERSION_TAG] = next.skippedVersionTag
            prefs[KEY_LAST_SUCCESSFUL_CHECK_MS] = next.lastSuccessfulCheckMs
            val release = next.cachedRelease
            if (release != null) {
                prefs[KEY_CACHED_TAG_NAME] = release.tagName
                prefs[KEY_CACHED_VERSION_NAME] = release.displayVersion
                prefs[KEY_CACHED_VERSION_CODE] = release.versionCode.toLong()
                prefs[KEY_CACHED_RELEASE_NAME] = release.name
                prefs[KEY_CACHED_RELEASE_NOTES] = release.changelog
                prefs[KEY_CACHED_RELEASE_PAGE_URL] = release.htmlUrl
                prefs[KEY_CACHED_APK_URL] = release.apkDownloadUrl.orEmpty()
                prefs[KEY_CACHED_APK_NAME] = release.apkAssetName.orEmpty()
                prefs[KEY_CACHED_APK_SIZE] = release.apkSizeBytes
            } else {
                prefs.remove(KEY_CACHED_TAG_NAME)
                prefs.remove(KEY_CACHED_VERSION_NAME)
                prefs.remove(KEY_CACHED_VERSION_CODE)
                prefs.remove(KEY_CACHED_RELEASE_NAME)
                prefs.remove(KEY_CACHED_RELEASE_NOTES)
                prefs.remove(KEY_CACHED_RELEASE_PAGE_URL)
                prefs.remove(KEY_CACHED_APK_URL)
                prefs.remove(KEY_CACHED_APK_NAME)
                prefs.remove(KEY_CACHED_APK_SIZE)
            }
        }
    }

    private companion object {
        val KEY_ETAG = stringPreferencesKey("update_etag")
        val KEY_RATE_LIMITED_UNTIL_MS = longPreferencesKey("update_rate_limited_until_ms")
        val KEY_SKIPPED_VERSION_TAG = stringPreferencesKey("update_skipped_version_tag")
        val KEY_LAST_SUCCESSFUL_CHECK_MS = longPreferencesKey("update_last_successful_check_ms")
        val KEY_CACHED_TAG_NAME = stringPreferencesKey("update_cached_tag_name")
        val KEY_CACHED_VERSION_NAME = stringPreferencesKey("update_cached_version_name")
        val KEY_CACHED_VERSION_CODE = longPreferencesKey("update_cached_version_code")
        val KEY_CACHED_RELEASE_NAME = stringPreferencesKey("update_cached_release_name")
        val KEY_CACHED_RELEASE_NOTES = stringPreferencesKey("update_cached_release_notes")
        val KEY_CACHED_RELEASE_PAGE_URL = stringPreferencesKey("update_cached_release_page_url")
        val KEY_CACHED_APK_URL = stringPreferencesKey("update_cached_apk_url")
        val KEY_CACHED_APK_NAME = stringPreferencesKey("update_cached_apk_name")
        val KEY_CACHED_APK_SIZE = longPreferencesKey("update_cached_apk_size")
    }
}

private class UrlConnectionUpdateTransport : UpdateHttpTransport {
    override suspend fun execute(
        method: String,
        url: String,
        headers: Map<String, String>,
        followRedirects: Boolean
    ): UpdateHttpResponse {
        var connection: HttpURLConnection? = null
        return try {
            connection = (URL(url).openConnection() as HttpURLConnection).apply {
                requestMethod = method
                connectTimeout = 10_000
                readTimeout = 15_000
                instanceFollowRedirects = followRedirects
                headers.forEach { (k, v) -> setRequestProperty(k, v) }
            }
            val code = connection.responseCode
            val message = connection.responseMessage.orEmpty()
            val responseHeaders = buildMap {
                for (i in 0 until connection.headerFields.size) {
                    val key = connection.getHeaderFieldKey(i) ?: continue
                    val value = connection.getHeaderField(i) ?: continue
                    put(key, value)
                }
            }
            val stream = if (method.equals("HEAD", ignoreCase = true)) {
                null
            } else if (code in 200..299) {
                connection.inputStream
            } else {
                connection.errorStream
            }
            val body = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            UpdateHttpResponse(
                statusCode = code,
                statusMessage = message,
                headers = responseHeaders,
                body = body
            )
        } finally {
            connection?.disconnect()
        }
    }
}
