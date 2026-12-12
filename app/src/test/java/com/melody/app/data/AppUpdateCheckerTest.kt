package com.melody.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AppUpdateCheckerTest {

    private val repo = "NafisImtiaz/Melody"

    private fun release(tag: String, code: Int = 0) = ReleaseInfo(
        tagName = tag, displayVersion = tag, name = tag, changelog = "",
        htmlUrl = "https://github.com/$repo/releases/tag/$tag",
        apkDownloadUrl = null, apkAssetName = null, apkSizeBytes = 0L, versionCode = code
    )

    @Test
    fun notModified_preservesCachedValidatorsAndSendsHeaders() {
        var seen: Map<String, String> = emptyMap()
        val client = UpdateHttpClient { _, _, headers, _ ->
            seen = headers
            UpdateHttpResponse(304, "", emptyMap())
        }
        val result = AppUpdateManager.fetchLatestReleaseCore(
            repo = repo, currentVersionName = "1.0.7", primaryAbi = null,
            cachedETag = "\"abc\"", cachedLastModified = "Wed, 01 Jan 2025 00:00:00 GMT",
            httpClient = client
        )
        assertTrue(result is FetchReleaseResult.NotModified)
        result as FetchReleaseResult.NotModified
        assertEquals("\"abc\"", result.etag)
        assertEquals("Wed, 01 Jan 2025 00:00:00 GMT", result.lastModified)
        assertEquals("\"abc\"", seen["If-None-Match"])
        assertEquals("Wed, 01 Jan 2025 00:00:00 GMT", seen["If-Modified-Since"])
        assertEquals("Melody-Android/1.0.7", seen["User-Agent"])
        assertEquals("application/vnd.github+json", seen["Accept"])
    }

    @Test
    fun rateLimited403_fallsBackToWebRedirectTag() {
        val now = 1_000_000L
        val client = UpdateHttpClient { url, method, _, _ ->
            when {
                url.startsWith("https://api.github.com/") -> UpdateHttpResponse(
                    403, "{}",
                    mapOf("x-ratelimit-remaining" to "0", "x-ratelimit-reset" to ((now / 1000) + 600).toString())
                )
                url == "https://github.com/$repo/releases/latest" ->
                    UpdateHttpResponse(302, "", mapOf("Location" to "https://github.com/$repo/releases/tag/v1.0.8"))
                else -> UpdateHttpResponse(200, "", emptyMap())
            }
        }
        val result = AppUpdateManager.fetchLatestReleaseCore(
            repo = repo, currentVersionName = "1.0.7", primaryAbi = null,
            nowMs = now, httpClient = client
        )
        assertTrue(result is FetchReleaseResult.Updated)
        result as FetchReleaseResult.Updated
        assertEquals("v1.0.8", result.release.tagName)
        assertTrue(result.rateLimitedUntilEpochMs > now)
    }

    @Test
    fun rateLimited_noFallback_reportsRateLimitMessage() {
        val now = 1_000_000L
        val client = UpdateHttpClient { url, _, _, _ ->
            if (url.startsWith("https://api.github.com/")) {
                UpdateHttpResponse(403, "{}", mapOf("x-ratelimit-remaining" to "0"))
            } else {
                UpdateHttpResponse(500, "", emptyMap())
            }
        }
        val result = AppUpdateManager.fetchLatestReleaseCore(
            repo = repo, currentVersionName = "1.0.7", primaryAbi = null,
            nowMs = now, httpClient = client
        )
        assertTrue(result is FetchReleaseResult.Failure)
        result as FetchReleaseResult.Failure
        assertTrue(result.error.message!!.startsWith("github rate limit reached — try again in"))
    }

    @Test
    fun passiveDismissal_doesNotSkip_explicitSkipPersistsUntil109() {
        val r108 = release("v1.0.8", 9)
        // Passive dismissal: only in-memory tag; after cold start (null) prompt returns.
        assertFalse(AppUpdatePolicy.shouldPrompt(r108, "1.0.7", 8, "", 0, "v1.0.8"))
        assertTrue(AppUpdatePolicy.shouldPrompt(r108, "1.0.7", 8, "", 0, null))
        // Explicit skip persists.
        assertFalse(AppUpdatePolicy.shouldPrompt(r108, "1.0.7", 8, "v1.0.8", 9, null))
        // Newer 1.0.9 prompts again.
        assertTrue(AppUpdatePolicy.shouldPrompt(release("v1.0.9", 10), "1.0.7", 8, "v1.0.8", 9, null))
    }

    @Test
    fun installedNewerOrEqual_clearsCachedRelease() {
        val cached = release("v1.0.8", 9)
        assertTrue(AppUpdatePolicy.shouldClearCachedRelease(cached, "1.0.8", 9))
        assertTrue(AppUpdatePolicy.shouldClearCachedRelease(cached, "1.0.9", 10))
        assertFalse(AppUpdatePolicy.shouldClearCachedRelease(cached, "1.0.7", 8))
        assertFalse(AppUpdatePolicy.shouldClearCachedRelease(null, "1.0.7", 8))
        assertFalse(AppUpdatePolicy.shouldPrompt(cached, "1.0.8", 9, "", 0, null))
        assertNull(null as String?)
    }
}
