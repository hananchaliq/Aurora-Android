package com.aurora.music.data

import android.content.Context
import com.aurora.music.BuildConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.URI
import java.util.concurrent.TimeUnit

@Serializable
data class UpdatePlatformEntry(
    val version: String = "",
    val downloadUrl: String = "",
    val url: String = "",
    val notes: String = "",
    val changelog: String = "",
    val releasedAt: String = "",
)

@Serializable
data class UpdatePlatforms(
    val android: UpdatePlatformEntry? = null,
    val ios: UpdatePlatformEntry? = null,
    val windows: UpdatePlatformEntry? = null,
)

@Serializable
data class UpdateFeedResponse(
    val latestVersion: String = "",
    val platforms: UpdatePlatforms? = null,
    val android: UpdatePlatformEntry? = null,
    val notes: String = "",
    val changelog: String = "",
)

data class AuroraAvailableUpdate(
    val version: String,
    val downloadUrl: String,
    val changelogSummary: String,
    val releasedAt: String = "",
)

/**
 * Lightweight automatic In-App Update Checker for Aurora Android:
 * - Polls `https://aurora.naan.my.id/api/releases` once per session (24h SharedPreferences throttle)
 * - Strictly compares SemVer against `BuildConfig.VERSION_NAME`
 * - Strictly validates download URLs to HTTPS on `github.com` or `aurora.naan.my.id` only!
 */
