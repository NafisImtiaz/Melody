package com.melody.app.data

import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.runBlocking
import org.junit.Test

class AppUpdateManagerTest {

    private class FakeCacheStore(
        initial: CachedUpdateState = CachedUpdateState()
    ) : UpdateCacheStore {
        var state: CachedUpdateState = initial
        override suspend fun read(): CachedUpdateState = state
        override suspend fun update(transform: (CachedUpdateState) -> CachedUpdateState) {
            state = transform(state)
        }
    }

    private class FakeTransport(
        private val handler: (method: String, url: String, headers: Map<String, String>, followRedirects: Boolean) -> UpdateHttpResponse
    ) : UpdateHttpTransport {
        val requests = mutableListOf<Triple<String, String, Map<String, String>>>()
        override suspend fun execute(
            method: String,
            url: String,
            headers: Map<String, String>,
            followRedirects: Boolean
        ): UpdateHttpResponse {
            requests += Triple(method, url, headers)
            return handler(method, url, headers, followRedirects)
        }
    }

    @Test
    fun fetchLatestRelease_on403WithRateLimitReset_fallsBackToGithubWebAndParsesApk() = runBlocking {
        val nowMs = 1_700_000_000_000L
        val resetEpochSec = (nowMs / 1000L) + 600L // 10 min from now
        val cache = FakeCacheStore()
        val transport = FakeTransport { method, url, _, followRedirects ->
            when {
                url.startsWith("https://api.github.com/") -> UpdateHttpResponse(
                    statusCode = 403,
                    statusMessage = "rate limit exceeded",
                    headers = mapOf(
                        "X-RateLimit-Remaining" to "0",
                        "X-RateLimit-Reset" to resetEpochSec.toString()
                    )
                )
                method == "HEAD" && url == "https://github.com/NafisImtiaz/Melody/releases/latest" -> {
                    assertThat(followRedirects).isFalse()
                    UpdateHttpResponse(
                        statusCode = 302,
                        headers = mapOf("Location" to "https://github.com/NafisImtiaz/Melody/releases/tag/v1.0.7")
                    )
                }
                url == "https://github.com/NafisImtiaz/Melody/releases/expanded_assets/v1.0.7" -> UpdateHttpResponse(
                    statusCode = 200,
                    body = """
                        <div>
                          <a href="/NafisImtiaz/Melody/releases/download/v1.0.7/melody-arm64-v8a-release.apk">arm64</a>
                          <a href="/NafisImtiaz/Melody/releases/download/v1.0.7/melody-universal.apk">universal</a>
                        </div>
                    """.trimIndent()
                )
                else -> error("Unexpected request: $method $url")
            }
        }

        val manager = AppUpdateManager(
            context = null,
            cacheStore = cache,
            transport = transport,
            githubRepo = "NafisImtiaz/Melody",
            currentVersionName = "1.0.6",
            primaryAbi = "arm64-v8a",
            clockMs = { nowMs }
        )

        val result = manager.fetchLatestRelease()
        assertThat(result.isSuccess).isTrue()
        val release = result.getOrThrow()
        assertThat(release.tagName).isEqualTo("v1.0.7")
        assertThat(release.displayVersion).isEqualTo("1.0.7")
        assertThat(release.apkDownloadUrl)
            .isEqualTo("https://github.com/NafisImtiaz/Melody/releases/download/v1.0.7/melody-arm64-v8a-release.apk")
        assertThat(cache.state.rateLimitedUntilEpochMs).isEqualTo(resetEpochSec * 1000L)
        assertThat(cache.state.cachedRelease?.tagName).isEqualTo("v1.0.7")
    }

    @Test
    fun fetchLatestRelease_whenBothApiAndFallbackFailOn403_formatsReadableWaitTimeAndSkipsApiDuringBackoff() = runBlocking {
        val nowMs = 1_700_000_000_000L
        val resetEpochSec = (nowMs / 1000L) + 420L // 7 min
        val cache = FakeCacheStore()
        val transport = FakeTransport { _, url, _, _ ->
            if (url.startsWith("https://api.github.com/")) {
                UpdateHttpResponse(
                    statusCode = 403,
                    statusMessage = "rate limit exceeded",
                    headers = mapOf(
                        "X-RateLimit-Remaining" to "0",
                        "X-RateLimit-Reset" to resetEpochSec.toString()
                    )
                )
            } else {
                UpdateHttpResponse(statusCode = 503, statusMessage = "Service Unavailable")
            }
        }

        val manager = AppUpdateManager(
            context = null,
            cacheStore = cache,
            transport = transport,
            githubRepo = "NafisImtiaz/Melody",
            currentVersionName = "1.0.6",
            primaryAbi = "arm64-v8a",
            clockMs = { nowMs }
        )

        val first = manager.fetchLatestRelease()
        assertThat(first.isFailure).isTrue()
        assertThat(first.exceptionOrNull()?.message)
            .isEqualTo("github rate limit reached — try again in 7 min")
        assertThat(cache.state.lastSuccessfulCheckMs).isEqualTo(0L)

        // Second check during backoff should skip api.github.com and go straight to github.com fallback
        transport.requests.clear()
        val second = manager.fetchLatestRelease()
        assertThat(second.isFailure).isTrue()
        assertThat(transport.requests.none { it.second.startsWith("https://api.github.com/") }).isTrue()
    }

