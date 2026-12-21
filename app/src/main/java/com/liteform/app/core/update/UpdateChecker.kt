package com.liteform.app.core.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

data class ReleaseAsset(
    val name: String,
    val downloadUrl: String,
    val sizeBytes: Long
)

data class UpdateInfo(
    val latestVersion: String,
    val releaseName: String,
    val notes: String,
    val htmlUrl: String,
    val asset: ReleaseAsset
)

/** Strips a leading `v`/`V` and any `-suffix` (e.g. `v1.0.2-beta` -> `1.0.2`). */
fun normalizeVersion(raw: String): String {
    val trimmed = raw.trim().removePrefix("v").removePrefix("V")
    return trimmed.substringBefore('-').trim()
}

/**
 * Compares dotted numeric versions. Missing components count as 0,
 * so `2.0` == `2.0.0` and `1.10.0` > `1.9.9`. Non-numeric input compares as 0.
 * Returns >0 if [a] is newer, <0 if [b] is newer, 0 if equal.
 */
fun compareVersions(a: String, b: String): Int {
    fun parts(v: String): List<Int> =
        normalizeVersion(v).split('.').map { it.toIntOrNull() ?: 0 }
    val pa = parts(a)
    val pb = parts(b)
    val len = maxOf(pa.size, pb.size)
    for (i in 0 until len) {
        val x = pa.getOrElse(i) { 0 }
        val y = pb.getOrElse(i) { 0 }
        if (x != y) return x.compareTo(y)
    }
    return 0
}

/** Picks the APK asset reported for the release: prefer a LiteForm APK, otherwise the first APK. */
fun pickApkAsset(assets: List<ReleaseAsset>): ReleaseAsset? {
    val apks = assets.filter { it.name.lowercase().endsWith(".apk") && it.downloadUrl.isNotBlank() }
    return apks.firstOrNull { it.name.contains("LiteForm", ignoreCase = true) } ?: apks.firstOrNull()
}

/**
 * Update *notifier* only: checks GitHub Releases for a newer version and opens
 * the release page in the user's browser. LiteForm deliberately never downloads
 * an APK itself and never requests install permission — the user downloads and
 * installs updates manually through the browser, like any normal APK install.
 */
object UpdateChecker {

    const val REPO_OWNER = "Rkjbad50"
    const val REPO_NAME = "LiteForm"
    const val LATEST_RELEASE_API =
        "https://api.github.com/repos/$REPO_OWNER/$REPO_NAME/releases/latest"

    fun currentVersionName(context: Context): String = try {
        val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val flags = android.content.pm.PackageManager.PackageInfoFlags.of(0)
            context.packageManager.getPackageInfo(context.packageName, flags)
        } else {
            @Suppress("DEPRECATION")
            context.packageManager.getPackageInfo(context.packageName, 0)
        }
        info.versionName ?: "0.0.0"
    } catch (_: Exception) {
        "0.0.0"
    }

    /**
     * Returns [UpdateInfo] when the latest GitHub release is newer than
     * [currentVersion], or null when already up to date / no APK asset exists.
     * @throws IOException on network or HTTP errors; IllegalStateException on bad JSON.
     */
    suspend fun fetchLatestUpdate(currentVersion: String): UpdateInfo? = withContext(Dispatchers.IO) {
        val connection = (URL(LATEST_RELEASE_API).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 15_000
            readTimeout = 30_000
            setRequestProperty("Accept", "application/vnd.github+json")
            setRequestProperty("User-Agent", "LiteForm-Android")
        }
        try {
            val code = connection.responseCode
            if (code !in 200..299) throw IOException("GitHub returned HTTP $code")
            val body = connection.inputStream.bufferedReader().use { it.readText() }
            parseLatestRelease(body, currentVersion)
        } finally {
            connection.disconnect()
        }
    }

    /** Parses the GitHub `releases/latest` JSON. Returns null if not newer or no APK asset. */
    fun parseLatestRelease(json: String, currentVersion: String): UpdateInfo? {
        val root = JSONObject(json)
        val tag = root.optString("tag_name")
        if (tag.isBlank()) throw IllegalStateException("Release response missing tag_name")
        val latest = normalizeVersion(tag)
        if (compareVersions(latest, currentVersion) <= 0) return null

        val assetsArray = root.optJSONArray("assets") ?: return null
        val assets = buildList {
            for (i in 0 until assetsArray.length()) {
                val item = assetsArray.optJSONObject(i) ?: continue
                add(
                    ReleaseAsset(
                        name = item.optString("name"),
                        downloadUrl = item.optString("browser_download_url"),
                        sizeBytes = item.optLong("size", 0L)
                    )
                )
            }
        }
        val asset = pickApkAsset(assets) ?: return null
        return UpdateInfo(
            latestVersion = latest,
            releaseName = root.optString("name").ifBlank { tag },
            notes = root.optString("body"),
            htmlUrl = root.optString("html_url"),
            asset = asset
        )
    }

    /** Opens the GitHub release page in the user's browser. Returns false if no browser handles it. */
    fun openReleasePage(context: Context, htmlUrl: String): Boolean {
        if (htmlUrl.isBlank()) return false
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(htmlUrl)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return try {
            context.startActivity(intent)
            true
        } catch (_: Exception) {
            false
        }
    }
}
