package io.github.hypertoolspro.compose.service

import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/**
 * A published GitHub Release, used for update checks and the version history page.
 */
internal data class AppRelease(
    val version: String,
    val title: String,
    val date: String,
    val notes: String,
    val pageUrl: String,
    val apkUrl: String?,
    val prerelease: Boolean,
) {
    /** One-line summary for the collapsed history card. */
    val summary: String
        get() = notes.lineSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() && !it.startsWith("#") && it != "---" }
            .map { it.removePrefix("- ").removePrefix("* ").trim() }
            .filter { it.isNotEmpty() }
            .joinToString(" · ")
}

/**
 * Reads release metadata from the public GitHub Releases API.
 *
 * The repository must be public for unauthenticated requests to succeed. No token is
 * embedded in the APK. The history and update check use the same API so the app only
 * needs one source of truth for release versions, notes and APK links.
 */
internal object ReleaseService {
    private const val RELEASES_API =
        "https://api.github.com/repos/HypertoolsPRO/HyperToolsPro/releases?per_page=100"
    private const val NETWORK_TIMEOUT_MILLIS = 10_000
    private const val VERSION_PART_COUNT = 3

    suspend fun fetchReleases(): List<AppRelease> = withContext(Dispatchers.IO) {
        val body = request(RELEASES_API)
        val array = JSONArray(body)
        buildList(array.length()) {
            for (index in 0 until array.length()) {
                val item = array.optJSONObject(index) ?: continue
                parseRelease(item)?.let(::add)
            }
        }
    }

    /** The newest non-prerelease release, or null when the repository has no releases yet. */
    suspend fun fetchLatestStable(): AppRelease? =
        fetchReleases().firstOrNull { !it.prerelease }

    fun isNewer(remote: String, current: String): Boolean {
        val remoteParts = versionParts(remote)
        val currentParts = versionParts(current)
        for (index in 0 until VERSION_PART_COUNT) {
            if (remoteParts[index] > currentParts[index]) return true
            if (remoteParts[index] < currentParts[index]) return false
        }
        return false
    }

    private fun versionParts(version: String): List<Int> = version
        .removePrefix("v")
        .removePrefix("V")
        .split('.')
        .take(VERSION_PART_COUNT)
        .map { part -> part.takeWhile(Char::isDigit).toIntOrNull() ?: 0 }
        .let { parts -> List(VERSION_PART_COUNT) { index -> parts.getOrElse(index) { 0 } } }

    private fun parseRelease(json: JSONObject): AppRelease? {
        val version = json.text("tag_name").removePrefix("v").removePrefix("V")
        if (version.isBlank()) return null
        var apkUrl: String? = null
        val assets = json.optJSONArray("assets")
        if (assets != null) {
            for (index in 0 until assets.length()) {
                val asset = assets.optJSONObject(index) ?: continue
                if (asset.text("name").endsWith(".apk", ignoreCase = true)) {
                    apkUrl = asset.text("browser_download_url").ifBlank { null }
                    if (apkUrl != null) break
                }
            }
        }
        val date = json.text("published_at").ifBlank { json.text("created_at") }.take(10)
        val pageUrl = json.text("html_url").ifBlank {
            "https://github.com/HypertoolsPRO/HyperToolsPro/releases/tag/v$version"
        }
        return AppRelease(
            version = version,
            title = json.text("name").ifBlank { version },
            date = date,
            notes = json.text("body"),
            pageUrl = pageUrl,
            apkUrl = apkUrl,
            prerelease = json.optBoolean("prerelease", false),
        )
    }

    private fun request(url: String): String {
        val connection = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = NETWORK_TIMEOUT_MILLIS
            readTimeout = NETWORK_TIMEOUT_MILLIS
            requestMethod = "GET"
            setRequestProperty("Accept", "application/vnd.github+json")
            setRequestProperty("User-Agent", "HyperToolsPro/${io.github.hypertoolspro.BuildConfig.VERSION_NAME}")
        }
        try {
            val code = connection.responseCode
            if (code != HttpURLConnection.HTTP_OK) {
                val detail = runCatching {
                    connection.errorStream?.bufferedReader()?.use { it.readText() }
                }.getOrNull()
                throw IOException("GitHub releases request failed (HTTP $code)" + detail.orEmpty().let { if (it.isBlank()) "" else ": ${it.take(200)}" })
            }
            return connection.inputStream.bufferedReader().use { it.readText() }
        } finally {
            connection.disconnect()
        }
    }
}

private fun JSONObject.text(key: String): String = if (isNull(key)) "" else optString(key)