class AuroraUpdateChecker(
    private val context: Context,
    baseHttpClient: OkHttpClient,
) {
    private val httpClient: OkHttpClient = baseHttpClient.newBuilder()
        .connectTimeout(6, TimeUnit.SECONDS)
        .readTimeout(8, TimeUnit.SECONDS)
        .callTimeout(10, TimeUnit.SECONDS)
        .build()

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }
    private val prefs by lazy {
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    }

    @Volatile private var checkedThisSession = false

    suspend fun checkForUpdate(
        force: Boolean = false,
        currentVersion: String = BuildConfig.VERSION_NAME,
    ): AuroraAvailableUpdate? = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        if (!force) {
            if (checkedThisSession) return@withContext null
            val lastCheck = prefs.getLong(KEY_LAST_CHECK_MS, 0L)
            if (now - lastCheck in 0L until CHECK_THROTTLE_MS) {
                checkedThisSession = true
                // Still surface cached newer version if not dismissed
                return@withContext loadCachedUpdateIfValid(currentVersion)
            }
        }
        checkedThisSession = true

        runCatching {
            val req = Request.Builder()
                .url(RELEASES_API_URL)
                .header("User-Agent", "AuroraMusic/$currentVersion (Android)")
                .header("Accept", "application/json")
                .build()
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@withContext null
                val body = resp.body?.string().orEmpty()
                if (body.isBlank()) return@withContext null
                prefs.edit().putLong(KEY_LAST_CHECK_MS, now).apply()

                val feed = json.decodeFromString<UpdateFeedResponse>(body)
                val entry = feed.platforms?.android ?: feed.android ?: return@withContext null
                val remoteVersion = entry.version.trim().ifBlank { feed.latestVersion.trim() }
                if (!isNewerVersion(remoteVersion, currentVersion)) {
                    clearCachedUpdate()
                    return@withContext null
                }

                val candidateUrl = entry.downloadUrl.trim().ifBlank { entry.url.trim() }
                    .ifBlank { DEFAULT_DOWNLOAD_PAGE }
                val safeUrl = if (isTrustedDownloadUrl(candidateUrl)) candidateUrl else DEFAULT_DOWNLOAD_PAGE
                val summary = entry.notes.trim()
                    .ifBlank { entry.changelog.trim() }
                    .ifBlank { feed.notes.trim() }
                    .ifBlank { feed.changelog.trim() }
                    .ifBlank { "Pembaruan Aurora v$remoteVersion tersedia dengan peningkatan stabilitas & fitur terbaru." }
                    .take(260)

                val update = AuroraAvailableUpdate(
                    version = remoteVersion.removePrefix("v").removePrefix("V"),
                    downloadUrl = safeUrl,
                    changelogSummary = summary,
                    releasedAt = entry.releasedAt.trim(),
                )
                saveCachedUpdate(update)
                if (!force && isVersionDismissed(update.version)) {
                    null
                } else {
                    update
                }
            }
        }.onFailure {
            if (it is CancellationException) throw it
        }.getOrNull()
    }

    fun dismissUpdate(version: String) {
        val clean = version.trim().removePrefix("v").removePrefix("V")
        prefs.edit().putString(KEY_DISMISSED_VERSION, clean).apply()
    }

    private fun isVersionDismissed(version: String): Boolean {
        val clean = version.trim().removePrefix("v").removePrefix("V")
        return prefs.getString(KEY_DISMISSED_VERSION, null) == clean
    }

    private fun saveCachedUpdate(update: AuroraAvailableUpdate) {
        prefs.edit()
            .putString(KEY_CACHED_VERSION, update.version)
            .putString(KEY_CACHED_URL, update.downloadUrl)
            .putString(KEY_CACHED_NOTES, update.changelogSummary)
            .putString(KEY_CACHED_RELEASED_AT, update.releasedAt)
            .apply()
    }

    private fun clearCachedUpdate() {
        prefs.edit()
            .remove(KEY_CACHED_VERSION)
            .remove(KEY_CACHED_URL)
            .remove(KEY_CACHED_NOTES)
            .remove(KEY_CACHED_RELEASED_AT)
            .apply()
    }

    private fun loadCachedUpdateIfValid(currentVersion: String): AuroraAvailableUpdate? {
        val ver = prefs.getString(KEY_CACHED_VERSION, null)?.trim() ?: return null
        if (!isNewerVersion(ver, currentVersion)) return null
        if (isVersionDismissed(ver)) return null
        val url = prefs.getString(KEY_CACHED_URL, null)?.trim().orEmpty()
        val safeUrl = if (isTrustedDownloadUrl(url)) url else DEFAULT_DOWNLOAD_PAGE
        val notes = prefs.getString(KEY_CACHED_NOTES, null)?.trim().orEmpty()
            .ifBlank { "Pembaruan Aurora v$ver siap diunduh." }
        val releasedAt = prefs.getString(KEY_CACHED_RELEASED_AT, null)?.trim().orEmpty()
        return AuroraAvailableUpdate(ver, safeUrl, notes, releasedAt)
    }

    companion object {
        const val RELEASES_API_URL = "https://aurora.naan.my.id/api/releases"
        const val DEFAULT_DOWNLOAD_PAGE = "https://aurora.naan.my.id/"
        private const val CHECK_THROTTLE_MS = 24L * 60L * 60L * 1000L
        private const val PREFS_NAME = "aurora_update_checker_prefs"
        private const val KEY_LAST_CHECK_MS = "last_check_ms"
        private const val KEY_DISMISSED_VERSION = "dismissed_version"
        private const val KEY_CACHED_VERSION = "cached_version"
        private const val KEY_CACHED_URL = "cached_url"
        private const val KEY_CACHED_NOTES = "cached_notes"
        private const val KEY_CACHED_RELEASED_AT = "cached_released_at"

        fun parseSemVer(raw: String): Triple<Int, Int, Int>? {
            val cleaned = raw.trim().removePrefix("v").removePrefix("V")
                .substringBefore('-')
                .substringBefore('+')
            if (cleaned.isBlank()) return null
            val parts = cleaned.split(".")
            if (parts.isEmpty() || parts.size > 4) return null
            val major = parts.getOrNull(0)?.toIntOrNull() ?: return null
            val minor = parts.getOrNull(1)?.toIntOrNull() ?: 0
            val patch = parts.getOrNull(2)?.toIntOrNull() ?: 0
            if (major < 0 || minor < 0 || patch < 0) return null
            return Triple(major, minor, patch)
        }

        fun isNewerVersion(remoteVersion: String, currentVersion: String): Boolean {
            val r = parseSemVer(remoteVersion) ?: return false
            val c = parseSemVer(currentVersion) ?: return false
            if (r.first != c.first) return r.first > c.first
            if (r.second != c.second) return r.second > c.second
            return r.third > c.third
        }

        /**
         * Strictly validates that update download links are HTTPS on `github.com` or `aurora.naan.my.id`.
         */
        fun isTrustedDownloadUrl(rawUrl: String): Boolean {
            val trimmed = rawUrl.trim()
            if (trimmed.isBlank()) return false
            val uri = runCatching { URI(trimmed) }.getOrNull() ?: return false
            if (!uri.scheme.equals("https", ignoreCase = true)) return false
            val host = uri.host?.lowercase() ?: return false
            return host == "github.com" || host == "aurora.naan.my.id"
        }
    }
}