    @Test
    fun fetchLatestRelease_sendsETagAndReusesCachedReleaseOn304() = runBlocking {
        val nowMs = 1_700_000_000_000L
        val cached = ReleaseInfo(
            tagName = "v1.0.7",
            displayVersion = "1.0.7",
            name = "Melody 1.0.7",
            changelog = "- Fix rate limit",
            htmlUrl = "https://github.com/NafisImtiaz/Melody/releases/tag/v1.0.7",
            apkDownloadUrl = "https://github.com/NafisImtiaz/Melody/releases/download/v1.0.7/app-release.apk",
            apkAssetName = "app-release.apk",
            apkSizeBytes = 12_345L
        )
        val cache = FakeCacheStore(
            CachedUpdateState(
                etag = "\"abc123\"",
                cachedRelease = cached,
                rateLimitedUntilEpochMs = 0L
            )
        )
        val transport = FakeTransport { _, url, headers, _ ->
            assertThat(url).isEqualTo("https://api.github.com/repos/NafisImtiaz/Melody/releases/latest")
            assertThat(headers["User-Agent"]).isEqualTo("Melody-Android/1.0.6")
            assertThat(headers["Accept"]).isEqualTo("application/vnd.github+json")
            assertThat(headers["If-None-Match"]).isEqualTo("\"abc123\"")
            UpdateHttpResponse(statusCode = 304)
        }

        val manager = AppUpdateManager(
            context = null,
            cacheStore = cache,
            transport = transport,
            githubRepo = "NafisImtiaz/Melody",
            currentVersionName = "1.0.6",
            primaryAbi = "arm64-v8a",
            clockMs = { nowMs }
        )

        val result = manager.fetchLatestRelease()
        assertThat(result.isSuccess).isTrue()
        assertThat(result.getOrThrow()).isEqualTo(cached)
        assertThat(cache.state.lastSuccessfulCheckMs).isEqualTo(nowMs)
    }

    @Test
    fun coldStartCachedPrompt_passiveDismissResurfacesOnNextStart_explicitSkipSuppressesUntilNewerVersion() = runBlocking {
        val release107 = ReleaseInfo(
            tagName = "v1.0.7",
            displayVersion = "1.0.7",
            name = "Melody 1.0.7",
            changelog = "Bug fixes",
            htmlUrl = "https://github.com/NafisImtiaz/Melody/releases/tag/v1.0.7",
            apkDownloadUrl = null,
            apkAssetName = null,
            apkSizeBytes = 0L
        )
        val release108 = release107.copy(
            tagName = "v1.0.8",
            displayVersion = "1.0.8",
            name = "Melody 1.0.8",
            htmlUrl = "https://github.com/NafisImtiaz/Melody/releases/tag/v1.0.8"
        )
        val cache = FakeCacheStore(CachedUpdateState(cachedRelease = release107))
        val transport = FakeTransport { _, _, _, _ -> UpdateHttpResponse(statusCode = 500) }
        val manager = AppUpdateManager(
            context = null,
            cacheStore = cache,
            transport = transport,
            githubRepo = "NafisImtiaz/Melody",
            currentVersionName = "1.0.6",
            primaryAbi = "arm64-v8a",
            clockMs = { 1_700_000_000_000L }
        )

        // Current session passive dismiss hides it for this session only
        assertThat(manager.getCachedPendingUpdate(dismissedForSession = true)).isNull()
        // Next cold start (new session, dismissedForSession = false) surfaces 1.0.7 again
        assertThat(manager.getCachedPendingUpdate(dismissedForSession = false)).isEqualTo(release107)

        // Explicit skip suppresses 1.0.7 on cold start
        manager.skipVersion(release107)
        assertThat(manager.getCachedPendingUpdate(dismissedForSession = false)).isNull()
        assertThat(manager.isVersionSkipped(release107)).isTrue()

        // Newer version 1.0.8 is not suppressed by skipping 1.0.7
        cache.update { it.copy(cachedRelease = release108) }
        assertThat(manager.getCachedPendingUpdate(dismissedForSession = false)).isEqualTo(release108)
        assertThat(manager.isVersionSkipped(release108)).isFalse()
    }
}
